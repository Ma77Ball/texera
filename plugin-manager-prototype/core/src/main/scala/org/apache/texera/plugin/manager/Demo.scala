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
import texera.plugin.connector.v1.connector.{ReadRequest, Record, Value}

import java.nio.file.Paths

/**
 * Runnable proof. Discovers plugins from a directory, then reads from every
 * enabled connector through ONE loop. The native (JVM jar) and external
 * (Python gRPC) connectors go through the exact same code -- that is the point.
 */
object Demo {

  def main(args: Array[String]): Unit = {
    val pluginsDir = Paths.get(if (args.nonEmpty) args(0) else "plugins-available").toAbsolutePath
    val manager = new PluginManager(pluginsDir)

    banner("1. DISCOVER")
    println(s"scanning: $pluginsDir\n")
    val installed = manager.discover()
    if (installed.isEmpty) {
      println("no plugins found. Did you run ./run.sh (it builds the jar and writes manifests)?")
      return
    }
    printRegistry(installed)

    try {
      banner("2. READ THROUGH EACH CONNECTOR (identical code path)")
      installed.filter(_.enabled).foreach { p =>
        readFrom(manager, p)
      }

      banner("3. LIFECYCLE: disable a plugin, prove it is gone")
      val victim = installed.head.manifest.id
      manager.disable(victim)
      println(s"disabled '$victim'. Now re-listing enabled connectors:")
      manager.list.filter(_.enabled).foreach(p => println(s"  - ${p.manifest.id}"))
      println(s"\nrequesting the disabled one should fail:")
      try manager.connector(victim)
      catch { case e: Exception => println(s"  blocked as expected: ${e.getMessage}") }
    } finally {
      manager.shutdown()
    }

    banner("DONE")
    println("Native and external connectors were consumed through the same")
    println("ConnectorPlugin interface. Core never branched on transport.")
  }

  private def readFrom(manager: PluginManager, p: InstalledPlugin): Unit = {
    val id = p.manifest.id
    println(s"\n>>> ${p.manifest.name}  [id=$id, transport=${p.manifest.transport}]")
    val connector: ConnectorPlugin = manager.connector(id) // native or external -- we don't care

    val info = connector.getInfo
    println(s"    info      : ${info.displayName} v${info.version}  caps=${info.capabilities.mkString(",")}")

    val request = ReadRequest(limit = 5)
    val schema = connector.getSchema(request)
    println(s"    schema    : ${schema.fields.map(f => s"${f.name}:${f.`type`}").mkString(", ")}")

    val rows = connector.read(request).take(5).toList
    println(s"    rows (${rows.size}):")
    rows.foreach(r => println(s"      ${render(r)}"))
  }

  private def render(record: Record): String =
    record.values.map(renderValue).mkString(" | ")

  private def renderValue(v: Value): String = v.kind match {
    case Value.Kind.StringValue(s) => s
    case Value.Kind.IntValue(i)    => i.toString
    case Value.Kind.DoubleValue(d) => d.toString
    case Value.Kind.BoolValue(b)   => b.toString
    case Value.Kind.IsNull(_)      => "<null>"
    case Value.Kind.Empty          => "<empty>"
  }

  private def printRegistry(plugins: Seq[InstalledPlugin]): Unit = {
    println(f"${"ID"}%-16s ${"CONTRACT"}%-14s ${"TRANSPORT"}%-10s ${"VERSION"}%-8s NAME")
    println("-" * 72)
    plugins.foreach { p =>
      val m = p.manifest
      println(f"${m.id}%-16s ${m.contract}%-14s ${m.transport}%-10s ${m.version}%-8s ${m.name}")
    }
  }

  private def banner(title: String): Unit =
    println(s"\n${"=" * 72}\n  $title\n${"=" * 72}")
}
