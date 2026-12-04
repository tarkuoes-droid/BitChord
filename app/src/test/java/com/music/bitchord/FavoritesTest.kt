package com.music.bitchord

import com.music.bitchord.data.Favorites
import com.music.bitchord.data.model.Song
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The favorites folder behind the Favorite Music page: one on-device
 * collection that files a stream and a device file alike, where the
 * offline Liked playlist takes only files and the account's Liked Music
 * takes only streams. Exercised through the store's in-memory state, as
 * [LocalPlaylistRemoveSongTest] exercises its store — persistence is the
 * framework's business and is not what these are checking.
 */
class FavoritesTest {

    @After
    fun tearDown() = Favorites.clear()

    /** A streamed track: a YouTube identity and no file behind it. */
    private fun stream(id: String) = Song(videoId = id, title = id, artist = "A", thumbnailUrl = null)

    /** A device file: its identity is the file, whatever id the row carries. */
    private fun file(uri: String) = Song(
        videoId = uri,
        title = uri,
        artist = "A",
        thumbnailUrl = null,
        localUri = uri,
        localPath = "/music/$uri",
    )

    private fun keys() = Favorites.songs.value.map { Favorites.keyOf(it) }

    @Test
    fun `a stream is filed under its videoId and a file under its uri`() {
        assertEquals("v1", Favorites.keyOf(stream("v1")))
        assertEquals("content://media/1", Favorites.keyOf(file("content://media/1")))
    }

    @Test
    fun `toggle files a stream and takes it back out`() {
        assertTrue(Favorites.toggle(stream("v1")))
        assertTrue(Favorites.isFavorite(stream("v1")))
        assertEquals(listOf("v1"), keys())

        assertFalse(Favorites.toggle(stream("v1")))
        assertFalse(Favorites.isFavorite(stream("v1")))
        assertTrue(Favorites.songs.value.isEmpty())
    }

    @Test
    fun `toggle files a device file the same way`() {
        val song = file("content://media/7")
        assertTrue(Favorites.toggle(song))
        assertTrue(Favorites.isFavorite(song))
        assertEquals(listOf("content://media/7"), keys())
        assertEquals(setOf("content://media/7"), Favorites.favoriteKeys.value)
    }

    @Test
    fun `streams and files share the one folder, newest first`() {
        Favorites.toggle(stream("old"))
        Favorites.toggle(file("content://media/2"))
        Favorites.toggle(stream("new"))
        assertEquals(listOf("new", "content://media/2", "old"), keys())
    }

    @Test
    fun `marking a track again moves it to the head rather than filing it twice`() {
        Favorites.add(stream("a"))
        Favorites.add(stream("b"))
        Favorites.toggle(stream("a"))
        Favorites.toggle(stream("a"))
        assertEquals(listOf("a", "b"), keys())
    }

    @Test
    fun `adding a track already filed changes nothing`() {
        Favorites.add(stream("a"))
        Favorites.add(stream("a"))
        assertEquals(listOf("a"), keys())
    }

    @Test
    fun `remove takes out only the named track`() {
        Favorites.add(stream("a"))
        Favorites.add(file("content://media/3"))
        Favorites.add(stream("c"))
        Favorites.remove(file("content://media/3"))
        assertEquals(listOf("c", "a"), keys())
        assertFalse(Favorites.isFavorite(file("content://media/3")))
    }

    @Test
    fun `a stored row keeps what playing it needs and drops the queue fields`() {
        val queued = stream("v9").copy(queueEntryId = "entry-1", radioName = "Radio")
        Favorites.add(queued)
        val stored = Favorites.songs.value.single()
        assertEquals("v9", stored.videoId)
        assertEquals(null, stored.queueEntryId)
        assertEquals(null, stored.radioName)
    }
}
