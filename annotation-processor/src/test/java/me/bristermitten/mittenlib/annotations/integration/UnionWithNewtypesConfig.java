package me.bristermitten.mittenlib.annotations.integration;

import io.toolisticon.cute.PassIn;
import me.bristermitten.mittenlib.config.Config;
import me.bristermitten.mittenlib.config.ConfigUnion;
import me.bristermitten.mittenlib.config.Newtype;

@Config
@PassIn
public interface UnionWithNewtypesConfig {

    TestConfig config();

    @ConfigUnion
    @Config
    interface TestConfig {
        @Newtype
        record StringTestConfig(String value) implements TestConfig {}

        @Config
        interface OtherConfig extends TestConfig {
            int blah();

            String other();
        }
    }
}
