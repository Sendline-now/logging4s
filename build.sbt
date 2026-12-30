import Dependencies.Versions
import com.typesafe.tools.mima.plugin.MimaKeys.mimaPreviousArtifacts

import scala.xml.{Elem, Node}

lazy val currentOrganization  = "now.sendline"
lazy val previousOrganization = "org.logging4s"

lazy val binaryCompatibleWith = Set((currentOrganization, "7.0.0"), (currentOrganization, "7.1.0"), (currentOrganization, "7.2.1"))

lazy val compilerOnlyOptions = Seq("-source", "-Xcheck-macros", "-Wvalue-discard", "-Wnonunit-statement", "-Wconf")

lazy val noPublishSettings = Seq(
  publish / skip        := true,
  mimaPreviousArtifacts := Set.empty,
)

lazy val relocated = settingKey[Boolean]("publish only a pom that moves the previous organization's coordinates to the current one")

def relocation(pom: Node, notice: String): Node =
  pom match {
    case project: Elem =>
      val kept = project.child.filterNot(child => Set("description", "dependencies", "packaging", "distributionManagement").contains(child.label))

      project.copy(child =
        kept ++
          <description>{notice}</description>
          <packaging>pom</packaging>
          <distributionManagement>
            <relocation>
              <groupId>{currentOrganization}</groupId>
              <message>{notice}</message>
            </relocation>
          </distributionManagement>
      )
    case other         => other
  }

addCommandAlias("publishRelocation", "set every relocated := true; publishSigned; set every relocated := false")

lazy val relocationSettings = Seq(
  relocated                              := false,
  Compile / packageBin / publishArtifact := !relocated.value,
  Compile / packageSrc / publishArtifact := !relocated.value,
  Compile / packageDoc / publishArtifact := !relocated.value,
  pomPostProcess                         := {
    val moving = relocated.value
    val notice = s"Moved to $currentOrganization, see ${homepage.value.mkString}"
    pom => if (moving) relocation(pom, notice) else pom
  },
)

lazy val commonSettings = relocationSettings ++ Seq(
  organization           := (if (relocated.value) previousOrganization else currentOrganization),
  organizationName       := "Sendline",
  organizationHomepage   := Some(uri("https://oss.sendline.now/")),
  homepage               := Some(uri("https://oss.sendline.now/logging4s/")),
  description            := "Structural logging for Scala 3 for any backend, runtime and json library",
  version                := "7.3.0",
  versionScheme          := Some("semver-spec"),
  scalaVersion           := Versions.scalaLTS,
  parallelExecution      := true,
  publishMavenStyle      := true,
  Test / publishArtifact := false,
  licenses               := List(License.Apache2),
  pomIncludeRepository   := { _ => false },
  publishTo              := localStaging.value,
  scmInfo                := Some(
    ScmInfo(
      uri("https://github.com/sendline-now/logging4s"),
      "git@github.com:sendline-now/logging4s.git",
    )
  ),
  developers             := List(
    Developer(
      "shadowsmind",
      "Alexandr Oshlakov",
      "shadowsmind.dev@gmail.com",
      uri("https://github.com/shadowsmind"),
    )
  ),
  exportJars             := false,
  mimaPreviousArtifacts  := binaryCompatibleWith.map((organization, version) => organization %% moduleName.value % version),
  libraryDependencies ++= Dependencies.Testing.all,
  scalacOptions ++= Seq(
    "-encoding",
    "UTF-8",
    "-source:future",
    "-deprecation",
    "-feature",
    "-unchecked",
    "-Xcheck-macros",
    "-Wunused:all",
    "-Wvalue-discard",
    "-Wnonunit-statement",
    "-release",
    "17",
  ),
  Test / scalacOptions ~= (_.filterNot(Set("-Wvalue-discard", "-Wnonunit-statement"))),
  Compile / doc / scalacOptions ~= (_.filterNot(option => compilerOnlyOptions.exists(option.startsWith))),
  credentials ++= Seq(Path.userHome / ".sbt" / "sonatype_credentials").filter(_.isFile).map(Credentials(_)),
)

