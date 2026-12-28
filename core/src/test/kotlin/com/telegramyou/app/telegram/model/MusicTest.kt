package com.telegramyou.app.telegram.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MusicTest {
    @Test
    fun `undo preserves duplicates and playback and refuses stale queues`() {
        val q = queue(1, 2).startingAt(0).copy(upNext = tracks(4, 5, 4))
        val after = q.withoutUpNext(1).startingAt(1)
        assertEquals(q.startingAt(1), after.undoRemoval(q, 1))
        val edited = after.withoutUpNext(0)
        assertEquals(edited, edited.undoRemoval(q, 1))
        val other = after.copy(chatId = q.chatId + 1)
        assertEquals(other, other.undoRemoval(q, 1))
        assertEquals(after, after.undoRemoval(q, -1))
        val last = q.copy(upNext = tracks(4))
        assertEquals(last, last.withoutUpNext(0).undoRemoval(last, 0))
    }

    @Test
    fun `reordering up next preserves the current track and ignores stale positions`() {
        val q = queue(1, 2).startingAt(0).copy(upNext = tracks(4, 5, 6))
        val moved = q.moveUpNext(2, 0)
        assertEquals(q.playing, moved.playing)
        assertEquals(tracks(6, 4, 5), moved.upNext)
        assertEquals(q, moved.moveUpNext(0, 2))
        assertEquals(q, q.moveUpNext(5, 0))
        assertEquals(q, q.moveUpNext(0, -1))
    }

    @Test
    fun `a local file belongs to its chat and revision`() {
        val a = Track(10, 1, "A", fileId = 7)
        val b = Track(10, 2, "B", fileId = 8)
        val q = MusicQueue(tracks = listOf(a), current = 0).playNext(b)
        assertEquals(b, q.nextAudioToWarm())
        val warmed = q.withPath(b, "/b")
        assertNull(warmed.playing?.path)
        assertEquals("/b", warmed.upNext.first().path)
        assertNull(q.withPath(a.copy(fileId = 9), "/old").playing?.path)
    }

    @Test
    fun `repeat one and a duplicate file never start another transfer`() {
        val a = Track(10, 1, "A", fileId = 7)
        val q = MusicQueue(tracks = listOf(a), current = 0)
        assertNull(q.playNext(a.copy(messageId = 9)).nextAudioToWarm())
        assertNull(q.copy(repeat = RepeatMode.One).playNext(a.copy(fileId = 8)).nextAudioToWarm())
        assertNull(q.nextAudioToWarm())
    }

    private fun tracks(vararg ids: Long) = ids.map { Track(messageId = it, chatId = 1, title = "Track $it") }

    private fun queue(vararg ids: Long, complete: Boolean = true) =
        MusicQueue(chatId = 1).withMore(tracks(*ids), complete)

    @Test
    fun `down the list, then nothing with repeat off`() {
        val q = queue(30, 20, 10).startingAt(0)
        assertEquals(1, q.following(auto = true))
        assertNull(q.startingAt(2).following(auto = true))
        assertNull(q.preceding())
    }

    @Test
    fun `an album plays as it was posted, whichever way the queue goes`() {
        // Newest first, as the chat's music comes: a single after an album
        // of three posted 1, 2, 3, after an older single.
        val list = listOf(
            Track(50, 1, "Single, newer"),
            Track(43, 1, "Album 3", albumId = 7),
            Track(42, 1, "Album 2", albumId = 7),
            Track(41, 1, "Album 1", albumId = 7),
            Track(30, 1, "Single, older")
        )
        val listed = MusicQueue(chatId = 1).withMore(list, complete = true).startingAt(0)
        val played = generateSequence(listed) { q -> q.following(auto = true)?.let { q.startingAt(it) } }
            .map { it.playing!!.title }.toList()
        assertEquals(listOf("Single, newer", "Album 1", "Album 2", "Album 3", "Single, older"), played)

        val reversed = listed.startingAt(4).ordered(QueueOrder.Reversed)
        val back = generateSequence(reversed) { q -> q.following(auto = true)?.let { q.startingAt(it) } }
            .map { it.playing!!.title }.toList()
        assertEquals(listOf("Single, older", "Album 1", "Album 2", "Album 3", "Single, newer"), back)
    }

    @Test
    fun `up next plays before the queue goes on, and the queue keeps its place`() {
        val other = Track(900, chatId = 2, title = "From elsewhere")
        val later = Track(901, chatId = 3, title = "Lined up last")
        var q = queue(30, 20, 10).startingAt(0).addToQueue(later).playNext(other)
        assertEquals(listOf(900L, 901L), q.upNext.map { it.messageId })

        q = q.advanced(auto = true)!!
        assertEquals("From elsewhere", q.playing!!.title)
        assertEquals(0, q.current)
        q = q.advanced(auto = true)!!
        assertEquals("Lined up last", q.playing!!.title)
        q = q.advanced(auto = true)!!
        assertEquals("the queue after the track heard before Up next", 20L, q.playing!!.messageId)
        assertNull(q.interlude)
    }

    @Test
    fun `previous from up next goes back to the queue's track, and a tap leaves it`() {
        val q = queue(30, 20).startingAt(1).playNext(Track(900, 2, "x")).advanced(auto = false)!!
        assertEquals(20L, q.retreated()!!.playing!!.messageId)
        assertNull(q.startingAt(0).interlude)
        assertEquals(emptyList<Track>(), queue(30).playNext(Track(900, 2, "x")).withoutUpNext(0).upNext)
    }

    @Test
    fun `reversed plays up the list`() {
        val q = queue(30, 20, 10).startingAt(2).ordered(QueueOrder.Reversed)
        assertEquals(1, q.following(auto = false))
        assertNull(q.startingAt(0).following(auto = false))
    }

    @Test
    fun `repeat one holds the track on its own, not on Next`() {
        val q = queue(30, 20).startingAt(0).copy(repeat = RepeatMode.One)
        assertEquals(0, q.following(auto = true))
        assertEquals(1, q.following(auto = false))
    }

    @Test
    fun `repeat all wraps round, once the whole chat is loaded`() {
        val q = queue(30, 20, 10).startingAt(2).copy(repeat = RepeatMode.All)
        assertEquals(0, q.following(auto = true))
        val partial = queue(30, 20, 10, complete = false).startingAt(2).copy(repeat = RepeatMode.All)
        assertNull("wrapped before older tracks were loaded", partial.following(auto = true))
        assertTrue(partial.needsMore())
    }

    @Test
    fun `more tracks are appended and never reshuffle the list`() {
        val q = queue(30, 20, complete = false).startingAt(1)
        val more = q.withMore(tracks(20, 10, 5), complete = true)
        assertEquals(listOf(30L, 20L, 10L, 5L), more.tracks.map { it.messageId })
        assertEquals(1, more.current)
        assertEquals(2, more.following(auto = true))
        assertFalse(more.needsMore())
    }

    @Test
    fun `shuffle starts from the playing track and covers every one`() {
        val q = queue(50, 40, 30, 20, 10).startingAt(2).ordered(QueueOrder.Shuffled, Random(7))
        assertEquals(2, q.shuffled.first())
        assertEquals((0..4).toSet(), q.shuffled.toSet())
        // The list itself is untouched: only the play order is shuffled.
        assertEquals(listOf(50L, 40L, 30L, 20L, 10L), q.tracks.map { it.messageId })
        val more = q.withMore(tracks(5, 1), complete = true, random = Random(1))
        assertEquals(q.shuffled, more.shuffled.take(5))
        assertEquals(setOf(5, 6), more.shuffled.drop(5).toSet())
    }

    @Test
    fun `a music message becomes a track, others do not`() {
        val song = ChatMessage(
            id = 9, chatId = 1, text = "", isOutgoing = false, timeLabel = "", senderName = "Lina",
            contentType = MessageContentType.Audio,
            audio = AudioContent(title = "Waves", performer = "Material Sound", durationSeconds = 200, fileId = 4)
        )
        val track = song.asTrack()!!
        assertEquals("Waves", track.title)
        assertEquals(4, track.fileId)
        assertEquals("Lina", track.senderName)
        assertNull(song.copy(audio = null).asTrack())
    }

    @Test
    fun `only a long track carries on, and not from its edges`() {
        assertNull(resumeFrom(durationSeconds = 200, savedMs = 60_000))
        assertEquals(300_000L, resumeFrom(durationSeconds = 3_600, savedMs = 300_000))
        assertNull(resumeFrom(durationSeconds = 3_600, savedMs = 3_000))
        assertNull(resumeFrom(durationSeconds = 3_600, savedMs = 3_599_000))
    }

    @Test
    fun `speed steps and comes back to normal`() {
        assertEquals(1.25f, nextMusicSpeed(1f))
        assertEquals("half speed comes after the fastest", 0.5f, nextMusicSpeed(2f))
        assertEquals(1f, nextMusicSpeed(0.75f))
        assertEquals(0.5f, MUSIC_SPEEDS.min())
        assertEquals(2f, MUSIC_SPEEDS.max())
    }
}
