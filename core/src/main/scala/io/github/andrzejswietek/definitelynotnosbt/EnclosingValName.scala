package io.github.andrzejswietek.definitelynotnosbt

import io.github.andrzejswietek.definitelynotnosbt.internal.ProjectGroupMacros

/**
 * Name of the `val` or `lazy val` that summons this given, e.g. `api` in `lazy val api: Project = mkSubProject`.
 *
 * A method that takes `(using EnclosingValName)` passes the name of the `val` it is assigned to down to
 * `mkSubProject` and friends.
 */
final case class EnclosingValName(name: String)

object EnclosingValName:
  inline given materialize: EnclosingValName = ${ ProjectGroupMacros.enclosingValName }