lazy val core = project
  .in(file("core"))
  .settings(commonSettings)
  .settings(
    name := "logging4s-core",
  )

lazy val logback = project
  .in(file("backend/logback"))
  .settings(commonSettings)
  .settings(
    name := "logging4s-logback",
    libraryDependencies ++= Dependencies.Logback.all,
    libraryDependencies += Dependencies.Logback.jacksonDatabind,
  )
  .dependsOn(core % "compile->compile;test->test")

lazy val log4j2 = project
  .in(file("backend/log4j2"))
  .settings(commonSettings)
  .settings(
    name := "logging4s-log4j2",
    libraryDependencies ++= Dependencies.Log4j2.all,
  )
  .dependsOn(core % "compile->compile;test->test")

lazy val slf4j = project
  .in(file("backend/slf4j"))
  .settings(commonSettings)
  .settings(
    name := "logging4s-slf4j",
    libraryDependencies ++= Dependencies.Slf4j.all,
  )
  .dependsOn(
    core    % "compile->compile;test->test",
    logback % Test,
  )

lazy val console = project
  .in(file("backend/console"))
  .settings(commonSettings)
  .settings(
    name := "logging4s-console",
    libraryDependencies ++= Dependencies.Console.all,
  )
  .dependsOn(core % "compile->compile;test->test")

lazy val backend = project
  .in(file("backend"))
  .settings(commonSettings)
  .settings(noPublishSettings)
  .aggregate(
    logback,
    log4j2,
    slf4j,
    console,
  )

lazy val cats = project
  .in(file("runtime/cats"))
  .settings(commonSettings)
  .settings(
    name := "logging4s-cats",
    libraryDependencies ++= Seq(
      Dependencies.Cats.catsEffect3,
      Dependencies.Cats.catsEffect3Testing,
    )
  )
  .dependsOn(
    core,
    logback % Test,
  )

lazy val zio = project
  .in(file("runtime/zio"))
  .settings(commonSettings)
  .settings(
    name := "logging4s-zio",
    libraryDependencies ++= Dependencies.Zio.all,
  )
  .dependsOn(
    core,
    logback % Test
  )

lazy val kyo = project
  .in(file("runtime/kyo"))
  .settings(commonSettings)
  .settings(
    name := "logging4s-kyo",
    libraryDependencies ++= Dependencies.Kyo.all,
    scalacOptions += "-Wconf:msg=@nowarn annotation does not suppress any warnings:s",
  )
  .dependsOn(
    core,
    logback % Test,
  )

lazy val rapid = project
  .in(file("runtime/rapid"))
  .settings(commonSettings)
  .settings(
    name := "logging4s-rapid",
    libraryDependencies ++= Dependencies.Rapid.all,
  )
  .dependsOn(
    core,
    logback % Test,
  )

lazy val ox = project
  .in(file("runtime/ox"))
  .settings(commonSettings)
  .settings(
    name                  := "logging4s-ox",
    mimaPreviousArtifacts := Set.empty,
    libraryDependencies += Dependencies.Ox.core,
  )
  .dependsOn(
    core    % "compile->compile;test->test",
    logback % Test,
  )

lazy val circe = project
  .in(file("json/circe"))
  .settings(commonSettings)
  .settings(
    name := "logging4s-circe",
    libraryDependencies ++= Dependencies.Json.circe,
  )
  .dependsOn(core)

lazy val jsoniter = project
  .in(file("json/jsoniter"))
  .settings(commonSettings)
  .settings(
    name := "logging4s-jsoniter",
    libraryDependencies ++= Dependencies.Json.jsoniter,
  )
  .dependsOn(core)

lazy val `play-json` = project
  .in(file("json/play"))
  .settings(commonSettings)
  .settings(
    name := "logging4s-play-json",
    libraryDependencies += Dependencies.Json.playJson,
    scalacOptions ~= (_.filterNot(_ == "-Xcheck-macros")),
  )
  .dependsOn(core)

