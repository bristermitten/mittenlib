package me.bristermitten.mittenlib.util;

import com.google.common.base.Splitter;
import java.util.List;
import java.util.Objects;
import org.bukkit.Bukkit;
import org.jetbrains.annotations.VisibleForTesting;

/** Minecraft versions "enum" */
public class Version implements Comparable<Version> {
    /** Unknown version, probably something very old */
    public static final Version UNKNOWN = new Version(0, 0, 0);

    /** Version 1.8.8 */
    public static final Version VER_1_8_8 = new Version(1, 8, 8);

    /** Version 1.8.9 */
    public static final Version VER_1_8_9 = new Version(1, 8, 9);

    /** Version 1.9 */
    public static final Version VER_1_9 = new Version(1, 9, 0);

    /** Version 1.9.1 */
    public static final Version VER_1_9_1 = new Version(1, 9, 1);

    /** Version 1.9.2 */
    public static final Version VER_1_9_2 = new Version(1, 9, 2);

    /** Version 1.9.3 */
    public static final Version VER_1_9_3 = new Version(1, 9, 3);

    /** Version 1.9.4 */
    public static final Version VER_1_9_4 = new Version(1, 9, 4);

    /** Version 1.10 */
    public static final Version VER_1_10 = new Version(1, 10, 0);

    /** Version 1.10.1 */
    public static final Version VER_1_10_1 = new Version(1, 10, 1);

    /** Version 1.10.2 */
    public static final Version VER_1_10_2 = new Version(1, 10, 2);

    /** Version 1.11 */
    public static final Version VER_1_11 = new Version(1, 11, 0);

    /** Version 1.11.1 */
    public static final Version VER_1_11_1 = new Version(1, 11, 1);

    /** Version 1.11.2 */
    public static final Version VER_1_11_2 = new Version(1, 11, 2);

    /** Version 1.12 */
    public static final Version VER_1_12 = new Version(1, 12, 0);

    /** Version 1.12.1 */
    public static final Version VER_1_12_1 = new Version(1, 12, 1);

    /** Version 1.12.2 */
    public static final Version VER_1_12_2 = new Version(1, 12, 2);

    /** Version 1.13 */
    public static final Version VER_1_13 = new Version(1, 13, 0);

    /** Version 1.13.1 */
    public static final Version VER_1_13_1 = new Version(1, 13, 1);

    /** Version 1.13.2 */
    public static final Version VER_1_13_2 = new Version(1, 13, 2);

    /** Version 1.14 */
    public static final Version VER_1_14 = new Version(1, 14, 0);

    /** Version 1.14.1 */
    public static final Version VER_1_14_1 = new Version(1, 14, 1);

    /** Version 1.14.2 */
    public static final Version VER_1_14_2 = new Version(1, 14, 2);

    /** Version 1.14.3 */
    public static final Version VER_1_14_3 = new Version(1, 14, 3);

    /** Version 1.14.4 */
    public static final Version VER_1_14_4 = new Version(1, 14, 4);

    /** Version 1.15 */
    public static final Version VER_1_15 = new Version(1, 15, 0);

    /** Version 1.15.1 */
    public static final Version VER_1_15_1 = new Version(1, 15, 1);

    /** Version 1.15.2 */
    public static final Version VER_1_15_2 = new Version(1, 15, 2);

    /** Version 1.16 */
    public static final Version VER_1_16 = new Version(1, 16, 0);

    /** Version 1.16.1 */
    public static final Version VER_1_16_1 = new Version(1, 16, 1);

    /** Version 1.16.2 */
    public static final Version VER_1_16_2 = new Version(1, 16, 2);

    /** Version 1.16.3 */
    public static final Version VER_1_16_3 = new Version(1, 16, 3);

    /** Version 1.16.4 */
    public static final Version VER_1_16_4 = new Version(1, 16, 4);

    /** Version 1.16.5 */
    public static final Version VER_1_16_5 = new Version(1, 16, 5);

    /** Version 1.17 */
    public static final Version VER_1_17 = new Version(1, 17, 0);

    /** Version 1.17.1 */
    public static final Version VER_1_17_1 = new Version(1, 17, 1);

    /** Version 1.18 */
    public static final Version VER_1_18 = new Version(1, 18, 0);

    /** Version 1.18.1 */
    public static final Version VER_1_18_1 = new Version(1, 18, 1);

    /** Version 1.18.2 */
    public static final Version VER_1_18_2 = new Version(1, 18, 2);

    /** Version 1.19 */
    public static final Version VER_1_19 = new Version(1, 19, 0);

    /** Version 1.19.1 */
    public static final Version VER_1_19_1 = new Version(1, 19, 1);

    /** Version 1.19.2 */
    public static final Version VER_1_19_2 = new Version(1, 19, 2);

    /** Version 1.19.3 */
    public static final Version VER_1_19_3 = new Version(1, 19, 3);

