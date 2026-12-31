package com.dwerbam.pixeltape.data

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "sources")
data class SourceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val protocol: String, // WEBDAV | SFTP
    val url: String,
    val user: String,
    val pass: String,
    val remotePath: String,
    val bridgeUrl: String,
    val bridgeToken: String,
    val sftpHost: String,
    val sftpPort: Int,
    val sftpUser: String,
    val sftpPassword: String,
    val sftpKeyPath: String,
    val sftpRemotePath: String,
    val sortOrder: Int
) {
    fun toSource() = Source(
        id = id, name = name,
        protocol = if (protocol == "SFTP") Protocol.SFTP else Protocol.WEBDAV,
        url = url, user = user, pass = pass, remotePath = remotePath,
        bridgeUrl = bridgeUrl, bridgeToken = bridgeToken,
        sftpHost = sftpHost, sftpPort = sftpPort, sftpUser = sftpUser,
        sftpPassword = sftpPassword, sftpKeyPath = sftpKeyPath, sftpRemotePath = sftpRemotePath
    )
    companion object {
        fun from(s: Source, order: Int) = SourceEntity(
            id = s.id, name = s.name, protocol = s.protocol.name,
            url = s.url, user = s.user, pass = s.pass, remotePath = s.remotePath,
            bridgeUrl = s.bridgeUrl, bridgeToken = s.bridgeToken,
            sftpHost = s.sftpHost, sftpPort = s.sftpPort, sftpUser = s.sftpUser,
            sftpPassword = s.sftpPassword, sftpKeyPath = s.sftpKeyPath,
            sftpRemotePath = s.sftpRemotePath, sortOrder = order
        )
    }
}

@Entity(tableName = "local_tracks")
data class LocalTrackEntity(
    @PrimaryKey val id: String,          // sourceId|remotePath (o legado server|path)
    val name: String,
    val remotePath: String,
    val server: String = "",
    val sourceId: String = "",
    val sourceName: String = "",
    val ext: String = "",
    val size: Long = 0,
    val storage: String,                 // fs | cache
    val treeUri: String = "",            // uri SAF si storage=fs
    val cachePath: String = "",          // ruta temporal si storage=cache
    val addedAt: Long = 0
)

@Entity(tableName = "dl_jobs")
data class DlJobEntity(
    @PrimaryKey val id: String,
    val kind: String,                    // track | folder | playlist
    val label: String,
    val groupPath: String? = null,
    val status: String,                  // queued|running|paused|done|error|cancelled
    val createdAt: Long,
    val updatedAt: Long,
    val error: String? = null
)

@Entity(tableName = "dl_items")
data class DlItemEntity(
    @PrimaryKey val id: String,          // jobId|localId
    val jobId: String,
    val seq: Int,
    val localId: String,
    val name: String,
    val remotePath: String,
    val fullPath: String,
    val ext: String = "",
    val size: Long? = null,
    val sourceId: String = "",
    val sourceName: String = "",
    val status: String,                  // queued|running|done|error
    val received: Long = 0,
    val dlFilePath: String = "",         // temporal en disco
    val retries: Int = 0,
    val error: String? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0
)

@Dao
interface PixelDao {
    @Query("SELECT * FROM sources ORDER BY sortOrder ASC")
    fun observeSources(): Flow<List<SourceEntity>>
    @Query("SELECT * FROM sources ORDER BY sortOrder ASC")
    suspend fun getSourcesOnce(): List<SourceEntity>
    @Upsert suspend fun upsertSource(s: SourceEntity)
    @Query("DELETE FROM sources WHERE id = :id") suspend fun deleteSource(id: String)
    @Query("DELETE FROM sources") suspend fun clearSources()

    @Query("SELECT * FROM local_tracks ORDER BY remotePath ASC")
    fun observeTracks(): Flow<List<LocalTrackEntity>>
    @Query("SELECT * FROM local_tracks ORDER BY remotePath ASC")
    suspend fun getTracksOnce(): List<LocalTrackEntity>
    @Upsert suspend fun upsertTrack(t: LocalTrackEntity)
    @Query("DELETE FROM local_tracks WHERE id = :id") suspend fun deleteTrack(id: String)
    @Query("DELETE FROM local_tracks") suspend fun clearTracks()

