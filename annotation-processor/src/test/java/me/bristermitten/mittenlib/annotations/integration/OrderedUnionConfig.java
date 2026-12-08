package me.bristermitten.mittenlib.annotations.integration;

import java.util.Map;
import me.bristermitten.mittenlib.config.Config;
import me.bristermitten.mittenlib.config.ConfigUnion;
import me.bristermitten.mittenlib.config.Newtype;

@Config
public interface OrderedUnionConfig {
    Value value();

    @Config
    @ConfigUnion
    interface Value {
        @Newtype
        record Raw(Map<String, String> entries) implements Value {}

        @Config
        interface Named extends Value {
            String name();
        }
    }
}
