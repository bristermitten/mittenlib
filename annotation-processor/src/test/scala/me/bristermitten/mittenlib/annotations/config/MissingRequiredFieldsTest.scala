package me.bristermitten.mittenlib.annotations.config

import com.google.testing.compile.Compilation
import com.google.testing.compile.CompilationSubject.assertThat as assertCompilation
import com.google.testing.compile.Compiler.javac
import com.google.testing.compile.JavaFileObjects
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class MissingRequiredFieldsTest extends AnyFunSuite with Matchers {

  test("testMissingRequiredFields") {
    val compilation: Compilation = javac()
      .withProcessors(new ConfigProcessor())
      .compile(
        JavaFileObjects.forSourceString(
          "me.bristermitten.mittenlib.tests.RequiredFieldsConfigDTO",
          """
          |package me.bristermitten.mittenlib.tests;
          |
          |import me.bristermitten.mittenlib.config.Config;
          |import me.bristermitten.mittenlib.config.Source;
          |import me.bristermitten.mittenlib.config.names.NamingPattern;
          |import me.bristermitten.mittenlib.config.names.NamingPatterns;
          |import org.jspecify.annotations.Nullable;
          |
          |@NamingPattern(NamingPatterns.LOWER_KEBAB_CASE)
          |@Source("required.yml")
          |@Config(requireDynamicInitialization = false)
          |public interface RequiredFieldsConfigDTO {
          |    // Required primitive fields (no default values)
          |    int requiredInt();
          |    boolean requiredBoolean();
          |
          |    // Required object fields (no default values)
          |    String requiredString();
          |
          |    // Optional fields (with default values)
          |    default double optionalDouble() { return 3.14; }
          |    @Nullable default String optionalString() { return null; }
          |
          |    // Required nested config
          |    NestedConfigDTO nestedConfig();
          |
          |    @Config
          |    interface NestedConfigDTO {
          |        // Required field in nested config
          |        int requiredNestedInt();
          |
          |        // Optional field in nested config
          |        default String optionalNestedString() { return "default"; }
          |    }
          |}
          |""".stripMargin
        )
      )

    assertCompilation(compilation).succeeded()
    assertCompilation(compilation)
      .generatedSourceFile(
        "me.bristermitten.mittenlib.tests.RequiredFieldsConfig"
      )
      .isNotNull()

    assertCompilation(compilation)
      .generatedSourceFile(
        "me.bristermitten.mittenlib.tests.RequiredFieldsConfigDeserializer"
      )
      .contentsAsUtf8String()
      .contains("ConfigLoadingErrors.notFoundException(\"requiredInt\"")
  }
}
