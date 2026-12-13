# Sound Toolkit

Kotlin/JVM utilities for sound generation, PCM mixing, music discovery, rhythm charts, score export and sound postcards.

The source code is licensed by module.

| Module | API | License |
| --- | --- | --- |
| `soundscape` | Mix stereo float PCM from caller-supplied `TrackSource` objects | [Apache-2.0](LICENSE) |
| `soundscape-noise` | Generate white, pink, brown and deep brown noise as a track source | [GPL-3.0-or-later](soundscape-noise/LICENSE) |
| `serendipity` | Compose an English playlist prompt from caller-supplied time, date, city, weather and activity | [Apache-2.0](LICENSE) |
| `rhythm` | Generate four-key tap charts from PCM, read beatmaps, derive difficulties and judge input | [Apache-2.0](LICENSE) |
| `music` | Write MIDI and MusicXML scores, fingerprint MIDI files and estimate tempo from taps | [Apache-2.0](LICENSE) |
| `postcard` | Plan a deterministic listening journey and compose bilingual postcard specifications | [Apache-2.0](LICENSE) |
| `inference-core` | Read PCM, separate stems with caller-supplied masks, and decode transcription results | [GPL-3.0-or-later](inference-core/LICENSE) |
| `inference-onnx` | Run Spleeter, GAME, Basic Pitch, Transkun and piano-solo detection on decoded audio | [GPL-3.0-or-later](inference-core/LICENSE), [notices](inference-onnx/NOTICE) |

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
Pass decoded mono float PCM and the sample rate to `RhythmChartGenerator.analyze` to detect onsets and beat timing.
Use `renderMaster` for a master chart or `generate` for a single difficulty. The caller owns PCM decoding.
The DSP implementation and synthetic fixtures originated in PiscesPlayer commits
`7b717a853` and `0865604cb` and follow the author's RhythmChartLab Python experiments.

The module is original work by pisces312, based on the author's RhythmChartLab
prototype and its Kotlin implementation in PiscesPlayer. The parser follows the
osu!mania beatmap format, and the judgement engine uses the ScoreV1 scoring formula.

For music tools, declare `implementation("io.github.pisces312:music:0.1.0")`.

- Pass a `MelodyScore` to `writeScoreMidi` for SMF bytes and playback positions,
  or to `writeMelodyMusicXml` with a title and a caller-owned `Writer`.
- Pass SMF bytes to `MidiFingerprint.analyze` for the musical fingerprint and duration.
- Pass monotonic nanosecond timestamps to `TapTempo.tap` for BPM and the latest tap time.

The music tools are original work by pisces312 and originated in PiscesPlayer
commits `c365620a6` (MusicXML), `b937c5007` (MIDI), `ffaf7f311` (chord models),
`15394546c` (MIDI fingerprint), and `13b02a827` (tap tempo).

For sound postcards, declare `implementation("io.github.pisces312:postcard:0.1.0")`.
Pass a `SongFacts` snapshot, a completion timestamp in epoch milliseconds and a
`ZoneId` to `JourneyPlanner.plan`. Pass the resulting `TripPlan` to
`PostcardComposer.compose` with the same snapshot, timestamp and zone. The
composer produces serializable `PostcardSpec` values with Chinese or English
message and stamp text. `SongFactsAggregation` can derive song features from
shared `rhythm` notes when available. The caller supplies playback events, stores
the results and renders the cards.

The generation core, bilingual content and golden fixtures are original work
by pisces312 from the PiscesPlayer `feature/sound-postcard` branch, starting at
`a3eb926fe` with frozen routes in `a02c75439` and bilingual content in `4db573063`.

For ONNX inference, declare `implementation("io.github.pisces312:inference-onnx:0.1.0")`
and add ONNX Runtime 1.27.0 for the host. Use `com.microsoft.onnxruntime:onnxruntime`
on desktop JVMs or `com.microsoft.onnxruntime:onnxruntime-android` on Android.
The caller supplies model files and decoded audio. Use `separateStems` with
16-bit PCM from `separationPcm` and two WAV output streams. Use `inferVocalGame`
with a vocal-stem WAV, or `inferOriginalPitches` and `Transkun.run` with decoded
16-bit PCM to obtain note or piano pedal events. The caller owns input files,
model downloads and the conversion of events to scores. For PCM and output
decoding without ONNX Runtime, depend on `inference-core` directly.
