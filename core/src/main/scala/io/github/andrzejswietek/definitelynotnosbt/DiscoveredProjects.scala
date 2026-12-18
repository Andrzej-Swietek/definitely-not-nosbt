package io.github.andrzejswietek.definitelynotnosbt

import io.github.andrzejswietek.definitelynotnosbt.internal.ProjectGroupMacros
import sbt.CompositeProject

/**
 * Reads the projects held by the public `val` and `lazy val` members of a [[ProjectGroup]] object whose type
 * conforms to `CompositeProject` (`Project`, `ProjectMatrix`, `CrossProject`, another [[ProjectGroup]]).
 *
 * The given is materialized in the parent constructor call of an object that extends [[ProjectGroup]]. An abstract
 * class between the two takes a `(using DiscoveredProjects)` parameter and passes it on.
 */
final class DiscoveredProjects(
    members: ProjectGroup => Seq[CompositeProject],
    childGroups: ProjectGroup => Seq[ProjectGroup],
):
  def of(group: ProjectGroup): Seq[CompositeProject] = members(group)

  /** The members whose declared type is a [[ProjectGroup]]; reading them creates no project. */
  def childGroupsOf(group: ProjectGroup): Seq[ProjectGroup] = childGroups(group)

object DiscoveredProjects:
  inline given materialize: DiscoveredProjects = ${ ProjectGroupMacros.discoveredProjects }
