package io.github.andrzejswietek.definitelynotnosbt

import io.github.andrzejswietek.definitelynotnosbt.internal.CycleCheckedMemo
import sbt.*
import sbt.Keys.*

/**
 * A group of sbt projects, defined as public `lazy val` members of an `object` that extends this class.
 *
 * The group's [[root]] project has the id [[rootProjectId]] and the directory [[baseDir]]. A project made with
 * `mkSubProject` in `lazy val api` gets the id `<rootProjectId>-api` and the directory `<baseDir>/api`. A child
 * group names this group as its parent, and this group holds it as a member: `lazy val commons: ProjectGroup =
 * Commons`. Loading the build fails when one side is missing.
 *
 * sbt loads the whole hierarchy from a `val` that holds the top-level group: `lazy val myproj = MyProj` in
 * `build.sbt`.
 */
abstract class ProjectGroup(val groupName: String, val parentGroup: Option[ProjectGroup])(using
    discovered: DiscoveredProjects
) extends AutoPlugin, CompositeProject:

  def this(groupName: String)(using DiscoveredProjects) = this(groupName, None)

  def this(groupName: String, parentGroup: ProjectGroup)(using DiscoveredProjects) =
    this(groupName, Some(parentGroup))

  /** Id of the root project: [[groupName]], prefixed with the parent's root project id and a dash. */
  protected def rootProjectId: String =
    parentGroup.fold(groupName)(parent => s"${parent.rootProjectId}-$groupName")

  protected def subProjectId(name: String): String = s"$rootProjectId-$name"

  /** Directory of the root project: the build root for a top-level group, `<parent baseDir>/<groupName>` otherwise. */
  def baseDir: File = parentGroup.fold(file("."))(_.baseDir / groupName)

  protected def subProjectDir(name: String): File = baseDir / name

  /** Settings of every project in this group and its descendant groups, including their root projects. */
  def commonSettings: Seq[Def.Setting[?]] = Nil

  /** Like [[commonSettings]], without the root project of this group. */
  def subProjectSettings: Seq[Def.Setting[?]] = Nil

  /** Settings of projects made with `mkSubProject` and friends in this group and its descendant groups. */
  def leafProjectSettings: Seq[Def.Setting[?]] = Nil

  /** Settings of the root project and the projects made with `mkSubProject` and friends in this group only. */
  def directCommonSettings: Seq[Def.Setting[?]] = Nil

  /** Settings of the projects made with `mkSubProject` and friends in this group only. */
  def directSubProjectSettings: Seq[Def.Setting[?]] = Nil

  /**
   * The root project of the group. It aggregates the roots of child groups and the other members' projects,
   * so a task run on it runs on the whole group. A project of the group that refers to it fails the build load:
   * use [[rootRef]] there.
   */
  final def root: Project = rootMemo.get

  /** A reference to [[root]] that does not create it. */
  final def rootRef: ProjectReference = LocalProject(rootProjectId)

  /**
   * Every project of this group and its descendant groups except [[root]]. A `Project` member replaces the
   * project with the same id from another member, as in `build.sbt`: `lazy val utilsJVM = utils.jvm.settings(...)`.
   */
  final def subprojects: Seq[Project] = subprojectsMemo.get

  /** [[root]] followed by [[subprojects]]: what sbt loads from a `val` that holds this group. */
  override final def componentProjects: Seq[Project] = root +: subprojects

  /**
   * Customizes [[root]], e.g. adds plugins or settings that only the root project needs. Keep its id and base:
   * [[rootRef]] and the parent's aggregate refer to them.
   */
  protected def configureRoot(root: Project): Project = root

  protected final def allRootProjectSettings: Seq[Def.Setting[?]] =
    ancestors.flatMap(ancestor => ancestor.commonSettings ++ ancestor.subProjectSettings) ++
      commonSettings ++
      directCommonSettings

  protected final def allSubProjectSettings: Seq[Def.Setting[?]] =
    ancestors.flatMap(ancestor =>
      ancestor.commonSettings ++ ancestor.subProjectSettings ++ ancestor.leafProjectSettings
    ) ++
      commonSettings ++
      subProjectSettings ++
      leafProjectSettings ++
      directCommonSettings ++
      directSubProjectSettings

  /** A project named after the `val` it is assigned to. */
  protected final def mkSubProject(using valName: EnclosingValName): Project = mkSubProject(valName.name)

  protected def mkSubProject(name: String): Project =
    Project(subProjectId(name), subProjectDir(name)).settings(allSubProjectSettings*)

  /**
   * A project matrix named after the `val` it is assigned to; add its rows with `jvmPlatform` and friends.
   * Each row keeps its own Scala version over a `scalaVersion` from the group settings.
   */
  protected final def mkSubProjectMatrix(using valName: EnclosingValName): ProjectMatrix =
    mkSubProjectMatrix(valName.name)

  protected def mkSubProjectMatrix(name: String): ProjectMatrix =
    ProjectMatrix(subProjectId(name), subProjectDir(name), getClass.getClassLoader)
      .settings(allSubProjectSettings*)
      .settings(rowScalaVersion)

  override final def trigger: PluginTrigger = noTrigger
  override final def requires: Plugins = Plugins.empty
  override final def projectConfigurations: Seq[Configuration] = Nil
  override final def projectSettings: Seq[Def.Setting[?]] = Nil

  /** Adds no projects. sbt calls it on every group, which fails the load of a group its parent does not hold. */
  override final def extraProjects: Seq[Project] =
    parentGroup.foreach(parent =>
      require(
        parent.childGroups.contains(this),
        s"Group '$groupName' names '${parent.groupName}' as its parent, which does not hold it, so its projects " +
          s"are not loaded: add a member such as `lazy val $groupName: ProjectGroup = ...` to '${parent.groupName}'",
      )
    )
    Nil

  private val rootMemo = CycleCheckedMemo(
    s"The root project of group '$groupName' is needed while it is being created; " +
      "a project of the group refers to `root`, use `rootRef` there",
    () => configureRoot(createRoot()),
  )

  private val subprojectsMemo = CycleCheckedMemo(
    s"The projects of group '$groupName' are needed while they are being collected; " +
      "a project in the group refers to `subprojects` or `componentProjects` of this group",
    () => expand(validatedMembers),
  )

  private def members: Seq[CompositeProject] = discovered.of(this)

  private def childGroups: Seq[ProjectGroup] = discovered.childGroupsOf(this)

  /** sbt's `CompositeProject.expand`: a `Project` member replaces another member's project with the same id. */
  private def expand(compositeProjects: Seq[CompositeProject]): Seq[Project] =
    val memberProjects = compositeProjects.collect { case project: Project => project }
    compositeProjects
      .flatMap(_.componentProjects)
      .map(project => memberProjects.find(_.id == project.id).getOrElse(project))
      .distinct

  private def validatedMembers: Seq[CompositeProject] =
    members.collect { case childGroup: ProjectGroup => childGroup }.foreach(childGroup =>
      require(
        childGroup.parentGroup.contains(this),
        s"Group '$groupName' holds group '${childGroup.groupName}', whose parent is " +
          s"${childGroup.parentGroup.fold("not set")(parent => s"'${parent.groupName}'")}: pass '$groupName' as " +
          s"the parent of '${childGroup.groupName}'",
      )
    )
    members

  private def createRoot(): Project =
    Project(rootProjectId, baseDir)
      .enablePlugins(this)
      .settings(allRootProjectSettings*)
      .aggregate(aggregatedRefs*)

  private def aggregatedRefs: Seq[ProjectReference] = members.flatMap(aggregatedRefsOf).distinct

  private def aggregatedRefsOf(member: CompositeProject): Seq[ProjectReference] = member match
    case childGroup: ProjectGroup => Seq(childGroup.rootRef)
    case other => other.componentProjects.map(project => LocalProject(project.id))

  /** Ancestor groups, outermost first. */
  private def ancestors: List[ProjectGroup] =
    parentGroup.toList.flatMap(parent => parent.ancestors :+ parent)

  private def rowScalaVersion: Def.Setting[?] =
    scalaVersion := {
      val groupScalaVersion = scalaVersion.value
      virtualAxes.value
        .collectFirst { case axis: VirtualAxis.ScalaVersionAxis => axis.scalaVersion }
        .getOrElse(groupScalaVersion)
    }
