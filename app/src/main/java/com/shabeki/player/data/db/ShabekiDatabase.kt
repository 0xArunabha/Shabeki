package com.shabeki.player.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "listening_log")
data class ListeningLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String,
    val catalogNumber: String,
    val sourceType: String,
    val codecLabel: String,
    val playedAtMs: Long,
    val durationPlayedMs: Long,
    val note: String = ""
)

@Entity(tableName = "saved_ytm_tracks")
data class SavedYtmTrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val catalogNumber: String,
    val sideCode: String,
    val durationMs: Long,
    val artworkUri: String?,
    val videoId: String,
    val addedAtMs: Long
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val note: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val sourcePlatform: String = "",
    val sourceUrl: String = "",
    val importBatchId: String = "",
    val lastSyncedAtMs: Long = 0L
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackId"]
)
data class PlaylistTrackEntity(
    val playlistId: String,
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String,
    val catalogNumber: String,
    val sideCode: String,
    val durationMs: Long,
    val sourceType: String,
    val mediaUri: String,
    val artworkUri: String?,
    val localCoverRes: String?,
    val albumId: Long?,
    val folderName: String,
    val codecLabel: String,
    val ytmVideoId: String?,
    val positionIndex: Int,
    val addedAtMs: Long
)

@Entity(tableName = "favorite_tracks")
data class FavoriteTrackEntity(
    @PrimaryKey val trackId: String,
    val favoritedAtMs: Long
)

@Entity(tableName = "cached_ytm_audio")
data class CachedYtmAudioEntity(
    @PrimaryKey val videoId: String,
    val trackId: String,
    val title: String,
    val artist: String,
    val localFilePath: String,
    val fileSizeBytes: Long,
    val codecLabel: String,
    val cachedAtMs: Long,
    val lastAccessedMs: Long
)

@Entity(tableName = "saved_hires_tracks")
data class SavedHiResTrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val catalogNumber: String,
    val sideCode: String,
    val durationMs: Long,
    val mediaUri: String,
    val artworkUri: String?,
    val codecLabel: String,
    val yearLabel: String,
    val linerNote: String,
    val addedAtMs: Long
)

@Entity(tableName = "saved_books")
data class SavedBookEntity(
    @PrimaryKey val id: String,
    val archiveId: String?,
    val title: String,
    val author: String,
    val mediaType: String,
    val description: String,
    val coverUri: String?,
    val yearLabel: String,
    val language: String,
    val sourceFormat: String,
    val downloadUrl: String?,
    val localFilePath: String?,
    val externalUrl: String? = null,
    val availabilityNote: String = "",
    val chapterCount: Int,
    val chaptersJson: String,
    val totalDurationMs: Long,
    val fileSizeBytes: Long,
    val narrator: String,
    val addedAtMs: Long
)

@Entity(tableName = "book_progress")
data class BookProgressEntity(
    @PrimaryKey val bookId: String,
    val chapterIndex: Int,
    val scrollOffset: Int,
    val positionMs: Long,
    val progressFraction: Float,
    val isFinished: Boolean = false,
    val totalWords: Int = 0,
    val updatedAtMs: Long
)

@Entity(
    tableName = "book_bookmarks",
    primaryKeys = ["bookId", "chapterIndex", "scrollOffset"]
)
data class BookBookmarkEntity(
    val bookId: String,
    val chapterIndex: Int,
    val scrollOffset: Int,
    val chapterTitle: String,
    val excerpt: String,
    val createdAtMs: Long
)

@Entity(tableName = "book_highlights")
data class BookHighlightEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val bookId: String,
    val chapterIndex: Int,
    /** Same coordinate as ReadingPosition.item: 0 is chapter title, n is paragraph n - 1. */
    val itemIndex: Int,
    val startChar: Int,
    val endChar: Int,
    val endItemIndex: Int = itemIndex,
    val colorId: String = "YELLOW",
    val selectedText: String,
    val note: String = "",
    val chapterTitle: String = "",
    val createdAtMs: Long,
    val updatedAtMs: Long
)

@Entity(tableName = "book_shelves")
data class BookShelfEntity(
    @PrimaryKey val id: String,
    val name: String,
    val note: String,
    val createdAtMs: Long,
    val updatedAtMs: Long
)

