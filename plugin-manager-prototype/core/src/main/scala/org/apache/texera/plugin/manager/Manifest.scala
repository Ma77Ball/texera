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

import com.fasterxml.jackson.annotation.{JsonIgnoreProperties, JsonProperty}
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory
import com.fasterxml.jackson.module.scala.DefaultScalaModule
import com.fasterxml.jackson.databind.ObjectMapper

import java.nio.file.{Files, Path}

/** `native:` block of a manifest (transport = native). */
@JsonIgnoreProperties(ignoreUnknown = true)
final case class NativeSpec(
    entrypoint: String,
    classpath: List[String]
)

/** `external:` block of a manifest (transport = external). */
@JsonIgnoreProperties(ignoreUnknown = true)
final case class ExternalSpec(
    endpoint: String,
    start: Option[List[String]] = None
)

/**
 * In-memory form of a `plugin.yaml`. The authoritative schema is
 * contracts/plugin.schema.json; [[Manifest.validate]] enforces the parts the
 * manager relies on.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
final case class Manifest(
    apiVersion: String,
    id: String,
    name: String,
    version: String,
    contract: String,
    transport: String,
    @JsonProperty("native") nativeSpec: Option[NativeSpec] = None,
    @JsonProperty("external") externalSpec: Option[ExternalSpec] = None
) {

  /** Fail fast with a precise reason if the manifest is unusable. */
  def validate(): Unit = {
    require(apiVersion == "texera.plugin/v1", s"[$id] unsupported apiVersion '$apiVersion'")
    require(id.matches("^[a-z0-9][a-z0-9-]*$"), s"invalid plugin id '$id'")
    require(version.matches("^[0-9]+\\.[0-9]+\\.[0-9]+.*"), s"[$id] invalid version '$version'")
    require(contract == "connector/v1", s"[$id] unknown contract '$contract'")
    transport match {
      case "native" =>
        require(nativeSpec.isDefined, s"[$id] transport=native requires a 'native:' block")
        require(nativeSpec.get.classpath.nonEmpty, s"[$id] native.classpath is empty")
      case "external" =>
        require(externalSpec.isDefined, s"[$id] transport=external requires an 'external:' block")
        require(externalSpec.get.endpoint.contains(":"), s"[$id] external.endpoint must be host:port")
      case other =>
        throw new IllegalArgumentException(s"[$id] unknown transport '$other'")
    }
  }
}

object Manifest {
  private val mapper: ObjectMapper = {
    val m = new ObjectMapper(new YAMLFactory())
    m.registerModule(DefaultScalaModule)
    m.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
    m
  }

  /** Parse and validate a `plugin.yaml`. Throws with a clear message on bad input. */
  def load(file: Path): Manifest = {
    require(Files.isRegularFile(file), s"manifest not found: $file")
    val manifest =
      try mapper.readValue(Files.readAllBytes(file), classOf[Manifest])
      catch {
        case e: Exception =>
          throw new IllegalArgumentException(s"failed to parse $file: ${e.getMessage}", e)
      }
    manifest.validate()
    manifest
  }
}
