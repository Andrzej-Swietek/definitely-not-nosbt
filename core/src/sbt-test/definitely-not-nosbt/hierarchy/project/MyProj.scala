import io.github.andrzejswietek.definitelynotnosbt.ProjectGroup
import sbt.{given, *}
import sbt.Keys.*

object MyProj extends ProjectGroup("myproj"):
  override def commonSettings: Seq[Def.Setting[?]] = Seq(scalaVersion := "3.8.4")
  override def buildSettings: Seq[Def.Setting[?]] = Seq(organizationName := "nosbt-org")

  override def derivedProjects(proj: ProjectDefinition[?]): Seq[Project] =
    Seq(Project(s"${proj.id}-generated", file("generated")))

  lazy val commons: ProjectGroup = Commons
  lazy val fooservice: ProjectGroup = FooService
  lazy val barservice: ProjectGroup = BarService

  override protected def configureRoot(root: Project): Project =
    root
      .settings(
        TaskKey[Unit]("checkBuildSettings") := Def.uncached {
          assert((ThisBuild / organizationName).value == "nosbt-org")
        }
      )
      .settings(LayoutCheck.settings(
        "myproj" -> ("", Set("myproj-commons", "myproj-fooservice", "myproj-barservice")),
        "myproj-commons" -> ("commons", Set("myproj-commons-db", "myproj-commons-api")),
        "myproj-commons-db" -> ("commons/db", Set.empty),
        "myproj-commons-api" -> ("commons/api", Set.empty),
        "myproj-fooservice" -> ("fooservice", Set("myproj-fooservice-api", "myproj-fooservice-impl")),
        "myproj-fooservice-api" -> ("fooservice/api", Set.empty),
        "myproj-fooservice-impl" -> ("fooservice/impl", Set.empty),
        "myproj-barservice" -> ("barservice", Set("myproj-barservice-api", "myproj-barservice-impl")),
        "myproj-barservice-api" -> ("barservice/api", Set.empty),
        "myproj-barservice-impl" -> ("barservice/impl", Set.empty),
        "myproj-generated" -> ("generated", Set.empty),
      )*)
