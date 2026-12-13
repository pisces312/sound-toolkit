# Sound Toolkit

Kotlin/JVM audio utilities for Android and desktop applications.

The source code is licensed by module.

| Module | API | License |
| --- | --- | --- |
| `soundscape` | Mix stereo float PCM from caller-supplied `TrackSource` objects | [Apache-2.0](LICENSE) |
| `soundscape-noise` | Generate white, pink, brown and deep brown noise as a track source | [GPL-3.0-or-later](soundscape-noise/LICENSE) |

The mixer originated in PiscesPlayer commit `2130d7592`. See the [noise
synthesis notice](soundscape-noise/NOTICE) for its separate provenance.

Build and test with JDK 25 using `./gradlew build` or `gradlew.bat build`.
Modules target JVM 21. The Java and Kotlin builds run without an Android SDK.

For source use in another Gradle project, add `includeBuild("path/to/sound-toolkit")`
in its settings and declare `implementation("io.github.pisces312:soundscape:0.1.0")`.
Applications that use the GPL noise generator can also add
`implementation("io.github.pisces312:soundscape-noise:0.1.0")`.
