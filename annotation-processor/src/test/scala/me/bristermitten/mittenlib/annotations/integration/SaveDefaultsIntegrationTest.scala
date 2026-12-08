package me.bristermitten.mittenlib.annotations.integration

import com.google.inject.{AbstractModule, Guice, Injector, Key, TypeLiteral}
import java.io.IOException
import java.nio.file.{Files, NoSuchFileException, Path}
import java.util.List
import me.bristermitten.mittenlib.MittenLibConsumer
import me.bristermitten.mittenlib.annotations.util.IntegrationTests.loadResourceString
import me.bristermitten.mittenlib.config.{
  Configuration,
  SerializationContext,
  SerializationFunction
}
import me.bristermitten.mittenlib.config.paths.PluginConfigInitializationStrategy
import me.bristermitten.mittenlib.config.provider.{
  ConfigProvider,
  FileBasedConfigProvider,
  SaveableConfigProvider
}
import me.bristermitten.mittenlib.config.provider.construct.ConfigProviderFactory
import me.bristermitten.mittenlib.config.reader.{ConfigReader, ObjectMapper}
import me.bristermitten.mittenlib.config.tree.DataTree
import me.bristermitten.mittenlib.config.writer.ConfigWriter
import me.bristermitten.mittenlib.files.FileTypeModule
import me.bristermitten.mittenlib.files.yaml.{YamlFileType, YamlObjectWriter}
import me.bristermitten.mittenlib.watcher.FileWatcherModule
import org.assertj.core.api.Assertions.assertThat
import org.mockito.Mockito._
import org.scalatest.{BeforeAndAfterEach, Outcome}
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers
import org.bukkit.plugin.Plugin
import java.util.Comparator

