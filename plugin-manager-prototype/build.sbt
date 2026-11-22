// =============================================================================
// Texera Plugin Manager -- prototype build
//
// Three modules:
//   contracts  : the .proto contract (compiled to Scala msgs + gRPC stubs) and
//                the native ConnectorPlugin trait + manifest model. The stable
//                artifact every plugin and core compiles against.
//   core       : the plugin manager -- discovery, manifests, native + external
//                transports, registry, and a runnable demo.
//   native-inmemory : a SAMPLE native plugin, built as a standalone jar that
//                core discovers at runtime (NOT a compile dependency of core).
// =============================================================================

ThisBuild / scalaVersion := "2.13.18"
ThisBuild / organization := "org.apache.texera.plugin"
ThisBuild / version := "0.1.0-SNAPSHOT"

val grpcVersion = scalapb.compiler.Version.grpcJavaVersion
val scalapbVersion = scalapb.compiler.Version.scalapbVersion
val jacksonVersion = "2.17.2"

lazy val contracts = (project in file("contracts"))
  .settings(
    name := "texera-plugin-contracts",
    Compile / PB.targets := Seq(
      scalapb.gen(grpc = true) -> (Compile / sourceManaged).value / "scalapb"
    ),
    libraryDependencies ++= Seq(
      "com.thesamet.scalapb" %% "scalapb-runtime"      % scalapbVersion % "protobuf",
      "com.thesamet.scalapb" %% "scalapb-runtime-grpc" % scalapbVersion,
      "io.grpc"               % "grpc-stub"            % grpcVersion,
      "io.grpc"               % "grpc-protobuf"        % grpcVersion
    )
  )

lazy val core = (project in file("core"))
  .dependsOn(contracts)
  .settings(
    name := "texera-plugin-manager",
    Compile / run / fork := true,
    libraryDependencies ++= Seq(
      "io.grpc"                        % "grpc-netty-shaded"       % grpcVersion,
      "com.fasterxml.jackson.core"     % "jackson-databind"        % jacksonVersion,
      "com.fasterxml.jackson.dataformat" % "jackson-dataformat-yaml" % jacksonVersion,
      "com.fasterxml.jackson.module"  %% "jackson-module-scala"    % jacksonVersion
    )
  )

// Sample native plugin. Depends on `contracts` only. Core loads its jar at
// runtime through an isolated classloader -- it is deliberately NOT on core's
// compile classpath, exactly like a third-party plugin would be.
lazy val `native-inmemory` = (project in file("samples/native-inmemory"))
  .dependsOn(contracts)
  .settings(
    name := "texera-plugin-sample-inmemory",
    // Emit a plain, stable-named jar. It carries ONLY this plugin's own classes;
    // the contract classes resolve from core's (parent) classloader at load time.
    Compile / packageBin / artifactPath :=
      baseDirectory.value / "target" / "inmemory-connector.jar"
  )

lazy val root = (project in file("."))
  .aggregate(contracts, core, `native-inmemory`)
  .settings(name := "texera-plugin-manager-prototype", publish / skip := true)
