/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements. See the NOTICE file distributed with this
 * work for additional information regarding copyright ownership. The ASF
 * licenses this file to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations
 * under the License.
 */

package org.apache.texera.plugin.manager

import org.apache.texera.plugin.contract.ConnectorPlugin

import java.io.IOException
import java.net.Socket
import java.nio.file.{Files, Path}
import scala.collection.mutable
import scala.jdk.CollectionConverters._
import scala.jdk.StreamConverters._

/** A discovered plugin and its current state. */
final class InstalledPlugin(val manifest: Manifest, val dir: Path) {
  @volatile var enabled: Boolean = true
}

/**
 * The plugin manager.
 *
 * Responsibilities a real Texera plugin manager has, all exercised here:
 *   - DISCOVERY : scan a plugins directory for `plugin.yaml` manifests.
 *   - REGISTRY  : track installed plugins, their contract, transport, state.
 *   - LIFECYCLE : enable / disable; start an external plugin's process.
 *   - BINDING   : hand core a `ConnectorPlugin`, native or external, uniformly.
 *
 * Core calls [[connector]] and never learns which transport it got.
 */
final class PluginManager(pluginsDir: Path) {

  private val registry = mutable.LinkedHashMap.empty[String, InstalledPlugin]
  private val active = mutable.Map.empty[String, ConnectorPlugin]
  private val processes = mutable.Map.empty[String, Process]

  /** Scan `pluginsDir/<plugin>/plugin.yaml` and register every valid manifest. */
  def discover(): Seq[InstalledPlugin] = {
    registry.clear()
    if (!Files.isDirectory(pluginsDir)) return Seq.empty
    Files
      .list(pluginsDir)
      .toScala(List)
      .filter(Files.isDirectory(_))
      .sorted
      .foreach { dir =>
        val manifestPath = dir.resolve("plugin.yaml")
        if (Files.isRegularFile(manifestPath)) {
          try {
            val manifest = Manifest.load(manifestPath)
            if (registry.contains(manifest.id))
              throw new IllegalStateException(s"duplicate plugin id '${manifest.id}'")
            registry(manifest.id) = new InstalledPlugin(manifest, dir)
          } catch {
            case e: Exception =>
              System.err.println(s"  ! skipping $dir: ${e.getMessage}")
          }
        }
      }
    list
  }

  def list: Seq[InstalledPlugin] = registry.values.toSeq

  def get(id: String): InstalledPlugin =
    registry.getOrElse(id, throw new NoSuchElementException(s"no plugin '$id' installed"))

  def enable(id: String): Unit = get(id).enabled = true

  def disable(id: String): Unit = {
    get(id).enabled = false
    active.remove(id).foreach(_.close())
  }

  /**
   * Resolve a plugin to a live `ConnectorPlugin`, instantiating its transport on
   * first use. Starting an external plugin's process (if a `start` command is
   * given) and waiting for its port happens here.
   */
  def connector(id: String): ConnectorPlugin = {
    val installed = get(id)
    require(installed.enabled, s"plugin '$id' is disabled")
    require(installed.manifest.contract == "connector/v1", s"plugin '$id' is not a connector")

    active.getOrElseUpdate(
      id, {
        installed.manifest.transport match {
          case "native" =>
            NativeConnectorLoader.load(installed.manifest.nativeSpec.get, installed.dir)

          case "external" =>
            val spec = installed.manifest.externalSpec.get
            spec.start.foreach(cmd => startProcess(id, cmd, installed.dir))
            waitForPort(spec.endpoint)
            new ExternalConnector(spec.endpoint)
        }
      }
    )
  }

  private def startProcess(id: String, command: List[String], dir: Path): Unit = {
    val pb = new ProcessBuilder(command.asJava)
    pb.directory(dir.toFile)
    pb.inheritIO()
    processes(id) = pb.start()
  }

  /** Block until a TCP port accepts a connection, or fail after a timeout. */
  private def waitForPort(endpoint: String, timeoutMs: Long = 10000): Unit = {
    val Array(host, port) = endpoint.split(":", 2)
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
      try {
        val s = new Socket(host, port.toInt)
        s.close()
        return
      } catch {
        case _: IOException => Thread.sleep(150)
      }
    }
    throw new IllegalStateException(s"external plugin at $endpoint did not come up in ${timeoutMs}ms")
  }

  /** Release connectors and terminate any processes we started. */
  def shutdown(): Unit = {
    active.values.foreach(c => try c.close() catch { case _: Throwable => () })
    active.clear()
    processes.values.foreach(p => if (p.isAlive) p.destroy())
    processes.clear()
  }
}
