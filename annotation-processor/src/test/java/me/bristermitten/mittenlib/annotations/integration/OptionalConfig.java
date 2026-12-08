package me.bristermitten.mittenlib.annotations.integration;

import java.util.List;
import java.util.Optional;
import me.bristermitten.mittenlib.config.Config;

@Config
public interface OptionalConfig {
    Optional<String> name();

    Optional<Integer> count();

    Optional<List<String>> tags();

    List<Optional<String>> aliases();

    default Optional<String> greeting() {
        return Optional.of("hello");
    }
}
