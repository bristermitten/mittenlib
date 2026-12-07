package me.bristermitten.mittenlib.annotations.integration;

import java.util.List;
import me.bristermitten.mittenlib.config.Config;
import me.bristermitten.mittenlib.config.ConfigUnion;
import me.bristermitten.mittenlib.config.Newtype;

@Config
public interface UnionListConfig {
    List<Id> ids();

    @Config
    @ConfigUnion
    interface Id {
        @Newtype
        interface NumberId extends Id {
            int number();
        }

        @Newtype
        record NameId(String name) implements Id {}

        @Config
        interface CompositeId extends Id {
            String namespace();
        }
    }
}
