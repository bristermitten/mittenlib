package me.bristermitten.mittenlib.annotations.config

import com.google.testing.compile.Compilation
import com.google.testing.compile.CompilationSubject.assertThat as assertCompilation
import com.google.testing.compile.Compiler.javac
import com.google.testing.compile.JavaFileObjects
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class NullableFieldsDeserializationTest extends AnyFunSuite with Matchers {

  test("testNullableFieldsDeserialization") {
    val compilation: Compilation = javac()
      .withProcessors(new ConfigProcessor())
      .compile(
        JavaFileObjects.forSourceString(
          "me.bristermitten.mittenlib.tests.NullableFieldsConfigDTO",
          """
            |package me.bristermitten.mittenlib.tests;
            |
            |import me.bristermitten.mittenlib.config.Config;
            |import me.bristermitten.mittenlib.config.Source;
            |import me.bristermitten.mittenlib.config.names.NamingPattern;
            |import me.bristermitten.mittenlib.config.names.NamingPatterns;
            |import org.jspecify.annotations.Nullable;
            |
            |import java.util.List;
            |import java.util.Map;
            |
            |@NamingPattern(NamingPatterns.LOWER_KEBAB_CASE)
            |@Source("nullable.yml")
            |@Config
            |public interface NullableFieldsConfigDTO {
            |    // Required fields (not nullable)
            |    default int requiredInt() { return 42; }
            |    default String requiredString() { return "Required"; }
            |
            |    // Nullable primitive wrappers
            |    @Nullable default Integer nullableInt() { return null; }
            |    @Nullable default Double nullableDouble() { return null; }
            |    @Nullable default Boolean nullableBoolean() { return null; }
            |
            |    // Nullable objects
            |    @Nullable default String nullableString() { return null; }
            |    @Nullable default List<String> nullableList() { return null; }
            |    @Nullable default Map<String, Integer> nullableMap() { return null; }
            |
            |    // Nullable nested config
            |    @Nullable default NestedConfigDTO nullableNestedConfig() { return null; }
            |
            |    @Config
            |    interface NestedConfigDTO {
            |        default int value() { return 100; }
            |        @Nullable default String description() { return null; }
            |    }
            |}
            |""".stripMargin
        )
      )

    assertCompilation(compilation).succeeded()

    // Verify that the generated class exists
    assertCompilation(compilation)
      .generatedSourceFile(
        "me.bristermitten.mittenlib.tests.NullableFieldsConfig"
      )
      .isNotNull()

    // Verify that the generated nested class exists
    assertCompilation(compilation)
      .generatedSourceFile(
        "me.bristermitten.mittenlib.tests.NullableFieldsConfig"
      )
      .contentsAsUtf8String()
      .contains("static class NestedConfig")
  }
}
