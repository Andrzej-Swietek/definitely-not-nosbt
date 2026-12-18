import sbt.{given, *}
import sbt.Keys.*

/** Compares the loaded projects with the expected ids, directories and aggregated project ids. */
object LayoutCheck:
  val checkLayout = taskKey[Unit]("Checks project ids, directories and aggregation")

  def settings(expected: (String, (String, Set[String]))*): Seq[Def.Setting[?]] = Seq(
    checkLayout := Def.uncached {
      val buildBase = baseDirectory.value
      val actual = loadedBuild.value.allProjectRefs.map { (_, project) =>
        val relativeBase = IO.relativize(buildBase, project.base).getOrElse(project.base.getPath)
        project.id -> (relativeBase, project.aggregate.map(_.project).toSet)
      }.toMap
      assert(actual == expected.toMap, s"expected ${expected.toMap}\nbut loaded $actual")
    }
  )
