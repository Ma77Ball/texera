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

package org.apache.texera.amber.core.executor

/**
  * Holds the classloader [[ExecFactory]] uses to resolve an operator executor by
  * name. It defaults to this module's own loader, which resolves every executor
  * bundled with core.
  *
  * A plugin operator loaded from a directory (not on the application classpath)
  * lives in a child classloader. `OperatorPluginRegistry` publishes that loader
  * here during bootstrap so the engine can instantiate a directory-loaded
  * executor by class name. The plugin loader's parent is core's loader, so
  * core executors keep resolving exactly as before.
  *
  * This indirection lets the lower `workflow-core` module reach the plugin
  * classloader without depending on `workflow-operator`, where the registry
  * lives.
  */
object ExecutorClassLoader {

  @volatile private var loader: ClassLoader = getClass.getClassLoader

  /** The classloader used to resolve executor classes by name. */
  def get: ClassLoader = loader

  /**
    * Publish the classloader executors should be resolved through. Called once
    * during bootstrap. A `null` is ignored so the default loader is kept.
    */
  def set(classLoader: ClassLoader): Unit =
    if (classLoader != null) loader = classLoader
}
