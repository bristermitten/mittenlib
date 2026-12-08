package me.bristermitten.mittenlib.annotations.integration;

import java.util.List;
import me.bristermitten.mittenlib.config.Config;
import me.bristermitten.mittenlib.config.ConfigUnion;
import me.bristermitten.mittenlib.config.ConstVal;
import me.bristermitten.mittenlib.config.names.NamingPattern;
import me.bristermitten.mittenlib.config.names.NamingPatterns;

@Config
public interface TaggedConfig {
    Storage storage();

    List<Storage> backups();

    @Config
    @ConfigUnion
    @NamingPattern(NamingPatterns.LOWER_KEBAB_CASE)
    interface Storage {
        String storageType();

        @Config
        interface File extends Storage {
            @Override
            @ConstVal("file")
            String storageType();

            String path();
        }

        @Config
        @NamingPattern(NamingPatterns.LOWER_SNAKE_CASE)
        interface Database extends Storage {
            @Override
            @ConstVal("database")
            String storageType();

            String path();

            int port();
        }

        @Config
        interface Memory extends Storage {
            @Override
            @ConstVal("memory")
            String storageType();
        }
    }
}