@Entity(
    tableName = "book_shelf_items",
    primaryKeys = ["shelfId", "bookId"]
)
data class BookShelfItemEntity(
    val shelfId: String,
    val bookId: String,
    val title: String,
    val author: String,
    val mediaType: String,
    val coverUri: String?,
    val yearLabel: String,
    val language: String,
    val sourceFormat: String,
    val archiveId: String?,
    val downloadUrl: String?,
    val positionIndex: Int,
    val addedAtMs: Long
)

@Entity(tableName = "daily_reading_stats")
data class DailyReadingEntity(
    @PrimaryKey val dateIso: String,
    val readingSeconds: Long,
    val wordsRead: Long = 0L,
    val updatedAtMs: Long
)

@Entity(
    tableName = "related_song_map",
    primaryKeys = ["seedTrackId", "relatedTrackId"]
)
data class RelatedSongEntity(
    val seedTrackId: String,
    val relatedTrackId: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val sourceType: String,
    val mediaUri: String,
    val artworkUri: String?,
    val ytmVideoId: String?,
    val artistBrowseId: String?,
    val cachedAtMs: Long
)

@Entity(tableName = "track_lyrics")
data class TrackLyricsEntity(
    @PrimaryKey val trackId: String,
    val sourceLabel: String,
    val isSynced: Boolean,
    val linesJson: String,
    val offsetMs: Long = 0L,
    val isUserEdited: Boolean = false,
    val updatedAtMs: Long
)

data class ForgottenFavoriteRow(
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String,
    val sourceType: String,
    val oldPlayMs: Long
)

@Dao
interface ListeningLogDao {
    @Query("SELECT * FROM listening_log ORDER BY playedAtMs DESC LIMIT 100")
    fun observeRecentLogs(): Flow<List<ListeningLogEntity>>

    /** Every play that began in [startMs, endMs), oldest first. */
    @Query("SELECT * FROM listening_log WHERE playedAtMs >= :startMs AND playedAtMs < :endMs ORDER BY playedAtMs ASC")
    fun observeLogsBetween(startMs: Long, endMs: Long): Flow<List<ListeningLogEntity>>

    /** How long music was playing in [startMs, endMs). Audiobooks are logged too, and left out. */
    @Query(
        "SELECT COALESCE(SUM(durationPlayedMs), 0) FROM listening_log " +
            "WHERE playedAtMs >= :startMs AND playedAtMs < :endMs AND sourceType != 'AUDIOBOOK'"
    )
    suspend fun listeningMsBetween(startMs: Long, endMs: Long): Long

