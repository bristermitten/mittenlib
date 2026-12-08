package me.bristermitten.mittenlib.annotations.config

import com.google.testing.compile.Compilation
import com.google.testing.compile.CompilationSubject.assertThat as assertCompilation
import com.google.testing.compile.Compiler.javac
import com.google.testing.compile.JavaFileObjects
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class ComplexNestedStructuresTest extends AnyFunSuite with Matchers {

  test("testComplexNestedStructures") {
    val compilation: Compilation = javac()
      .withProcessors(new ConfigProcessor())
      .compile(
        JavaFileObjects.forSourceString(
          "me.bristermitten.mittenlib.tests.GameConfigDTO",
          """
          |package me.bristermitten.mittenlib.tests;
          |
          |import me.bristermitten.mittenlib.config.Config;
          |import me.bristermitten.mittenlib.config.Source;
          |import me.bristermitten.mittenlib.config.names.NamingPattern;
          |import me.bristermitten.mittenlib.config.names.NamingPatterns;
          |import org.jspecify.annotations.Nullable;
          |
          |import java.util.List;
          |import java.util.Map;
          |
          |@NamingPattern(NamingPatterns.LOWER_KEBAB_CASE)
          |@Source("game.yml")
          |@Config(requireDynamicInitialization = false)
          |public interface GameConfigDTO {
          |    // Game settings
          |    default String name() { return "Default Game"; }
          |    default int maxPlayers() { return 10; }
          |    default boolean enableTeams() { return true; }
          |
          |    // Nested world configuration
          |    WorldConfigDTO world();
          |
          |    // Multiple game modes
          |    Map<String, GameModeDTO> gameModes();
          |
          |    // List of available items
          |    List<ItemDTO> availableItems();
          |
          |    // Nested classes
          |    @Config
          |    interface WorldConfigDTO {
          |        default String name() { return "default_world"; }
          |        default int size() { return 1000; }
          |        default boolean generateStructures() { return true; }
          |
          |        // Nested biome configuration
          |        Map<String, BiomeDTO> biomes();
          |
          |        // Nested spawn configuration
          |        SpawnConfigDTO spawnConfig();
          |
          |        @Config
          |        interface BiomeDTO {
          |            String name();
          |            default double temperature() { return 0.5; }
          |            default double humidity() { return 0.5; }
          |            List<String> entities();
          |        }
          |
          |        @Config
          |        interface SpawnConfigDTO {
          |            default int x() { return 0; }
          |            default int y() { return 64; }
          |            default int z() { return 0; }
          |            @Nullable default String message() { return null; }
          |        }
          |    }
          |
          |    @Config
          |    interface GameModeDTO {
          |        String name();
          |        default int duration() { return 600; } // in seconds
          |        List<String> allowedItems();
          |        Map<String, Integer> scoreMultipliers();
          |    }
          |
          |    @Config
          |    interface ItemDTO {
          |        String id();
          |        String name();
          |        default int value() { return 1; }
          |        default boolean tradeable() { return true; }
          |
          |        // Nested attributes
          |        Map<String, Integer> attributes();
          |
          |        // Nested effects
          |        @Nullable default List<EffectDTO> effects() { return null; }
          |
          |        @Config
          |        interface EffectDTO {
          |            String type();
          |            default int duration() { return 30; }
          |            default int amplifier() { return 1; }
          |        }
          |    }
          |}
          |""".stripMargin
        )
      )

    assertCompilation(compilation).succeeded()
    assertCompilation(compilation)
      .generatedSourceFile("me.bristermitten.mittenlib.tests.GameConfig")
      .isNotNull()
  }
}
