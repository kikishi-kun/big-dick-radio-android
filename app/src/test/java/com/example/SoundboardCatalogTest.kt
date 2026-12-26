package com.example

import com.example.audio.SoundboardCatalog
import com.example.audio.SoundboardKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class SoundboardCatalogTest {
    @Test
    fun bigDickCatalogMatchesAssetsAndHasUniqueIds() {
        val clips = SoundboardCatalog.BIG_DICK_CLIPS
        assertEquals(13, clips.size)
        assertEquals(clips.size, clips.map { it.id }.toSet().size)
        clips.forEach { clip ->
            assertEquals(SoundboardKind.BIG_DICK, clip.kind)
            assertTrue("Missing asset ${clip.assetPath}", File("src/main/assets/${clip.assetPath}").exists())
        }
    }

    @Test
    fun imPissedCatalogMatchesAssetsAndHasUniqueIds() {
        val clips = SoundboardCatalog.IM_PISSED_CLIPS
        assertEquals(22, clips.size)
        assertEquals(clips.size, clips.map { it.id }.toSet().size)
        clips.forEach { clip ->
            assertEquals(SoundboardKind.IM_PISSED, clip.kind)
            assertTrue("Missing asset ${clip.assetPath}", File("src/main/assets/${clip.assetPath}").exists())
        }
    }

    @Test
    fun goodMorningCatalogMatchesAssetsAndHasUniqueIds() {
        val clips = SoundboardCatalog.GOOD_MORNING_CLIPS
        assertEquals(9, clips.size)
        assertEquals(clips.size, clips.map { it.id }.toSet().size)
        clips.forEach { clip ->
            assertEquals(SoundboardKind.GOOD_MORNING, clip.kind)
            assertTrue("Missing asset ${clip.assetPath}", File("src/main/assets/${clip.assetPath}").exists())
        }
    }

    @Test
    fun findClipReturnsMatchOrFallsBackToFirst() {
        assertEquals(
            "going-big-dick",
            SoundboardCatalog.findClip(SoundboardKind.BIG_DICK, "going-big-dick").id,
        )
        assertEquals(
            "fuck-you-bloody",
            SoundboardCatalog.findClip(SoundboardKind.IM_PISSED, "fuck-you-bloody").id,
        )
        assertEquals(
            "hey-now-triple",
            SoundboardCatalog.findClip(SoundboardKind.GOOD_MORNING, "hey-now-triple").id,
        )
        assertEquals(
            SoundboardCatalog.BIG_DICK_CLIPS.first().id,
            SoundboardCatalog.findClip(SoundboardKind.BIG_DICK, "missing-id").id,
        )
        assertEquals(
            SoundboardCatalog.IM_PISSED_CLIPS.first().id,
            SoundboardCatalog.findClip(SoundboardKind.IM_PISSED, null).id,
        )
        assertEquals(
            SoundboardCatalog.GOOD_MORNING_CLIPS.first().id,
            SoundboardCatalog.findClip(SoundboardKind.GOOD_MORNING, "unknown").id,
        )
    }

    @Test
    fun pickNextClipAvoidsBackToBackRepeats() {
        val rng = Random(42)
        var prevBd = SoundboardCatalog.BIG_DICK_CLIPS.first().id
        repeat(20) {
            val next = SoundboardCatalog.pickNextClip(SoundboardKind.BIG_DICK, prevBd, rng)
            assertNotEquals(prevBd, next.id)
            prevBd = next.id
        }
        var prevIp = SoundboardCatalog.IM_PISSED_CLIPS.first().id
        repeat(20) {
            val next = SoundboardCatalog.pickNextClip(SoundboardKind.IM_PISSED, prevIp, rng)
            assertNotEquals(prevIp, next.id)
            prevIp = next.id
        }
        var prevGm = SoundboardCatalog.GOOD_MORNING_CLIPS.first().id
        repeat(20) {
            val next = SoundboardCatalog.pickNextClip(SoundboardKind.GOOD_MORNING, prevGm, rng)
            assertNotEquals(prevGm, next.id)
            prevGm = next.id
        }
    }
}
