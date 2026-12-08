package me.bristermitten.mittenlib.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Fixes the value of a property in one alternative of a {@link ConfigUnion}, making it the tag that
 * identifies that alternative in the data. The method must override a {@code String} method of the
 * union.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ConstVal {
    /**
     * Returns the value that identifies the alternative.
     *
     * @return the tag value
     */
    String value();
}
