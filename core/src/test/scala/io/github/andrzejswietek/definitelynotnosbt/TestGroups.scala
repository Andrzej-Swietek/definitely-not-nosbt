package io.github.andrzejswietek.definitelynotnosbt

import sbt.{given, *}
import sbt.Keys.*

import scala.language.implicitConversions

object Shop extends ProjectGroup("shop"):
  override def commonSettings: Seq[Def.Setting[?]] = Seq(organization := "shop.example")
  override def leafProjectSettings: Seq[Def.Setting[?]] = Seq(description := "leaf")

  lazy val api: Project = mkSubProject
  lazy val impl: Project = mkSubProject.dependsOn(api)
  lazy val payments: ProjectGroup = Payments
  lazy val model: ProjectMatrix = mkSubProjectMatrix.jvmPlatform(scalaVersions = Seq("3.8.4", "2.13.18"))
  lazy val cli: Project = mkServiceProject
  lazy val modelLegacy: Project = model.jvm("2.13.18").settings(description := "legacy row")

  private def mkServiceProject(using EnclosingValName): Project = mkSubProject.dependsOn(impl)

object Payments extends ProjectGroup("payments", Shop):
  override def directSubProjectSettings: Seq[Def.Setting[?]] = Seq(homepage := None)

  lazy val gateway: Project = mkSubProject.dependsOn(Shop.api)
  lazy val ledger: Project = mkSubProject.dependsOn(gateway, Shop.rootRef)
  lazy val audit: ProjectGroup = Audit

object Audit extends ProjectGroup("audit", Payments):
  lazy val events: Project = mkSubProject

object RootCycle extends ProjectGroup("cycle"):
  lazy val needsRoot: Project = mkSubProject.dependsOn(root)

object LoopParent extends ProjectGroup("loop"):
  lazy val child: ProjectGroup = LoopChild

object LoopChild extends ProjectGroup("child", LoopParent):
  lazy val parent: ProjectGroup = LoopParent

object Orphan extends ProjectGroup("orphan", Shop):
  lazy val tool: Project = mkSubProject

abstract class AcmeGroup(name: String, parent: Option[ProjectGroup])(using DiscoveredProjects)
    extends ProjectGroup(name, parent):
  override protected def rootProjectId: String = super.rootProjectId.stripPrefix("acme-")
  override protected def subProjectId(name: String): String = super.subProjectId(name).stripPrefix("acme-")

object Acme extends AcmeGroup("acme", None):
  lazy val tools = AcmeTools

object AcmeTools extends AcmeGroup("tools", Some(Acme)):
  lazy val cli = mkSubProject

object CollectingParent extends ProjectGroup("collecting"):
  lazy val child: ProjectGroup = CollectingChild

object CollectingChild extends ProjectGroup("child", CollectingParent):
  lazy val everything: Project =
    mkSubProject.aggregate(CollectingParent.subprojects.map(project => LocalProject(project.id))*)

abstract class LegacyGroup(name: String)(implicit discovered: DiscoveredProjects) extends ProjectGroup(name):
  protected def mkLegacyProject(implicit valName: EnclosingValName): Project = mkSubProject

object Legacy extends LegacyGroup("legacy"):
  lazy val tool: Project = mkLegacyProject
