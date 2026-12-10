plugins {
    id("mittenlib.java-conventions")
    id("mittenlib.publishing-conventions")
}

dependencies {
    implementation(project(":core"))
    implementation(project(":record-generator:api"))
    annotationProcessor(project(":record-generator:processor"))

    testAnnotationProcessor(project(":record-generator:processor"))
    testImplementation("com.github.stefanbirkner:system-lambda:1.2.1")
    testImplementation(libs.mockbukkit)
}

tasks.compileTestJava {
    sourceCompatibility = JavaVersion.VERSION_25.toString()
    targetCompatibility = JavaVersion.VERSION_25.toString()
}
