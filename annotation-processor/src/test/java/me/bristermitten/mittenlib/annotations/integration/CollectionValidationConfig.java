package me.bristermitten.mittenlib.annotations.integration;

import java.util.List;
import java.util.Map;
import java.util.Set;
import me.bristermitten.mittenlib.config.Config;
import me.bristermitten.mittenlib.config.validation.*;
import org.jspecify.annotations.Nullable;

@Config
public interface CollectionValidationConfig {
    List<@NotBlank String> names();

    Set<@Positive Integer> values();

    Map<@NotBlank String, @Min(0) Integer> scores();

    List<@Nullable @NotBlank String> nullableNames();

    List<@ValidateWith(CustomStringValidator.class) String> customList();

    Map<String, @ValidateWith(CustomStringValidator.class) String> customMap();
}
