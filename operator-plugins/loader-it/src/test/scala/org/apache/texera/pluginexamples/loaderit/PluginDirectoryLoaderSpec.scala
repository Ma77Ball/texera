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

package org.apache.texera.pluginexamples.loaderit

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.scala.DefaultScalaModule
import org.apache.texera.amber.core.executor.ExecFactory
import org.apache.texera.amber.core.tuple.{Attribute, AttributeType, Schema, Tuple}
import org.apache.texera.amber.operator.LogicalOp
import org.apache.texera.amber.operator.plugin.OperatorPluginRegistry
import org.apache.texera.amber.util.JSONUtils
import org.scalatest.BeforeAndAfterAll
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

import java.nio.file.{Files, Path, Paths}

/**
  * Proves the plugins-DIRECTORY loader: the example-echo jar is NOT a dependency
  * of this module (not on the classpath). The test drops it into a directory and
  * the registry discovers, registers, and deserializes its operator from there.
  *
  * The jar's built path arrives as `-Dtexera.example.plugin.jar` (set in build.sbt).
  */
class PluginDirectoryLoaderSpec extends AnyFlatSpec with Matchers with BeforeAndAfterAll {

  private val EchoDescClass = "org.apache.texera.pluginexamples.echo.ExampleEchoOpDesc"
  private val EchoExecClass = "org.apache.texera.pluginexamples.echo.ExampleEchoOpExec"

  override def beforeAll(): Unit = {
    val jar: Path = Paths.get(
      sys.props.getOrElse(
        "texera.example.plugin.jar",
        throw new IllegalStateException("texera.example.plugin.jar system property not set")
      )
    )
    require(Files.isRegularFile(jar), s"example plugin jar was not built: $jar")
    val pluginsDir = Files.createTempDirectory("texera-plugins")
    Files.copy(jar, pluginsDir.resolve("example-echo.jar"))
    System.setProperty("texera.plugins.dir", pluginsDir.toString)
  }

  "the example-echo plugin" should "NOT be on this module's classpath" in {
    // If it were a compile dependency, this would resolve. It must not.
    an[ClassNotFoundException] should be thrownBy Class.forName(EchoDescClass)
  }

  "OperatorPluginRegistry" should "discover the plugin from the plugins directory" in {
    OperatorPluginRegistry.pluginsDir should not be empty
    val plugins = OperatorPluginRegistry.discover()
    plugins.map(_.pluginName) should contain("example-echo")
    plugins.flatMap(_.operators).map(_.operatorType) should contain("ExampleEcho")
  }

  it should "register the directory-loaded operator so it deserializes into its descriptor" in {
    val mapper = new ObjectMapper()
    mapper.registerModule(DefaultScalaModule)
    OperatorPluginRegistry.registerAll(mapper)

    val op = mapper.readValue(
      """{"operatorType":"ExampleEcho","message":"from a jar off the classpath"}""",
      classOf[LogicalOp]
    )
    // Loaded by the directory classloader, so we assert by name rather than type.
    op.getClass.getName shouldBe EchoDescClass
  }

  "the engine's ExecFactory" should "instantiate and run a directory-loaded executor by class name" in {
    // init() registers the subtypes AND publishes the plugin classloader into
    // ExecutorClassLoader, which is exactly what ExecFactory resolves through.
    OperatorPluginRegistry.init()

    // Build the serialized descriptor the way the engine does: deserialize the
    // workflow JSON into a LogicalOp, then serialize it back for the executor.
    val logicalOp = JSONUtils.objectMapper.readValue(
      """{"operatorType":"ExampleEcho","message":"echoed from the engine"}""",
      classOf[LogicalOp]
    )
    val descString = JSONUtils.objectMapper.writeValueAsString(logicalOp)

    // ExampleEchoOpExec is NOT on this module's classpath; ExecFactory must find
    // it through the plugin classloader alone.
    an[ClassNotFoundException] should be thrownBy Class.forName(EchoExecClass)
    val exec = ExecFactory.newExecFromJavaClassName(EchoExecClass, descString)
    exec.getClass.getName shouldBe EchoExecClass

    val schema = Schema()
      .add(new Attribute("name", AttributeType.STRING))
      .add(new Attribute("age", AttributeType.STRING))
    val tuple = Tuple
      .builder(schema)
      .add("name", AttributeType.STRING, "Ada")
      .add("age", AttributeType.STRING, "36")
      .build()

    exec.open()
    val out = exec.processTuple(tuple, 0).toList
    exec.close()

    out should have size 1
    out.head.getFields should contain theSameElementsInOrderAs Seq(
      "Ada",
      "36",
      "echoed from the engine"
    )
  }
}
