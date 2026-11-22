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

import org.apache.texera.amber.core.tuple.{Attribute, AttributeType, Schema, Tuple}
import org.apache.texera.amber.core.virtualidentity.{ExecutionIdentity, WorkflowIdentity}
import org.apache.texera.amber.core.workflow.PortIdentity
import org.apache.texera.amber.util.JSONUtils.objectMapper
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

/** Proves the plugin operator actually executes, not just registers. */
class ExampleEchoOpExecSpec extends AnyFlatSpec with Matchers {

  private val inputSchema: Schema = Schema()
    .add(new Attribute("name", AttributeType.STRING))
    .add(new Attribute("age", AttributeType.STRING))

  private def descWith(message: String): ExampleEchoOpDesc = {
    val d = new ExampleEchoOpDesc()
    d.message = message
    d
  }

  private def tupleOf(name: String, age: String): Tuple =
    Tuple
      .builder(inputSchema)
      .add("name", AttributeType.STRING, name)
      .add("age", AttributeType.STRING, age)
      .build()

  "ExampleEchoOpExec" should "append the configured message as a new column to every tuple" in {
    val exec = new ExampleEchoOpExec(objectMapper.writeValueAsString(descWith("hello")))
    exec.open()
    val out = exec.processTuple(tupleOf("Ada", "36"), 0).toList
    out should have size 1
    out.head.getFields should contain theSameElementsInOrderAs Seq("Ada", "36", "hello")
    exec.close()
  }

  it should "echo independently for each input tuple" in {
    val exec = new ExampleEchoOpExec(objectMapper.writeValueAsString(descWith("x")))
    val rows = Seq(tupleOf("Grace", "85"), tupleOf("Alan", "41"))
    val out = rows.flatMap(t => exec.processTuple(t, 0).toList)
    out.map(_.getFields.last) shouldBe Seq("x", "x")
    out.map(_.getFields.head) shouldBe Seq("Grace", "Alan")
  }

  "getExternalOutputSchemas" should "declare the input columns plus 'echo'" in {
    val outSchema =
      descWith("x").getExternalOutputSchemas(Map(PortIdentity() -> inputSchema)).values.head
    outSchema.getAttributeNames should contain theSameElementsInOrderAs Seq("name", "age", "echo")
  }

  "getPhysicalOp" should "wire the plugin executor by class name" in {
    val physicalOp =
      descWith("x").getPhysicalOp(WorkflowIdentity(1), ExecutionIdentity(1))
    physicalOp should not be null
  }
}
