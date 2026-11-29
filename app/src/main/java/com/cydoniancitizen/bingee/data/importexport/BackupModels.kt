package com.cydoniancitizen.bingee.data.importexport

import com.cydoniancitizen.bingee.core.model.MediaSource
import com.cydoniancitizen.bingee.core.model.MediaType
import com.cydoniancitizen.bingee.data.imports.PortableRecordLimits
import com.cydoniancitizen.bingee.data.settings.AppLanguage
import com.cydoniancitizen.bingee.data.settings.AppTheme
import com.cydoniancitizen.bingee.data.settings.ProfileDisplayModes
import java.io.IOException
import java.time.Instant
import java.time.LocalDate

internal const val BACKUP_FORMAT_ID = "bingee-backup"
internal const val BACKUP_SCHEMA_VERSION_V1 = 1
internal const val BACKUP_SCHEMA_VERSION_V2 = 2
internal const val BACKUP_SCHEMA_VERSION = 3
internal const val BACKUP_MIME_TYPE = "application/json"
internal const val MAX_BACKUP_BYTES = 50 * 1024 * 1024

internal object BackupLimits {
    const val MAX_MEDIA = PortableRecordLimits.MAX_MEDIA
    const val MAX_SEASONS = PortableRecordLimits.MAX_SEASONS
    const val MAX_EPISODES = PortableRecordLimits.MAX_EPISODES
    const val MAX_LEGACY_EPISODES = 500_000
    const val MAX_STRING = 8_192
    const val MAX_URL = 2_048
    const val MAX_GENRES_PER_MEDIA = 100
}

internal data class BackupRef(val source: MediaSource, val externalId: String)

internal fun BackupRef.key(): String = "${source.name}:$externalId"

/** Media identity: TMDB numbers movies and series independently, so the type is part of the key. */
internal fun BackupRef.key(type: MediaType): String = "${type.name}:${key()}"

internal data class BackupGenre(val name: String, val source: MediaSource?, val genreId: Long?)

internal data class BackupMedia(
    val primaryRef: BackupRef,
    val externalRefs: List<BackupRef>,
    val mediaType: MediaType,
    val title: String,
    val originalTitle: String?,
    val overview: String?,
    val posterUrl: String?,
    val releaseDate: LocalDate?,
    val isFavorite: Boolean = false,
    val favoriteAddedAt: Instant? = null,
    val genres: List<BackupGenre> = emptyList(),
    /** Movie runtime, so offline statistics survive a restore that drops the Details cache. */
    val runtimeMinutes: Int? = null
)

internal data class BackupSeason(
    val mediaRef: BackupRef,
    val externalRef: BackupRef,
    val seasonNumber: Int,
    val name: String?,
    val overview: String?,
    val posterUrl: String?,
    val airDate: LocalDate?,
    val episodeCount: Int,
    /** Missing in older backups: zero alone does not prove that the season is empty. */
    val isKnownEmpty: Boolean = false
)

internal data class BackupEpisode(
    val seasonRef: BackupRef,
    val externalRef: BackupRef,
    val episodeNumber: Int,
    val title: String,
    val overview: String?,
    val airDate: LocalDate?,
    val runtimeMinutes: Int?,
    val stillUrl: String?
)

/** [mediaType] tells a movie from a series with the same TMDB ID; v1 files omit it and are never ambiguous. */
internal data class BackupLibraryEntry(val mediaRef: BackupRef, val addedAt: Instant, val mediaType: MediaType? = null)

internal data class BackupMovieProgress(
    val mediaRef: BackupRef,
    val watchedAt: Instant,
    val watchedDate: LocalDate? = null
)

internal data class BackupSeriesProgress(
    val mediaRef: BackupRef,
    val completedAt: Instant,
    val watchedDate: LocalDate? = null
)

internal data class BackupAbandonedSeries(val mediaRef: BackupRef)

internal data class BackupEpisodeProgress(val episodeRef: BackupRef, val watchedAt: Instant)

internal data class BackupRating(
    val mediaRef: BackupRef,
    val rating: Int,
    val ratedAt: Instant,
    val updatedAt: Instant,
    val mediaType: MediaType? = null
)

