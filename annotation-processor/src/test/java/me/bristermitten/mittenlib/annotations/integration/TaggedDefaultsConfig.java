package me.bristermitten.mittenlib.annotations.integration;

import java.util.Optional;
import me.bristermitten.mittenlib.config.Config;
import me.bristermitten.mittenlib.config.ConfigUnion;
import me.bristermitten.mittenlib.config.ConstVal;

@Config
public interface TaggedDefaultsConfig {
    Shape shape();

    @Config
    @ConfigUnion
    interface Shape {
        String type();

        @Config
        interface Circle extends Shape {
            @Override
            @ConstVal("circle")
            String type();

            default int radius() {
                return 5;
            }

            Optional<String> label();
        }
    }
}
