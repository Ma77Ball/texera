#!/usr/bin/env python3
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
"""
A SAMPLE external connector plugin, in Python.

It implements EXACTLY the connector.proto contract -- the same file the native
Scala plugin's trait is generated from. Texera core reaches it over gRPC and
cannot tell it apart from a native plugin. This is how someone adds support for
an arbitrary external service without touching Texera's source.

Run: python3 server.py --port 50071 [--path data.csv]
"""
import argparse
import csv
import os
from concurrent import futures

import grpc

import connector_pb2 as pb
import connector_pb2_grpc as pb_grpc

HERE = os.path.dirname(os.path.abspath(__file__))


def infer_type(values):
    """Pick a column type from its sample values: int | double | bool | string."""
    def all_match(pred):
        return len(values) > 0 and all(pred(v) for v in values)

    def is_int(v):
        try:
            int(v); return True
        except ValueError:
            return False

    def is_float(v):
        try:
            float(v); return True
        except ValueError:
            return False

    if all_match(lambda v: v.lower() in ("true", "false")):
        return "bool"
    if all_match(is_int):
        return "int"
    if all_match(is_float):
        return "double"
    return "string"


def to_value(raw, typ):
    if raw == "" or raw is None:
        return pb.Value(is_null=True)
    if typ == "bool":
        return pb.Value(bool_value=(raw.lower() == "true"))
    if typ == "int":
        return pb.Value(int_value=int(raw))
    if typ == "double":
        return pb.Value(double_value=float(raw))
    return pb.Value(string_value=raw)


class ConnectorServicer(pb_grpc.ConnectorServicer):
    def __init__(self, csv_path):
        self.csv_path = csv_path
        with open(csv_path, newline="") as f:
            rows = list(csv.reader(f))
        self.header = rows[0]
        self.rows = rows[1:]
        self.types = [
            infer_type([r[i] for r in self.rows if i < len(r)])
            for i in range(len(self.header))
        ]

    def GetInfo(self, request, context):
        return pb.ConnectorInfo(
            id="python-csv",
            display_name="CSV File (external, Python)",
            version="1.0.0",
            description="Reads a CSV over gRPC; demonstrates the external transport.",
            capabilities=["read"],
        )

    def GetSchema(self, request, context):
        return pb.Schema(
            fields=[pb.Field(name=n, type=t) for n, t in zip(self.header, self.types)]
        )

    def Read(self, request, context):
        limit = request.limit if request.limit > 0 else len(self.rows)
        batch, BATCH = [], 2  # tiny batch size to show streaming works
        for row in self.rows[:limit]:
            values = [to_value(row[i] if i < len(row) else "", self.types[i])
                      for i in range(len(self.header))]
            batch.append(pb.Record(values=values))
            if len(batch) >= BATCH:
                yield pb.RecordBatch(records=batch)
                batch = []
        if batch:
            yield pb.RecordBatch(records=batch)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--port", type=int, default=50071)
    ap.add_argument("--path", default=os.path.join(HERE, "cities.csv"))
    args = ap.parse_args()

    server = grpc.server(futures.ThreadPoolExecutor(max_workers=4))
    pb_grpc.add_ConnectorServicer_to_server(ConnectorServicer(args.path), server)
    server.add_insecure_port(f"127.0.0.1:{args.port}")
    server.start()
    print(f"[python-csv] external connector serving on 127.0.0.1:{args.port} "
          f"from {args.path}", flush=True)
    server.wait_for_termination()


if __name__ == "__main__":
    main()
