plugins {
    id("mittenlib.java-conventions")
    id("mittenlib.publishing-conventions")
}

dependencies {
    api(libs.guice)
    api(libs.adventure.api)
    api(libs.adventure.platform.bukkit)
    api(libs.jspecify)

    testImplementation(libs.jimfs)
    testImplementation(libs.mockbukkit)

    // Property-based testing with jqwik
    testImplementation("net.jqwik:jqwik:1.9.3")
    testRuntimeOnly("net.jqwik:jqwik-engine:1.9.3")
}

tasks.compileTestJava {
    sourceCompatibility = JavaVersion.VERSION_25.toString()
    targetCompatibility = JavaVersion.VERSION_25.toString()
}

tasks.test {
    useJUnitPlatform {
        includeEngines("jqwik", "junit-jupiter")
    }
}

// MockBukkit needs the Paper API it was built against, not the 1.8.8 Spigot API we use by default
configurations.testImplementation {
    exclude(group = "org.spigotmc", module = "spigot-api")
}
dependencies {
    testImplementation("io.papermc.paper:paper-api:26.3.build.273-stable")
}
