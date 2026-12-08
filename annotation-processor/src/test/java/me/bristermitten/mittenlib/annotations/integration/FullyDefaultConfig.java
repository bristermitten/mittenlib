package me.bristermitten.mittenlib.annotations.integration;

import me.bristermitten.mittenlib.config.Config;

@Config
public interface FullyDefaultConfig {
    default int age() {
        return 42;
    }

    default String name() {
        return "default";
    }
}
