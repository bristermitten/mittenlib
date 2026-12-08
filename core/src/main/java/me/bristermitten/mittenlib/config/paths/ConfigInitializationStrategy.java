package me.bristermitten.mittenlib.config.paths;

import me.bristermitten.mittenlib.util.Result;
import me.bristermitten.mittenlib.util.Unit;

/**
 * Responsible for setting up access to a config file. This should perform any logic necessary to
 * ensure the file exists and is in a readable, valid state. For example, in a plugin, the typical
 * implementation is to copy the default config file from the jar if it doesn't exist, which is
 * handled by {@link PluginConfigInitializationStrategy}
 */
public interface ConfigInitializationStrategy {
    /**
     * Prepare a config file before it is first read.
     *
     * @param filePath the name of the config file
     * @param configClass the implementation type of the config
     * @param <T> the type of the config
     * @return success, or the reason the file could not be initialized
     */
    <T> Result<Unit> initializeConfig(String filePath, Class<T> configClass);
}
