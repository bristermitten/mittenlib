package me.bristermitten.mittenlib.annotations.integration.extension

import com.google.inject.{AbstractModule, Guice, Injector, Key}
import me.bristermitten.mittenlib.MittenLibConsumer
import me.bristermitten.mittenlib.annotations.integration.ConfigLoaderModule
import me.bristermitten.mittenlib.annotations.integration.extension.fallback.{
  CustomTypeFallback,
  CustomTypeFallbackConfig,
  CustomTypeFallbackConfigDeserializer,
  CustomTypeFallbackConfigImpl,
  CustomTypeFallbackConfigSerializer
}
import me.bristermitten.mittenlib.config.{Configuration, SerializationFunction}
import me.bristermitten.mittenlib.config.provider.construct.ConfigProviderFactory
import me.bristermitten.mittenlib.files.FileTypeModule
import me.bristermitten.mittenlib.files.yaml.YamlFileType
import me.bristermitten.mittenlib.watcher.FileWatcherModule
import org.assertj.core.api.Assertions.assertThat
import org.scalatest.BeforeAndAfterEach
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class CustomDeserializerIntegrationTest
    extends AnyFunSuite
    with Matchers
    with BeforeAndAfterEach {

  private var injector: Injector = _

  override def beforeEach(): Unit = {
    injector = Guice.createInjector(
      new ConfigLoaderModule().asModuleWithInfrastructure(),
      new FileWatcherModule(),
      new FileTypeModule(),
      new AbstractModule() {
        override def configure(): Unit = {
          bind(classOf[MittenLibConsumer]).toInstance(
            new MittenLibConsumer("EnumTests")
          )
        }
      }
    )
  }

  test("test") {
    val deserializerKey = Key.get(classOf[CustomTypeConfigDeserializer])

    val serializerKey = Key.get(classOf[CustomTypeConfigSerializer])

    val stringReaderProvider = injector
      .getInstance(classOf[ConfigProviderFactory])
      .createStringReaderProvider(
        injector.getInstance(classOf[YamlFileType]),
        """
          |customType: 'blahblah'
          |customTypes: [ 'f' ]
          |""".stripMargin,
        CustomTypeConfigImpl.config(null)
      )
      .getOrThrow()

    val customTypeConfig = stringReaderProvider.get()
    customTypeConfig.customType() shouldBe new CustomType("hello")

    import scala.jdk.CollectionConverters.*
    val list = customTypeConfig.customTypes().asScala.toList
    list should have size 1
    list.head shouldBe new CustomType("hello")
  }

  test("testFallback") {
    val deserializerKey = Key.get(classOf[CustomTypeFallbackConfigDeserializer])

    val serializerKey = Key.get(classOf[CustomTypeFallbackConfigSerializer])

    val stringReaderProvider = injector
      .getInstance(classOf[ConfigProviderFactory])
      .createStringReaderProvider(
        injector.getInstance(classOf[YamlFileType]),
        "customType: { test: blahblah }",
        CustomTypeFallbackConfigImpl.config(null)
      )
      .getOrThrow()

    val customTypeConfig = stringReaderProvider.get()
    customTypeConfig.customType().test() shouldBe "blahblah"
  }
}
