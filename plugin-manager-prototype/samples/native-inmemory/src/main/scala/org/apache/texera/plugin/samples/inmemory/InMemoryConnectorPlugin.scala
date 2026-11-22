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

package org.apache.texera.plugin.samples.inmemory

import org.apache.texera.plugin.contract.ConnectorPlugin
import texera.plugin.connector.v1.connector.{
  ConnectorInfo,
  Field,
  ReadRequest,
  Record,
  Schema,
  Value
}

/**
 * A SAMPLE native connector. It is compiled into its own jar and discovered at
 * runtime via ServiceLoader -- Texera core has no compile-time knowledge of it.
 * A third-party native plugin would look exactly like this.
 */
class InMemoryConnectorPlugin extends ConnectorPlugin {

  private val people: Seq[(Int, String, Double, Boolean)] = Seq(
    (1, "Ada Lovelace", 36.0, true),
    (2, "Alan Turing", 41.0, true),
    (3, "Grace Hopper", 85.0, false),
    (4, "Edsger Dijkstra", 72.0, false),
    (5, "Barbara Liskov", 86.0, true)
  )

  override def getInfo: ConnectorInfo =
    ConnectorInfo(
      id = "inmemory-people",
      displayName = "In-Memory People (native)",
      version = "1.0.0",
      description = "Static in-JVM dataset; demonstrates the native transport.",
      capabilities = Seq("read")
    )

  override def getSchema(request: ReadRequest): Schema =
    Schema(
      Seq(
        Field("id", "int"),
        Field("name", "string"),
        Field("age", "double"),
        Field("active", "bool")
      )
    )

  override def read(request: ReadRequest): Iterator[Record] = {
    val rows = people.iterator.map {
      case (id, name, age, active) =>
        Record(
          Seq(
            Value(Value.Kind.IntValue(id.toLong)),
            Value(Value.Kind.StringValue(name)),
            Value(Value.Kind.DoubleValue(age)),
            Value(Value.Kind.BoolValue(active))
          )
        )
    }
    if (request.limit > 0) rows.take(request.limit.toInt) else rows
  }
}
