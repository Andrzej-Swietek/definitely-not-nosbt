import io.github.andrzejswietek.definitelynotnosbt.ProjectGroup
import sbt.{given, *}

object Commons extends ProjectGroup("commons", MyProj):
  lazy val db: Project = mkSubProject
  lazy val api: Project = mkSubProject
