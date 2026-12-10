package me.bristermitten.mittenlib.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.bukkit.Bukkit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class VersionTest {

    @AfterEach
    void tearDown() {
        Version.resetCachedVersion();
    }

    @Test
    void getServerVersion() {
        try (var mockedBukkit = Mockito.mockStatic(Bukkit.class)) {
            mockedBukkit.when(Bukkit::getBukkitVersion).thenReturn("1.21.1-R0.1-SNAPSHOT");

            Version version = Version.getServerVersion();
            assertEquals(1, version.getMajor());
            assertEquals(21, version.getMinor());
            assertEquals(1, version.getPatch());
        }
    }

    @Test
    void getNewServerVersion() {
        try (var mockedBukkit = Mockito.mockStatic(Bukkit.class)) {
            mockedBukkit.when(Bukkit::getBukkitVersion).thenReturn("26.3.build.273-stable");

            Version version = Version.getServerVersion();
            assertEquals(26, version.getMajor());
            assertEquals(3, version.getMinor());
            assertEquals(0, version.getPatch());
        }
    }
}
