package me.bristermitten.mittenlib.annotations.integration;

import me.bristermitten.mittenlib.config.Config;
import me.bristermitten.mittenlib.config.ConfigUnion;
import me.bristermitten.mittenlib.config.Newtype;

@Config
public interface NestedRewardConfig {
    Reward reward();

    @Config
    @ConfigUnion
    interface Reward {
        @Config
        @ConfigUnion
        interface Complex extends Reward {
            @Newtype
            record Simple(String name) implements Complex {}

            @Config
            interface Item extends Complex {
                String material();
            }
        }
    }
}
