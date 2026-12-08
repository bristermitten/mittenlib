package me.bristermitten.mittenlib.annotations.parser

import com.google.testing.compile.Compilation
import com.google.testing.compile.CompilationSubject.assertThat as assertCompilation
import com.google.testing.compile.Compiler.javac
import com.google.testing.compile.JavaFileObjects
import me.bristermitten.mittenlib.annotations.config.ConfigProcessor
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class VerifierTest extends AnyFunSuite with Matchers {

  test("testUnionAlternativeNotExtendingUnion") {
    val compilation: Compilation = javac()
      .withProcessors(new ConfigProcessor())
      .compile(
        JavaFileObjects.forSourceString(
          "me.bristermitten.mittenlib.tests.UnionConfigDTO",
          """
            |package me.bristermitten.mittenlib.tests;
            |import me.bristermitten.mittenlib.config.*;
            |
            |@Config
            |@ConfigUnion
            |public class UnionConfigDTO {
            |    public int sharedProperty;
            |
            |    @Config
            |    public static class AlternativeOneDTO {
            |        // Missing 'extends UnionConfigDTO'
            |        public String altProperty;
            |    }
            |}
            |""".stripMargin
        )
      )

    assertCompilation(compilation).failed()
    assertCompilation(compilation).hadErrorContaining(
      "UnionConfigDTO MUST extend the union type"
    )
  }

  test("testEnumParsingSchemeNotEnumWarning") {
    val compilation: Compilation = javac()
      .withProcessors(new ConfigProcessor())
      .compile(
        JavaFileObjects.forSourceString(
          "me.bristermitten.mittenlib.tests.EnumWarnConfigDTO",
          """
            |package me.bristermitten.mittenlib.tests;
            |import me.bristermitten.mittenlib.config.*;
            |import me.bristermitten.mittenlib.config.names.*;
            |
            |@Config
            |public class EnumWarnConfigDTO {
            |    @EnumParsingScheme(EnumParsingSchemes.EXACT_MATCH)
            |    public String notAnEnumField;
            |}
            |""".stripMargin
        )
      )

    assertCompilation(compilation).succeeded()
    assertCompilation(compilation)
      .hadWarningContaining(
        "This property's type is not an enum, so the @EnumParsingScheme annotation will have no effect"
      )
  }

  test("testClassDtoMissingNoArgConstructor") {
    val compilation: Compilation = javac()
      .withProcessors(new ConfigProcessor())
      .compile(
        JavaFileObjects.forSourceString(
          "me.bristermitten.mittenlib.tests.NoArgMissingConfigDTO",
          """
            |package me.bristermitten.mittenlib.tests;
            |import me.bristermitten.mittenlib.config.*;
            |
            |@Config(requireDynamicInitialization = false)
            |public class NoArgMissingConfigDTO {
            |    public int level = 5;
            |
            |    private NoArgMissingConfigDTO(int level) {
            |        this.level = level;
            |    }
            |}
            |""".stripMargin
        )
      )

    assertCompilation(compilation).failed()
    assertCompilation(compilation)
      .hadErrorContaining(
        "has fields with default values, but is missing an accessible (non-private) zero-arguments constructor"
      )
  }

  test("testConstraintTypeMismatch") {
    val compilation: Compilation = javac()
      .withProcessors(new ConfigProcessor())
      .compile(
        JavaFileObjects.forSourceString(
          "me.bristermitten.mittenlib.tests.ConstraintMismatchConfigDTO",
          """
            |package me.bristermitten.mittenlib.tests;
            |import me.bristermitten.mittenlib.config.*;
            |import me.bristermitten.mittenlib.config.validation.*;
            |
            |@Config
            |public class ConstraintMismatchConfigDTO {
            |    @NotBlank public int invalidNotBlankOnInt;
            |
            |    @Positive public String invalidPositiveOnString;
            |}
            |""".stripMargin
        )
      )

    assertCompilation(compilation).failed()
    assertCompilation(compilation)
      .hadErrorContaining(
        "Constraint annotation @NotBlank cannot be applied to type int. Expected a String or CharSequence"
      )
    assertCompilation(compilation)
      .hadErrorContaining(
        "Constraint annotation @Positive cannot be applied to type java.lang.String. Expected a numeric type"
      )
  }

  test("testSerializationNotSupported") {
    val compilation: Compilation = javac()
      .withProcessors(new ConfigProcessor())
      .compile(
        JavaFileObjects.forSourceString(
          "me.bristermitten.mittenlib.tests.UnserializableConfigDTO",
          """
            |package me.bristermitten.mittenlib.tests;
            |import me.bristermitten.mittenlib.config.*;
            |
            |@Config(requireSerialization = true)
            |public class UnserializableConfigDTO {
            |    public java.lang.Thread unsupportedField;
            |}
            |""".stripMargin
        )
      )

    assertCompilation(compilation).failed()
    assertCompilation(compilation)
      .hadErrorContaining(
        "Serialization is required for this config, but it contains properties that cannot be serialized"
      )
  }

  test("testSerializationNotSupportedWarning") {
    val compilation: Compilation = javac()
      .withProcessors(new ConfigProcessor())
      .compile(
        JavaFileObjects.forSourceString(
          "me.bristermitten.mittenlib.tests.UnserializableWarnConfigDTO",
          """
            |package me.bristermitten.mittenlib.tests;
            |import me.bristermitten.mittenlib.config.*;
            |
            |@Config(requireSerialization = false)
            |public class UnserializableWarnConfigDTO {
            |    public java.lang.Thread unsupportedField;
            |}
            |""".stripMargin
        )
      )

    assertCompilation(compilation).succeeded()
    assertCompilation(compilation).hadWarningContaining(
      "This config contains properties that cannot be serialized"
    )
  }

  test("testNotDynamicallyInitializableError") {
    val compilation: Compilation = javac()
      .withProcessors(new ConfigProcessor())
      .compile(
        JavaFileObjects.forSourceString(
          "me.bristermitten.mittenlib.tests.NotDynInitConfigDTO",
          """
            |package me.bristermitten.mittenlib.tests;
            |import me.bristermitten.mittenlib.config.*;
            |
            |@Source("config.yml")
            |@Config(requireDynamicInitialization = true)
            |public class NotDynInitConfigDTO {
            |    public String requiredFieldNoDefault;
            |}
            |""".stripMargin
        )
      )

    assertCompilation(compilation).failed()
    assertCompilation(compilation)
      .hadErrorContaining(
        "has a @Source but is not dynamically initializable because the following required properties lack default values"
      )
  }

  test("testNotDynamicallyInitializableWarning") {
    val compilation: Compilation = javac()
      .withProcessors(new ConfigProcessor())
      .compile(
        JavaFileObjects.forSourceString(
          "me.bristermitten.mittenlib.tests.NotDynInitWarnConfigDTO",
          """
            |package me.bristermitten.mittenlib.tests;
            |import me.bristermitten.mittenlib.config.*;
            |
            |@Source("config.yml")
            |@Config(requireDynamicInitialization = false)
            |public class NotDynInitWarnConfigDTO {
            |    public String requiredFieldNoDefault;
            |}
            |""".stripMargin
        )
      )

    assertCompilation(compilation).succeeded()
    assertCompilation(compilation)
      .hadWarningContaining(
        "has a @Source but is not dynamically initializable because the following required properties lack default values"
      )
  }

  test("testUnionAlternativeExtendingOtherClassNotUnion") {
    val compilation: Compilation = javac()
      .withProcessors(new ConfigProcessor())
      .compile(
        JavaFileObjects.forSourceString(
          "me.bristermitten.mittenlib.tests.UnionConfigDTO",
          """
            |package me.bristermitten.mittenlib.tests;
            |import me.bristermitten.mittenlib.config.*;
            |
            |@Config
            |@ConfigUnion
            |public class UnionConfigDTO {
            |    public int sharedProperty;
            |
            |    public static class SomeOtherClass {}
            |
            |    @Config
            |    public static class AlternativeOneDTO extends SomeOtherClass {
            |        public String altProperty;
            |    }
            |}
            |""".stripMargin
        )
      )

    assertCompilation(compilation).failed()
    assertCompilation(compilation).hadErrorContaining(
      "UnionConfigDTO MUST extend the union type"
    )
  }

  test("testTransientMethodNotDefaultError") {
    val compilation: Compilation = javac()
      .withProcessors(new ConfigProcessor())
      .compile(
        JavaFileObjects.forSourceString(
          "me.bristermitten.mittenlib.tests.TransientAbstractConfigDTO",
          """
            |package me.bristermitten.mittenlib.tests;
            |import me.bristermitten.mittenlib.config.*;
            |
            |@Config
            |public interface TransientAbstractConfigDTO {
            |    @ConfigTransient
            |    String invalidAbstractTransient();
            |
            |    int validProp();
            |}
            |""".stripMargin
        )
      )

    assertCompilation(compilation).failed()
    assertCompilation(compilation)
      .hadErrorContaining(
        "Method 'invalidAbstractTransient' in @Config interface 'TransientAbstractConfigDTO' is annotated with @ConfigTransient but is not a default method"
      )
  }

  private def compileUnion(
      body: String,
      root: String = "String type();"
  ): Compilation =
    javac()
      .withProcessors(new ConfigProcessor())
      .compile(
        JavaFileObjects.forSourceString(
          "me.bristermitten.mittenlib.tests.U",
          s"""
             |package me.bristermitten.mittenlib.tests;
             |import me.bristermitten.mittenlib.config.*;
             |import me.bristermitten.mittenlib.config.names.*;
             |import me.bristermitten.mittenlib.config.validation.*;
             |
             |@Config
             |@ConfigUnion
             |public interface U {
             |  $root
             |  $body
             |}
             |""".stripMargin
        )
      )

  private def variant(name: String, members: String): String =
    s"@Config interface $name extends U { $members }"

  private def tag(value: String, method: String = "String type();"): String =
    s"""@Override @ConstVal("$value") $method"""

  private val tagErrors = List(
    (
      "a newtype alternative",
      variant(
        "A",
        tag("a")
      ) + " @Newtype record N(String s) implements U { public String type() { return s; } }",
      "String type();",
      "cannot have @Newtype alternatives"
    ),
    (
      "an alternative without a tag",
      variant("A", tag("a")) + variant("B", "int x();"),
      "String type();",
      "must declare @ConstVal"
    ),
    (
      "a duplicate value",
      variant("A", tag("a")) + variant("B", tag("a")),
      "String type();",
      "share the @ConstVal value \"a\""
    ),
    (
      "two tags",
      variant("A", tag("a")) + variant("B", tag("b", "String kind();")),
      "String type(); String kind();",
      "only have one @ConstVal tag"
    ),
    (
      "a union alternative",
      variant("A", tag("a")) + "@Config @ConfigUnion interface B extends U {}",
      "String type();",
      "cannot itself be a union"
    ),
    (
      "@ConfigName on a tag",
      variant("A", "@ConfigName(\"t\") " + tag("a")),
      "String type();",
      "@ConfigName cannot be used with @ConstVal"
    ),
    (
      "@ConstVal on a new method",
      variant("A", "@ConstVal(\"a\") String other();"),
      "String type();",
      "must override a String method of a @ConfigUnion"
    ),
    (
      "@ConstVal on an int method",
      variant("A", tag("1", "int type();")),
      "int type();",
      "must override a String method of a @ConfigUnion"
    )
  )

  for ((name, body, root, message) <- tagErrors)
    test(s"tagged union rejects $name") {
      val compilation = compileUnion(body, root)
      assertCompilation(compilation).failed()
      assertCompilation(compilation).hadErrorContaining(message)
    }

  private def shadowWarnings(body: String, root: String = ""): Boolean = {
    val compilation = compileUnion(body, root)
    assertCompilation(compilation).succeeded()
    compilation.diagnostics().toString.contains("can never match")
  }

  test("an alternative hidden by an earlier one is warned about") {
    shadowWarnings(
      variant("A", "String blah();") + variant(
        "B",
        "String blah(); int other();"
      ),
      ""
    ) shouldBe true
  }

  test("reachable alternatives are not warned about") {
    val wide = variant("B", "String blah(); int other();")
    shadowWarnings(wide + variant("A", "String blah();")) shouldBe false
    shadowWarnings(
      variant("A", "@NotBlank String blah();") + wide
    ) shouldBe false
    shadowWarnings(variant("A", "int blah();") + wide) shouldBe false
    shadowWarnings(
      variant("A", tag("a")) + variant("B", tag("b") + " int other();"),
      "String type();"
    ) shouldBe false
  }

  private def rejects(compilation: Compilation, message: String): Unit = {
    assertCompilation(compilation).failed()
    assertCompilation(compilation).hadErrorContaining(message)
  }

  test("@ConstVal is never silently ignored") {
    rejects(
      compileUnion(
        variant("A", tag("a")) + "interface B extends U { " + tag("b") + " }"
      ),
      "needs @Config"
    )
    rejects(
      compileUnion(
        "@Config interface A extends U { " + tag(
          "a"
        ) + " @ConstVal(\"x\") default String f(int i) { return \"\"; } }"
      ),
      "must override a String method of a @ConfigUnion"
    )
    rejects(
      javac()
        .withProcessors(new ConfigProcessor())
        .compile(
          JavaFileObjects.forSourceString(
            "me.bristermitten.mittenlib.tests.C",
            """package me.bristermitten.mittenlib.tests;
              |import me.bristermitten.mittenlib.config.*;
              |@Config
              |public class C {
              |  public String type = "";
              |  @ConstVal("a") public String type() { return type; }
              |}""".stripMargin
          )
        ),
      "must override a String method of a @ConfigUnion"
    )
  }

  test("a tag cannot have a default body") {
    val body = "{ return \"z\"; }"
    rejects(
      compileUnion(variant("A", tag("a")), s"default String type() $body"),
      "tag cannot be a default method"
    )
    rejects(
      compileUnion(variant("A", tag("a", s"default String type() $body"))),
      "tag cannot be a default method"
    )
  }

  private def newtype(name: String, tpe: String): String =
    s"@Newtype record $name($tpe v) implements U {}"

  test("alternatives written the same way are warned about") {
    for (
      body <- List(
        newtype("A", "String") + newtype("B", "String"),
        newtype("A", "int") + newtype("B", "long"),
        variant("B", "String x();") + newtype(
          "A",
          "java.util.Map<String, String>"
        ),
        newtype("A", "String") +
          "@Config @ConfigUnion interface N extends U { @Newtype record B(String v) implements N {} }",
        newtype("A", "java.util.Map<String, String>") + variant(
          "B",
          "String x();"
        )
      )
    ) diagnosticsFor(body) should include("after saving")

    diagnosticsFor(
      newtype("A", "String") + newtype("B", "int") + variant("C", "String x();")
    ) should not include "after saving"
  }

  private def diagnosticsFor(body: String): String = {
    val compilation = compileUnion(body, "")
    assertCompilation(compilation).succeeded()
    compilation.diagnostics().toString
  }

  test("a variant missing @Config is warned about") {
    diagnosticsFor(
      variant("A", "String x();") + "interface B extends U { String y(); }"
    ) should include("B is not a union alternative")
  }
}
