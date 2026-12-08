package me.bristermitten.mittenlib.annotations.integration

import com.google.gson.GsonBuilder
import com.google.inject.{AbstractModule, Guice, Key}
import me.bristermitten.mittenlib.MittenLibConsumer
import me.bristermitten.mittenlib.config.{
  Configuration,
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

  private def serializer[T](
      configuration: Configuration[T]
  ): SerializationFunction[T] =
    injector.getInstance(configuration.getSerializerType)

  private def load[T](yaml: String, configuration: Configuration[T]): T =
    injector
      .getInstance(classOf[ConfigProviderFactory])
      .createStringReaderProvider(
        injector.getInstance(classOf[YamlFileType]),
        yaml,
        configuration
      )
      .getOrThrow()
      .get()

  private def save[T](config: T, configuration: Configuration[T]): String = {
    val context =
      new SerializationContext(injector.getInstance(classOf[ObjectMapper]))
    val tree = serializer(configuration).apply(config, context)
    // JSON is valid YAML, so it can be loaded straight back
    new GsonBuilder().create().toJson(DataTreeTransforms.toPOJO(tree))
  }

  private def loadSingle(yaml: String): UnionWithNewtypesConfig =
    load(
      yaml,
      UnionWithNewtypesConfigImpl.config(null)
    )

  test("a scalar loads as the newtype alternative and round trips") {
    val loaded = loadSingle("config: hello")

    loaded.config() shouldBe
      new UnionWithNewtypesConfig.TestConfig.StringTestConfig("hello")

    val saved = save(loaded, UnionWithNewtypesConfigImpl.config(null))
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
    loadSingle(
      save(loaded, UnionWithNewtypesConfigImpl.config(null))
    ) shouldBe loaded
  }

  test("a map matching no alternative is not swallowed by a newtype") {
    an[Exception] should be thrownBy loadSingle("config: {nope: 1}")
  }

  test("newtype alternatives work in lists, in declaration order") {
    def loadList(yaml: String): UnionListConfig =
      load(yaml, UnionListConfigImpl.config(null))

    val loaded = loadList("ids: [4, bob, {namespace: a}]")
    val ids = loaded.ids().asScala.toList

    ids.head.asInstanceOf[UnionListConfig.Id.NumberId].number() shouldBe 4
    ids(1) shouldBe new UnionListConfig.Id.NameId("bob")
    ids(2)
      .asInstanceOf[UnionListConfig.Id.CompositeId]
      .namespace() shouldBe "a"
    loadList(save(loaded, UnionListConfigImpl.config(null))) shouldBe loaded
  }

  test("saving a union keeps the alternative's own properties") {
    def loadUnion(yaml: String): UnionConfig =
      load(yaml, UnionConfigImpl.config(null))

    val loaded = loadUnion("{common: a, hello: b}")

    loadUnion(save(loaded, UnionConfigImpl.config(null))) shouldBe loaded
  }

  private def messages(t: Throwable): String =
    Iterator
      .iterate(t)(_.getCause)
      .takeWhile(_ != null)
      .map(_.toString)
      .mkString("\n")

  test("a map-shaped newtype declared first wins over a later config") {
    load(
      "value: {name: x}",
      OrderedUnionConfigImpl.config(null)
    )
      .value() shouldBe a[OrderedUnionConfig.Value.Raw]
  }

  test(
    "a nested union that accepts text is reachable through the outer union"
  ) {
    load(
      "reward: diamond",
      NestedRewardConfigImpl.config(null)
    )
      .reward() shouldBe new NestedRewardConfig.Reward.Complex.Simple("diamond")
  }

  test("a text-or-object union works with the object declared first") {
    def l(y: String) =
      load(y, ObjectFirstConfigImpl.config(null))
    val text = l("value: hello")
    text.value() shouldBe new ObjectFirstConfig.Value.Text("hello")
    val named = l("value: {name: x}")
    named.value() shouldBe a[ObjectFirstConfig.Value.Named]
    l(save(text, ObjectFirstConfigImpl.config(null))) shouldBe text
    l(save(named, ObjectFirstConfigImpl.config(null))) shouldBe named
  }

  test("a failed union load reports why each variant failed") {
    val e = the[Exception] thrownBy loadSingle("config: {blah: 1}")
    messages(e) should include("No union alternatives matched.")
    messages(e) should include("other")
  }

  private def loadTagged(yaml: String): TaggedConfig =
    load(yaml, TaggedConfigImpl.config(null))

  private def loadDatabase(yaml: String): TaggedConfig.Storage.Database =
    load(
      yaml,
      TaggedConfigImpl.StorageImpl.DatabaseImpl.config(null)
    )

  private def failure(body: => Any): String =
    messages(the[Exception] thrownBy body)

  test("a tagged variant whose keys are a superset round trips") {
    val loaded = loadTagged(
      "{storage: {storage-type: database, path: p, port: 1}, backups: [{storage-type: memory}]}"
    )
    loaded.storage() shouldBe a[TaggedConfig.Storage.Database]
    loaded.backups().get(0) shouldBe a[TaggedConfig.Storage.Memory]
    val saved = save(loaded, TaggedConfigImpl.config(null))
    saved should include(""""storage-type":"database"""")
    saved should not include "storage_type"
    loadTagged(saved) shouldBe loaded
  }

  test("a missing union tag is reported") {
    for (storage <- List("{path: p}", "hello"))
      failure(loadTagged(s"{storage: $storage, backups: []}")) should include(
        """Missing union tag "storage-type""""
      )
  }

  test("an unknown union tag lists the valid values") {
    for (value <- List("Database", "5")) {
      val message = failure(
        loadTagged(s"{storage: {storage-type: $value, path: p}, backups: []}")
      )
      message should include("Unknown union tag")
      message should include("file, database, memory")
    }
  }

  test("the tagged variant's own error is reported") {
    val message = failure(
      loadTagged("{storage: {storage-type: database, path: p}, backups: []}")
    )
    message should include("port")
    message should not include "No union alternatives"
  }

  test("loading a variant directly checks a present tag") {
    failure(
      loadDatabase("{storage-type: file, path: p, port: 1}")
    ) should include(
      "expected database"
    )
    loadDatabase("{path: p, port: 1}").storageType() shouldBe "database"
  }

  test("the tag survives with methods and default generation") {
    val database = loadDatabase("{path: p, port: 1}")
      .asInstanceOf[TaggedConfigImpl.StorageImpl.DatabaseImpl]
    database.withPort(2).storageType() shouldBe "database"

    val defaults =
      serializer(TaggedConfigImpl.StorageImpl.DatabaseImpl.config(null))
        .generateDefault(
          new SerializationContext(injector.getInstance(classOf[ObjectMapper]))
        )
    new GsonBuilder()
      .create()
      .toJson(DataTreeTransforms.toPOJO(defaults)) should include(
      """"storage-type":"database""""
    )
  }

  test("a text-or-tagged-objects union round trips") {
    def l(y: String) =
      load(y, TaggedRewardConfigImpl.config(null))
    for (
      yaml <- List(
        "reward: diamond",
        "reward: {type: item, material: x}",
        "reward: {type: command, run: hi}"
      )
    ) {
      val loaded = l(yaml)
      l(save(loaded, TaggedRewardConfigImpl.config(null))) shouldBe loaded
    }
    l("reward: {type: command, run: hi}")
      .reward() shouldBe a[TaggedRewardConfig.Reward.Complex.Command]
    failure(l("reward: {type: itm, material: x}")) should include(
      "Unknown union tag"
    )
  }

  test("numeric text reloads as text even after a number variant") {
    def l(y: String) =
      load(y, UnionListConfigImpl.config(null))
    val config = l("ids: []")
      .asInstanceOf[UnionListConfigImpl]
      .withIds(java.util.List.of(new UnionListConfig.Id.NameId("5")))
    l(save(config, UnionListConfigImpl.config(null))).ids().get(0) shouldBe
      new UnionListConfig.Id.NameId("5")
  }

  test("numbers and flags are not swallowed by an earlier text variant") {
    def l(y: String) =
      load(y, ScalarUnionConfigImpl.config(null))
        .value()
    l("value: 5") shouldBe new ScalarUnionConfig.Value.Other.Number(5)
    l("value: true") shouldBe new ScalarUnionConfig.Value.Other.Flag(true)
    l("value: '5'") shouldBe new ScalarUnionConfig.Value.Text("5")
    l("value: hello") shouldBe new ScalarUnionConfig.Value.Text("hello")
    // nothing matches exactly, so declaration order converts
    l("value: 1.5") shouldBe new ScalarUnionConfig.Value.Text("1.5")
  }

  test("an unquoted tag says it is not text") {
    failure(
      loadTagged("{storage: {storage-type: 5, path: p}, backups: []}")
    ) should include("quote")
  }

  test("a tagged variant can have defaults and optional properties") {
    def l(y: String) =
      load(y, TaggedDefaultsConfigImpl.config(null))
    val loaded = l("shape: {type: circle}")
    val circle =
      loaded.shape().asInstanceOf[TaggedDefaultsConfig.Shape.Circle]
    circle.radius() shouldBe 5
    circle.label().isPresent shouldBe false
    l(save(loaded, TaggedDefaultsConfigImpl.config(null))) shouldBe loaded
  }

  test("text given to a union of objects says why each was skipped") {
    val message = failure(
      load(
        "value: hi",
        OrderedUnionConfigImpl.config(null)
      )
    )
    message should include("Named needs a map")
  }

  private def saveYaml[T](
      config: T,
      configuration: Configuration[T]
  ): String = {
    val context =
      new SerializationContext(injector.getInstance(classOf[ObjectMapper]))
    injector
      .getInstance(classOf[YamlFileType])
      .writer()
      .write(
        serializer(configuration).apply(config, context)
      )
      .getOrThrow()
  }

  test("decimals, numeric text and an 'on' tag survive a real YAML file") {
    def l(y: String) =
      load(y, NumericUnionConfigImpl.config(null))
    for (number <- List("5", "5.0", "2.5")) {
      val loaded = l(s"{number: $number, toggle: {state: 'on'}}")
      l(saveYaml(loaded, NumericUnionConfigImpl.config(null))) shouldBe loaded
    }
    l("{number: 5.0, toggle: {state: 'on'}}")
      .number() shouldBe new NumericUnionConfig.Number.Precise(5.0)

    def ids(y: String) =
      load(y, UnionListConfigImpl.config(null))
    val text = ids("ids: ['5', 'true', 'null']")
    ids(saveYaml(text, UnionListConfigImpl.config(null))) shouldBe text
  }
}
