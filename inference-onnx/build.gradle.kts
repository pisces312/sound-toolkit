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
    api(project(":inference-core"))
    implementation(project(":rhythm"))
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    compileOnly("com.microsoft.onnxruntime:onnxruntime:1.27.0")
}

tasks.processResources {
    from(listOf("NOTICE", "Transkun-LICENSE")) {
        into("META-INF")
        rename { "pisces-inference-$it.txt" }
    }
}
