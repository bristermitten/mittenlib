package me.bristermitten.mittenlib.annotations.integration

import com.google.inject.{Injector, Key, TypeLiteral}
import com.google.inject.util.Types
import java.nio.file.{Files, Path}
import java.util.Comparator
import java.util.logging.Logger
import me.bristermitten.mittenlib.MittenLib
import me.bristermitten.mittenlib.config.provider.ConfigProvider
import me.bristermitten.mittenlib.config.provider.construct.ConfigProviderFactory
import me.bristermitten.mittenlib.files.FileTypeModule
import me.bristermitten.mittenlib.watcher.FileWatcherModule
import org.bukkit.plugin.Plugin
import org.mockito.Mockito.{mock, when}
import org.scalatest.BeforeAndAfterEach
import org.scalatest.concurrent.Eventually.*
import org.scalatest.time.{Millis, Seconds, Span}
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

/** A config class with no generated code, loaded by plain object mapping */
class HandWrittenConfig {
  var host: String = null
}

class ManualConfigRegistrationTest
    extends AnyFunSuite
    with Matchers
    with BeforeAndAfterEach {

  private var tempDir: Path = _
  private var plugin: Plugin = _

  override def beforeEach(): Unit = {
    tempDir = Files.createTempDirectory("mittenlib-manual")
    plugin = mock(classOf[Plugin])
    when(plugin.getDataFolder).thenReturn(tempDir.toFile)
    when(plugin.getName).thenReturn("TestPlugin")
    when(plugin.getLogger).thenReturn(Logger.getLogger("TestPlugin"))
    write("config.yml", "default-host")
    write("other.yml", "other-host")
  }

  override def afterEach(): Unit =
    Files
      .walk(tempDir)
      .sorted(Comparator.reverseOrder())
      .forEach(p => Files.delete(p))

  private def write(fileName: String, host: String): Unit =
    Files.writeString(
      tempDir.resolve(fileName),
      s"host: $host\ndatabase:\n  username: admin\n"
    )

  private def mittenLib(): MittenLib[Plugin] =
    MittenLib
      .empty(plugin)
      .addModules(new FileWatcherModule(), new FileTypeModule())

  private def providerSet(
      injector: Injector
  ): java.util.Set[ConfigProvider[?]] =
    injector
      .getInstance(
        Key.get(
          TypeLiteral.get(
            Types.setOf(
              Types.newParameterizedType(
                classOf[ConfigProvider[?]],
                Types.subtypeOf(classOf[Object])
              )
            )
          )
        )
      )
      .asInstanceOf[java.util.Set[ConfigProvider[?]]]

  test("a manually registered generated config loads") {
    val injector = mittenLib().configs(AdvancedConfigImpl.CONFIG).setup()

    val config = injector.getInstance(classOf[AdvancedConfig])

    config.host() shouldBe "default-host"
    config.port() shouldBe 3306
    config.database().username() shouldBe "admin"
  }

  test("a generated config can be registered with a different file name") {
    val injector = mittenLib()
      .configs(AdvancedConfigImpl.config("other.yml"))
      .setup()

    injector.getInstance(classOf[AdvancedConfig]).host() shouldBe "other-host"
  }

  test("a manually registered hand-written config loads") {
    val injector = mittenLib()
      .config("other.yml", classOf[HandWrittenConfig])
      .setup()

    injector.getInstance(classOf[HandWrittenConfig]).host shouldBe "other-host"
  }

  test("the provider set holds the same instance that is injected") {
    val injector = mittenLib().configs(AdvancedConfigImpl.CONFIG).setup()
    val injected = injector.getInstance(
      Key.get(
        Types.newParameterizedType(
          classOf[ConfigProvider[?]],
          classOf[AdvancedConfig]
        )
      )
    )

    providerSet(injector) should have size 1
    providerSet(injector).iterator().next() should be theSameInstanceAs injected
  }

  test("registering a config manually and through the loader module works") {
    val injector = mittenLib()
      .config(new ConfigLoaderModule())
      .configs(AdvancedConfigImpl.CONFIG)
      .setup()

    injector.getInstance(classOf[AdvancedConfig]).host() shouldBe "default-host"
  }

  private def factory(injector: Injector): ConfigProviderFactory =
    injector.getInstance(classOf[ConfigProviderFactory])

  test("the injected factory loads a generated config chosen at runtime") {
    val injector = mittenLib().setup()
    Files.createDirectories(tempDir.resolve("shops"))
    write("shops/food.yml", "food-host")

    val provider = factory(injector)
      .createProvider(AdvancedConfigImpl.config("shops/food.yml"))
      .getOrThrow()

    provider.get().host() shouldBe "food-host"
  }

  test("a config created by the factory reloads when its file changes") {
    val injector = mittenLib().setup()
    // a first watched directory, so that the second is added while watching
    factory(injector)
      .createProvider(AdvancedConfigImpl.config("config.yml"))
      .getOrThrow()
    Files.createDirectories(tempDir.resolve("shops"))
    write("shops/food.yml", "before")
    val provider = factory(injector)
      .createProvider(AdvancedConfigImpl.config("shops/food.yml"))
      .getOrThrow()
    provider.get().host() shouldBe "before"

    write("shops/food.yml", "after")

    eventually(timeout(Span(30, Seconds)), interval(Span(200, Millis))) {
      provider.get().host() shouldBe "after"
    }
  }

  test("the factory returns the same provider that is injected") {
    val injector = mittenLib().configs(AdvancedConfigImpl.CONFIG).setup()
    val injected = injector.getInstance(
      Key.get(
        Types.newParameterizedType(
          classOf[ConfigProvider[?]],
          classOf[AdvancedConfig]
        )
      )
    )

    factory(injector)
      .createProvider(AdvancedConfigImpl.config("config.yml"))
      .getOrThrow() should be theSameInstanceAs injected
  }
}
