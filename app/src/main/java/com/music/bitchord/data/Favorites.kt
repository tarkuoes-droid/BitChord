package com.music.bitchord.data

import android.content.Context
import android.content.SharedPreferences
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * The one favorites folder: a single on-device collection that takes a track
 * however it is played — streamed off YouTube Music or a file on this device —
 * where [OfflinePlaylists] takes only files and the account's Liked Music
 * takes only streams, and belongs to the account rather than to this device.
 *
 * A track is held by the one identity both kinds have: its
 * [Song.localUri] when it is a file, its [Song.videoId] when it is a stream
 * (see [keyOf]). The row is kept whole, as an offline playlist keeps it, so
 * the folder's page can be drawn without asking YouTube or the device for
 * anything; whether a file behind a row is still there is asked when the
 * page is read (see [com.music.bitchord.data.LocalMediaRepository.present]),
 * not by rewriting the record.
 *
 * In memory as a [StateFlow], on disk as one JSON document in its own
 * preferences, in the shape [OfflinePlaylists] keeps. Newest first: the
 * folder reads as a running list of what was last marked, not as the order
 * the tracks were found in.
 */
object Favorites {
    /**
     * Under `local:` like every other page whose tracks are kept on this
     * device, in a segment of its own — the page is a plain track listing,
     * not one of the device folders, so [isFavoritesPage] is also named in
     * the checks that keep those apart (see MainActivity's isDeviceFolder).
     */
    const val PREFIX = "local:favorites:"
    const val BROWSE_ID = PREFIX + "all"

    private const val PREF_NAME = "bitchord_favorites"
    private const val KEY_SONGS = "songs_json"

    private lateinit var prefs: SharedPreferences
    private val lock = Any()

    private val _songs = MutableStateFlow<List<Song>>(emptyList())

    /** The folder's tracks, newest first. */
    val songs: StateFlow<List<Song>> = _songs.asStateFlow()

    private val _favoriteKeys = MutableStateFlow<Set<String>>(emptySet())

    /** The [keyOf] of every favorite, for a heart to be drawn without a scan. */
    val favoriteKeys: StateFlow<Set<String>> = _favoriteKeys.asStateFlow()

