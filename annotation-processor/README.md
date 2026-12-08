# annotation-processor

This module defines an Annotation Processor for easy generation of
`Configuration` types.

**No code in this module is public API!** Breaking changes may happen at any point without
respecting the Semantic Versioning in other modules.

## Quick Start

Let's say we want to define a Configuration for loading SQL database settings.

Configs are always interfaces, with one method per property. We can define one like this:

```java
import me.bristermitten.mittenlib.config.*;
import org.jspecify.annotations.Nullable;

@Config
public interface SQLConfig {
    String host();
    String username();
    String password();
    String database();

    default int port() {
        return 3306;
    }

    @Nullable String tablePrefix();
}
```

Running the annotation processor produces an immutable implementation, `SQLConfigImpl`, which contains copy methods
(`withX`) for each property, along with classes that deserialize, serialize and validate it.

The deserialization will load a file with a structure like this:

```yaml
host: localhost
username: root
password: root
database: database
port: 3306
tablePrefix: prefix_
```

If the `host`, `username`, `password`, or `database` keys are not present, an error is returned.
If the `port` key is not present, the default value of `3306` will be used.
If the `tablePrefix` key is not present, it will be `null`.

### Naming

The implementation is named after the interface with `Impl` appended. If the interface name ends in `DTO`, the suffix is
dropped instead, so `SQLConfigDTO` generates `SQLConfig`.

You can also choose the name yourself with `@Config(className = "ClassNameHere")`.

### Deserialization

Every config is registered in the generated `ConfigLoaderModule`. To have it loaded from a file and bound
automatically, add `@Source`, which defines which file the config should be read from:

```java
@Config(requireDynamicInitialization = false)
@Source("database.yml")
public interface SQLConfig {
    // ...
}
```

`requireDynamicInitialization = false` is needed because some properties have no default, so you must ship a default
`database.yml` in your jar.

Register it with `MittenLib.withDefaults(plugin).config(new ConfigLoaderModule()).setup()`, and you can inject
`SQLConfig` anywhere in your program.
Recommended usage is to inject a `ConfigProvider<SQLConfig>`, as this provides a few advantages:

- The configuration will be lazily loaded, potentially improving performance
- The configuration will be automatically reloaded when the file changes (if using the `FileWatcherModule`)
- It gives a little more information, such as the path of the file that was loaded

## Inheritance

Config interfaces may extend other config interfaces, which includes all of their properties. An interface can extend
more than one.

## Extra Configuration

### Generating `toString` methods

To generate a `toString()` for your configuration, add the annotation
`@GenerateToString` to your config interface. The generated method will use all properties of the config with a standard
template (`"ClassName{fieldName=fieldValue(,)}"`)

### Different key names

By default, the deserialization methods will use the method name as the key in the file.
However, you may want to write your keys using a different naming convention, eg `lower_snake_case`.
To do this, use the `@NamingPattern` annotation, which can either be applied to a whole interface or a specific method.
This takes a `NamingPatterns` enum as a parameter and translates the method name into the specified format.
For example,

```java
@NamingPattern(NamingPatterns.LOWER_KEBAB_CASE)
String someFieldName();
```

will use the key `some-field-name`

For further customization, you can manually set the key with `@ConfigName("key-name")`

### Saving Default Values

When a config file is loaded, fields that are not present in the file will use their default values (from `default` methods).
To save these default values back to the config file, you can use the `save()` method on the `SaveableConfigProvider`.

By default, `save()` only adds missing fields to the config file without overriding existing values. This ensures that user modifications are preserved.

```java
// Inject a ConfigProvider (or SaveableConfigProvider specifically)
@Inject
private Provider<ConfigProvider<SQLConfig>> configProvider;

public void saveDefaults() {
    ConfigProvider<SQLConfig> provider = configProvider.get();
    if (provider instanceof SaveableConfigProvider<SQLConfig> savingProvider) {
        SQLConfig config = provider.get();
        // Save only missing default values to the file (preserves existing values)
        savingProvider.save(config).getOrThrow();

        // Or, to override the entire file with the in-memory config:
        savingProvider.save(config, true).getOrThrow();
    }
}
```

**Behavior:**
- `save(config)` or `save(config, false)`: Merges the serialized config with the existing file, only adding fields that don't already exist. This is useful for upgrading config files when you add new fields with defaults.
- `save(config, true)`: Overwrites the entire file with the serialized config, replacing all existing values.

This is particularly useful for "upgrading" config files when you add new properties with defaults to your config.
After loading an old config file, calling `save()` will write it back with the new fields included while preserving user customizations.

The generated config class includes both deserialization and serialization methods,
making it easy to save configs back to files.
