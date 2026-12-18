package io.github.andrzejswietek.definitelynotnosbt

import io.github.andrzejswietek.definitelynotnosbt.internal.CycleCheckedMemo
import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec
import sbt.{given, *}

import java.util.concurrent.atomic.AtomicInteger
import scala.compiletime.testing.typeCheckErrors

final class ProjectGroupTest extends AnyWordSpec with Matchers {

  private def idsOf(projects: Seq[Project]): Set[String] = projects.map(_.id).toSet

  private def aggregatedIds(project: Project): Set[String] =
    project.aggregate.collect { case LocalProject(id) => id }.toSet

  private def settingLabels(project: Project): Set[String] = project.settings.map(_.key.key.label).toSet

  "ProjectGroup.root" should {

    "live in the build root for a top-level group" in {
      Shop.root.id shouldBe "shop"
      Shop.root.base shouldBe file(".")
    }

    "nest its id and directory under the parent group for a child group" in {
      Payments.root.id shouldBe "shop-payments"
      Payments.root.base shouldBe file(".") / "payments"
    }

    "aggregate the projects of its members and the roots of its child groups" in {
      aggregatedIds(Shop.root) shouldBe
        Set("shop-api", "shop-impl", "shop-payments", "shop-model", "shop-model2_13", "shop-cli")
      aggregatedIds(Payments.root) shouldBe Set("shop-payments-gateway", "shop-payments-ledger", "shop-payments-audit")
    }

    "take the ids of a base class that overrides rootProjectId and subProjectId" in {
      Acme.root.id shouldBe "acme"
      AcmeTools.root.id shouldBe "tools"
      AcmeTools.cli.id shouldBe "tools-cli"
      AcmeTools.cli.base shouldBe file(".") / "tools" / "cli"
      aggregatedIds(Acme.root) shouldBe Set("tools")
    }

    "fail with a hint about rootRef when a subproject of the group needs it" in {
      val failure = the[IllegalStateException] thrownBy RootCycle.root
      failure.getMessage should include("use `rootRef`")
    }
  }

  "ProjectGroup.mkSubProject" should {

    "name and place the project after the val it is assigned to" in {
      Shop.api.id shouldBe "shop-api"
      Shop.api.base shouldBe file(".") / "api"
    }

    "take the val name through a method that requires EnclosingValName" in {
      Shop.cli.id shouldBe "shop-cli"
      Shop.cli.base shouldBe file(".") / "cli"
    }

    "prefix ids and directories with every ancestor group" in {
      Payments.gateway.id shouldBe "shop-payments-gateway"
      Audit.events.id shouldBe "shop-payments-audit-events"
      Audit.events.base shouldBe file(".") / "payments" / "audit" / "events"
    }

    "not compile outside of a val definition" in {
      val messages = typeCheckErrors(
        """object NotAVal extends ProjectGroup("x") { def project: Project = mkSubProject }"""
      ).map(_.message)
      atLeast(1, messages) should include("assign the call directly to a `val` or `lazy val`")
    }
  }

  "ProjectGroup.subprojects" should {

    "hold every project of the group and its descendant groups, matrix rows included" in {
      idsOf(Shop.subprojects) shouldBe Set(
        "shop-api",
        "shop-impl",
        "shop-model",
        "shop-model2_13",
        "shop-cli",
        "shop-payments",
        "shop-payments-gateway",
        "shop-payments-ledger",
        "shop-payments-audit",
        "shop-payments-audit-events",
      )
    }

    "accept implicit parameters of type DiscoveredProjects and EnclosingValName" in {
      Legacy.tool.id shouldBe "legacy-tool"
      Legacy.subprojects shouldBe Seq(Legacy.tool)
    }

    "let a Project member replace the project with the same id from another member" in {
      Shop.subprojects.filter(_.id == "shop-model2_13") shouldBe Seq(Shop.modelLegacy)
    }

    "fail with a hint when a project of a child group needs the projects being collected" in {
      val failure = the[IllegalStateException] thrownBy CollectingParent.subprojects
      failure.getMessage should include("refers to `subprojects` or `componentProjects`")
    }

    "fail with a hint when a member group names another parent" in {
      val failure = the[IllegalArgumentException] thrownBy LoopParent.subprojects
      failure.getMessage should include("whose parent is not set")
    }
  }

  "ProjectGroup.componentProjects" should {

    "give sbt the root followed by the subprojects" in {
      Shop.componentProjects.map(_.id) shouldBe Shop.root.id +: Shop.subprojects.map(_.id)
    }
  }

  "ProjectGroup.extraProjects" should {

    "add no projects for a group its parent holds" in {
      Payments.extraProjects shouldBe empty
    }

    "fail with a hint for a group its parent does not hold" in {
      val failure = the[IllegalArgumentException] thrownBy Orphan.extraProjects
      failure.getMessage should include("lazy val orphan: ProjectGroup")
    }
  }

  "ProjectGroup settings" should {

    "reach the root projects through commonSettings and subProjectSettings only" in {
      settingLabels(Shop.root) shouldBe Set("organization")
      settingLabels(Payments.root) shouldBe Set("organization")
    }

    "reach leaf projects of descendant groups and stop directSubProjectSettings at the group" in {
      settingLabels(Shop.api) shouldBe Set("organization", "description")
      settingLabels(Payments.gateway) shouldBe Set("organization", "description", "homepage")
      settingLabels(Audit.events) shouldBe Set("organization", "description")
    }
  }

  "DiscoveredProjects" should {

    "not compile outside of a ProjectGroup parent constructor call" in {
      val messages = typeCheckErrors("summon[DiscoveredProjects]").map(_.message)
      atLeast(1, messages) should include("parent constructor call")
    }

    "not compile for a group that is not an object" in {
      val messages = typeCheckErrors("""class NotAnObject extends ProjectGroup("x")""").map(_.message)
      atLeast(1, messages) should include("is not an object")
    }
  }

  "CycleCheckedMemo" should {

    "run the computation again after a fatal error" in {
      val attempts = AtomicInteger()
      val memo = CycleCheckedMemo(
        "cycle",
        () => Option.when(attempts.incrementAndGet() > 1)("value").getOrElse(throw LinkageError("boom")),
      )
      a[LinkageError] should be thrownBy memo.get
      memo.get shouldBe "value"
      attempts.get shouldBe 2
    }
  }
}
