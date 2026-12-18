// The plugin is compiled against the oldest supported sbt 2 release and with its Scala version,
// so that meta-builds of every sbt 2.x release can read its TASTy and expand its macros.
val minimumSbtVersion = "2.0.0"
val minimumSbtScalaVersion = "3.8.4"

inThisBuild(
  Seq(
    organization := "io.github.andrzej-swietek",
    version := "0.1.0-SNAPSHOT",
    scalaVersion := minimumSbtScalaVersion,
    homepage := Some(uri("https://github.com/Andrzej-Swietek/definitely-not-nosbt")),
    licenses := Seq("Apache-2.0" -> uri("https://www.apache.org/licenses/LICENSE-2.0")),
    developers := List(
      Developer("Andrzej-Swietek", "Andrzej Świętek", "", uri("https://github.com/Andrzej-Swietek"))
    ),
  )
)

val pluginSettings: Seq[Def.Setting[?]] = Seq(
  pluginCrossBuild / sbtVersion := minimumSbtVersion,
  scalacOptions ++= Seq(
    "-encoding",
    "utf-8",
    "-deprecation",
    "-feature",
    "-unchecked",
    "-Wunused:all",
    "-Werror",
  ),
  scriptedLaunchOpts ++= Seq("-Xmx1024M", s"-Dplugin.version=${version.value}"),
  scriptedBufferLog := false,
)

lazy val root = (project in file("."))
  .aggregate(core, crossproject)
  .settings(
    name := "definitely-not-nosbt-root",
    publish / skip := true,
  )

lazy val core = project
  .enablePlugins(SbtPlugin)
  .settings(
    pluginSettings,
    name := "definitely-not-nosbt",
    libraryDependencies += "org.scalatest" %% "scalatest" % "3.2.20" % Test,
  )

lazy val crossproject = project
  .enablePlugins(SbtPlugin)
  .dependsOn(core)
  .settings(
    pluginSettings,
    name := "definitely-not-nosbt-crossproject",
    addSbtPlugin("org.portable-scala" % "sbt-crossproject" % "1.4.0"),
    scriptedDependencies := scriptedDependencies.dependsOn(core / publishLocal).value,
  )
