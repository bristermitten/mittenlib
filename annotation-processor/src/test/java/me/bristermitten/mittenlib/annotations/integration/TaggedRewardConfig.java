package me.bristermitten.mittenlib.annotations.integration;

import me.bristermitten.mittenlib.config.Config;
import me.bristermitten.mittenlib.config.ConfigUnion;
import me.bristermitten.mittenlib.config.ConstVal;
import me.bristermitten.mittenlib.config.Newtype;

@Config
public interface TaggedRewardConfig {
    Reward reward();

    @Config
    @ConfigUnion
    interface Reward {
        @Newtype
        record Simple(String name) implements Reward {}

        @Config
        @ConfigUnion
        interface Complex extends Reward {
            String type();

            @Config
            interface Item extends Complex {
                @Override
                @ConstVal("item")
                String type();

                String material();
            }

            @Config
            interface Command extends Complex {
                @Override
                @ConstVal("command")
                String type();

                String run();
            }
        }
    }
}
