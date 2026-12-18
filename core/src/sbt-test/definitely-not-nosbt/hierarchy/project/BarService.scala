import io.github.andrzejswietek.definitelynotnosbt.ProjectGroup
import sbt.{given, *}

object BarService extends ProjectGroup("barservice", MyProj):
  lazy val api: Project = mkSubProject.dependsOn(Commons.api)
  lazy val impl: Project = mkSubProject.dependsOn(api, Commons.db, FooService.api)
