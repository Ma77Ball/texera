// scalapb codegen for the connector contract (.proto -> Scala messages + gRPC stubs).
// Pinned to the same scalapb version Texera's main build uses, so artifacts are
// already in the local coursier/ivy cache.
addSbtPlugin("com.thesamet" % "sbt-protoc" % "1.0.7")
libraryDependencies += "com.thesamet.scalapb" %% "compilerplugin" % "0.11.20"
