package me.bristermitten.mittenlib.config;

import com.google.inject.AbstractModule;
import com.google.inject.Key;
import com.google.inject.Provider;
import com.google.inject.Singleton;
import com.google.inject.TypeLiteral;
import com.google.inject.multibindings.Multibinder;
import java.util.Objects;
import java.util.Set;
import me.bristermitten.mittenlib.config.provider.ConfigProvider;
import me.bristermitten.mittenlib.config.provider.SaveableConfigProvider;
import me.bristermitten.mittenlib.config.provider.construct.ConfigProviderFactory;
import me.bristermitten.mittenlib.util.CompositeType;

/** Guice module for binding configurations. */
public class ConfigDataModule extends AbstractModule {
    private final Set<Configuration<?>> configurations;

    public ConfigDataModule(Set<Configuration<?>> configurations) {
        this.configurations = configurations;
    }

    @Override
    protected void configure() {
        Multibinder<Configuration<?>> configurationMultibinder =
                Multibinder.newSetBinder(binder(), new TypeLiteral<Configuration<?>>() {});

        Multibinder<ConfigProvider<?>> configProviderMultibinder =
                Multibinder.newSetBinder(binder(), new TypeLiteral<ConfigProvider<?>>() {});

        configurations.forEach(
                configuration -> bindConfiguration(configuration, configurationMultibinder, configProviderMultibinder));
    }

    private <T> void bindConfiguration(
            Configuration<T> configuration,
            Multibinder<Configuration<?>> configurationMultibinder,
            Multibinder<ConfigProvider<?>> configProviderMultibinder) {
        final Class<T> type = configuration.getType();
        final Key<Configuration<T>> configurationKey = keyOf(Configuration.class, type);
        final Key<SaveableConfigProvider<T>> saveableKey = keyOf(SaveableConfigProvider.class, type);
        final Key<ConfigProvider<T>> providerKey = keyOf(ConfigProvider.class, type);

        bind(configurationKey).toInstance(configuration);
        configurationMultibinder.addBinding().toInstance(configuration);

        final Provider<ConfigProviderFactory> factory = getProvider(ConfigProviderFactory.class);
        bind(saveableKey)
                .toProvider(() -> factory.get().createProvider(configuration).getOrThrow())
                .in(Singleton.class);
        bind(providerKey).to(saveableKey);
        configProviderMultibinder.addBinding().to(providerKey);

        bind(type).toProvider(providerKey);
    }

    @SuppressWarnings("unchecked")
    private static <K> Key<K> keyOf(Class<?> rawType, Class<?> typeArgument) {
        return (Key<K>) Key.get(new CompositeType(rawType, typeArgument));
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ConfigDataModule)) return false;
        ConfigDataModule that = (ConfigDataModule) o;
        return Objects.equals(configurations, that.configurations);
    }

    @Override
    public int hashCode() {
        return Objects.hash(configurations);
    }
}
