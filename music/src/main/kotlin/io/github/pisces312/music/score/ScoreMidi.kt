// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 pisces312

package io.github.pisces312.music.score

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class ScoreAudition {
    MELODY, ACCOMPANIMENT, ENSEMBLE, ORIGINAL;

    val usesHarmony get() = this == ACCOMPANIMENT || this == ENSEMBLE
}

enum class AccompanimentPattern { BLOCK, BASS_CHORD, ARPEGGIO }

data class ScoreMidi(
    val bytes: ByteArray,
    val measurePositionsMs: List<Long>,
    val durationMs: Long,
) {
    fun sourcePositionMs(score: MelodyScore, startMeasure: Int, sourceStartMs: Long, positionMs: Long): Long {
        if (positionMs <= 0L) return sourceStartMs
        val index = measurePositionsMs.binarySearch(positionMs).let { if (it >= 0) it else (-it - 2).coerceAtLeast(0) }
        val measure = score.measures[startMeasure + index]
        val sourceStart = if (index == 0) sourceStartMs else measure.startMs
        val midiStart = measurePositionsMs[index]
        val midiEnd = measurePositionsMs.getOrNull(index + 1) ?: durationMs
        val fraction = (positionMs - midiStart).toDouble() / (midiEnd - midiStart).coerceAtLeast(1L)
        return (sourceStart + fraction.coerceIn(0.0, 1.0) * (measure.endMs - sourceStart)).roundToLong()
    }
}

fun MelodyScore.measureIndexAt(positionMs: Long): Int =
    measures.binarySearchBy(positionMs, selector = MelodyMeasure::startMs).let {
        if (it >= 0) it else (-it - 2).coerceAtLeast(0)
    }

private const val MIDI_PPQ = 480
private const val MIDI_SCALE = MIDI_PPQ / MELODY_TICKS_PER_BEAT

fun writeScoreMidi(
    score: MelodyScore,
    audition: ScoreAudition,
    startMeasure: Int = 0,
    pattern: AccompanimentPattern = AccompanimentPattern.BLOCK,
    transpose: Int = 0,
    startPositionMs: Long = score.measures[startMeasure].startMs,
): ScoreMidi {
    require(startMeasure in score.measures.indices)
    val startBar = score.measures[startMeasure]
    val startOffset = startBar.midiOffsetAt(startPositionMs)
    val firstTick = score.measures.take(startMeasure).sumOf(MelodyMeasure::ticks) * MIDI_SCALE + startOffset
    require(audition in score.auditions())
    require(transpose in -12..12)
    val measurePositions = mutableListOf<Long>()
    val tempos = mutableListOf<MidiMessage>()
    var measureStart = 0
    var elapsed = 0L
    for ((index, measure) in score.measures.drop(startMeasure).withIndex()) {
        measurePositions.add(elapsed.toMidiMilliseconds())
        val offset = if (index == 0) startOffset else 0
        for (span in measure.tempoSpans()) {
            if (span.end <= offset) continue
            val from = maxOf(span.start, offset)
            val tick = measureStart + from - offset
            val micros = span.micros
            tempos.add(MidiMessage(tick, byteArrayOf(
                0xFF.toByte(), 0x51, 3, (micros shr 16).toByte(), (micros shr 8).toByte(), micros.toByte(),
            )))
            elapsed += (span.end - from).toLong() * micros
        }
        measureStart += measure.ticks * MIDI_SCALE - offset
    }
    val end = measureStart
    val tracks = buildList {
        add(tempos)
        if (audition != ScoreAudition.ACCOMPANIMENT) {
            val notes = noteTrack(writtenTones(score), firstTick, 0, transpose)
            val pedals = score.pedals.flatMap { pedal ->
                val from = (pedal.from * MIDI_SCALE - firstTick).coerceAtLeast(0)
                val to = pedal.to * MIDI_SCALE - firstTick
                if (to <= from) emptyList() else listOf(
                    MidiMessage(from, byteArrayOf(0xB0.toByte(), pedal.control.toByte(), 127)),
                    MidiMessage(to, byteArrayOf(0xB0.toByte(), pedal.control.toByte(), 0)),
                )
            }
            add(if (pedals.isEmpty()) notes else (pedals + notes).sortedBy { it.tick })
        }
        if (audition.usesHarmony) add(noteTrack(accompanimentTones(score, pattern), firstTick, 1, transpose))
    }
    val bytes = ByteArrayOutputStream()
    DataOutputStream(bytes).use { output ->
        output.writeBytes("MThd")
        output.writeInt(6)
        output.writeShort(1)
        output.writeShort(tracks.size)
        output.writeShort(MIDI_PPQ)
        tracks.forEach { output.track(it, end) }
    }
    return ScoreMidi(bytes.toByteArray(), measurePositions, elapsed.toMidiMilliseconds())
}

