package me.bristermitten.mittenlib.annotations.integration

import com.google.gson.GsonBuilder
import com.google.inject.{AbstractModule, Guice, Key, TypeLiteral}
import com.google.inject.util.Types
import me.bristermitten.mittenlib.MittenLibConsumer
import me.bristermitten.mittenlib.config.{
  Configuration,
  DeserializationFunction,
  SerializationContext,
  SerializationFunction
}
import me.bristermitten.mittenlib.config.provider.construct.ConfigProviderFactory
import me.bristermitten.mittenlib.config.reader.ObjectMapper
import me.bristermitten.mittenlib.config.tree.DataTreeTransforms
import me.bristermitten.mittenlib.files.FileTypeModule
import me.bristermitten.mittenlib.files.yaml.YamlFileType
import me.bristermitten.mittenlib.watcher.FileWatcherModule
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers
import scala.jdk.CollectionConverters.*

class UnionWithNewtypesIntegrationTest extends AnyFunSuite with Matchers {

  private val injector = Guice.createInjector(
    new ConfigLoaderModule().asModuleWithInfrastructure(),
    new FileWatcherModule(),
    new FileTypeModule(),
    new AbstractModule() {
      override def configure(): Unit =
        bind(classOf[MittenLibConsumer])
          .toInstance(new MittenLibConsumer("UnionTests"))
    }
  )

  private def function[F](function: Class[?], config: Class[?]): F =
    injector
      .getInstance(
        Key.get(
          TypeLiteral.get(Types.newParameterizedType(function, config))
        )
      )
      .asInstanceOf[F]

  private def load[T](yaml: String, tpe: Class[T], impl: Class[?]): T =
    injector
      .getInstance(classOf[ConfigProviderFactory])
      .createStringReaderProvider(
        injector.getInstance(classOf[YamlFileType]),
        yaml,
        new Configuration(null, tpe, impl.asInstanceOf[Class[T]]),
        function[DeserializationFunction[T]](
          classOf[DeserializationFunction[?]],
          tpe
        ),
        function[SerializationFunction[T]](
          classOf[SerializationFunction[?]],
          tpe
        )
      )
      .getOrThrow()
      .get()

  private def save[T](config: T, tpe: Class[T]): String = {
    val context =
      new SerializationContext(injector.getInstance(classOf[ObjectMapper]))
    val tree = function[SerializationFunction[T]](
      classOf[SerializationFunction[?]],
      tpe
    ).apply(config, context)
    // JSON is valid YAML, so it can be loaded straight back
    new GsonBuilder().create().toJson(DataTreeTransforms.toPOJO(tree))
  }

  private def loadSingle(yaml: String): UnionWithNewtypesConfig =
    load(
      yaml,
      classOf[UnionWithNewtypesConfig],
      classOf[UnionWithNewtypesConfigImpl]
    )

  test("a scalar loads as the newtype alternative and round trips") {
    val loaded = loadSingle("config: hello")

    loaded.config() shouldBe
      new UnionWithNewtypesConfig.TestConfig.StringTestConfig("hello")

    val saved = save(loaded, classOf[UnionWithNewtypesConfig])
    saved shouldBe """{"config":"hello"}"""
    loadSingle(saved) shouldBe loaded
  }

  test("a map loads as the config alternative and round trips") {
    val loaded = loadSingle("config: {blah: 1, other: x}")

    val other = loaded
      .config()
      .asInstanceOf[UnionWithNewtypesConfig.TestConfig.OtherConfig]
    other.blah() shouldBe 1
    other.other() shouldBe "x"
    loadSingle(save(loaded, classOf[UnionWithNewtypesConfig])) shouldBe loaded
  }

  test("a map matching no alternative is not swallowed by a newtype") {
    an[Exception] should be thrownBy loadSingle("config: {nope: 1}")
  }

  test("newtype alternatives work in lists, in declaration order") {
    def loadList(yaml: String): UnionListConfig =
      load(yaml, classOf[UnionListConfig], classOf[UnionListConfigImpl])

    val loaded = loadList("ids: [4, bob, {namespace: a}]")
    val ids = loaded.ids().asScala.toList

    ids.head.asInstanceOf[UnionListConfig.Id.NumberId].number() shouldBe 4
    ids(1) shouldBe new UnionListConfig.Id.NameId("bob")
    ids(2)
      .asInstanceOf[UnionListConfig.Id.CompositeId]
      .namespace() shouldBe "a"
    loadList(save(loaded, classOf[UnionListConfig])) shouldBe loaded
  }

  test("saving a union keeps the alternative's own properties") {
    def loadUnion(yaml: String): UnionConfig =
      load(yaml, classOf[UnionConfig], classOf[UnionConfigImpl])

    val loaded = loadUnion("{common: a, hello: b}")

    loadUnion(save(loaded, classOf[UnionConfig])) shouldBe loaded
  }
}
