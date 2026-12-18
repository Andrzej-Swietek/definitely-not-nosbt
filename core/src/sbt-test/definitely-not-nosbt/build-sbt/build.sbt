lazy val myproj = MyProj

// A plain sbt project next to the group.
lazy val docs = project.settings(scalaVersion := "3.8.4")

// In sbt 2, bare settings in the root build.sbt apply to every project, the group's included.
organization := "from.build.sbt"

lazy val checkBuild = taskKey[Unit]("Checks the loaded projects and where their settings come from")

checkBuild := Def.uncached {
  val buildBase = (ThisBuild / baseDirectory).value
  val loadedProjects = loadedBuild.value.allProjectRefs.map(_._2)
  val loadedIds = loadedProjects.map(_.id).toSet
  assert(loadedIds == Set("myproj", "myproj-api", "docs"), s"loaded $loadedIds")
  val rootIds = loadedProjects.filter(_.base == buildBase).map(_.id)
  assert(rootIds == Seq("myproj"), s"projects in the build root $rootIds")
  val organizations = Set(
    (LocalProject("myproj") / organization).value,
    (LocalProject("myproj-api") / organization).value,
    (LocalProject("docs") / organization).value,
  )
  assert(organizations == Set("from.build.sbt"), s"organizations $organizations")
  val apiDescription = (LocalProject("myproj-api") / description).value
  assert(apiDescription == "from api/build.sbt", s"api description $apiDescription")
}
