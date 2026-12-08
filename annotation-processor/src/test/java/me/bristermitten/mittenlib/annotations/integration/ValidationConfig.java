package me.bristermitten.mittenlib.annotations.integration;

import me.bristermitten.mittenlib.config.Config;
import me.bristermitten.mittenlib.config.validation.*;

@Config
public interface ValidationConfig {
    @Positive int positiveInt();

    @Negative double negativeDouble();

    @Min(10) int minInt();

    @Max(100) long maxLong();

    @Range(min = 1.0, max = 5.0)
    double rangeDouble();

    @NotBlank String notBlankString();

    @ValidateWith(CustomStringValidator.class)
    String customValidated();
}
