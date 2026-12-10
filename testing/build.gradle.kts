plugins {
    id("mittenlib.java-conventions")
    id("mittenlib.publishing-conventions")
}

dependencies {
    api(project(":core"))
    api(libs.mockito.core)
    api(libs.mockbukkit)
}

java {
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = sourceCompatibility
}
