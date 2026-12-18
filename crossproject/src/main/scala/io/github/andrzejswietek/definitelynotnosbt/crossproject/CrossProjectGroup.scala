package io.github.andrzejswietek.definitelynotnosbt.crossproject

import io.github.andrzejswietek.definitelynotnosbt.{DiscoveredProjects, EnclosingValName, ProjectGroup}
import sbt.{CompositeProject, Def, Project}
import sbtcrossproject.{CrossProject, CrossType, Platform}

/** Adds `sbt-crossproject` subprojects to a [[ProjectGroup]], e.g. one that extends a base class of your build. */
trait CrossProjectSupport extends ProjectGroup:

  /** A cross project named after the `val` it is assigned to; use it in place of `crossProject`. */
  protected final def mkCrossSubProject(platforms: Platform*)(using valName: EnclosingValName): CrossProjectBuilder =
    mkCrossSubProject(valName.name)(platforms*)

  protected def mkCrossSubProject(name: String)(platforms: Platform*): CrossProjectBuilder =
    CrossProjectBuilder(CrossProject(subProjectId(name), subProjectDir(name))(platforms*), allSubProjectSettings)

/** A [[ProjectGroup]] with [[CrossProjectSupport]]. */
abstract class CrossProjectGroup(groupName: String, parentGroup: Option[ProjectGroup])(using
    DiscoveredProjects
) extends ProjectGroup(groupName, parentGroup),
      CrossProjectSupport:

  def this(groupName: String)(using DiscoveredProjects) = this(groupName, None)

  def this(groupName: String, parentGroup: ProjectGroup)(using DiscoveredProjects) =
    this(groupName, Some(parentGroup))

/**
 * Mirrors `CrossProject.Builder`; the group's settings are added to every platform project when it is built. A
 * member that holds a builder is a member that holds the built cross project.
 */
final class CrossProjectBuilder(wrapped: CrossProject.Builder, groupSettings: Seq[Def.Setting[?]])
    extends CompositeProject:

  def withoutSuffixFor(platform: Platform): CrossProjectBuilder =
    CrossProjectBuilder(wrapped.withoutSuffixFor(platform), groupSettings)

  def crossType(crossType: CrossType): CrossProjectBuilder =
    CrossProjectBuilder(wrapped.crossType(crossType), groupSettings)

  def build(): CrossProject = built

  override def componentProjects: Seq[Project] = built.componentProjects

  private lazy val built: CrossProject = wrapped.build().settings(groupSettings*)

object CrossProjectBuilder:
  given Conversion[CrossProjectBuilder, CrossProject] = _.build()
