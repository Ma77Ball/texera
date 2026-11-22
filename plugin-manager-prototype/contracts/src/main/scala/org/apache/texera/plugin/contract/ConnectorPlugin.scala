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

package org.apache.texera.plugin.contract

import texera.plugin.connector.v1.connector.{ConnectorInfo, ReadRequest, Record, Schema}

/**
 * The in-JVM face of the Connector contract.
 *
 * This is the ONLY type Texera core programs against. A connector reaches core
 * one of two ways, but core always receives a `ConnectorPlugin`:
 *
 *   - NATIVE  : a plugin jar provides a class implementing this trait directly,
 *               discovered via `java.util.ServiceLoader`.
 *   - EXTERNAL: the plugin manager wraps a gRPC `Connector` stub in an adapter
 *               that implements this trait (see core's ExternalConnector).
 *
 * The message types (`ConnectorInfo`, `Record`, ...) are generated from
 * connector.proto, so native and external plugins speak the exact same shapes.
 */
trait ConnectorPlugin {

  /** Identify the connector and advertise its capabilities. */
  def getInfo: ConnectorInfo

  /** Describe the columns produced for the given request. */
  def getSchema(request: ReadRequest): Schema

  /** Stream records from the external system. Lazily consumed by core. */
  def read(request: ReadRequest): Iterator[Record]

  /** Release any resources (connections, subprocesses, channels). */
  def close(): Unit = ()
}
