package me.bristermitten.mittenlib.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import me.bristermitten.mittenlib.config.tree.DataTree;
import me.bristermitten.mittenlib.util.Result;
import org.junit.jupiter.api.Test;

class CollectionsUtilsOptionalTest {

    @Test
    void nullFromTheElementDeserializerIsEmpty() {
        DeserializationContext context = new DeserializationContext(null, DataTree.string("x"));

        Result<Optional<Object>> result =
                CollectionsUtils.deserializeOptional(DataTree.string("x"), context, ctx -> Result.ok(null));

        assertThat(result.getOrThrow()).isEmpty();
    }
}
