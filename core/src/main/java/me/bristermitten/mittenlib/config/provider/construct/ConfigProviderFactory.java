package me.bristermitten.mittenlib.config.provider.construct;

import me.bristermitten.mittenlib.config.Configuration;
import me.bristermitten.mittenlib.config.provider.ConfigProvider;
import me.bristermitten.mittenlib.config.provider.SaveableConfigProvider;
import me.bristermitten.mittenlib.files.FileType;
import me.bristermitten.mittenlib.util.Result;
import org.jetbrains.annotations.NotNull;

/** Creates {@link ConfigProvider}s for {@link Configuration}s. Inject this to load configs at runtime. */
public interface ConfigProviderFactory {
    /**
     * Get the provider for a configuration file. The provider caches the config, and reloads it when
     * the file changes. This is the same provider that is bound for registered configurations, and
     * equal configurations share one provider.
     *
     * @param configuration the configuration to load
     * @param <T> the type of the configuration
     * @return the provider
     */
    @NotNull <T> Result<SaveableConfigProvider<T>> createProvider(Configuration<T> configuration);

    /**
     * Create a provider that reads a given String for its data, rather than a file. The value of
     * {@link Configuration#getFileName()} is ignored.
     *
     * @param type the file type of the data
     * @param data the data to read
     * @param configuration the configuration to create a provider for
     * @param <T> the type of the configuration
     * @return the created provider
     */
    @NotNull <T> Result<ConfigProvider<T>> createStringReaderProvider(
            FileType type, String data, Configuration<T> configuration);
}
