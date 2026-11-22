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

import org.apache.texera.amber.operator.LogicalOp

/**
  * One operator a plugin contributes: its descriptor class and the stable
  * `operatorType` string workflows reference it by (the same string a core
  * operator declares in LogicalOp's `@JsonSubTypes`).
  */
final case class OperatorRegistration(
    descriptorClass: Class[_ <: LogicalOp],
    operatorType: String
)

/**
  * The contract a Texera operator plugin implements.
  *
  * An implementation is discovered on the classpath via `java.util.ServiceLoader`
  * (declared in `META-INF/services/org.apache.texera.amber.operator.plugin.OperatorPlugin`),
  * so operators can ship in their own jar/module instead of being compiled into
  * `workflow-operator` and hardcoded in `LogicalOp`'s `@JsonSubTypes` list.
  *
  * This is the native (in-JVM) transport. An out-of-process transport would
  * implement the same registration shape over gRPC; see the plugin-manager
  * prototype for that direction.
  */
trait OperatorPlugin {

  /** Stable, human-readable plugin id (e.g. "example-echo"). */
  def pluginName: String

  /** The operators this plugin adds to Texera. */
  def operators: Seq[OperatorRegistration]
}
