package me.bristermitten.mittenlib.annotations.config

import com.google.testing.compile.Compilation
import com.google.testing.compile.CompilationSubject.assertThat as assertCompilation
import com.google.testing.compile.Compiler.javac
import com.google.testing.compile.JavaFileObjects
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class NestedDefaultsTest extends AnyFunSuite with Matchers {

  test("testNestedConfigWithDefaultsIsDynamicallyInitializable") {
    val compilation: Compilation = javac()
      .withProcessors(new ConfigProcessor())
      .compile(
        JavaFileObjects.forSourceString(
          "me.bristermitten.mittenlib.tests.NestedDefaultsConfigDTO",
          """
            |package me.bristermitten.mittenlib.tests;
            |
            |import me.bristermitten.mittenlib.config.Config;
            |import me.bristermitten.mittenlib.config.Source;
            |
            |@Source("config.yml")
            |@Config
            |public interface NestedDefaultsConfigDTO {
            |    NestedConfigDTO nestedConfig();
            |
            |    @Config
            |    interface NestedConfigDTO {
            |        default int value() { return 5; }
            |    }
            |}
            |""".stripMargin
        )
      )

    assertCompilation(compilation).succeeded()
  }

  test("testDeeplyNestedConfigWithDefaultsIsDynamicallyInitializable") {
    val compilation: Compilation = javac()
      .withProcessors(new ConfigProcessor())
      .compile(
        JavaFileObjects.forSourceString(
          "me.bristermitten.mittenlib.tests.DeeplyNestedDefaultsConfigDTO",
          """
            |package me.bristermitten.mittenlib.tests;
            |
            |import me.bristermitten.mittenlib.config.Config;
            |import me.bristermitten.mittenlib.config.Source;
            |
            |@Source("config.yml")
            |@Config
            |public interface DeeplyNestedDefaultsConfigDTO {
            |    Level1 level1();
            |
            |    @Config
            |    interface Level1 {
            |        Level2 level2();
            |
            |        @Config
            |        interface Level2 {
            |            default int value() { return 5; }
            |        }
            |    }
            |}
            |""".stripMargin
        )
      )

    assertCompilation(compilation).succeeded()
  }
}
