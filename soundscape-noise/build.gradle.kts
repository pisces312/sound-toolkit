plugins {
    kotlin("jvm")
    `java-library`
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21
    }
}

dependencies {
    api(project(":soundscape"))
    testImplementation("junit:junit:4.13.2")
}

tasks.processResources {
    from(listOf("LICENSE", "NOTICE")) {
        into("META-INF")
        rename { "$it-pisces-soundscape-noise.txt" }
    }
}
