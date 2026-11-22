/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package org.apache.texera.amber.operator.plugin

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.jsontype.NamedType
import org.apache.texera.amber.core.executor.ExecutorClassLoader
import org.apache.texera.amber.util.JSONUtils

import java.net.{URL, URLClassLoader}
import java.nio.file.{Files, Path, Paths}
import java.util.ServiceLoader
import java.util.concurrent.ConcurrentHashMap
import scala.jdk.CollectionConverters._
import scala.util.Using

/**
  * Discovers [[OperatorPlugin]]s and registers their operators as Jackson
  * subtypes of `LogicalOp`.
  *
  * Plugins are found two ways, both through the same `ServiceLoader` contract:
  *   - on the application classpath (a plugin bundled with a deployment), and
  *   - in a plugins DIRECTORY: every `*.jar` there is loaded into an isolated
  *     child classloader whose parent is core's loader, so a plugin jar need
  *     NOT be on the classpath. The directory comes from `-Dtexera.plugins.dir`
  *     or the `TEXERA_PLUGINS_DIR` environment variable.
  *
  * Registering on the shared `JSONUtils.objectMapper` is all it takes: it is the
  * mapper used both to (de)serialize workflows AND the one
  * `OperatorMetadataGenerator` enumerates for the UI palette. So a registered
  * plugin operator becomes usable and visible WITHOUT editing `LogicalOp`.
  */
object OperatorPluginRegistry {

  private val PluginsDirProperty = "texera.plugins.dir"
  private val PluginsDirEnv = "TEXERA_PLUGINS_DIR"

  @volatile private var initialized = false
  // One classloader per plugins directory, so repeated discovery reuses the same
  // loaded Class instances (stable identities for Jackson subtype registration).
  private val loaderCache = new ConcurrentHashMap[String, ClassLoader]()

  /**
    * The plugins directory, if configured via `-Dtexera.plugins.dir` or
    * `$TEXERA_PLUGINS_DIR` and it exists.
    */
  def pluginsDir: Option[Path] =
    sys.props
      .get(PluginsDirProperty)
      .orElse(sys.env.get(PluginsDirEnv))
      .map(Paths.get(_))
      .filter(Files.isDirectory(_))

  private def jarUrls(dir: Path): Array[URL] =
    Using.resource(Files.list(dir)) { stream =>
      stream
        .iterator()
        .asScala
        .filter(p => p.getFileName.toString.toLowerCase.endsWith(".jar"))
        .toList
        .sortBy(_.getFileName.toString)
        .map(_.toUri.toURL)
        .toArray
    }

  /**
    * Classloader used for discovery. When a non-empty plugins directory is
    * configured, it is a [[URLClassLoader]] over those jars whose parent is
    * core's loader (so plugins link against the same contract classes, and
    * `ServiceLoader` also still sees any classpath-bundled plugins via the
    * parent). Otherwise it is core's own classloader.
    */
  def pluginClassLoader: ClassLoader =
    pluginsDir match {
      case Some(dir) =>
        val urls = jarUrls(dir)
        if (urls.isEmpty) getClass.getClassLoader
        else
          loaderCache.computeIfAbsent(
            dir.toAbsolutePath.toString,
            _ => new URLClassLoader(urls, getClass.getClassLoader)
          )
      case None => getClass.getClassLoader
    }

  /** All operator plugins visible on the classpath and in the plugins directory. */
  def discover(): Seq[OperatorPlugin] =
    ServiceLoader.load(classOf[OperatorPlugin], pluginClassLoader).iterator().asScala.toSeq

  /**
    * Register every discovered plugin operator as a subtype on `mapper`.
    * Returns the registrations applied (useful for logging/tests).
    */
  def registerAll(mapper: ObjectMapper): Seq[OperatorRegistration] = {
    val registrations = discover().flatMap(_.operators)
    registrations.foreach { r =>
      mapper.registerSubtypes(new NamedType(r.descriptorClass, r.operatorType))
    }
    registrations
  }

  /**
    * Idempotently register all plugin operators on the shared Texera mapper.
    * Call once early in application bootstrap; it is also triggered lazily the
    * first time `OperatorMetadataGenerator` is used.
    */
  def init(): Unit =
    synchronized {
      if (!initialized) {
        registerAll(JSONUtils.objectMapper)
        // Let the engine resolve directory-loaded executors by class name through
        // the same loader that discovered them (a no-op when no plugins dir is set,
        // since pluginClassLoader is then core's own loader).
        ExecutorClassLoader.set(pluginClassLoader)
        initialized = true
      }
    }
}