/**
 * Writes the written notation as a Standard MIDI File (Type 1) for external editors:
 * a conductor track (title, time/key signatures and tempo map), one track per written
 * staff with ties resolved independently per voice, pedal CCs on each staff channel,
 * and optionally the generated chord accompaniment.
 */
fun writeMelodyScoreMidi(
    title: String,
    score: MelodyScore,
    includeAccompaniment: Boolean = false,
    pattern: AccompanimentPattern = AccompanimentPattern.BLOCK,
    transpose: Int = 0,
): ByteArray {
    require(transpose in -12..12)
    val tempos = mutableListOf<MidiMessage>()
    var end = 0
    for (measure in score.measures) {
        for (span in measure.tempoSpans()) {
            val micros = span.micros
            tempos.add(MidiMessage(end + span.start, byteArrayOf(
                0xFF.toByte(), 0x51, 3, (micros shr 16).toByte(), (micros shr 8).toByte(), micros.toByte(),
            )))
        }
        end += measure.ticks * MIDI_SCALE
    }
    val conductor = buildList {
        add(MidiMessage(0, midiText(0x03, title)))
        add(MidiMessage(0, if (score.compound) {
            byteArrayOf(0xFF.toByte(), 0x58, 4, 6, 3, 36, 8)
        } else {
            byteArrayOf(0xFF.toByte(), 0x58, 4, score.beatsPerBar.toByte(), 2, 24, 8)
        }))
        score.key?.let { key ->
            add(MidiMessage(0, byteArrayOf(
                0xFF.toByte(), 0x59, 2, melodyFifths(key).toByte(), (if (key.minor) 1 else 0).toByte(),
            )))
        }
        addAll(tempos)
    }
    val twoStaves = score.originalAudio
    val staves = if (twoStaves) listOf(0, 1) else listOf(0)
    val tracks = buildList {
        add(conductor)
        for (staff in staves) {
            val channel = staff
            val name = when {
                !twoStaves && score.piano -> "Piano"
                !twoStaves && score.originalAudio -> "Original audio"
                !twoStaves -> "Melody"
                score.piano && staff == 0 -> "Piano RH"
                score.piano -> "Piano LH"
                staff == 0 -> "Original audio RH"
                else -> "Original audio LH"
            }
            val pedals = score.pedals.flatMap { pedal ->
                val from = pedal.from * MIDI_SCALE
                val to = pedal.to * MIDI_SCALE
                if (to <= from) emptyList() else listOf(
                    MidiMessage(from, byteArrayOf((0xB0 + channel).toByte(), pedal.control.toByte(), 127)),
                    MidiMessage(to, byteArrayOf((0xB0 + channel).toByte(), pedal.control.toByte(), 0)),
                )
            }
            val notes = noteTrack(writtenStaffTones(score, staff), 0, channel, transpose)
            add((listOf(MidiMessage(0, midiText(0x03, name))) + pedals + notes)
                .sortedWith(compareBy({ it.tick }, { it.bytes[0] }, { it.bytes[1] })))
        }
        if (includeAccompaniment && !score.originalAudio) {
            val channel = staves.size
            val notes = noteTrack(accompanimentTones(score, pattern), 0, channel, transpose)
            add((listOf(MidiMessage(0, midiText(0x03, "Accompaniment"))) + notes).sortedBy { it.tick })
        }
    }
    val bytes = ByteArrayOutputStream()
    DataOutputStream(bytes).use { output ->
        output.writeBytes("MThd")
        output.writeInt(6)
        output.writeShort(1)
        output.writeShort(tracks.size)
        output.writeShort(MIDI_PPQ)
        tracks.forEach { output.track(it, end) }
    }
    return bytes.toByteArray()
}