class SaveDefaultsIntegrationTest
    extends AnyFunSuite
    with Matchers
    with BeforeAndAfterEach {

  private val mockPlugin = mock(classOf[Plugin])
  private var tempDir: Path = _
  private var injector: Injector = _

  override def beforeEach(): Unit = {
    tempDir = Files.createTempDirectory("mittenlib-temp")
    when(mockPlugin.getDataFolder).thenReturn(tempDir.toFile)
    when(mockPlugin.getName).thenReturn("TestPlugin")

    injector = Guice.createInjector(
      new ConfigLoaderModule().asModuleWithInfrastructure(),
      new FileWatcherModule(),
      new FileTypeModule(),
      new AbstractModule() {
        override def configure(): Unit = {
          bind(classOf[Plugin]).toInstance(mockPlugin)
          bind(classOf[MittenLibConsumer]).toInstance(
            new MittenLibConsumer("Tests")
          )
        }
      }
    )
  }

  override def afterEach(): Unit = {
    // Delete tempDir contents and the directory itself
    if (tempDir != null && Files.exists(tempDir)) {
      import scala.jdk.CollectionConverters.*
      Files
        .walk(tempDir)
        .sorted(Comparator.reverseOrder())
        .forEach(p => Files.delete(p))
    }
  }

  test("testSerializeConfigWithDefaults") {
    val fileContents =
      loadResourceString("integration/InterfaceConfig_dummy.yml")

    val loaderKey = Key.get(classOf[SaveDefaultsConfigDeserializer])

    val saverKey = Key.get(classOf[SaveDefaultsConfigSerializer])

    val loader = injector.getInstance(loaderKey)
    val saverFunc = injector.getInstance(saverKey)

    val stringReaderProvider = injector
      .getInstance(classOf[ConfigProviderFactory])
      .createStringReaderProvider(
        injector.getInstance(classOf[YamlFileType]),
        fileContents,
        SaveDefaultsConfigImpl.config(null)
      )
      .getOrThrow()

    val config = stringReaderProvider.get()

    // Verify default value was applied
    config.defaultValue() shouldBe 1

    // Serialize the config back to a DataTree
    val saver = injector.getInstance(saverKey)
    val serialized = saver.apply(
      config,
      new SerializationContext(injector.getInstance(classOf[ObjectMapper]))
    )

    // Verify the serialized data contains all fields including the default
    serialized shouldBe a[DataTree.DataTreeMap]
    val map = serialized.asInstanceOf[DataTree.DataTreeMap]

    val defaultValueTree = map.get("defaultValue")
    defaultValueTree should not be null
    defaultValueTree shouldBe a[DataTree.DataTreeLiteral.DataTreeLiteralInt]
    defaultValueTree
      .asInstanceOf[DataTree.DataTreeLiteral.DataTreeLiteralInt]
      .value shouldBe 1
  }

  test("testSaveOnlyMissingFields") {
    val originalContent =
      """
        |age: 3
        |thing-name: a
        |children: []
        |""".stripMargin

    val configFile = tempDir.resolve("test-config.yml")
    Files.writeString(configFile, originalContent)

    val reader = injector.getInstance(classOf[ConfigReader])
    val writer = injector.getInstance(classOf[YamlObjectWriter])
    val saver = injector.getInstance(classOf[ConfigWriter])

    val loaderKey = Key.get(classOf[SaveDefaultsConfigDeserializer])

    val saverKey = Key.get(classOf[SaveDefaultsConfigSerializer])

    val loader = injector.getInstance(loaderKey)
    val saverFunc = injector.getInstance(saverKey)

    val provider = new FileBasedConfigProvider[SaveDefaultsConfig](
      configFile,
      reader,
      loader,
      saver,
      saverFunc,
      writer
    )

    val config = provider.get()
    config.defaultValue() shouldBe 1
    config.age() shouldBe 3
    config.name() shouldBe "a"

    provider.save(config).getOrThrow()

    val savedContent = Files.readString(configFile)
    savedContent should include("defaultValue: 1")
    savedContent should include("age: 3")
    savedContent should include("thing-name: a")
  }

  test("testSaveWithOverride") {
    val originalContent =
      """
        |age: 5
        |thing-name: original
        |children: []
        |""".stripMargin

    val configFile = tempDir.resolve("test-config-override.yml")
    Files.writeString(configFile, originalContent)

    val reader = injector.getInstance(classOf[ConfigReader])
    val writer = injector.getInstance(classOf[YamlObjectWriter])
    val saver = injector.getInstance(classOf[ConfigWriter])

    val loaderKey = Key.get(classOf[SaveDefaultsConfigDeserializer])

    val saverKey = Key.get(classOf[SaveDefaultsConfigSerializer])

    val loader = injector.getInstance(loaderKey)
    val saverFunc = injector.getInstance(saverKey)

    val provider = new FileBasedConfigProvider[SaveDefaultsConfig](
      configFile,
      reader,
      loader,
      saver,
      saverFunc,
      writer
    )

    val config = provider.get()
    config.age() shouldBe 5

    val modifiedConfig = config
      .asInstanceOf[SaveDefaultsConfigImpl]
      .withAge(10)
      .withName("modified")

    provider.save(modifiedConfig, true).getOrThrow()

    val savedContent = Files.readString(configFile)
    savedContent should include("age: 10")
    savedContent should include("thing-name: modified")
    savedContent should include("defaultValue: 1")
  }

  test("testSavePreservesExistingFields") {
    val originalContent =
      """
        |age: 7
        |thing-name: existing
        |defaultValue: 99
        |children: []
        |""".stripMargin

    val configFile = tempDir.resolve("test-config-preserve.yml")
    Files.writeString(configFile, originalContent)

    val reader = injector.getInstance(classOf[ConfigReader])
    val writer = injector.getInstance(classOf[YamlObjectWriter])
    val saver = injector.getInstance(classOf[ConfigWriter])

    val loaderKey = Key.get(classOf[SaveDefaultsConfigDeserializer])

    val saverKey = Key.get(classOf[SaveDefaultsConfigSerializer])

    val loader = injector.getInstance(loaderKey)
    val saverFunc = injector.getInstance(saverKey)

    val provider = new FileBasedConfigProvider[SaveDefaultsConfig](
      configFile,
      reader,
      loader,
      saver,
      saverFunc,
      writer
    )

    val config = provider.get()
    config.defaultValue() shouldBe 99

    provider.save(config, false).getOrThrow()

    val savedContent = Files.readString(configFile)
    savedContent should include("defaultValue: 99")
    savedContent should include("age: 7")
    savedContent should include("thing-name: existing")
  }

  test("testSaveCreatesNewFileIfNotExists") {
    val configFile = tempDir.resolve("new-config.yml")
    Files.exists(configFile) shouldBe false

    val reader = injector.getInstance(classOf[ConfigReader])
    val writer = injector.getInstance(classOf[YamlObjectWriter])
    val saver = injector.getInstance(classOf[ConfigWriter])

    val loaderKey = Key.get(classOf[SaveDefaultsConfigDeserializer])

    val saverKey = Key.get(classOf[SaveDefaultsConfigSerializer])

    val loader = injector.getInstance(loaderKey)
    val saverFunc = injector.getInstance(saverKey)

    val provider = new FileBasedConfigProvider[SaveDefaultsConfig](
      configFile,
      reader,
      loader,
      saver,
      saverFunc,
      writer
    )

    val config = new SaveDefaultsConfigImpl("test", 42, 1, List.of(), null)

    provider.save(config, false).getOrThrow()

    Files.exists(configFile) shouldBe true

    val savedContent = Files.readString(configFile)
    savedContent should include("age: 42")
    savedContent should include("thing-name: test")
    savedContent should include("defaultValue: 1")
  }

  test("testGenerateDefaultWhenFileMissing") {
    val configFile = tempDir.resolve("generated-default-config.yml")
    Files.exists(configFile) shouldBe false

    val reader = injector.getInstance(classOf[ConfigReader])
    val writer = injector.getInstance(classOf[YamlObjectWriter])
    val saver = injector.getInstance(classOf[ConfigWriter])

    val loaderKey = Key.get(classOf[FullyDefaultConfigDeserializer])

    val saverKey = Key.get(classOf[FullyDefaultConfigSerializer])

    val loader = injector.getInstance(loaderKey)
    val saverFunc = injector.getInstance(saverKey)

    val provider = new FileBasedConfigProvider[FullyDefaultConfig](
      configFile,
      reader,
      loader,
      saver,
      saverFunc,
      writer
    )

    val config = provider.get()

    Files.exists(configFile) shouldBe true
    config.age() shouldBe 42
    config.name() shouldBe "default"

    val savedContent = Files.readString(configFile)
    savedContent should include("age: 42")
    savedContent should include("name: default")
  }

  test("testNestedDefaultConfigInstantiationFromEmptyConfig") {
    val configFile = tempDir.resolve("nested-default-config.yml")
    Files.writeString(configFile, "") // Empty config

    val reader = injector.getInstance(classOf[ConfigReader])
    val writer = injector.getInstance(classOf[YamlObjectWriter])
    val saver = injector.getInstance(classOf[ConfigWriter])

    val loaderKey = Key.get(classOf[NestedDefaultConfigDeserializer])

    val saverKey = Key.get(classOf[NestedDefaultConfigSerializer])

    val loader = injector.getInstance(loaderKey)
    val saverFunc = injector.getInstance(saverKey)

    val provider = new FileBasedConfigProvider[NestedDefaultConfig](
      configFile,
      reader,
      loader,
      saver,
      saverFunc,
      writer
    )

    val config = provider.get()
    config.auditLog() should not be null
    config.auditLog().flushIntervalSeconds() shouldBe 5
    config.auditLog().batchSize() shouldBe 100
  }

  test("testDenyMissingResourceForNonDynamicConfig") {
    val configFile = tempDir.resolve("non-existent-config.yml")

    val reader = injector.getInstance(classOf[ConfigReader])
    val writer = injector.getInstance(classOf[YamlObjectWriter])
    val saver = injector.getInstance(classOf[ConfigWriter])

    val loaderKey = Key.get(classOf[SaveDefaultsConfigDeserializer])

    val saverKey = Key.get(classOf[SaveDefaultsConfigSerializer])

    val loader = injector.getInstance(loaderKey)
    val saverFunc = injector.getInstance(saverKey)

    val provider = new FileBasedConfigProvider[SaveDefaultsConfig](
      configFile,
      reader,
      loader,
      saver,
      saverFunc,
      writer
    )

    intercept[NoSuchFileException] {
      provider.get()
    }
    Files.exists(configFile) shouldBe false
  }

  test("testInformativeErrorMessageWhenDynamicInitializationFails") {
    val strategy =
      injector.getInstance(classOf[PluginConfigInitializationStrategy])
    val result = strategy.initializeConfig(
      "non-existent-config.yml",
      classOf[SaveDefaultsConfigImpl]
    )

    result.isFailure shouldBe true
    val message = result.error().get().getMessage
    message should include("Could not find resource non-existent-config.yml")
    message should include("is not dynamically initializable")
    message should include(
      "following required properties lack default values: name, age, children"
    )
    message should include(
      "Either provide a default config file in your jar's resources"
    )
  }

  test("testFeaturesConfigDefaultValueSerialization") {
    val saverKey = Key.get(classOf[FeaturesConfigSerializer])

    val saver = injector.getInstance(saverKey)

    val defaultValue = saver.generateDefault(
      new SerializationContext(injector.getInstance(classOf[ObjectMapper]))
    )

    defaultValue should not be null
    defaultValue shouldBe a[DataTree.DataTreeMap]
    val map = defaultValue.asInstanceOf[DataTree.DataTreeMap]

    val flagsTree = map.get("flags")
    flagsTree should not be null
    flagsTree shouldBe a[DataTree.DataTreeMap]
    flagsTree.asInstanceOf[DataTree.DataTreeMap].values().isEmpty shouldBe true

    val flagsWithDefaultsTree = map.get("flagsWithDefaults")
    flagsWithDefaultsTree should not be null
    flagsWithDefaultsTree shouldBe a[DataTree.DataTreeMap]

    val innerMap =
      flagsWithDefaultsTree.asInstanceOf[DataTree.DataTreeMap].values()
    innerMap should have size 2
    innerMap.get(DataTree.string("a")) shouldBe DataTree.bool(true)
    innerMap.get(DataTree.string("b")) shouldBe DataTree.bool(false)
  }

  test("testGuiceBindingsForSaveableConfigProvider") {
    val saveableProvider = injector.getInstance(
      Key.get(new TypeLiteral[SaveableConfigProvider[UnionConfig]]() {})
    )
    saveableProvider should not be null

    val saveableImplProvider = injector.getInstance(
      Key.get(new TypeLiteral[SaveableConfigProvider[UnionConfigImpl]]() {})
    )
    saveableImplProvider should not be null

    val configProvider = injector.getInstance(
      Key.get(new TypeLiteral[ConfigProvider[UnionConfig]]() {})
    )
    configProvider should not be null

    val configImplProvider = injector.getInstance(
      Key.get(new TypeLiteral[ConfigProvider[UnionConfigImpl]]() {})
    )
    configImplProvider should not be null

    injector.getProvider(classOf[UnionConfig]) should not be null
    injector.getProvider(classOf[UnionConfigImpl]) should not be null
  }
}
