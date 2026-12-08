package me.bristermitten.mittenlib.annotations.integration

import com.google.inject.{AbstractModule, Guice, Key, TypeLiteral}
import com.google.inject.util.Types
import java.util.Optional
import me.bristermitten.mittenlib.MittenLibConsumer
import me.bristermitten.mittenlib.config.{
  Configuration,
  DeserializationFunction,
  SerializationContext,
  SerializationFunction
}
import me.bristermitten.mittenlib.config.provider.construct.ConfigProviderFactory
import me.bristermitten.mittenlib.config.reader.ObjectMapper
import me.bristermitten.mittenlib.files.FileTypeModule
import me.bristermitten.mittenlib.files.yaml.YamlFileType
import me.bristermitten.mittenlib.watcher.FileWatcherModule
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers
import com.google.gson.GsonBuilder
import java.util.{List => JList}
import me.bristermitten.mittenlib.config.tree.DataTreeTransforms

class OptionalIntegrationTest extends AnyFunSuite with Matchers {

  private val injector = Guice.createInjector(
    new ConfigLoaderModule().asModuleWithInfrastructure(),
    new FileWatcherModule(),
    new FileTypeModule(),
    new AbstractModule() {
      override def configure(): Unit =
        bind(classOf[MittenLibConsumer])
          .toInstance(new MittenLibConsumer("OptionalTests"))
    }
  )

  private def instanceOf[T](function: Class[?]): T =
    injector
      .getInstance(
        Key.get(
          TypeLiteral.get(
            Types.newParameterizedType(function, classOf[OptionalConfig])
          )
        )
      )
      .asInstanceOf[T]

  private val serializer: SerializationFunction[OptionalConfig] =
    instanceOf(classOf[SerializationFunction[?]])

  private def load(yaml: String): OptionalConfig =
    injector
      .getInstance(classOf[ConfigProviderFactory])
      .createStringReaderProvider(
        injector.getInstance(classOf[YamlFileType]),
        yaml,
        new Configuration(
          null,
          classOf[OptionalConfig],
          classOf[OptionalConfigImpl]
        ),
        instanceOf[DeserializationFunction[OptionalConfig]](
          classOf[DeserializationFunction[?]]
        ),
        serializer
      )
      .getOrThrow()
      .get()

  private def roundTrip(config: OptionalConfig): OptionalConfig = {
    val mapper = injector.getInstance(classOf[ObjectMapper])
    val tree = serializer.apply(config, new SerializationContext(mapper))
    // JSON is valid YAML, so this reads back exactly what was serialized
    load(
      new GsonBuilder()
        .serializeNulls()
        .create()
        .toJson(
          DataTreeTransforms.toPOJO(tree)
        )
    )
  }

  test("present optionals survive a round trip") {
    val loaded = load("""
        |name: bob
        |count: 3
        |tags: [a, b]
        |aliases: [x, null]
        |greeting: hi
        |""".stripMargin)

    loaded.name() shouldBe Optional.of("bob")
    loaded.count() shouldBe Optional.of(3)
    loaded.tags() shouldBe Optional.of(JList.of("a", "b"))
    loaded.aliases() shouldBe JList.of(
      Optional.of("x"),
      Optional.empty()
    )
    loaded.greeting() shouldBe Optional.of("hi")
    roundTrip(loaded) shouldBe loaded
  }

  test("missing optionals are empty, or take their default") {
    val loaded = load("aliases: []")

    loaded.name() shouldBe Optional.empty()
    loaded.count() shouldBe Optional.empty()
    loaded.tags() shouldBe Optional.empty()
    loaded.greeting() shouldBe Optional.of("hello")
    roundTrip(loaded) shouldBe loaded
  }

  test("explicit nulls are empty") {
    val loaded = load("""
        |name: null
        |count: null
        |tags: null
        |aliases: []
        |greeting: null
        |""".stripMargin)

    loaded.name() shouldBe Optional.empty()
    loaded.count() shouldBe Optional.empty()
    loaded.tags() shouldBe Optional.empty()
    loaded.greeting() shouldBe Optional.empty()
  }

  test("class configs treat missing optionals the same way") {
    def classKey[T](function: Class[?]): T =
      injector
        .getInstance(
          Key.get(
            TypeLiteral.get(
              Types
                .newParameterizedType(
                  function,
                  classOf[OptionalClassConfigImpl]
                )
            )
          )
        )
        .asInstanceOf[T]

    val loaded = injector
      .getInstance(classOf[ConfigProviderFactory])
      .createStringReaderProvider(
        injector.getInstance(classOf[YamlFileType]),
        "id: a",
        new Configuration(
          null,
          classOf[OptionalClassConfigImpl],
          classOf[OptionalClassConfigImpl]
        ),
        classKey[DeserializationFunction[OptionalClassConfigImpl]](
          classOf[DeserializationFunction[?]]
        ),
        classKey[SerializationFunction[OptionalClassConfigImpl]](
          classOf[SerializationFunction[?]]
        )
      )
      .getOrThrow()
      .get()

    loaded.name() shouldBe Optional.empty()
    loaded.greeting() shouldBe Optional.of("hello")
  }
}