internal data class BackupPreferences(
    val notificationLeadDays: Int,
    val notifyMovieReleases: Boolean,
    val notifySeasonPremieres: Boolean,
    val notifyEpisodeAirings: Boolean,
    val theme: AppTheme = AppTheme.SYSTEM_DEFAULT,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val hideEpisodeSpoilers: Boolean = false,
    val profileDisplayModes: ProfileDisplayModes = ProfileDisplayModes()
)

internal data class BackupData(
    val media: List<BackupMedia>,
    val seasons: List<BackupSeason>,
    val episodes: List<BackupEpisode>,
    val library: List<BackupLibraryEntry>,
    val movieProgress: List<BackupMovieProgress>,
    val episodeProgress: List<BackupEpisodeProgress>,
    val ratings: List<BackupRating>,
    val preferences: BackupPreferences,
    val seriesProgress: List<BackupSeriesProgress> = emptyList(),
    val abandonedSeries: List<BackupAbandonedSeries> = emptyList()
)

internal data class BackupDocument(
    val formatId: String,
    val schemaVersion: Int,
    val exportedAt: Instant,
    val data: BackupData
)

/** Returns the numeric TMDB identity in canonical decimal form, or null when it is not restorable. */
internal fun BackupRef.canonicalTmdbIdOrNull(): String? {
    if (source != MediaSource.TMDB || externalId.length !in 1..BackupLimits.MAX_STRING) return null
    if (externalId.any { it !in '0'..'9' }) return null
    val numericId = externalId.toLongOrNull()?.takeIf { it > 0 } ?: return null
    return if (externalId[0] == '0') numericId.toString() else externalId
}

/** Canonicalizes TMDB references while preserving every non-reference field and unchanged instance. */
internal fun BackupDocument.withCanonicalTmdbRefs(): BackupDocument {
    val canonicalData = data.withCanonicalTmdbRefs()
    return if (canonicalData === data) this else copy(data = canonicalData)
}

private fun BackupData.withCanonicalTmdbRefs(): BackupData {
    val canonicalMedia = media.mapIfChanged(BackupMedia::withCanonicalTmdbRefs)
    val canonicalSeasons = seasons.mapIfChanged(BackupSeason::withCanonicalTmdbRefs)
    val canonicalEpisodes = episodes.mapIfChanged(BackupEpisode::withCanonicalTmdbRefs)
    val canonicalLibrary = library.mapIfChanged { it.copyRef(it.mediaRef.canonicalTmdbRef()) }
    val canonicalMovieProgress = movieProgress.mapIfChanged { it.copyRef(it.mediaRef.canonicalTmdbRef()) }
    val canonicalSeriesProgress = seriesProgress.mapIfChanged { it.copyRef(it.mediaRef.canonicalTmdbRef()) }
    val canonicalAbandonedSeries = abandonedSeries.mapIfChanged { it.copyRef(it.mediaRef.canonicalTmdbRef()) }
    val canonicalEpisodeProgress = episodeProgress.mapIfChanged { it.copyRef(it.episodeRef.canonicalTmdbRef()) }
    val canonicalRatings = ratings.mapIfChanged { it.copyRef(it.mediaRef.canonicalTmdbRef()) }
    return if (
        canonicalMedia === media && canonicalSeasons === seasons && canonicalEpisodes === episodes &&
        canonicalLibrary === library && canonicalMovieProgress === movieProgress &&
        canonicalSeriesProgress === seriesProgress && canonicalAbandonedSeries === abandonedSeries &&
        canonicalEpisodeProgress === episodeProgress && canonicalRatings === ratings
    ) {
        this
    } else {
        copy(
            media = canonicalMedia,
            seasons = canonicalSeasons,
            episodes = canonicalEpisodes,
            library = canonicalLibrary,
            movieProgress = canonicalMovieProgress,
            seriesProgress = canonicalSeriesProgress,
            abandonedSeries = canonicalAbandonedSeries,
            episodeProgress = canonicalEpisodeProgress,
            ratings = canonicalRatings
        )
    }
}

