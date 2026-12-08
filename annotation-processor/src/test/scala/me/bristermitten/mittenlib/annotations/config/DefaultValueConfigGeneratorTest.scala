package me.bristermitten.mittenlib.annotations.config

import com.google.testing.compile.Compilation
import com.google.testing.compile.CompilationSubject.assertThat as assertCompilation
import com.google.testing.compile.Compiler.javac
import com.google.testing.compile.JavaFileObjects
import io.toolisticon.cute.Cute
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class DefaultValueConfigGeneratorTest extends AnyFunSuite with Matchers {

  test("generateFullConfigClassName") {
    val compilation: Compilation = javac()
      .withProcessors(new ConfigProcessor())
      .compile(
        JavaFileObjects.forSourceString(
          "me.bristermitten.mittenlib.tests.DefaultValueConfigDTO",
          """
          |package me.bristermitten.mittenlib.tests;
          |
          |import me.bristermitten.mittenlib.config.Config;
          |
          |@Config
          |public interface DefaultValueConfigDTO {
          |    default int x() { return 3; }
          |    int y();
          |    default Integer z() { return null; }
          |}
          |""".stripMargin
        )
      )

    assertCompilation(compilation).succeeded()
    assertCompilation(compilation)
      .generatedSourceFile(
        "me.bristermitten.mittenlib.tests.DefaultValueConfig"
      )
      .isNotNull()
  }

  test("testWithInterface") {
    Cute
      .blackBoxTest()
      .`given`()
      .processor(classOf[ConfigProcessor])
      .andSourceFile(
        "DefaultValueConfig",
        """
          |package me.bristermitten.mittenlib.tests;
          |
          |import me.bristermitten.mittenlib.config.Config;
          |
          |@Config
          |public interface DefaultValueConfig {
          |    default int x() {
          |        return 3;
          |    }
          |    int y();
          |    default Integer z() {
          |        return null;
          |    }
          |}
          |""".stripMargin
      )
      .whenCompiled()
      .thenExpectThat()
      .compilationSucceeds()
      .andThat()
      .generatedClass("me.bristermitten.mittenlib.tests.DefaultValueConfigImpl")
      .exists()
      .executeTest()
  }

  test("testWithInterfaceAllDefault") {
    Cute
      .blackBoxTest()
      .`given`()
      .processor(classOf[ConfigProcessor])
      .andSourceFile(
        "DefaultValueConfigAllDefault",
        """
          |package me.bristermitten.mittenlib.tests;
          |
          |import me.bristermitten.mittenlib.config.Config;
          |
          |@Config
          |public interface DefaultValueConfigAllDefault {
          |    default int x() {
          |        return 3;
          |    }
          |    default Integer z() {
          |        return null;
          |    }
          |}
          |""".stripMargin
      )
      .whenCompiled()
      .thenExpectThat()
      .compilationSucceeds()
      .andThat()
      .generatedClass(
        "me.bristermitten.mittenlib.tests.DefaultValueConfigAllDefaultImpl"
      )
      .exists()
      .executeTest()
  }

  test("testConstraintTypeMismatchNumeric") {
    Cute
      .blackBoxTest()
      .`given`()
      .processor(classOf[ConfigProcessor])
      .andSourceFile(
        "InvalidNumericConstraintDTO",
        """
          |package me.bristermitten.mittenlib.tests;
          |
          |import me.bristermitten.mittenlib.config.Config;
          |import me.bristermitten.mittenlib.config.validation.Positive;
          |
          |@Config
          |public interface InvalidNumericConstraintDTO {
          |    @Positive String name();
          |}
          |""".stripMargin
      )
      .whenCompiled()
      .thenExpectThat()
      .compilationFails()
      .andThat()
      .compilerMessage()
      .ofKindError()
      .contains(
        "Constraint annotation @Positive cannot be applied to type java.lang.String. Expected a numeric type."
      )
      .executeTest()
  }

  test("testConstraintTypeMismatchString") {
    Cute
      .blackBoxTest()
      .`given`()
      .processor(classOf[ConfigProcessor])
      .andSourceFile(
        "InvalidStringConstraintDTO",
        """
          |package me.bristermitten.mittenlib.tests;
          |
          |import me.bristermitten.mittenlib.config.Config;
          |import me.bristermitten.mittenlib.config.validation.NotBlank;
          |
          |@Config
          |public interface InvalidStringConstraintDTO {
          |    @NotBlank int age();
          |}
          |""".stripMargin
      )
      .whenCompiled()
      .thenExpectThat()
      .compilationFails()
      .andThat()
      .compilerMessage()
      .ofKindError()
      .contains(
        "Constraint annotation @NotBlank cannot be applied to type int. Expected a String or CharSequence."
      )
      .executeTest()
  }

  test("testConstraintTypeMismatchValidateWith") {
    Cute
      .blackBoxTest()
      .`given`()
      .processor(classOf[ConfigProcessor])
      .andSourceFile(
        "InvalidValidateWithDTO",
        """
          |package me.bristermitten.mittenlib.tests;
          |
          |import me.bristermitten.mittenlib.config.Config;
          |import me.bristermitten.mittenlib.config.validation.ValidateWith;
          |
          |@Config
          |public interface InvalidValidateWithDTO {
          |    @ValidateWith(DummyValidator.class)
          |    int age();
          |}
          |""".stripMargin
      )
      .andSourceFile(
        "DummyValidator",
        """
          |package me.bristermitten.mittenlib.tests;
          |
          |import me.bristermitten.mittenlib.config.validation.Validator;
          |
          |import java.util.Optional;
          |
          |public class DummyValidator implements Validator<String> {
          |    @Override
          |    public Optional<String> validate(String value) {
          |        return Optional.empty();
          |    }
          |}
          |""".stripMargin
      )
      .whenCompiled()
      .thenExpectThat()
      .compilationFails()
      .andThat()
      .compilerMessage()
      .ofKindError()
      .contains(
        "Constraint annotation @ValidateWith(DummyValidator.class) cannot be applied to type int. Expected a Validator compatible with int."
      )
      .executeTest()
  }
}