    @Query("SELECT * FROM listening_log ORDER BY playedAtMs DESC")
    suspend fun getAllLogsOnce(): List<ListeningLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(entry: ListeningLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLogReturningId(entry: ListeningLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllLogs(entries: List<ListeningLogEntity>)

    @Query("UPDATE listening_log SET note = :note WHERE id = :id")
    suspend fun updateNote(id: Long, note: String)

    @Query("UPDATE listening_log SET durationPlayedMs = :durationPlayedMs WHERE id = :id")
    suspend fun updateDurationPlayed(id: Long, durationPlayedMs: Long)

    @Query(
        """
        SELECT old_t.trackId AS trackId,
               old_t.title AS title,
               old_t.artist AS artist,
               old_t.album AS album,
               old_t.sourceType AS sourceType,
               old_t.oldPlayMs AS oldPlayMs
        FROM (
            SELECT trackId,
                   MAX(title) AS title,
                   MAX(artist) AS artist,
                   MAX(album) AS album,
                   MAX(sourceType) AS sourceType,
                   SUM(durationPlayedMs) AS oldPlayMs
            FROM listening_log
            WHERE playedAtMs < :cutoffMs AND sourceType != 'AUDIOBOOK'
            GROUP BY trackId
        ) AS old_t
        LEFT JOIN (
            SELECT trackId, SUM(durationPlayedMs) AS newPlayMs
            FROM listening_log
            WHERE playedAtMs >= :cutoffMs AND sourceType != 'AUDIOBOOK'
            GROUP BY trackId
        ) AS new_t ON old_t.trackId = new_t.trackId
        WHERE (0.2 * old_t.oldPlayMs) > COALESCE(new_t.newPlayMs, 0)
          AND old_t.oldPlayMs >= :minOldPlayMs
        ORDER BY old_t.oldPlayMs DESC
        LIMIT :limit
        """
    )
    suspend fun queryForgottenFavorites(
        cutoffMs: Long,
        minOldPlayMs: Long = 60_000L,
        limit: Int = 60
    ): List<ForgottenFavoriteRow>

    @Query("DELETE FROM listening_log")
    suspend fun clearAll()
}

@Dao
interface RelatedSongDao {
    @Query("SELECT * FROM related_song_map WHERE seedTrackId = :seedTrackId ORDER BY cachedAtMs DESC LIMIT :limit")
    suspend fun getForSeedOnce(seedTrackId: String, limit: Int = 24): List<RelatedSongEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(items: List<RelatedSongEntity>)

    @Query("DELETE FROM related_song_map WHERE cachedAtMs < :olderThanMs")
    suspend fun pruneOlderThan(olderThanMs: Long)
}

@Dao
interface SavedYtmTrackDao {
    @Query("SELECT * FROM saved_ytm_tracks ORDER BY addedAtMs DESC")
    fun observeSavedTracks(): Flow<List<SavedYtmTrackEntity>>

    @Query("SELECT * FROM saved_ytm_tracks ORDER BY addedAtMs DESC")
    suspend fun getAllSavedOnce(): List<SavedYtmTrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrack(track: SavedYtmTrackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tracks: List<SavedYtmTrackEntity>)

    @Query("DELETE FROM saved_ytm_tracks WHERE id = :id")
    suspend fun deleteTrack(id: String)
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY updatedAtMs DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists ORDER BY updatedAtMs DESC")
    suspend fun getPlaylistsOnce(): List<PlaylistEntity>

    @Query("SELECT * FROM playlist_tracks ORDER BY positionIndex ASC, addedAtMs ASC")
    fun observeAllPlaylistTracks(): Flow<List<PlaylistTrackEntity>>

    @Query("SELECT * FROM playlist_tracks ORDER BY positionIndex ASC, addedAtMs ASC")
    suspend fun getAllPlaylistTracksOnce(): List<PlaylistTrackEntity>

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY positionIndex ASC, addedAtMs ASC")
    suspend fun getTracksForPlaylistOnce(playlistId: String): List<PlaylistTrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Query("UPDATE playlists SET name = :name, note = :note, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun updatePlaylistMeta(id: String, name: String, note: String, updatedAtMs: Long)

    @Query("UPDATE playlists SET lastSyncedAtMs = :lastSyncedAtMs, sourceUrl = :sourceUrl, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun updatePlaylistSyncMeta(id: String, sourceUrl: String, lastSyncedAtMs: Long, updatedAtMs: Long)

    @Query("SELECT * FROM playlists WHERE sourcePlatform = :platform ORDER BY updatedAtMs DESC")
    suspend fun getPlaylistsBySourceOnce(platform: String): List<PlaylistEntity>

    @Query("SELECT * FROM playlists WHERE sourcePlatform != '' ORDER BY updatedAtMs DESC")
    suspend fun getImportedPlaylistsOnce(): List<PlaylistEntity>

    @Query("SELECT * FROM playlists WHERE importBatchId = :batchId")
    suspend fun getPlaylistsByBatchOnce(batchId: String): List<PlaylistEntity>

    @Query("UPDATE playlists SET updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun touchPlaylist(id: String, updatedAtMs: Long)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: String)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun deleteTracksForPlaylist(playlistId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylistTrack(item: PlaylistTrackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllPlaylistTracks(items: List<PlaylistTrackEntity>)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun deletePlaylistTrack(playlistId: String, trackId: String)

    @Transaction
    suspend fun replacePlaylistTracks(playlistId: String, items: List<PlaylistTrackEntity>) {
        deleteTracksForPlaylist(playlistId)
        if (items.isNotEmpty()) {
            insertAllPlaylistTracks(items)
        }
        touchPlaylist(playlistId, System.currentTimeMillis())
    }
}

@Dao
interface FavoriteTrackDao {
    @Query("SELECT trackId FROM favorite_tracks ORDER BY favoritedAtMs DESC")
    fun observeFavoriteIds(): Flow<List<String>>

    @Query("SELECT * FROM favorite_tracks ORDER BY favoritedAtMs DESC")
    suspend fun getAllFavoritesOnce(): List<FavoriteTrackEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_tracks WHERE trackId = :trackId)")
    suspend fun isFavorite(trackId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFavorite(entry: FavoriteTrackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<FavoriteTrackEntity>)

    @Query("DELETE FROM favorite_tracks WHERE trackId = :trackId")
    suspend fun deleteFavorite(trackId: String)
}

@Dao
interface CachedYtmAudioDao {
    @Query("SELECT * FROM cached_ytm_audio ORDER BY lastAccessedMs DESC")
    fun observeAllCached(): Flow<List<CachedYtmAudioEntity>>

    @Query("SELECT * FROM cached_ytm_audio ORDER BY lastAccessedMs ASC")
    suspend fun getAllOldestFirstOnce(): List<CachedYtmAudioEntity>

    @Query("SELECT * FROM cached_ytm_audio WHERE videoId = :videoId LIMIT 1")
    suspend fun getByVideoId(videoId: String): CachedYtmAudioEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCached(entry: CachedYtmAudioEntity)

    @Query("UPDATE cached_ytm_audio SET lastAccessedMs = :nowMs WHERE videoId = :videoId")
    suspend fun touchLastAccessed(videoId: String, nowMs: Long)

    @Query("DELETE FROM cached_ytm_audio WHERE videoId = :videoId")
    suspend fun deleteByVideoId(videoId: String)

    @Query("DELETE FROM cached_ytm_audio")
    suspend fun clearAll()
}

@Dao
interface SavedHiResTrackDao {
    @Query("SELECT * FROM saved_hires_tracks ORDER BY addedAtMs DESC")
    fun observeSavedTracks(): Flow<List<SavedHiResTrackEntity>>

    @Query("SELECT * FROM saved_hires_tracks ORDER BY addedAtMs DESC")
    suspend fun getAllSavedOnce(): List<SavedHiResTrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrack(track: SavedHiResTrackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tracks: List<SavedHiResTrackEntity>)

    @Query("DELETE FROM saved_hires_tracks WHERE id = :id")
    suspend fun deleteTrack(id: String)
}

@Dao
interface SavedBookDao {
    @Query("SELECT * FROM saved_books ORDER BY addedAtMs DESC")
    fun observeSavedBooks(): Flow<List<SavedBookEntity>>

    @Query("SELECT * FROM saved_books WHERE id = :id LIMIT 1")
    suspend fun getBookOnce(id: String): SavedBookEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBook(book: SavedBookEntity)

    @Query("UPDATE saved_books SET localFilePath = :localPath WHERE id = :id")
    suspend fun updateLocalPath(id: String, localPath: String?)

    @Query("DELETE FROM saved_books WHERE id = :id")
    suspend fun deleteBook(id: String)
}

@Dao
interface BookProgressDao {
    @Query("SELECT * FROM book_progress ORDER BY updatedAtMs DESC")
    fun observeAllProgress(): Flow<List<BookProgressEntity>>

    @Query("SELECT * FROM book_progress WHERE bookId = :bookId LIMIT 1")
    suspend fun getProgressOnce(bookId: String): BookProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(progress: BookProgressEntity)

    @Query("SELECT * FROM book_bookmarks ORDER BY createdAtMs DESC")
    fun observeAllBookmarks(): Flow<List<BookBookmarkEntity>>

    @Query("SELECT * FROM book_bookmarks WHERE bookId = :bookId ORDER BY createdAtMs DESC")
    fun observeBookmarksForBook(bookId: String): Flow<List<BookBookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: BookBookmarkEntity)

    @Query("DELETE FROM book_bookmarks WHERE bookId = :bookId AND chapterIndex = :chapterIndex AND scrollOffset = :scrollOffset")
    suspend fun deleteBookmark(bookId: String, chapterIndex: Int, scrollOffset: Int)
}

@Dao
interface BookHighlightDao {
    @Query("SELECT * FROM book_highlights WHERE bookId = :bookId ORDER BY chapterIndex ASC, itemIndex ASC, startChar ASC")
    fun observeHighlightsForBook(bookId: String): Flow<List<BookHighlightEntity>>

    @Query("SELECT * FROM book_highlights WHERE bookId = :bookId ORDER BY chapterIndex ASC, itemIndex ASC, startChar ASC")
    suspend fun getHighlightsForBookOnce(bookId: String): List<BookHighlightEntity>

    @Query("SELECT * FROM book_highlights ORDER BY updatedAtMs DESC, createdAtMs DESC")
    fun observeAllHighlights(): Flow<List<BookHighlightEntity>>

    @Query("SELECT * FROM book_highlights ORDER BY createdAtMs ASC")
    suspend fun getAllHighlightsOnce(): List<BookHighlightEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHighlight(highlight: BookHighlightEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllHighlights(highlights: List<BookHighlightEntity>)

    @Query("UPDATE book_highlights SET note = :note, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun updateNote(id: Long, note: String, updatedAtMs: Long)

    @Query("UPDATE book_highlights SET colorId = :colorId, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun updateColor(id: Long, colorId: String, updatedAtMs: Long)

    @Query("DELETE FROM book_highlights WHERE id = :id")
    suspend fun deleteHighlight(id: Long)
}

@Dao
interface BookShelfDao {
    @Query("SELECT * FROM book_shelves ORDER BY updatedAtMs DESC")
    fun observeShelves(): Flow<List<BookShelfEntity>>

    @Query("SELECT * FROM book_shelves ORDER BY updatedAtMs DESC")
    suspend fun getShelvesOnce(): List<BookShelfEntity>

    @Query("SELECT * FROM book_shelf_items ORDER BY positionIndex ASC, addedAtMs ASC")
    fun observeAllShelfItems(): Flow<List<BookShelfItemEntity>>

    @Query("SELECT * FROM book_shelf_items ORDER BY positionIndex ASC, addedAtMs ASC")
    suspend fun getAllShelfItemsOnce(): List<BookShelfItemEntity>

    @Query("SELECT * FROM book_shelf_items WHERE shelfId = :shelfId ORDER BY positionIndex ASC, addedAtMs ASC")
    suspend fun getItemsForShelfOnce(shelfId: String): List<BookShelfItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertShelf(shelf: BookShelfEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllShelves(shelves: List<BookShelfEntity>)

    @Query("UPDATE book_shelves SET name = :name, note = :note, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun updateShelfMeta(id: String, name: String, note: String, updatedAtMs: Long)

    @Query("UPDATE book_shelves SET updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun touchShelf(id: String, updatedAtMs: Long)

    @Query("DELETE FROM book_shelves WHERE id = :id")
    suspend fun deleteShelfById(id: String)

    @Query("DELETE FROM book_shelf_items WHERE shelfId = :shelfId")
    suspend fun deleteItemsForShelf(shelfId: String)

    @Transaction
    suspend fun deleteShelf(id: String) {
        deleteItemsForShelf(id)
        deleteShelfById(id)
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(item: BookShelfItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllItems(items: List<BookShelfItemEntity>)

    @Query("DELETE FROM book_shelf_items WHERE shelfId = :shelfId AND bookId = :bookId")
    suspend fun deleteItem(shelfId: String, bookId: String)

    @Query("UPDATE book_shelf_items SET positionIndex = :positionIndex WHERE shelfId = :shelfId AND bookId = :bookId")
    suspend fun updateItemPosition(shelfId: String, bookId: String, positionIndex: Int)
}

@Dao
interface DailyReadingDao {
    @Query("SELECT * FROM daily_reading_stats ORDER BY dateIso DESC")
    fun observeDailyStats(): Flow<List<DailyReadingEntity>>

    @Query("SELECT * FROM daily_reading_stats WHERE dateIso = :dateIso LIMIT 1")
    suspend fun getByDateOnce(dateIso: String): DailyReadingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: DailyReadingEntity)
}

@Dao
interface TrackLyricsDao {
    @Query("SELECT * FROM track_lyrics WHERE trackId = :trackId LIMIT 1")
    suspend fun getForTrackOnce(trackId: String): TrackLyricsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: TrackLyricsEntity)

    @Query("UPDATE track_lyrics SET offsetMs = :offsetMs, updatedAtMs = :updatedAtMs WHERE trackId = :trackId")
    suspend fun updateOffset(trackId: String, offsetMs: Long, updatedAtMs: Long)

    @Query("DELETE FROM track_lyrics WHERE trackId = :trackId")
    suspend fun deleteForTrack(trackId: String)
}

private val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS playlists (
                id TEXT NOT NULL PRIMARY KEY,
                name TEXT NOT NULL,
                note TEXT NOT NULL,
                createdAtMs INTEGER NOT NULL,
                updatedAtMs INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS playlist_tracks (
                playlistId TEXT NOT NULL,
                trackId TEXT NOT NULL,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                album TEXT NOT NULL,
                catalogNumber TEXT NOT NULL,
                sideCode TEXT NOT NULL,
                durationMs INTEGER NOT NULL,
                sourceType TEXT NOT NULL,
                mediaUri TEXT NOT NULL,
                artworkUri TEXT,
                localCoverRes TEXT,
                albumId INTEGER,
                folderName TEXT NOT NULL,
                codecLabel TEXT NOT NULL,
                ytmVideoId TEXT,
                positionIndex INTEGER NOT NULL,
                addedAtMs INTEGER NOT NULL,
                PRIMARY KEY(playlistId, trackId)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS favorite_tracks (
                trackId TEXT NOT NULL PRIMARY KEY,
                favoritedAtMs INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS cached_ytm_audio (
                videoId TEXT NOT NULL PRIMARY KEY,
                trackId TEXT NOT NULL,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                localFilePath TEXT NOT NULL,
                fileSizeBytes INTEGER NOT NULL,
                codecLabel TEXT NOT NULL,
                cachedAtMs INTEGER NOT NULL,
                lastAccessedMs INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }
}

private val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS saved_hires_tracks (
                id TEXT NOT NULL PRIMARY KEY,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                album TEXT NOT NULL,
                catalogNumber TEXT NOT NULL,
                sideCode TEXT NOT NULL,
                durationMs INTEGER NOT NULL,
                mediaUri TEXT NOT NULL,
                artworkUri TEXT,
                codecLabel TEXT NOT NULL,
                yearLabel TEXT NOT NULL,
                linerNote TEXT NOT NULL,
                addedAtMs INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }
}

private val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS saved_books (
                id TEXT NOT NULL PRIMARY KEY,
                archiveId TEXT,
                title TEXT NOT NULL,
                author TEXT NOT NULL,
                mediaType TEXT NOT NULL,
                description TEXT NOT NULL,
                coverUri TEXT,
                yearLabel TEXT NOT NULL,
                language TEXT NOT NULL,
                sourceFormat TEXT NOT NULL,
                downloadUrl TEXT,
                localFilePath TEXT,
                chapterCount INTEGER NOT NULL,
                chaptersJson TEXT NOT NULL,
                totalDurationMs INTEGER NOT NULL,
                fileSizeBytes INTEGER NOT NULL,
                narrator TEXT NOT NULL,
                addedAtMs INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS book_progress (
                bookId TEXT NOT NULL PRIMARY KEY,
                chapterIndex INTEGER NOT NULL,
                scrollOffset INTEGER NOT NULL,
                positionMs INTEGER NOT NULL,
                progressFraction REAL NOT NULL,
                updatedAtMs INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS book_bookmarks (
                bookId TEXT NOT NULL,
                chapterIndex INTEGER NOT NULL,
                scrollOffset INTEGER NOT NULL,
                chapterTitle TEXT NOT NULL,
                excerpt TEXT NOT NULL,
                createdAtMs INTEGER NOT NULL,
                PRIMARY KEY(bookId, chapterIndex, scrollOffset)
            )
            """.trimIndent()
        )
    }
}

private val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE saved_books ADD COLUMN externalUrl TEXT")
        db.execSQL("ALTER TABLE saved_books ADD COLUMN availabilityNote TEXT NOT NULL DEFAULT ''")
    }
}

private val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE book_progress ADD COLUMN isFinished INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE book_progress ADD COLUMN totalWords INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS book_highlights (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                bookId TEXT NOT NULL,
                chapterIndex INTEGER NOT NULL,
                itemIndex INTEGER NOT NULL,
                startChar INTEGER NOT NULL,
                endChar INTEGER NOT NULL,
                endItemIndex INTEGER NOT NULL,
                colorId TEXT NOT NULL,
                selectedText TEXT NOT NULL,
                note TEXT NOT NULL,
                chapterTitle TEXT NOT NULL,
                createdAtMs INTEGER NOT NULL,
                updatedAtMs INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS daily_reading_stats (
                dateIso TEXT NOT NULL PRIMARY KEY,
                readingSeconds INTEGER NOT NULL,
                wordsRead INTEGER NOT NULL,
                updatedAtMs INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }
}

private val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS related_song_map (
                seedTrackId TEXT NOT NULL,
                relatedTrackId TEXT NOT NULL,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                album TEXT NOT NULL,
                durationMs INTEGER NOT NULL,
                sourceType TEXT NOT NULL,
                mediaUri TEXT NOT NULL,
                artworkUri TEXT,
                ytmVideoId TEXT,
                artistBrowseId TEXT,
                cachedAtMs INTEGER NOT NULL,
                PRIMARY KEY(seedTrackId, relatedTrackId)
            )
            """.trimIndent()
        )
    }
}

private val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE playlists ADD COLUMN sourcePlatform TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE playlists ADD COLUMN sourceUrl TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE playlists ADD COLUMN importBatchId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE playlists ADD COLUMN lastSyncedAtMs INTEGER NOT NULL DEFAULT 0")
    }
}

private val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS track_lyrics (
                trackId TEXT NOT NULL PRIMARY KEY,
                sourceLabel TEXT NOT NULL,
                isSynced INTEGER NOT NULL,
                linesJson TEXT NOT NULL,
                offsetMs INTEGER NOT NULL DEFAULT 0,
                isUserEdited INTEGER NOT NULL DEFAULT 0,
                updatedAtMs INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }
}

private val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS book_shelves (
                id TEXT NOT NULL PRIMARY KEY,
                name TEXT NOT NULL,
                note TEXT NOT NULL,
                createdAtMs INTEGER NOT NULL,
                updatedAtMs INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS book_shelf_items (
                shelfId TEXT NOT NULL,
                bookId TEXT NOT NULL,
                title TEXT NOT NULL,
                author TEXT NOT NULL,
                mediaType TEXT NOT NULL,
                coverUri TEXT,
                yearLabel TEXT NOT NULL,
                language TEXT NOT NULL,
                sourceFormat TEXT NOT NULL,
                archiveId TEXT,
                downloadUrl TEXT,
                positionIndex INTEGER NOT NULL,
                addedAtMs INTEGER NOT NULL,
                PRIMARY KEY(shelfId, bookId)
            )
            """.trimIndent()
        )
    }
}

@Database(
    entities = [
        ListeningLogEntity::class,
        SavedYtmTrackEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        FavoriteTrackEntity::class,
        CachedYtmAudioEntity::class,
        SavedHiResTrackEntity::class,
        SavedBookEntity::class,
        BookProgressEntity::class,
        BookBookmarkEntity::class,
        BookHighlightEntity::class,
        BookShelfEntity::class,
        BookShelfItemEntity::class,
        DailyReadingEntity::class,
        RelatedSongEntity::class,
        TrackLyricsEntity::class
    ],
    version = 10,
    exportSchema = true
)
abstract class ShabekiDatabase : RoomDatabase() {
    abstract fun listeningLogDao(): ListeningLogDao
    abstract fun savedYtmTrackDao(): SavedYtmTrackDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun favoriteTrackDao(): FavoriteTrackDao
    abstract fun cachedYtmAudioDao(): CachedYtmAudioDao
    abstract fun savedHiResTrackDao(): SavedHiResTrackDao
    abstract fun savedBookDao(): SavedBookDao
    abstract fun bookProgressDao(): BookProgressDao
    abstract fun bookHighlightDao(): BookHighlightDao
    abstract fun bookShelfDao(): BookShelfDao
    abstract fun dailyReadingDao(): DailyReadingDao
    abstract fun relatedSongDao(): RelatedSongDao
    abstract fun trackLyricsDao(): TrackLyricsDao

    companion object {
        internal val ALL_MIGRATIONS = arrayOf(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10
        )

        @Volatile
        private var instance: ShabekiDatabase? = null

        fun get(context: Context): ShabekiDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ShabekiDatabase::class.java,
                    "kissa_archive.db"
                )
                    .addMigrations(*ALL_MIGRATIONS)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
