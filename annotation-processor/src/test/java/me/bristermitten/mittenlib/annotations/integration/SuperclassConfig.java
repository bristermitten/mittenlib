package me.bristermitten.mittenlib.annotations.integration;

import me.bristermitten.mittenlib.config.Config;
import me.bristermitten.mittenlib.config.names.NamingPattern;
import me.bristermitten.mittenlib.config.names.NamingPatterns;

@SuppressWarnings("unused")
@NamingPattern(value = NamingPatterns.LOWER_KEBAB_CASE)
@Config
public interface SuperclassConfig {
    Child1 child1();

    Child2 child2();

    Child3 child3();

    Child4 child4();

    @Config
    interface Child1 {
        int a();
    }

    @Config
    interface Child2 extends Child1 {
        int b();
    }

    @Config
    interface Child3 extends Child2 {
        int c();
    }

    @Config
    interface Child4 extends Child3 {
        int d();
    }
}