private fun writtenStaffTones(score: MelodyScore, staff: Int): List<MidiTone> = buildList {
    val attacksByVoice = mutableMapOf<Int, IntArray>()
    var start = 0
    for (measure in score.measures) {
        val events = if (staff == 0) measure.events else measure.bassEvents
        for (event in events.sortedBy { it.tick }) {
            val tick = start + event.tick
            val release = tick + event.ticks
            val attacks = attacksByVoice.getOrPut(event.voice) { IntArray(128) }
            fun addTone(pitch: Int, tieStart: Boolean, tieStop: Boolean, velocity: Int) {
                if (!tieStop) attacks[pitch] = tick
                if (!tieStart) add(MidiTone(attacks[pitch], release, pitch, velocity.coerceAtLeast(1)))
            }
            event.pitch?.let { addTone(it, event.tieStart, event.tieStop, event.velocity) }
            event.chord.forEach { addTone(it.pitch, it.tieStart, it.tieStop, it.velocity) }
        }
        start += measure.ticks
    }
}

private fun midiText(type: Int, text: String): ByteArray {
    val clean = text.filter { it.code >= 32 && it.code != 127 }.take(120)
    val payload = clean.toByteArray(Charsets.UTF_8)
    val out = ByteArrayOutputStream()
    out.write(0xFF)
    out.write(type)
    out.delta(payload.size)
    out.write(payload)
    return out.toByteArray()
}

private data class TempoSpan(val start: Int, val end: Int, val micros: Int) {
    val durationScaled get() = (end - start).toLong() * micros
}

private fun MelodyMeasure.tempoSpans(): List<TempoSpan> {
    val changes = listOf(MelodyTempo(0, tempo)) + tempoChanges
    return changes.mapIndexed { index, change ->
        val end = changes.getOrNull(index + 1)?.tick ?: ticks
        TempoSpan(change.tick * MIDI_SCALE, end * MIDI_SCALE,
            (60_000_000.0 / change.bpm).roundToInt().coerceIn(1, 0xFFFFFF))
    }
}

private fun MelodyMeasure.midiOffsetAt(positionMs: Long): Int {
    if (positionMs <= startMs) return 0
    val spans = tempoSpans()
    val fraction = (positionMs - startMs).toDouble() / (endMs - startMs).coerceAtLeast(1L)
    var elapsed = (fraction.coerceAtMost(1.0) * spans.sumOf(TempoSpan::durationScaled)).roundToLong()
    for (span in spans) {
        if (elapsed < span.durationScaled) return span.start + (elapsed / span.micros).toInt()
        elapsed -= span.durationScaled
    }
    return ticks * MIDI_SCALE - 1
}

private fun Long.toMidiMilliseconds(): Long = (this + MIDI_PPQ * 500) / (MIDI_PPQ * 1_000)

private data class MidiTone(val attack: Int, val release: Int, val pitch: Int, val velocity: Int)

private fun writtenTones(score: MelodyScore): List<MidiTone> = buildList {
    val attacks = IntArray(128)
    var start = 0
    for (measure in score.measures) {
        for (event in (measure.events + measure.bassEvents).sortedBy { it.tick }) {
            val tick = start + event.tick
            val release = tick + event.ticks
            fun addTone(pitch: Int, tieStart: Boolean, tieStop: Boolean, velocity: Int) {
                if (!tieStop) attacks[pitch] = tick
                if (!tieStart) add(MidiTone(attacks[pitch], release, pitch, velocity.coerceAtLeast(1)))
            }
            event.pitch?.let { addTone(it, event.tieStart, event.tieStop, event.velocity) }
            event.chord.forEach { addTone(it.pitch, it.tieStart, it.tieStop, it.velocity) }
        }
        start += measure.ticks
    }
}

