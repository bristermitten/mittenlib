package me.bristermitten.mittenlib.annotations.compile.deserializer

import com.google.inject.Guice
import com.palantir.javapoet.ClassName
import com.palantir.javapoet.TypeName.*
import io.toolisticon.aptk.common.ToolingProvider
import io.toolisticon.aptk.tools.TypeMirrorWrapper
import io.toolisticon.aptk.tools.wrapper.TypeElementWrapper
import io.toolisticon.cute.Cute
import me.bristermitten.mittenlib.annotations.domain.ConfigStructure
import me.bristermitten.mittenlib.annotations.compile.{
  ConfigNameCache,
  ConfigProcessorModule,
  FieldNameGenerator,
  MethodNames
}
import me.bristermitten.mittenlib.annotations.parser.{
  ConfigParser,
  CustomDeserializers
}
import org.assertj.core.api.Assertions.{assertThat, assertThatThrownBy}
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

import javax.lang.model.element.{ElementKind, ExecutableElement, TypeElement}
import scala.jdk.CollectionConverters.*

class GenericTypeDeserializerGeneratorTest extends AnyFunSuite with Matchers {

  test("testUnexpectedGenericTypeThrowsException") {
    Cute
      .unitTest()
      .when()
      .passInElement()
      .fromSourceString[TypeElement](
        "me.bristermitten.mittenlib.tests.UnexpectedGenericConfig",
        """
          |package me.bristermitten.mittenlib.tests;
          |import me.bristermitten.mittenlib.config.Config;
          |import io.toolisticon.cute.PassIn;
          |import java.util.concurrent.CompletableFuture;
          |
          |@Config(requireSerialization = false)
          |@PassIn
          |public interface UnexpectedGenericConfig {
          |    CompletableFuture<String> futureField();
          |}
          |""".stripMargin
      )
      .intoUnitTest((processingEnvironment, element) => {
        ToolingProvider.setTooling(processingEnvironment)
        val injector =
          Guice.createInjector(new ConfigProcessorModule(processingEnvironment))
        val generator =
          injector.getInstance(classOf[GenericTypeDeserializerGenerator])
        val parser = injector.getInstance(classOf[ConfigParser])
        val cache = injector.getInstance(classOf[ConfigNameCache])
        val domainAst = parser.getParsedStructure(element)
        val ast: ConfigStructure = cache.lookupDomain(domainAst.name).get

        val field = element.getEnclosedElements
          .stream()
          .filter(e => e.getSimpleName.toString == "futureField")
          .findFirst()
          .orElseThrow()
          .asInstanceOf[ExecutableElement]

        val wrapper = TypeMirrorWrapper.wrap(field.getReturnType)
        val property = ast.properties.head
        val typeElementWrapper = TypeElementWrapper.wrap(
          processingEnvironment.getTypeUtils
            .asElement(
              processingEnvironment.getTypeUtils.erasure(field.getReturnType)
            )
            .asInstanceOf[TypeElement]
        )

        assertThatThrownBy(() =>
          generator.generateDeserializeMethod(
            property,
            ClassName.get(element),
            field.getReturnType,
            wrapper,
            typeElementWrapper,
            get(field.getReturnType),
            null,
            injector.getInstance(classOf[FieldNameGenerator]),
            injector.getInstance(classOf[MethodNames])
          )
        )
          .hasMessageContaining(
            "Unexpected generic type: java.util.concurrent.CompletableFuture"
          )
      })
      .thenExpectThat()
      .compilationFails()
      .executeTest()
  }

  test("testNestedGenericCollectionsCoverage") {
    Cute
      .unitTest()
      .when()
      .passInElement()
      .fromSourceString[TypeElement](
        "me.bristermitten.mittenlib.tests.NestedGenericConfig",
        """
          |package me.bristermitten.mittenlib.tests;
          |import me.bristermitten.mittenlib.config.Config;
          |import io.toolisticon.cute.PassIn;
          |import java.util.List;
          |import java.util.Map;
          |import java.util.Set;
          |import me.bristermitten.mittenlib.config.extension.CustomDeserializerFor;
          |import me.bristermitten.mittenlib.config.DeserializationContext;
          |import me.bristermitten.mittenlib.util.Result;
          |
          |@Config(requireSerialization = false)
          |@PassIn
          |public interface NestedGenericConfig {
          |    List<List<String>> listOfList();
          |    Set<Set<Integer>> setOfSet();
          |    Map<String, Map<String, Boolean>> mapOfMap();
          |    List<CustomType> listOfCustom();
          |}
          |
          |class CustomType {}
          |
          |@CustomDeserializerFor(CustomType.class)
          |class CustomTypeDeserializer {
          |    public static Result<CustomType> deserialize(DeserializationContext context) {
          |        return Result.ok(new CustomType());
          |    }
          |}
          |""".stripMargin
      )
      .intoUnitTest((processingEnvironment, element) => {
        ToolingProvider.setTooling(processingEnvironment)
        val injector =
          Guice.createInjector(new ConfigProcessorModule(processingEnvironment))
        val generator =
          injector.getInstance(classOf[GenericTypeDeserializerGenerator])
        val parser = injector.getInstance(classOf[ConfigParser])
        val cache = injector.getInstance(classOf[ConfigNameCache])

        val customDeserializers =
          injector.getInstance(classOf[CustomDeserializers])
        val customDeserializerElement = processingEnvironment.getElementUtils
          .getTypeElement(
            "me.bristermitten.mittenlib.tests.CustomTypeDeserializer"
          )
        customDeserializers.registerCustomDeserializer(
          customDeserializerElement
        )

        val domainAst = parser.getParsedStructure(element)
        val ast: ConfigStructure = cache.lookupDomain(domainAst.name).get

        var i = 0
        element.getEnclosedElements
          .stream()
          .filter(e => e.getKind == ElementKind.METHOD)
          .map(e => e.asInstanceOf[ExecutableElement])
          .forEach(method => {
            val wrapper = TypeMirrorWrapper.wrap(method.getReturnType)
            val property = ast.properties(i)
            i += 1
            val typeElementWrapper = TypeElementWrapper.wrap(
              processingEnvironment.getTypeUtils
                .asElement(
                  processingEnvironment.getTypeUtils
                    .erasure(method.getReturnType)
                )
                .asInstanceOf[TypeElement]
            )

            val result = generator.generateDeserializeMethod(
              property,
              ClassName.get(element),
              method.getReturnType,
              wrapper,
              typeElementWrapper,
              get(method.getReturnType),
              null,
              injector.getInstance(classOf[FieldNameGenerator]),
              injector.getInstance(classOf[MethodNames])
            )
            assertThat(result).isNotNull
            assertThat(result.toString).isNotBlank()
          })
        assertThat(i).isEqualTo(4)
      })
      .thenExpectThat()
      .compilationSucceeds()
      .executeTest()
  }
}
