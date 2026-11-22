#!/usr/bin/env bash
# Licensed to the Apache Software Foundation (ASF) under one or more
# contributor license agreements. See the NOTICE file distributed with this
# work for additional information regarding copyright ownership. The ASF
# licenses this file to you under the Apache License, Version 2.0 (the
# "License"); you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#   http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
# WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
# License for the specific language governing permissions and limitations
# under the License.
#
# One command to prove the whole thing:
#   1. compile the contract + manager + native sample (sbt)
#   2. "install" the native plugin: copy its jar into its plugin folder
#   3. "install" the external plugin: generate Python gRPC stubs from the SAME
#      connector.proto, copy server + data into its plugin folder
#   4. run the manager demo, which discovers both and reads through each
set -euo pipefail
cd "$(dirname "$0")"
ROOT="$(pwd)"
PROTO="$ROOT/contracts/src/main/protobuf/connector.proto"
PY="${PYTHON:-python3}"

echo "== [1/4] building Scala (contract + manager + native sample) =="
sbt -batch -no-colors "project native-inmemory" package "project core" compile

echo "== [2/4] installing native plugin =="
cp "$ROOT/samples/native-inmemory/target/inmemory-connector.jar" \
   "$ROOT/plugins-available/inmemory-people/inmemory-connector.jar"
echo "   -> plugins-available/inmemory-people/inmemory-connector.jar"

echo "== [3/4] installing external (Python) plugin =="
EXT="$ROOT/plugins-available/python-csv"
cp "$ROOT/samples/external-python-csv/server.py" "$EXT/server.py"
cp "$ROOT/samples/external-python-csv/cities.csv" "$EXT/cities.csv"
"$PY" -m grpc_tools.protoc \
  -I "$(dirname "$PROTO")" \
  --python_out="$EXT" \
  --grpc_python_out="$EXT" \
  "$PROTO"
echo "   -> generated connector_pb2*.py from the SAME connector.proto"

echo "== [4/4] running the plugin manager demo =="
# Run core with the native sample jar also on the classpath only so the demo's
# own JVM can load gRPC/netty; the native PLUGIN jar is still loaded dynamically
# by the manager from the plugin folder, not from here.
sbt -batch -no-colors "project core" "run $ROOT/plugins-available"
