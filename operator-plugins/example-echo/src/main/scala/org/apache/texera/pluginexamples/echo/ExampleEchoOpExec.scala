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

package org.apache.texera.pluginexamples.echo

import org.apache.texera.amber.core.tuple.{Tuple, TupleLike}
import org.apache.texera.amber.operator.map.MapOpExec
import org.apache.texera.amber.util.JSONUtils.objectMapper

/**
  * Executor for [[ExampleEchoOpDesc]]. The engine instantiates it by class name
  * (see the descriptor's `OpExecWithClassName`) with the serialized descriptor,
  * then calls `processTuple` per input tuple -- exactly as for a built-in
  * operator. Each output tuple is the input tuple plus the `echo` column.
  */
class ExampleEchoOpExec(descString: String) extends MapOpExec {

  private val desc: ExampleEchoOpDesc =
    objectMapper.readValue(descString, classOf[ExampleEchoOpDesc])

  setMapFunc((tuple: Tuple) => TupleLike(tuple.getFields ++ Seq(desc.message)))
}
