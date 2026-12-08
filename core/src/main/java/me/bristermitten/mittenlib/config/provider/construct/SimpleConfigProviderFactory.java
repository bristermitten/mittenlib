package me.bristermitten.mittenlib.config.provider.construct;

import com.google.gson.reflect.TypeToken;
import com.google.inject.Inject;
import com.google.inject.Injector;
import com.google.inject.Singleton;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import me.bristermitten.mittenlib.config.Configuration;
import me.bristermitten.mittenlib.config.DeserializationFunction;
import me.bristermitten.mittenlib.config.SerializationFunction;
import me.bristermitten.mittenlib.config.paths.ConfigInitializationStrategy;
import me.bristermitten.mittenlib.config.paths.ConfigPathResolver;
import me.bristermitten.mittenlib.config.provider.CachingConfigProvider;
import me.bristermitten.mittenlib.config.provider.ConfigProvider;
import me.bristermitten.mittenlib.config.provider.FileBasedConfigProvider;
import me.bristermitten.mittenlib.config.provider.FileWatchingConfigProvider;
import me.bristermitten.mittenlib.config.provider.SaveableConfigProvider;
import me.bristermitten.mittenlib.config.provider.StringReadingConfigProvider;
import me.bristermitten.mittenlib.config.reader.ConfigReader;
import me.bristermitten.mittenlib.config.writer.ConfigWriter;
import me.bristermitten.mittenlib.config.writer.ObjectWriter;
import me.bristermitten.mittenlib.files.FileType;
import me.bristermitten.mittenlib.util.Result;
import me.bristermitten.mittenlib.watcher.FileWatcherService;
import org.jetbrains.annotations.NotNull;

@Singleton
public class SimpleConfigProviderFactory implements ConfigProviderFactory {

    private final ConfigReader reader;
    private final ConfigWriter saver;
    private final ConfigInitializationStrategy initializationStrategy;
    private final ConfigPathResolver pathResolver;
    private final ObjectWriter objectWriter;
    private final FileWatcherService watcherService;
    private final Injector injector;
    private final Map<Configuration<?>, SaveableConfigProvider<?>> providers = new HashMap<>();

    @Inject
    public SimpleConfigProviderFactory(
            ConfigReader reader,
            ConfigWriter saver,
            ConfigInitializationStrategy initializationStrategy,
            ConfigPathResolver pathResolver,
            ObjectWriter objectWriter,
            FileWatcherService watcherService,
            Injector injector) {
        this.reader = reader;
        this.saver = saver;
        this.initializationStrategy = initializationStrategy;
        this.pathResolver = pathResolver;
        this.objectWriter = objectWriter;
        this.watcherService = watcherService;
        this.injector = injector;
    }

    @SuppressWarnings("unchecked")
    @Override
    public synchronized <T> @NotNull Result<SaveableConfigProvider<T>> createProvider(Configuration<T> configuration) {
        final SaveableConfigProvider<?> existing = providers.get(configuration);
        if (existing != null) {
            return Result.ok((SaveableConfigProvider<T>) existing);
        }

        final Result<Path> configPathResult = pathResolver.getConfigPath(configuration.getFileName());
        return configPathResult.flatMap(configPath -> initializationStrategy
                .initializeConfig(configuration.getFileName(), configuration.getImplementationType())
                .map(unit -> {
                    final SaveableConfigProvider<T> provider = createFileProvider(configuration, configPath);
                    providers.put(configuration, provider);
                    return provider;
                }));
    }

    private <T> SaveableConfigProvider<T> createFileProvider(Configuration<T> configuration, Path path) {
        final FileBasedConfigProvider<T> fileProvider = new FileBasedConfigProvider<>(
                path, reader, deserializer(configuration), saver, serializer(configuration), objectWriter);
        return new FileWatchingConfigProvider<>(new CachingConfigProvider<>(fileProvider), watcherService);
    }

    private <T> DeserializationFunction<T> deserializer(Configuration<T> configuration) {
        final Class<? extends DeserializationFunction<T>> deserializerType = configuration.getDeserializerType();
        if (deserializerType != null) {
            return injector.getInstance(deserializerType);
        }
        final Class<T> type = configuration.getType();
        return context -> context.getMapper().map(context.getData(), TypeToken.get(type));
    }

    private <T> SerializationFunction<T> serializer(Configuration<T> configuration) {
        final Class<? extends SerializationFunction<T>> serializerType = configuration.getSerializerType();
        if (serializerType != null) {
            return injector.getInstance(serializerType);
        }
        final Class<T> type = configuration.getType();
        return (value, context) -> saver.serialize(value, type).getOrThrow();
    }

    @Override
    public <T> @NotNull Result<ConfigProvider<T>> createStringReaderProvider(
            FileType type, String data, Configuration<T> configuration) {
        return Result.ok(
                new StringReadingConfigProvider<>(data, reader.withLoader(type.loader()), deserializer(configuration)));
    }
}
