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

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.exc.InvalidTypeIdException
import com.fasterxml.jackson.module.scala.DefaultScalaModule
import org.apache.texera.amber.operator.LogicalOp
import org.apache.texera.amber.operator.metadata.OperatorMetadataGenerator
import org.apache.texera.amber.operator.plugin.OperatorPluginRegistry
import org.apache.texera.amber.util.JSONUtils.objectMapper
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

/**
  * End-to-end proof of the operator-plugin MVP: an operator shipped in this
  * separate module, absent from LogicalOp's hardcoded `@JsonSubTypes` list, is
  * discovered and registered dynamically, then deserializes and shows up in the
  * operator palette.
  */
class OperatorPluginMvpSpec extends AnyFlatSpec with Matchers {

  private val echoJson = """{"operatorType":"ExampleEcho","message":"hi there"}"""

  "ServiceLoader discovery" should "find the example-echo plugin on the classpath" in {
    val plugins = OperatorPluginRegistry.discover()
    plugins.map(_.pluginName) should contain("example-echo")
    plugins.flatMap(_.operators).map(_.operatorType) should contain("ExampleEcho")
  }

  // Negative direction: ExampleEcho is NOT part of LogicalOp's compiled-in
  // @JsonSubTypes, so a mapper that only has those annotations cannot resolve it.
  "A mapper without the plugin registered" should "reject the ExampleEcho type" in {
    val bare = new ObjectMapper()
    bare.registerModule(DefaultScalaModule)
    an[InvalidTypeIdException] should be thrownBy
      bare.readValue(echoJson, classOf[LogicalOp])
  }

  // Positive direction: after the registry registers plugins on the shared
  // mapper, the same JSON deserializes into the plugin's descriptor.
  "After OperatorPluginRegistry.init()" should "deserialize ExampleEcho from the plugin jar" in {
    OperatorPluginRegistry.init()
    val op = objectMapper.readValue(echoJson, classOf[LogicalOp])
    op shouldBe a[ExampleEchoOpDesc]
    op.asInstanceOf[ExampleEchoOpDesc].message shouldBe "hi there"
  }

  "The operator palette" should "include the plugin operator without editing LogicalOp" in {
    // OperatorMetadataGenerator calls OperatorPluginRegistry.init() itself, then
    // enumerates subtypes off the shared mapper -- the same path the UI uses.
    OperatorMetadataGenerator.operatorTypeMap.values should contain("ExampleEcho")
    val metadataTypes =
      OperatorMetadataGenerator.allOperatorMetadata.operators.map(_.operatorType)
    metadataTypes should contain("ExampleEcho")
  }
}
