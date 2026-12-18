package io.github.andrzejswietek.definitelynotnosbt.internal

import io.github.andrzejswietek.definitelynotnosbt.{DiscoveredProjects, EnclosingValName, ProjectGroup}
import sbt.CompositeProject

import scala.annotation.tailrec
import scala.quoted.*

private[definitelynotnosbt] object ProjectGroupMacros:

  def enclosingValName(using Quotes): Expr[EnclosingValName] =
    import quotes.reflect.*
    val enclosingTerm = enclosingTermOf(Symbol.spliceOwner)
    if enclosingTerm.isValDef then '{ EnclosingValName(${ Expr(enclosingTerm.name) }) }
    else report.errorAndAbort(enclosingValNameHint)

  def discoveredProjects(using Quotes): Expr[DiscoveredProjects] =
    import quotes.reflect.*
    groupObjectOf(Symbol.spliceOwner).typeRef.asType match
      case '[group] =>
        '{
          DiscoveredProjects(
            members = projectGroup => {
              val typedGroup = projectGroup.asInstanceOf[group]
              ${ membersOf[group, CompositeProject]('typedGroup) }
            },
            childGroups = projectGroup => {
              val typedGroup = projectGroup.asInstanceOf[group]
              ${ membersOf[group, ProjectGroup]('typedGroup) }
            },
          )
        }

  /** The public `val` and `lazy val` members of `group` whose type conforms to `Member`, sorted by name. */
  private def membersOf[Group: Type, Member: Type](group: Expr[Group])(using Quotes): Expr[Seq[Member]] =
    import quotes.reflect.*
    val groupType = TypeRepr.of[Group]
    val members = groupType.typeSymbol.fieldMembers
      .filter(member => isPublic(member) && groupType.memberType(member) <:< TypeRepr.of[Member])
      .sortBy(_.name)
    Expr.ofSeq(members.map(member => group.asTerm.select(member).asExprOf[Member]))

  private def isPublic(using Quotes)(member: quotes.reflect.Symbol): Boolean =
    import quotes.reflect.*
    !member.flags.is(Flags.Private) && !member.flags.is(Flags.Protected)

  /** Skips the owners the compiler adds around a macro call, as `sbt.std.KeyMacro` does. */
  @tailrec
  private def enclosingTermOf(using Quotes)(symbol: quotes.reflect.Symbol): quotes.reflect.Symbol =
    import quotes.reflect.*
    if symbol.isNoSymbol then report.errorAndAbort(enclosingValNameHint)
    else if symbol.flags.is(Flags.Macro) || symbol.flags.is(Flags.Synthetic) || !symbol.isTerm then
      enclosingTermOf(symbol.owner)
    else symbol

  /** The object whose parent constructor call summons the given. */
  @tailrec
  private def groupObjectOf(using Quotes)(symbol: quotes.reflect.Symbol): quotes.reflect.Symbol =
    import quotes.reflect.*
    if symbol.isNoSymbol then
      report.errorAndAbort(
        s"${Type.show[DiscoveredProjects]} is materialized only in the parent constructor call of an object " +
          s"that extends ${Type.show[ProjectGroup]}, e.g. `object MyProj extends ProjectGroup(\"myproj\")`"
      )
    else if symbol.isClassConstructor then
      val constructedClass = symbol.owner
      if constructedClass.flags.is(Flags.Module) then constructedClass
      else
        report.errorAndAbort(
          s"${constructedClass.name} extends ${Type.show[ProjectGroup]} but is not an object: define each group " +
            s"as an object, and give an abstract base class a `(using ${Type.show[DiscoveredProjects]})` " +
            "parameter that it passes on"
        )
    else groupObjectOf(symbol.owner)

  private val enclosingValNameHint =
    "The project name is taken from the name of the val it is assigned to: assign the call directly to a " +
      "`val` or `lazy val`, or call it from a method that takes `(using EnclosingValName)`"