private fun accompanimentTones(score: MelodyScore, pattern: AccompanimentPattern): List<MidiTone> {
    val beat = MELODY_TICKS_PER_BEAT
    val bar = score.beatsPerBar * beat
    val pickupOffset = score.measures.first().beatOffsetTicks
    var start = 0
    val changes = buildList {
        for (measure in score.measures) {
            measure.harmonies.forEach { add(it.copy(tick = start + it.tick)) }
            start += measure.ticks
        }
    }
    return buildList {
        changes.forEachIndexed { index, (from, chord) ->
            if (chord == ChordSymbol.NoChord) return@forEachIndexed
            val to = changes.getOrNull(index + 1)?.tick ?: start
            val bass = 36 + (chord.bass ?: chord.root)
            val voicing = chord.quality.intervals.map { 48 + chord.root + it }
            fun strike(tick: Int, release: Int, pitches: List<Int>, velocity: Int) {
                pitches.forEach { add(MidiTone(tick, release, it, velocity)) }
            }
            if (pattern == AccompanimentPattern.BLOCK) {
                strike(from, to, listOf(bass) + voicing, 62)
            } else {
                val step = if (pattern == AccompanimentPattern.ARPEGGIO) beat / 2 else beat
                var tick = from
                while (tick < to) {
                    val offset = (tick + pickupOffset).mod(bar)
                    val duration = step - offset.mod(step)
                    val release = minOf(tick + duration, to)
                    if (pattern == AccompanimentPattern.ARPEGGIO) {
                        val slot = offset / step
                        val pitch = if (slot == 0 || tick == from) bass else voicing[(slot - 1) % voicing.size]
                        strike(tick, release, listOf(pitch), 64)
                    } else {
                        val strong = offset == 0 || (score.beatsPerBar == 4 && offset == 2 * beat)
                        val pitches = when {
                            strong -> listOf(bass)
                            tick == from -> listOf(bass) + voicing
                            else -> voicing
                        }
                        strike(tick, release, pitches, 62)
                    }
                    tick = release
                }
            }
        }
    }
}

private fun noteTrack(tones: List<MidiTone>, firstTick: Int, channel: Int, transpose: Int): List<MidiMessage> =
    buildList {
        for (tone in tones) {
            val release = tone.release * MIDI_SCALE - firstTick
            if (release <= 0) continue
            // When seeking into a tie or sustained chord, play the remainder.
            val attack = (tone.attack * MIDI_SCALE - firstTick).coerceAtLeast(0)
            val pitch = (tone.pitch + transpose).coerceIn(0, 127).toByte()
            add(MidiMessage(attack, byteArrayOf((0x90 + channel).toByte(), pitch, tone.velocity.toByte())))
            add(MidiMessage(release, byteArrayOf((0x80 + channel).toByte(), pitch, 0)))
        }
    }.sortedWith(compareBy({ it.tick }, { it.bytes[0] }))

private data class MidiMessage(val tick: Int, val bytes: ByteArray)

private fun DataOutputStream.track(events: List<MidiMessage>, end: Int) {
    val data = ByteArrayOutputStream()
    var previous = 0
    for (event in events) {
        val tick = event.tick.coerceIn(previous, end)
        data.delta(tick - previous)
        data.write(event.bytes)
        previous = tick
    }
    data.delta(end - previous)
    data.write(byteArrayOf(0xFF.toByte(), 0x2F, 0))
    writeBytes("MTrk")
    writeInt(data.size())
    data.writeTo(this)
}

private fun ByteArrayOutputStream.delta(value: Int) {
    for (shift in 21 downTo 7 step 7) {
        if (value shr shift != 0) write((value shr shift and 127) or 128)
    }
    write(value and 127)
}
