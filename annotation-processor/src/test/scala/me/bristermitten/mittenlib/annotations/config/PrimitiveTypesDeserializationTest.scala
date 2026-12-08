package me.bristermitten.mittenlib.annotations.config

import com.google.testing.compile.Compilation
import com.google.testing.compile.CompilationSubject.assertThat as assertCompilation
import com.google.testing.compile.Compiler.javac
import com.google.testing.compile.JavaFileObjects
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class PrimitiveTypesDeserializationTest extends AnyFunSuite with Matchers {

  test("testPrimitiveTypesDeserialization") {
    val compilation: Compilation = javac()
      .withProcessors(new ConfigProcessor())
      .compile(
        JavaFileObjects.forSourceString(
          "me.bristermitten.mittenlib.tests.PrimitiveTypesConfigDTO",
          """
            |package me.bristermitten.mittenlib.tests;
            |
            |import me.bristermitten.mittenlib.config.Config;
            |import me.bristermitten.mittenlib.config.Source;
            |import me.bristermitten.mittenlib.config.names.NamingPattern;
            |import me.bristermitten.mittenlib.config.names.NamingPatterns;
            |
            |@NamingPattern(NamingPatterns.LOWER_KEBAB_CASE)
            |@Source("primitives.yml")
            |@Config
            |public interface PrimitiveTypesConfigDTO {
            |    // Primitive types
            |    default int intValue() { return 42; }
            |    default long longValue() { return 1234567890L; }
            |    default double doubleValue() { return 3.14159; }
            |    default float floatValue() { return 2.71828f; }
            |    default boolean booleanValue() { return true; }
            |    default char charValue() { return 'A'; }
            |    default byte byteValue() { return 127; }
            |    default short shortValue() { return 32767; }
            |
            |    // Boxed primitive types
            |    default Integer boxedIntValue() { return 42; }
            |    default Long boxedLongValue() { return 1234567890L; }
            |    default Double boxedDoubleValue() { return 3.14159; }
            |    default Float boxedFloatValue() { return 2.71828f; }
            |    default Boolean boxedBooleanValue() { return true; }
            |    default Character boxedCharValue() { return 'A'; }
            |    default Byte boxedByteValue() { return 127; }
            |    default Short boxedShortValue() { return 32767; }
            |
            |    // String (not a primitive but commonly used)
            |    default String stringValue() { return "Hello, World!"; }
            |}
            |""".stripMargin
        )
      )

    assertCompilation(compilation).succeeded()

    // Verify that the generated class exists
    assertCompilation(compilation)
      .generatedSourceFile(
        "me.bristermitten.mittenlib.tests.PrimitiveTypesConfig"
      )
      .isNotNull()
  }
}
