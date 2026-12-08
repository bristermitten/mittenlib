package me.bristermitten.mittenlib.annotations.integration;

import java.util.Optional;
import me.bristermitten.mittenlib.config.Config;

@Config
public class OptionalClassConfig {
    public String id;

    public Optional<String> name;

    public Optional<String> greeting = Optional.of("hello");
}