    fun init(context: Context) {
        if (this::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        synchronized(lock) { publish(load()) }
    }

    fun isFavoritesPage(browseId: String?): Boolean = browseId == BROWSE_ID

    /** The identity a track is filed under: its file when it has one, else its stream. */
    fun keyOf(song: Song): String = song.localUri ?: song.videoId

    fun isFavorite(song: Song): Boolean = keyOf(song) in _favoriteKeys.value

    /** Marks or unmarks a track; returns whether it is a favorite now. */
    fun toggle(song: Song): Boolean {
        var nowFavorite = false
        mutate { list ->
            nowFavorite = keyOf(song) !in _favoriteKeys.value
            toggled(list, song, nowFavorite)
        }
        return nowFavorite
    }

    /** Files [song] at the head of the folder; a track already there stays put. */
    fun add(song: Song) {
        mutate { list -> if (keyOf(song) in _favoriteKeys.value) list else listOf(song.stored()) + list }
    }

    fun remove(song: Song) {
        mutate { list -> list.filterNot { keyOf(it) == keyOf(song) } }
    }

    /** Empties the folder. The menu's remove and the tests both reach for this. */
    fun clear() {
        mutate { emptyList() }
    }

    /**
     * [list] with [song] filed or taken out, newest first — the whole of the
     * folder's ordering rule, kept apart from the store so it can be read
     * (and tested) without a device behind it.
     */
    internal fun toggled(list: List<Song>, song: Song, favorite: Boolean): List<Song> {
        val rest = list.filterNot { keyOf(it) == keyOf(song) }
        return if (favorite) listOf(song.stored()) + rest else rest
    }

    private inline fun mutate(change: (List<Song>) -> List<Song>) {
        synchronized(lock) {
            val next = change(_songs.value)
            if (next == _songs.value) return
            publish(next)
            persist(next)
        }
    }

    /** Sets the list and the key set together, so a heart never disagrees with the page. */
    private fun publish(list: List<Song>) {
        _songs.value = list
        _favoriteKeys.value = list.mapTo(HashSet()) { keyOf(it) }
    }

    /**
     * Only what playing and drawing a row needs — the same trimming
     * [OfflinePlaylists] gives a stored row: the queue fields a song picks
     * up on its way through the player are left behind, as they describe
     * where it was played from last, not the track.
     */
    private fun Song.stored(): Song = Song(
        videoId = videoId,
        title = title,
        artist = artist,
        thumbnailUrl = thumbnailUrl,
        durationText = durationText,
        artistId = artistId,
        albumId = albumId,
        albumName = albumName,
        isVideo = isVideo,
        localUri = localUri,
        localPath = localPath,
        localDateAddedSeconds = localDateAddedSeconds,
        localDateModifiedSeconds = localDateModifiedSeconds,
        trackNumber = trackNumber,
    )

    private fun load(): List<Song> {
        val raw = prefs.getString(KEY_SONGS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { songFrom(array.getJSONObject(it)) }
        }.getOrElse {
            DebugLog.w("BitChord", "Favorites unreadable: ${it.message}")
            emptyList()
        }
    }

    private fun persist(list: List<Song>) {
        // Uninitialised only in a unit test, which is exercising the list
        // logic and has no disk to write to — the same arrangement
        // LocalPlaylistStore keeps.
        if (!this::prefs.isInitialized) return
        runCatching {
            val array = JSONArray()
            list.forEach { array.put(it.toJson()) }
            prefs.edit().putString(KEY_SONGS, array.toString()).apply()
        }.onFailure { DebugLog.w("BitChord", "Favorites not saved: ${it.message}") }
    }

    private fun Song.toJson(): JSONObject = JSONObject().apply {
        put("videoId", videoId)
        put("title", title)
        put("artist", artist)
        putOpt("thumbnailUrl", thumbnailUrl)
        putOpt("durationText", durationText)
        putOpt("artistId", artistId)
        putOpt("albumId", albumId)
        putOpt("albumName", albumName)
        put("isVideo", isVideo)
        putOpt("localUri", localUri)
        putOpt("localPath", localPath)
        localDateAddedSeconds?.let { put("added", it) }
        localDateModifiedSeconds?.let { put("modified", it) }
        trackNumber?.let { put("track", it) }
    }

    private fun songFrom(obj: JSONObject): Song? {
        fun JSONObject.text(key: String): String? = if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }
        // Unlike an offline playlist's row, a stream has no file to name it
        // by: its videoId is the identity, and a row without either is not
        // a track this folder can play or draw.
        val videoId = obj.text("videoId") ?: obj.text("localUri") ?: return null
        return Song(
            videoId = videoId,
            title = obj.optString("title"),
            artist = obj.optString("artist"),
            thumbnailUrl = obj.text("thumbnailUrl"),
            durationText = obj.text("durationText"),
            artistId = obj.text("artistId"),
            albumId = obj.text("albumId"),
            albumName = obj.text("albumName"),
            isVideo = obj.optBoolean("isVideo", false),
            localUri = obj.text("localUri"),
            localPath = obj.text("localPath"),
            localDateAddedSeconds = if (obj.has("added")) obj.getLong("added") else null,
            localDateModifiedSeconds = if (obj.has("modified")) obj.getLong("modified") else null,
            trackNumber = if (obj.has("track")) obj.getInt("track") else null,
        )
    }
}

/**
 * As the Local Music Playlists tab lists the folder and its page opens — the
 * same [LocalGroup] an offline playlist is. It keeps its heart rather than
 * borrowing the sleeve of whatever was marked last, as Liked does.
 */
fun Favorites.toGroup(title: String): LocalGroup = LocalGroup(
    browseId = BROWSE_ID,
    title = title,
    subtitle = "",
    thumbnailUrl = null,
    type = BrowseType.PLAYLIST,
    songs = songs.value,
)
