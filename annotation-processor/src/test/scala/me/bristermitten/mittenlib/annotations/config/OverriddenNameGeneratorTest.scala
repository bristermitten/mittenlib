package me.bristermitten.mittenlib.annotations.config

import io.toolisticon.cute.Cute
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class OverriddenNameGeneratorTest extends AnyFunSuite with Matchers {

  test("testOverriddenConfigName") {
    Cute
      .blackBoxTest()
      .`given`()
      .processor(classOf[ConfigProcessor])
      .andSourceFile(
        "OverriddenImplConfig",
        """
          |import me.bristermitten.mittenlib.config.Config;
          |@Config(className = "ThisIsTheImpl")
          |public interface OverriddenImplConfig {
          |    int id();
          |}
          |""".stripMargin
      )
      .whenCompiled()
      .thenExpectThat()
      .compilationSucceeds()
      .andThat()
      .generatedClass("ThisIsTheImpl")
      .exists()
      .executeTest()
  }

  test("testNestedOverriddenConfigName") {
    Cute
      .blackBoxTest()
      .`given`()
      .processor(classOf[ConfigProcessor])
      .andSourceFile(
        "OverriddenImplConfig",
        """
          |import me.bristermitten.mittenlib.config.Config;
          |
          |@Config(className = "ThisIsTheImpl")
          |public interface OverriddenImplConfig {
          |    int id();
          |
          |    @Config
          |    interface NormalSubConfig {
          |        int id2();
          |    }
          |}
          |""".stripMargin
      )
      .whenCompiled()
      .thenExpectThat()
      .compilationSucceeds()
      .andThat()
      .generatedClass("ThisIsTheImpl")
      .exists()
      .executeTest()
  }
}
