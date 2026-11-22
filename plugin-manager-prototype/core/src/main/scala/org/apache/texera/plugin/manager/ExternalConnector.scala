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

import io.grpc.{ManagedChannel, ManagedChannelBuilder}
import org.apache.texera.plugin.contract.ConnectorPlugin
import texera.plugin.connector.v1.connector.{
  ConnectorGrpc,
  ConnectorInfo,
  GetInfoRequest,
  ReadRequest,
  Record,
  Schema
}

/**
 * EXTERNAL transport.
 *
 * Wraps a gRPC `Connector` stub in the `ConnectorPlugin` trait. This adapter is
 * the whole trick behind "hybrid": once constructed, it is indistinguishable
 * from a native plugin to every caller in core. The remote service may be
 * written in any language -- here, Python.
 */
final class ExternalConnector(endpoint: String) extends ConnectorPlugin {
  private val Array(host, port) = endpoint.split(":", 2)

  private val channel: ManagedChannel =
    ManagedChannelBuilder.forAddress(host, port.toInt).usePlaintext().build()

  private val stub = ConnectorGrpc.blockingStub(channel)

  override def getInfo: ConnectorInfo = stub.getInfo(GetInfoRequest())

  override def getSchema(request: ReadRequest): Schema = stub.getSchema(request)

  override def read(request: ReadRequest): Iterator[Record] =
    // Server-streaming: batches arrive lazily; flatten to a record iterator.
    stub.read(request).flatMap(_.records)

  override def close(): Unit = {
    channel.shutdownNow()
    ()
  }
}