    /** Version 1.19.4 */
    public static final Version VER_1_19_4 = new Version(1, 19, 4);

    /** Version 1.20 */
    public static final Version VER_1_20 = new Version(1, 20, 0);

    /** Version 1.20.1 */
    public static final Version VER_1_20_1 = new Version(1, 20, 1);

    /** Version 1.21 */
    public static final Version VER_1_21 = new Version(1, 21, 0);
    /** Version 1.21.1 */
    public static final Version VER_1_21_1 = new Version(1, 21, 1);
    /** Version 1.21.2 */
    public static final Version VER_1_21_2 = new Version(1, 21, 2);
    /** Version 1.21.3 */
    public static final Version VER_1_21_3 = new Version(1, 21, 3);
    /** Version 1.21.4 */
    public static final Version VER_1_21_4 = new Version(1, 21, 4);
    /** Version 1.21.5 */
    public static final Version VER_1_21_5 = new Version(1, 21, 5);
    /** Version 1.21.6 */
    public static final Version VER_1_21_6 = new Version(1, 21, 6);
    /** Version 1.21.7 */
    public static final Version VER_1_21_7 = new Version(1, 21, 7);
    /** Version 1.21.8 */
    public static final Version VER_1_21_8 = new Version(1, 21, 8);
    /** Version 1.21.9 */
    public static final Version VER_1_21_9 = new Version(1, 21, 9);
    /** Version 1.21.10 */
    public static final Version VER_1_21_10 = new Version(1, 21, 10);
    /** Version 1.21.11 */
    public static final Version VER_1_21_11 = new Version(1, 21, 11);

    /** Version 26.1 */
    public static final Version VER_26_1 = new Version(26, 1, 0);
    /** Version 26.2 */
    public static final Version VER_26_2 = new Version(26, 2, 0);
    /** Version 26.3 */
    public static final Version VER_26_3 = new Version(26, 3, 0);

    private static final Cached<Version> serverVersion;
    private static final Splitter DASH_SPLITTER =
            Splitter.on('-').omitEmptyStrings().trimResults();
    private static final Splitter DOT_SPLITTER =
            Splitter.on('.').omitEmptyStrings().trimResults();

    private static final Splitter BUILD_SPLITTER =
            Splitter.on("build").omitEmptyStrings().trimResults();

    static {
        serverVersion = new Cached<>(() -> {
            try {
                String bukkitVersion = Bukkit.getBukkitVersion();

                List<String> newString = BUILD_SPLITTER.splitToList(bukkitVersion);
                if (newString.size() > 1) { // new-style build string
                    final String version = newString.get(0);
                    final List<String> parts = DOT_SPLITTER.splitToList(version);
                    int majorVer = Integer.parseInt(parts.get(0));
                    int minorVer = Integer.parseInt(parts.get(1));
                    return new Version(majorVer, minorVer, 0);
                }

                final String version = DASH_SPLITTER
                        .split(bukkitVersion)
                        .iterator()
                        .next();
                final List<String> parts = DOT_SPLITTER.splitToList(version);
                int majorVer = Integer.parseInt(parts.get(0));
                int minorVer = Integer.parseInt(parts.get(1));
                int patchVer = parts.size() > 2 ? Integer.parseInt(parts.get(2)) : 0;
                return new Version(majorVer, minorVer, patchVer);
            } catch (RuntimeException e) {
                e.printStackTrace();
                return UNKNOWN;
            }
        });
    }

    private final int major;
    private final int minor;
    private final int patch;

    public Version(int major, int minor, int patch) {
        this.major = major;
        this.minor = minor;
        this.patch = patch;
    }

    /**
     * Gets the server version.
     *
     * @return the server version, or {@link Version#UNKNOWN} if it could not be determined
     */
    public static Version getServerVersion() {
        return serverVersion.get();
    }

    @VisibleForTesting
    static void resetCachedVersion() {
        serverVersion.invalidate();
    }

    public int getMajor() {
        return major;
    }

    public int getMinor() {
        return minor;
    }

    public int getPatch() {
        return patch;
    }

    public boolean isNewerThan(Version other) {
        return compareTo(other) > 0;
    }

    public boolean isOlderThan(Version other) {
        return compareTo(other) < 0;
    }

    @Override
    public int compareTo(Version o) {
        if (this.major > o.major) {
            return 1;
        }
        if (this.major < o.major) {
            return -1;
        }
        if (this.minor > o.minor) {
            return 1;
        }
        if (this.minor < o.minor) {
            return -1;
        }
        return Integer.compare(this.patch, o.patch);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Version)) return false;
        Version version = (Version) o;
        return getMajor() == version.getMajor() && getMinor() == version.getMinor() && getPatch() == version.getPatch();
    }

    @Override
    public int hashCode() {
        return Objects.hash(getMajor(), getMinor(), getPatch());
    }

    @Override
    public String toString() {
        return getMajor() + "." + getMinor() + "." + getPatch();
    }
}
