package me.bristermitten.mittenlib.annotations.integration;

import me.bristermitten.mittenlib.config.Config;
import me.bristermitten.mittenlib.config.ConfigUnion;
import me.bristermitten.mittenlib.config.Newtype;

@Config
public interface ScalarUnionConfig {
    Value value();

    @Config
    @ConfigUnion
    interface Value {
        @Newtype
        record Text(String text) implements Value {}

        @Config
        @ConfigUnion
        interface Other extends Value {
            @Newtype
            record Flag(boolean flag) implements Other {}

            @Newtype
            record Number(int number) implements Other {}
        }
    }
}
