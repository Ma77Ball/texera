# Texera Plugin Manager - prototype

A working proof-of-concept for a **contract-based plugin system** for Texera.
The goal: shrink core and let anyone extend Texera (including making it work
with external services) by implementing a **contract**, with no change to
Texera's source.

A plugin is **anything that implements a Texera contract**. Operators are just
one future contract. This prototype proves the mechanism on the **Connector**
contract (read records from an external system).

## The one idea: one contract, two transports ("hybrid")

```
                  connector.proto  (THE CONTRACT)
                 /                                \
        NATIVE plugin                        EXTERNAL plugin
   JVM jar, in-process                  any language, its own process
   implements ConnectorPlugin           implements the Connector gRPC service
   (loaded via ServiceLoader)           (reached over gRPC)
                 \                                /
                  \____ PluginManager hides it ___/
                                 |
                   core sees ONLY ConnectorPlugin,
                   it never branches on transport
```

* **Native**: fast, in-JVM, trusted; also the path that lets core stop
  hardcoding 500+ operators.
* **External**: true microservice: independent deploy/scale, any language.

Same `.proto`. The manager adapts a gRPC stub to the same Scala trait, so core
cannot tell the two apart.

## The contract is explicit, as files

| File | Role |
| --- | --- |
| [`contracts/src/main/protobuf/connector.proto`](contracts/src/main/protobuf/connector.proto) | **The contract.** gRPC service + message shapes. Native and external both implement this. |
| [`contracts/plugin.schema.json`](contracts/plugin.schema.json) | **The manifest schema.** What a `plugin.yaml` must contain. |
| `plugins-available/<id>/plugin.yaml` | A plugin's manifest: id, version, contract, transport, how to load/reach it. |

This mirrors how HashiCorp `go-plugin`, Kafka Connect, and Grafana define
plugins: a stable interface/`.proto` plus a manifest file.

## Layout

```
contracts/     the .proto contract + generated code + the ConnectorPlugin trait
core/          the PluginManager: discovery, manifests, native+external transports, demo
samples/
  native-inmemory/      a native plugin (Scala jar, in-memory dataset)
  external-python-csv/  an external plugin (Python gRPC server reading a CSV)
plugins-available/      one folder per installed plugin, each with a plugin.yaml
```

Key source:
* `core/.../PluginManager.scala`: discover / registry / lifecycle / bind
* `core/.../NativeConnectorLoader.scala`: classloader + ServiceLoader (native)
* `core/.../ExternalConnector.scala`: gRPC stub to `ConnectorPlugin` (external)
* `core/.../Demo.scala`: reads every connector through one loop

## Run it

```bash
./run.sh
```

It (1) compiles the contract, manager, and native sample with sbt; (2) installs
the native jar into its plugin folder; (3) generates Python gRPC stubs from the
**same** `connector.proto` and installs the external plugin; (4) runs the
manager, which discovers both and reads through each.

Requirements: JDK + sbt, Python 3 with `grpcio` and `grpcio-tools`
(`pip install grpcio grpcio-tools`).

Expected output: a discovery table listing both plugins, then rows read from the
native in-memory connector and the external Python CSV connector (through the
same code path), followed by a disable/lifecycle check.

## How this maps back to Texera

* Today `common/workflow-operator/LogicalOp.scala` hardcodes **167** operator
  types in one `@JsonSubTypes` registry, all compiled into a 579-file module.
  That is the "everything in core" bloat.
* With this model, a contract (e.g. a future `operator/v1`) plus a manifest lets
  operator bundles, and third-party integrations, load **dynamically**, native
  or external, without editing core.

## Status / not yet done (prototype scope)

* One contract (`connector/v1`). Operator/storage/auth contracts are future work.
* No sandboxing, versioning/compat negotiation, or jar-dependency isolation
  beyond a child classloader.
* `read` is one-directional; write, pushdown, and auth are not modeled yet.
* Manifest validation is hand-rolled against the schema (no JSON-Schema lib).
* No unit tests yet: this is a runnable spike, not production code.
