package me.bristermitten.mittenlib.annotations.compile

import com.google.testing.compile.Compilation
import com.google.testing.compile.CompilationSubject.assertThat as assertCompilation
import com.google.testing.compile.Compiler.javac
import com.google.testing.compile.JavaFileObjects
import me.bristermitten.mittenlib.annotations.config.ConfigProcessor
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class ValidatorGeneratorTest extends AnyFunSuite with Matchers {

  test("testCompilationWithAllValidators") {
    val compilation: Compilation = javac()
      .withProcessors(new ConfigProcessor())
      .compile(
        JavaFileObjects.forSourceString(
          "me.bristermitten.mittenlib.tests.MyCustomValidator",
          """
            |package me.bristermitten.mittenlib.tests;
            |
            |import java.util.Optional;
            |import me.bristermitten.mittenlib.config.validation.Validator;
            |
            |public class MyCustomValidator implements Validator<String> {
            |    @Override
            |    public Optional<String> validate(String value) {
            |        if ("invalid".equals(value)) {
            |            return Optional.of("Value cannot be 'invalid'");
            |        }
            |        return Optional.empty();
            |    }
            |}
            |""".stripMargin
        ),
        JavaFileObjects.forSourceString(
          "me.bristermitten.mittenlib.tests.ValidatorTestConfigDTO",
          """
            |package me.bristermitten.mittenlib.tests;
            |
            |import me.bristermitten.mittenlib.config.Config;
            |import me.bristermitten.mittenlib.config.validation.*;
            |import org.jspecify.annotations.Nullable;
            |import java.util.List;
            |import java.util.Map;
            |import java.util.Set;
            |
            |@Config
            |public interface ValidatorTestConfigDTO {
            |    @Positive int positiveInt();
            |    @Negative double negativeDouble();
            |    @Min(10) int minInt();
            |    @Max(100) long maxLong();
            |    @Range(min = 1.0, max = 5.0) double rangeDouble();
            |    @NotBlank String notBlankString();
            |    @ValidateWith(MyCustomValidator.class) String customValidated();
            |
            |    // Collection validations
            |    List<@NotBlank String> names();
            |    Set<@Positive Integer> values();
            |    Map<@NotBlank String, @Min(0) Integer> scores();
            |
            |    // Nullable elements inside collection
            |    List<@Nullable @NotBlank String> nullableNames();
            |
            |    // Custom validator on collection/map key & value
            |    List<@ValidateWith(MyCustomValidator.class) String> customList();
            |    Map<@ValidateWith(MyCustomValidator.class) String, @ValidateWith(MyCustomValidator.class) String> customMap();
            |}
            |""".stripMargin
        )
      )

    assertCompilation(compilation).succeeded()
    assertCompilation(compilation)
      .generatedSourceFile(
        "me.bristermitten.mittenlib.tests.ValidatorTestConfigValidator"
      )
  }
}
