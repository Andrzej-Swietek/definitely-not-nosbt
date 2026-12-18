import io.github.andrzejswietek.definitelynotnosbt.ProjectGroup
import sbt.{given, *}
import sbt.Keys.*

object MyProj extends ProjectGroup("myproj"):
  override def commonSettings: Seq[Def.Setting[?]] = Seq(scalaVersion := "3.8.4")

  lazy val api: Project = mkSubProject
