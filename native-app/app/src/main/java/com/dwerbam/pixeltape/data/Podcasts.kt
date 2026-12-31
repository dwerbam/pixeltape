package com.dwerbam.pixeltape.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Canal/podcast suscrito (F1). [effectsJson] guarda velocidad/silencios/boost por canal (P1). */
@Entity(tableName = "podcast_feeds")
data class PodcastFeedEntity(
    @PrimaryKey val id: String,               // "podcast:<uuid8>"
    val title: String = "",
    val author: String = "",
    val description: String = "",
    val feedUrl: String = "",
    val artworkUrl: String = "",
    val language: String = "",
    val etag: String = "",
    val lastModified: String = "",
    val lastCheckedAt: Long = 0,
    // Ajustes Pocket Casts por canal (JSON): speed, trimSilence ("off"|"soft"|"medium"|"aggressive"),
    // volumeBoost (dB), skipIntroSec, skipOutroSec, autoDeletePlayed (0/1), autoDeleteAfterDays,
    // autoDownload (0/1), keepMaxEpisodes, wifiOnly, downloadLimitGb.
    val effectsJson: String = "{}",
    val createdAt: Long = 0
)

/** Episodio de un feed. [guid] es la identidad estable dentro del feed. */
@Entity(tableName = "podcast_episodes")
data class PodcastEpisodeEntity(
    @PrimaryKey val episodeKey: String,       // "<feedId>|<guid>"
    val feedId: String = "",
    val guid: String = "",
    val title: String = "",
    val description: String = "",
    val enclosureUrl: String = "",
    val enclosureLength: Long = 0,
    val enclosureType: String = "",
    val pubDateMs: Long = 0,
    val durationSec: Double = 0.0,
    val artworkUrl: String = "",
    val chaptersUrl: String = "",
    val link: String = "",
    val isNew: Boolean = true,
    val playedAtMs: Long = 0,                 // 0 = no escuchado por completo
    val playPositionMs: Long = 0,             // último punto de escucha
    val downloaded: Boolean = false,
    val localId: String = "",                 // LocalTrackEntity.id cuando está descargado
    val firstSeenAt: Long = 0
)

data class PodcastChapter(
    val startSec: Double = 0.0,
    val title: String = "",
    val url: String = "",
    val img: String = ""
)
