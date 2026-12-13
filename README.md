# Sound Toolkit

Kotlin/JVM utilities for sound generation, PCM mixing, music discovery and rhythm charts.

The source code is licensed by module.

| Module | API | License |
| --- | --- | --- |
| `soundscape` | Mix stereo float PCM from caller-supplied `TrackSource` objects | [Apache-2.0](LICENSE) |
| `soundscape-noise` | Generate white, pink, brown and deep brown noise as a track source | [GPL-3.0-or-later](soundscape-noise/LICENSE) |
| `serendipity` | Compose an English playlist prompt from caller-supplied time, date, city, weather and activity | [Apache-2.0](LICENSE) |
| `rhythm` | Read four-key tap charts, derive difficulties and judge timestamped input | [Apache-2.0](LICENSE) |

The mixer originated in PiscesPlayer commit `2130d7592`. See the [noise
synthesis notice](soundscape-noise/NOTICE) for its separate provenance.

The Serendipity composer, input types and tests originated in PiscesPlayer
[commit `6e4a944b5`](https://github.com/pisces312/PiscesPlayer/commit/6e4a944b59a87b5d3d4ac62dc653f06764572582).

Build and test with JDK 25 using `./gradlew build` or `gradlew.bat build`.
Modules target JVM 21. The Java and Kotlin builds run without an Android SDK.

For source use in another Gradle project, add `includeBuild("path/to/sound-toolkit")`
in its settings and declare `implementation("io.github.pisces312:soundscape:0.1.0")`.
Applications that use the GPL noise generator can also add
`implementation("io.github.pisces312:soundscape-noise:0.1.0")`.

For Serendipity, declare `implementation("io.github.pisces312:serendipity:0.1.0")`
and pass a `SerendipityContext` to `SerendipityPromptComposer.compose(context, variant)`.
The caller supplies the signals and can choose a variant from `0 until VARIANT_COUNT`.
The same context and variant always produce the same text.

For rhythm charts, declare `implementation("io.github.pisces312:rhythm:0.1.0")`.
Use `OsuManiaParser.parse` to read a four-key tap beatmap,
`RhythmChartDeriver` to derive a difficulty from an existing chart, and
`RhythmJudgementEngine` to score taps using song time in milliseconds.
The chart model uses Kotlin serialization. The caller supplies playback time and input events.

The module is original work by pisces312, based on the author's RhythmChartLab
prototype and its Kotlin implementation in PiscesPlayer. The parser follows the
osu!mania beatmap format, and the judgement engine uses the ScoreV1 scoring formula.
