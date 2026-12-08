package me.bristermitten.mittenlib.config.names;

import java.lang.annotation.ElementType;
import java.lang.annotation.Target;
import me.bristermitten.mittenlib.config.generate.CascadeToInnerClasses;

/**
 * Defines a naming pattern for a config or property. See {@link NamingPatterns} for the available
 * patterns and why they are useful.
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@CascadeToInnerClasses
public @interface NamingPattern {
    /**
     * The naming pattern to use for the annotated interface or method.
     *
     * @return the naming pattern to use
     */
    NamingPatterns value() default NamingPatterns.DEFAULT;
}
