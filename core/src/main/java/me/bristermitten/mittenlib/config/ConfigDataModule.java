package me.bristermitten.mittenlib.config;

import com.google.inject.AbstractModule;
import com.google.inject.Key;
import com.google.inject.Singleton;
import com.google.inject.TypeLiteral;
import com.google.inject.multibindings.Multibinder;
import java.util.Collections;
import java.util.Objects;
import java.util.Set;
import me.bristermitten.mittenlib.config.provider.ConfigProvider;
import me.bristermitten.mittenlib.config.provider.DelegatingConfigProvider;
import me.bristermitten.mittenlib.util.CompositeType;

/** Guice module for binding configurations. */
public class ConfigDataModule extends AbstractModule {
    private final Set<Configuration<?>> manualConfigurations;
    private final Set<Configuration<?>> generatedConfigurations;

    public ConfigDataModule(Set<Configuration<?>> configurations) {
        this(configurations, Collections.emptySet());
    }

    public ConfigDataModule(Set<Configuration<?>> manualConfigurations, Set<Configuration<?>> generatedConfigurations) {
        this.manualConfigurations = manualConfigurations;
        this.generatedConfigurations = generatedConfigurations;
    }

    @SuppressWarnings("unchecked")
    @Override
    protected void configure() {
        Multibinder<Configuration<?>> configurationMultibinder =
                Multibinder.newSetBinder(binder(), new TypeLiteral<Configuration<?>>() {});

        Multibinder<ConfigProvider<?>> configProviderMultibinder =
                Multibinder.newSetBinder(binder(), new TypeLiteral<ConfigProvider<?>>() {});

        // Bind manual configurations fully
        manualConfigurations.forEach(configuration -> {
            final Class<?> key = configuration.getType();

            // Bind Configuration<T> dynamically
            final TypeLiteral<Configuration<?>> configType =
                    (TypeLiteral<Configuration<?>>) TypeLiteral.get(new CompositeType(Configuration.class, key));
            bind(configType).toInstance(configuration);
            configurationMultibinder.addBinding().toInstance(configuration);

            // Bind ConfigProvider<T> to DelegatingConfigProvider<T> in Singleton scope
            final Key<ConfigProvider<?>> providerType =
                    (Key<ConfigProvider<?>>) Key.get(new CompositeType(ConfigProvider.class, key));
            final Key<DelegatingConfigProvider<?>> delegatingProviderType =
                    (Key<DelegatingConfigProvider<?>>) Key.get(new CompositeType(DelegatingConfigProvider.class, key));

            bind(providerType).to(delegatingProviderType).in(Singleton.class);
            configProviderMultibinder.addBinding().to(delegatingProviderType);

            // Bind T to the provider key
            bind((Class<? super Object>) key).toProvider(providerType);
        });

        // Bind generated configurations (only multibinder contributions and Configuration<T>)
        generatedConfigurations.forEach(configuration -> {
            final Class<?> key = configuration.getType();

            // Bind Configuration<T> dynamically
            final TypeLiteral<Configuration<?>> configType =
                    (TypeLiteral<Configuration<?>>) TypeLiteral.get(new CompositeType(Configuration.class, key));
            bind(configType).toInstance(configuration);
            configurationMultibinder.addBinding().toInstance(configuration);

            // Add the already-bound ConfigProvider<T> to the multibinder
            final Key<ConfigProvider<?>> providerType =
                    (Key<ConfigProvider<?>>) Key.get(new CompositeType(ConfigProvider.class, key));
            configProviderMultibinder.addBinding().to(providerType);
        });
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ConfigDataModule)) return false;
        ConfigDataModule that = (ConfigDataModule) o;
        return Objects.equals(manualConfigurations, that.manualConfigurations)
                && Objects.equals(generatedConfigurations, that.generatedConfigurations);
    }

    @Override
    public int hashCode() {
        return Objects.hash(manualConfigurations, generatedConfigurations);
    }
}
