package me.bristermitten.mittenlib.annotations.integration;

import me.bristermitten.mittenlib.config.Config;
import me.bristermitten.mittenlib.config.ConfigUnion;
import me.bristermitten.mittenlib.config.Newtype;

@Config
public interface ObjectFirstConfig {
    Value value();

    @Config
    @ConfigUnion
    interface Value {
        @Config
        interface Named extends Value {
            String name();
        }

        @Newtype
        record Text(String text) implements Value {}
    }
}
