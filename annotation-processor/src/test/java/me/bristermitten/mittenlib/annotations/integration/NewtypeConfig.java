package me.bristermitten.mittenlib.annotations.integration;

import me.bristermitten.mittenlib.config.Config;

@Config
public interface NewtypeConfig {
    NewtypeRecord recordKey();

    NewtypeInterface interfaceKey();
}
