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

import java.net.{URL, URLClassLoader}
import java.nio.file.Path
import java.util.ServiceLoader
import scala.jdk.CollectionConverters._

/**
 * NATIVE transport.
 *
 * Loads a plugin jar into an isolated child classloader and resolves a
 * `ConnectorPlugin` via `java.util.ServiceLoader`. The child's parent is core's
 * own classloader, so the plugin's references to the contract classes resolve
 * to the exact same types core uses -- no shading, no reflection gymnastics.
 */
object NativeConnectorLoader {

  def load(spec: NativeSpec, baseDir: Path): ConnectorPlugin = {
    val urls: Array[URL] =
      spec.classpath.map(cp => baseDir.resolve(cp).toUri.toURL).toArray

    val loader = new URLClassLoader(urls, getClass.getClassLoader)

    val found = ServiceLoader.load(classOf[ConnectorPlugin], loader).iterator().asScala.toList
    if (found.isEmpty) {
      throw new IllegalStateException(
        s"no ConnectorPlugin service found on classpath ${spec.classpath.mkString(", ")} " +
          s"(is META-INF/services/${classOf[ConnectorPlugin].getName} present in the jar?)"
      )
    }
    // Prefer the declared entrypoint; fall back to the single provided service.
    found
      .find(_.getClass.getName == spec.entrypoint)
      .getOrElse(found.head)
  }
}