    @Query("SELECT * FROM dl_jobs ORDER BY createdAt DESC")
    fun observeJobs(): Flow<List<DlJobEntity>>
    @Query("SELECT * FROM dl_items ORDER BY seq ASC")
    fun observeItems(): Flow<List<DlItemEntity>>
    @Query("SELECT * FROM dl_jobs ORDER BY createdAt DESC")
    suspend fun getJobsOnce(): List<DlJobEntity>
    @Query("SELECT * FROM dl_items WHERE jobId = :jobId ORDER BY seq ASC")
    suspend fun getItemsForJob(jobId: String): List<DlItemEntity>
    @Upsert suspend fun upsertJob(j: DlJobEntity)
    @Upsert suspend fun upsertItem(i: DlItemEntity)
    @Query("DELETE FROM dl_jobs WHERE id = :id") suspend fun deleteJob(id: String)
    @Query("DELETE FROM dl_items WHERE jobId = :jobId") suspend fun deleteItemsOf(jobId: String)

    // Podcasts (F1)
    @Query("SELECT * FROM podcast_feeds ORDER BY title ASC")
    fun observePodcastFeeds(): Flow<List<PodcastFeedEntity>>
    @Query("SELECT * FROM podcast_feeds ORDER BY title ASC")
    suspend fun getPodcastFeedsOnce(): List<PodcastFeedEntity>
    @Query("SELECT * FROM podcast_feeds WHERE id = :id")
    suspend fun getPodcastFeed(id: String): PodcastFeedEntity?
    @Upsert suspend fun upsertPodcastFeed(f: PodcastFeedEntity)
    @Query("DELETE FROM podcast_feeds WHERE id = :id") suspend fun deletePodcastFeed(id: String)
    @Query("DELETE FROM podcast_episodes WHERE feedId = :feedId") suspend fun deletePodcastEpisodesOf(feedId: String)

    @Query("SELECT * FROM podcast_episodes WHERE feedId = :feedId ORDER BY pubDateMs DESC, firstSeenAt DESC")
    fun observePodcastEpisodes(feedId: String): Flow<List<PodcastEpisodeEntity>>
    @Query("SELECT * FROM podcast_episodes WHERE feedId = :feedId ORDER BY pubDateMs DESC, firstSeenAt DESC")
    suspend fun getPodcastEpisodesOf(feedId: String): List<PodcastEpisodeEntity>
    @Query("SELECT * FROM podcast_episodes ORDER BY pubDateMs DESC")
    suspend fun getAllPodcastEpisodesOnce(): List<PodcastEpisodeEntity>
    @Query("SELECT * FROM podcast_episodes WHERE episodeKey = :key")
    suspend fun getPodcastEpisode(key: String): PodcastEpisodeEntity?
    @Query("SELECT * FROM podcast_episodes WHERE enclosureUrl = :url LIMIT 1")
    suspend fun getPodcastEpisodeByUrl(url: String): PodcastEpisodeEntity?
    @Upsert suspend fun upsertPodcastEpisode(e: PodcastEpisodeEntity)
    @Query("DELETE FROM podcast_episodes WHERE episodeKey = :key") suspend fun deletePodcastEpisode(key: String)
}

@Database(
    entities = [SourceEntity::class, LocalTrackEntity::class, DlJobEntity::class, DlItemEntity::class, PodcastFeedEntity::class, PodcastEpisodeEntity::class],
    version = 2, exportSchema = false
)
abstract class PixelDatabase : RoomDatabase() {
    abstract fun dao(): PixelDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `podcast_feeds` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `author` TEXT NOT NULL, `description` TEXT NOT NULL, `feedUrl` TEXT NOT NULL, `artworkUrl` TEXT NOT NULL, `language` TEXT NOT NULL, `etag` TEXT NOT NULL, `lastModified` TEXT NOT NULL, `lastCheckedAt` INTEGER NOT NULL, `effectsJson` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `podcast_episodes` (`episodeKey` TEXT NOT NULL, `feedId` TEXT NOT NULL, `guid` TEXT NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `enclosureUrl` TEXT NOT NULL, `enclosureLength` INTEGER NOT NULL, `enclosureType` TEXT NOT NULL, `pubDateMs` INTEGER NOT NULL, `durationSec` REAL NOT NULL, `artworkUrl` TEXT NOT NULL, `chaptersUrl` TEXT NOT NULL, `link` TEXT NOT NULL, `isNew` INTEGER NOT NULL, `playedAtMs` INTEGER NOT NULL, `playPositionMs` INTEGER NOT NULL, `downloaded` INTEGER NOT NULL, `localId` TEXT NOT NULL, `firstSeenAt` INTEGER NOT NULL, PRIMARY KEY(`episodeKey`))"
                )
            }
        }
    }
}
