package me.bristermitten.mittenlib.annotation.benchmark;

import java.util.Map;
import me.bristermitten.mittenlib.config.Config;
import me.bristermitten.mittenlib.config.names.NamingPattern;
import me.bristermitten.mittenlib.config.names.NamingPatterns;
import org.bukkit.Material;

@Config
@NamingPattern(NamingPatterns.LOWER_KEBAB_CASE)
public interface TestDataDTO {
    boolean a();

    Material b();

    int c();

    int d();

    int e();

    Map<Integer, Material> f();

    int g();

    int h();

    Material i();

    int j();

    int k();

    LGsonDTO l();

    Material m();

    Material n();

    Material o();

    @Config
    interface LGsonDTO {
        String p();

        int q();
    }
}
