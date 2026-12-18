import io.github.andrzejswietek.definitelynotnosbt.crossproject.CrossProjectGroup
import sbt.{given, *}
import sbt.Keys.*
import sbtcrossproject.CrossPlugin.autoImport.*
import sbtcrossproject.{CrossProject, CrossType, JVMPlatform}

import scala.language.implicitConversions

object MyProj extends CrossProjectGroup("myproj"):
  override def commonSettings: Seq[Def.Setting[?]] = Seq(scalaVersion := "3.8.4")
  override def leafProjectSettings: Seq[Def.Setting[?]] = Seq(TaskKey[Unit]("checkLeafSettings") := ())

  lazy val utils: CrossProject = mkCrossSubProject(JVMPlatform).crossType(CrossType.Pure)
  lazy val extras = mkCrossSubProject(JVMPlatform).crossType(CrossType.Pure)
  lazy val utilsJVM = utils.jvm.settings(TaskKey[Unit]("checkOverride") := ())
  lazy val app = mkSubProject.dependsOn(utilsJVM)

  override protected def configureRoot(root: Project): Project =
    root.settings(
      TaskKey[Unit]("checkCross") := Def.uncached {
        val loadedIds = loadedBuild.value.allProjectRefs.map(_._2.id).toSet
        assert(loadedIds == Set("myproj", "myproj-utilsJVM", "myproj-extrasJVM", "myproj-app"), s"loaded $loadedIds")
      }
    )
