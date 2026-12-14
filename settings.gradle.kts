pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "sound-toolkit"
include(":soundscape", ":soundscape-noise", ":serendipity", ":rhythm", ":music", ":postcard", ":inference-core", ":inference-onnx")
include(":car-lyrics")
