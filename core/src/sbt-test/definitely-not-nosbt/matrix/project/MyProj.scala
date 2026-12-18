import io.github.andrzejswietek.definitelynotnosbt.ProjectGroup
import sbt.{given, *}
import sbt.Keys.*

object MyProj extends ProjectGroup("myproj"):
  val scala3 = "3.8.4"
  val scala213 = "2.13.18"

  override def commonSettings: Seq[Def.Setting[?]] = Seq(scalaVersion := scala3)

  lazy val utils: ProjectMatrix = mkSubProjectMatrix.jvmPlatform(scalaVersions = Seq(scala3, scala213))
  lazy val app: Project = mkSubProject.dependsOn(utils.jvm(scala3))

  override protected def configureRoot(root: Project): Project =
    root.settings(
      TaskKey[Unit]("checkMatrix") := Def.uncached {
        val projects = loadedBuild.value.allProjectRefs.map(_._2)
        val loadedIds = projects.map(_.id).toSet
        val rootAggregate = projects.find(_.id == "myproj").toSeq.flatMap(_.aggregate.map(_.project)).toSet
        val expectedSubprojects = Set("myproj-utils", "myproj-utils2_13", "myproj-app")
        assert(loadedIds == expectedSubprojects + "myproj", s"loaded $loadedIds")
        assert(rootAggregate == expectedSubprojects, s"root aggregates $rootAggregate")
        val scala213Row = (LocalProject("myproj-utils2_13") / scalaVersion).value
        assert(scala213Row == scala213, s"2.13 row has Scala $scala213Row")
      }
    )