lazy val `spray-json` = project
  .in(file("json/spray"))
  .settings(commonSettings)
  .settings(
    name := "logging4s-spray-json",
    libraryDependencies += Dependencies.Json.sprayJson,
  )
  .dependsOn(core)

lazy val json4s = project
  .in(file("json/json4s"))
  .settings(commonSettings)
  .settings(
    name := "logging4s-json4s",
    libraryDependencies += Dependencies.Json.json4s,
  )
  .dependsOn(core)

lazy val argonaut = project
  .in(file("json/argonaut"))
  .settings(commonSettings)
  .settings(
    name := "logging4s-argonaut",
    libraryDependencies += Dependencies.Json.argonaut,
  )
  .dependsOn(core)

lazy val borer = project
  .in(file("json/borer"))
  .settings(commonSettings)
  .settings(
    name := "logging4s-borer",
    libraryDependencies ++= Dependencies.Json.borer,
  )
  .dependsOn(core)

lazy val upickle = project
  .in(file("json/upickle"))
  .settings(commonSettings)
  .settings(
    name := "logging4s-upickle",
    libraryDependencies += Dependencies.Json.upickle,
  )
  .dependsOn(core)

lazy val weepickle = project
  .in(file("json/weepickle"))
  .settings(commonSettings)
  .settings(
    name := "logging4s-weepickle",
    libraryDependencies += Dependencies.Json.weepickle,
  )
  .dependsOn(core)

lazy val `zio-json` = project
  .in(file("json/zio"))
  .settings(commonSettings)
  .settings(
    name := "logging4s-zio-json",
    libraryDependencies += Dependencies.Json.zioJson,
  )
  .dependsOn(core)

lazy val fabric = project
  .in(file("json/fabric"))
  .settings(commonSettings)
  .settings(
    name := "logging4s-fabric",
    libraryDependencies ++= Dependencies.Json.fabric,
  )
  .dependsOn(core)

val runtime = project
  .in(file("runtime"))
  .settings(commonSettings)
  .settings(noPublishSettings)
  .aggregate(
    zio,
    kyo,
    cats,
    rapid,
    ox,
  )

lazy val json = project
  .in(file("json"))
  .settings(commonSettings)
  .settings(noPublishSettings)
  .aggregate(
    circe,
    json4s,
    borer,
    fabric,
    upickle,
    jsoniter,
    argonaut,
    weepickle,
    `zio-json`,
    `play-json`,
    `spray-json`,
  )

lazy val examples = project
  .in(file("examples"))
  .settings(commonSettings)
  .settings(noPublishSettings)
  .settings(
    name       := "logging4s-examples",
    libraryDependencies += Dependencies.Cats.catsEffect3,
    run / fork := true,
  )
  .dependsOn(
    zio,
    kyo,
    cats,
    rapid,
    ox,
    circe,
    logback,
    console,
  )

lazy val benchmarks = project
  .in(file("benchmarks"))
  .enablePlugins(JmhPlugin)
  .settings(commonSettings)
  .settings(noPublishSettings)
  .settings(
    name        := "logging4s-benchmarks",
    Test / fork := true,
    Jmh / dependencyClasspath += Attributed.blank((Compile / packageBin).value),
    libraryDependencies ++= Dependencies.Json.jsoniter,
    libraryDependencies ++= Dependencies.Benchmarks.all,
    libraryDependencies += Dependencies.Log4j2.log4jLayoutJsonTemplate,
    scalacOptions ~= (_.filterNot(_ == "-Xcheck-macros")),
  )
  .dependsOn(
    core,
    logback,
    log4j2,
    slf4j,
    console,
    cats,
    zio,
    kyo,
    rapid,
    ox,
    circe,
    json4s,
    borer,
    fabric,
    upickle,
    jsoniter,
    argonaut,
    weepickle,
    `zio-json`,
    `play-json`,
    `spray-json`,
  )

lazy val logging4s = project
  .in(file("."))
  .settings(commonSettings)
  .settings(noPublishSettings)
  .settings(
    name := "logging4s",
  )
  .aggregate(
    core,
    json,
    backend,
    runtime,
  )