private fun BackupRef.canonicalTmdbRef(): BackupRef {
    if (externalId.firstOrNull() != '0') return this
    val canonicalId = canonicalTmdbIdOrNull() ?: return this
    return if (canonicalId == externalId) this else copy(externalId = canonicalId)
}

private fun BackupMedia.withCanonicalTmdbRefs(): BackupMedia {
    val canonicalPrimary = primaryRef.canonicalTmdbRef()
    val canonicalExternalRefs = externalRefs.mapIfChanged(BackupRef::canonicalTmdbRef)
    return if (canonicalPrimary === primaryRef && canonicalExternalRefs === externalRefs) {
        this
    } else {
        copy(primaryRef = canonicalPrimary, externalRefs = canonicalExternalRefs)
    }
}

private fun BackupSeason.withCanonicalTmdbRefs(): BackupSeason {
    val canonicalMedia = mediaRef.canonicalTmdbRef()
    val canonicalExternal = externalRef.canonicalTmdbRef()
    return if (canonicalMedia === mediaRef && canonicalExternal === externalRef) {
        this
    } else {
        copy(mediaRef = canonicalMedia, externalRef = canonicalExternal)
    }
}

private fun BackupEpisode.withCanonicalTmdbRefs(): BackupEpisode {
    val canonicalSeason = seasonRef.canonicalTmdbRef()
    val canonicalExternal = externalRef.canonicalTmdbRef()
    return if (canonicalSeason === seasonRef && canonicalExternal === externalRef) {
        this
    } else {
        copy(seasonRef = canonicalSeason, externalRef = canonicalExternal)
    }
}

private fun BackupLibraryEntry.copyRef(ref: BackupRef): BackupLibraryEntry =
    if (ref === mediaRef) this else copy(mediaRef = ref)

private fun BackupMovieProgress.copyRef(ref: BackupRef): BackupMovieProgress =
    if (ref === mediaRef) this else copy(mediaRef = ref)

private fun BackupSeriesProgress.copyRef(ref: BackupRef): BackupSeriesProgress =
    if (ref === mediaRef) this else copy(mediaRef = ref)

private fun BackupAbandonedSeries.copyRef(ref: BackupRef): BackupAbandonedSeries =
    if (ref === mediaRef) this else copy(mediaRef = ref)

private fun BackupEpisodeProgress.copyRef(ref: BackupRef): BackupEpisodeProgress =
    if (ref === episodeRef) this else copy(episodeRef = ref)

private fun BackupRating.copyRef(ref: BackupRef): BackupRating = if (ref === mediaRef) this else copy(mediaRef = ref)

private inline fun <T : Any> List<T>.mapIfChanged(transform: (T) -> T): List<T> {
    var mapped: MutableList<T>? = null
    for (index in indices) {
        val current = this[index]
        val transformed = transform(current)
        if (mapped == null) {
            if (transformed !== current) {
                mapped = ArrayList<T>(size).apply {
                    addAll(this@mapIfChanged.subList(0, index))
                    add(transformed)
                }
            }
        } else {
            mapped.add(transformed)
        }
    }
    return mapped ?: this
}

internal enum class BackupFailureKind {
    UNREADABLE,
    TOO_LARGE,
    INVALID_UTF8,
    MALFORMED_JSON,
    WRONG_FORMAT,
    UNSUPPORTED_VERSION,
    INVALID_STRUCTURE,
    VALIDATION,
    DUPLICATE_IDENTITY,
    MISSING_REFERENCE,
    CONFLICTING_REFERENCE,
    WRITE_FAILED,
    EXPORT_TOO_LARGE,
    TRANSACTION_FAILED,
    SCHEDULING_WARNING
}

internal class BackupExportFailure(val kind: BackupFailureKind = BackupFailureKind.EXPORT_TOO_LARGE) : IOException()

internal data class BackupParseFailure(val kind: BackupFailureKind) : Exception()

internal sealed interface BackupParseResult {
    data class Success(val document: BackupDocument) : BackupParseResult
    data class Failure(val failure: BackupParseFailure) : BackupParseResult
}
