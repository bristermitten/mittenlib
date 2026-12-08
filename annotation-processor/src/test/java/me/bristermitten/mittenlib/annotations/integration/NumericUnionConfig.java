package me.bristermitten.mittenlib.annotations.integration;

import me.bristermitten.mittenlib.config.Config;
import me.bristermitten.mittenlib.config.ConfigUnion;
import me.bristermitten.mittenlib.config.ConstVal;
import me.bristermitten.mittenlib.config.Newtype;

@Config
public interface NumericUnionConfig {
    Number number();

    Switch toggle();

    @Config
    @ConfigUnion
    interface Number {
        @Newtype
        record Whole(int v) implements Number {}

        @Newtype
        record Precise(double v) implements Number {}
    }

    @Config
    @ConfigUnion
    interface Switch {
        String state();

        @Config
        interface On extends Switch {
            @Override
            @ConstVal("on")
            String state();
        }
    }
}
