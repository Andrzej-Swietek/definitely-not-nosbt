# definitely-not-nosbt

An sbt 2 plugin for defining a multi-project build in plain Scala 3 files, organised as a hierarchy of project
groups. Inspired by [ghik/sbt-nosbt](https://github.com/ghik/sbt-nosbt), rewritten for sbt 2 and Scala 3 macros.

`build.sbt` shrinks to one line. Every project lives in `project/*.scala` as a `lazy val` of an `object`, gets its
id and directory from its place in the hierarchy, and inherits settings from the groups above it.

## Setup

`project/plugins.sbt`:

```scala
addSbtPlugin("io.github.andrzej-swietek" % "definitely-not-nosbt" % "<version>")
```

`build.sbt`:

```scala
lazy val myproj = MyProj
```

The plugin works with sbt 2.0.0 and later.

## Defining the build

```scala
// project/MyProj.scala
import io.github.andrzejswietek.definitelynotnosbt.ProjectGroup
import sbt.{given, *}
import sbt.Keys.*

object MyProj extends ProjectGroup("myproj"):
  override def commonSettings: Seq[Def.Setting[?]] = Seq(scalaVersion := "3.8.4")

  lazy val commons: ProjectGroup = Commons
  lazy val fooservice: ProjectGroup = FooService

// project/Commons.scala
object Commons extends ProjectGroup("commons", MyProj):
  lazy val db: Project = mkSubProject
  lazy val api: Project = mkSubProject

// project/FooService.scala
object FooService extends ProjectGroup("fooservice", MyProj):
  lazy val api: Project = mkSubProject.dependsOn(Commons.api)
  lazy val impl: Project = mkSubProject.dependsOn(api, Commons.db)
```

This defines:

| Project id               | Directory          | Aggregates                                   |
|--------------------------|--------------------|----------------------------------------------|
| `myproj`                 | `.`                | `myproj-commons`, `myproj-fooservice`        |
| `myproj-commons`         | `commons`          | `myproj-commons-db`, `myproj-commons-api`    |
| `myproj-commons-db`      | `commons/db`       |                                              |
| `myproj-commons-api`     | `commons/api`      |                                              |
| `myproj-fooservice`      | `fooservice`       | `myproj-fooservice-api`, `myproj-fooservice-impl` |
| `myproj-fooservice-api`  | `fooservice/api`   |                                              |
| `myproj-fooservice-impl` | `fooservice/impl`  |                                              |

Rules:

- A group is an `object` extending `ProjectGroup`, directly or through an abstract class of your build that takes
  `(using DiscoveredProjects)` and passes it on. Its projects are its public `lazy val` members whose type is a
  `Project`, a `ProjectMatrix`, a `CrossProject` or another `ProjectGroup`.
- Use `lazy val`, not `val`: groups refer to each other, and a `val` would read an object that is still being
  constructed. Member types can be inferred; Scala needs them written out only for members that refer to each other
  in a cycle.
- `mkSubProject` names the project after its `lazy val`: id `<group root id>-<val name>`, directory
  `<group directory>/<val name>`. `mkSubProject("name")` takes the name explicitly.
- A child group passes its parent to the constructor, and the parent holds the child as a member. sbt loads the
  whole hierarchy from the top-level group in `build.sbt`. When one side is missing, loading the build fails and
  names the member to add.
- A `Project` member replaces the project with the same id from another member, as in `build.sbt`:
  `lazy val utilsJVM = utils.jvm.settings(...)` customises the JVM project of the cross project `utils`.
- Import `sbt.{given, *}`: sbt 2 provides the conversions behind `dependsOn(project)` as givens. They also raise
  feature warnings, which `import scala.language.implicitConversions` silences.

`build.sbt` keeps working as usual next to the group: its bare settings apply to every project, as always in
sbt 2, other projects can be defined there, and every project directory can have its own `.sbt` file. sbt 2 applies
these `.sbt` settings before the settings a project gets in Scala code, the group's included, so an `api/build.sbt`
cannot override a key the group sets; set it with `.settings(...)` on the member instead.

## Root project

Each group has a root project, `root`, created by the library. It aggregates the projects of the group's members and
the roots of its child groups, so `sbt test` tests everything and `sbt myproj-commons/test` tests one subtree.

To customise it, override `configureRoot`. Keep the id and directory: `rootRef` and the parent's aggregate refer to
them.

```scala
override protected def configureRoot(root: Project): Project =
  super.configureRoot(root).settings(publish / skip := true)
```

A project of the group that refers to `root` would need the root while the root is being created. The build load
then fails with a message that points to `rootRef`, a `ProjectReference` to the root that does not create it.

## Settings

Override these in a group; all default to empty:

| Method                     | Applied to                                                                 |
|----------------------------|----------------------------------------------------------------------------|
| `commonSettings`           | every project of the group and its descendant groups, roots included      |
| `subProjectSettings`       | like `commonSettings`, without this group's root                          |
| `leafProjectSettings`      | projects made with `mkSubProject` and friends, in this group and below     |
| `directCommonSettings`     | this group's root and its `mkSubProject` projects, not descendant groups  |
| `directSubProjectSettings` | this group's `mkSubProject` projects only                                 |

Settings are applied outermost group first, so a group overrides its ancestors. They are project settings, not
`ThisBuild` ones, so plugins cannot silently override them. `buildSettings` and `globalSettings`, inherited from
`AutoPlugin`, still put settings in `ThisBuild` and `Global`.

## Project matrix

`mkSubProjectMatrix` makes an sbt 2 `projectMatrix` with the group's naming and settings:

```scala
lazy val utils: ProjectMatrix = mkSubProjectMatrix.jvmPlatform(scalaVersions = Seq("3.8.4", "2.13.18"))
lazy val app: Project = mkSubProject.dependsOn(utils.jvm("3.8.4"))
```

Each row keeps its own Scala version even when the group settings set `scalaVersion`.

## sbt-crossproject

`definitely-not-nosbt-crossproject` adds `mkCrossSubProject`, the counterpart of `crossProject`. Extend `CrossProjectGroup`,
or mix `CrossProjectSupport` into a group that extends a base class of your build:

```scala
addSbtPlugin("io.github.andrzej-swietek" % "definitely-not-nosbt-crossproject" % "<version>")
```

```scala
import io.github.andrzejswietek.definitelynotnosbt.crossproject.CrossProjectGroup
import sbtcrossproject.{CrossProject, CrossType, JVMPlatform}

object MyProj extends CrossProjectGroup("myproj"):
  lazy val utils: CrossProject = mkCrossSubProject(JVMPlatform).crossType(CrossType.Pure)
  lazy val app: Project = mkSubProject.dependsOn(utils.jvm)
```

`utils.jvm` needs the `CrossProject` type: `mkCrossSubProject` returns a builder, and the platform methods come
from `sbt-crossproject`. Without the type the member is still loaded.

## Project helpers

A method that takes `(using EnclosingValName)` names its project after the `val` it is assigned to:

```scala
private def mkService(using EnclosingValName): Project =
  mkSubProject.dependsOn(Commons.api, Commons.db)

lazy val billing: Project = mkService // id myproj-billing, directory billing
```

## Migrating from sbt-nosbt

| sbt-nosbt                                                     | definitely-not-nosbt                                                              |
|---------------------------------------------------------------|-------------------------------------------------------------------------|
| `com.github.ghik.sbt.nosbt.ProjectGroup`, `DiscoveredProjects` | `io.github.andrzejswietek.definitelynotnosbt.ProjectGroup`, `DiscoveredProjects`     |
| `com.github.ghik.sbt.nosbt.util.EnclosingValName`             | `io.github.andrzejswietek.definitelynotnosbt.EnclosingValName`                       |
| `lazy val root = mkRootProject.settings(...)`                 | `override protected def configureRoot(root: Project) = super.configureRoot(root).settings(...)` |
| `override protected def mkRootProject = super.mkRootProject...` | the same `configureRoot` override                                     |
| `.aggregate(subprojects...)` on the root                      | nothing: the root aggregates the group                                  |
| `lazy val foo = FooService.root`                              | `lazy val foo: ProjectGroup = FooService`                               |
| `lazy val root = MyProj.root` in `build.sbt`                  | `lazy val myproj = MyProj`                                              |
| parent as `OptArg[ProjectGroup]`                              | `Option[ProjectGroup]`, or the parent group itself                      |
| `CrossProjectSupport`, `CrossProjectGroup`                    | the same names in `io.github.andrzejswietek.definitelynotnosbt.crossproject`         |

Other differences:

- `subprojects` holds the projects of descendant groups too, not only the group's own members.
- Group settings reach every descendant group, not only direct children.
- In Scala 3 a constructor parameter named `groupName` in a base class hides `ProjectGroup.groupName` from
  other classes; give it another name.
- `mkSubProjectMatrix` makes sbt 2's built-in project matrix.
- `implicit` parameters of type `DiscoveredProjects` and `EnclosingValName` keep working next to `using` ones.

## Development

```
sbt core/test core/scripted crossproject/scripted
```

Sources are formatted with scalafmt: `sbt scalafmtAll scalafmtSbt` formats them, `sbt scalafmtCheckAll scalafmtSbtCheck`
checks them.

The plugin is compiled against sbt 2.0.0 and its Scala version, so that meta-builds of every sbt 2 release can
expand its macros; scripted tests run on the same sbt version. To run them on a newer sbt, add
`"set core / scriptedSbt := \"2.1.3\""` and the same for `crossproject` before the scripted commands.
