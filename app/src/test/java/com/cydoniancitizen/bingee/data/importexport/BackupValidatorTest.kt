package com.cydoniancitizen.bingee.data.importexport

import com.cydoniancitizen.bingee.core.model.MediaSource
import com.cydoniancitizen.bingee.core.model.MediaType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupValidatorTest {
    private val today = LocalDate.of(2026, 8, 18)
    private val validationNow = Instant.parse("2026-08-18T09:00:00Z")

    @Test
    fun personalDatesFromLaterSourceZoneSurviveRestoreValidation() {
        val watchedDate = LocalDate.of(2026, 11, 29)
        val exportedAt = Instant.parse("2026-11-28T10:00:00Z")
        val restoreDate = exportedAt.atZone(ZoneId.of("Pacific/Honolulu")).toLocalDate()
        assertEquals(watchedDate, exportedAt.atZone(ZoneId.of("Pacific/Kiritimati")).toLocalDate())
        assertEquals(LocalDate.of(2026, 11, 28), restoreDate)

        val original = personalProgressDocument(watchedDate, exportedAt).copy(schemaVersion = BACKUP_SCHEMA_VERSION)
        val parsed = BackupJsonCodec.parse(BackupJsonCodec.encode(original)) as BackupParseResult.Success

        val result = BackupValidator.validate(parsed.document, restoreDate, exportedAt)

        assertTrue(
            "The personal November 29 dates must survive restore at Honolulu",
            result is BackupValidationResult.Success
        )
        assertEquals(original, (result as BackupValidationResult.Success).plan.document)
        assertEquals(watchedDate, result.plan.document.data.movieProgress.single().watchedDate)
        assertEquals(watchedDate, result.plan.document.data.seriesProgress.single().watchedDate)
    }

    @Test
    fun personalDatesRequireBothExportAndRestoreToReachTheUtcPlusFourteenBoundary() {
        val watchedDate = LocalDate.of(2026, 11, 29)
        val boundary = Instant.parse("2026-11-28T10:00:00Z")
        val futureExport = Instant.parse("2099-01-01T00:00:00Z")

        listOf(true, false).forEach { movieProgress ->
            assertPersonalDateRejected(
                watchedDate = watchedDate,
                movieProgress = movieProgress,
                exportedAt = boundary.minusNanos(1),
                now = boundary
            )
            assertPersonalDateRejected(
                watchedDate = watchedDate,
                movieProgress = movieProgress,
                exportedAt = futureExport,
                now = boundary.minusNanos(1)
            )
            assertPersonalDateRejected(
                watchedDate = watchedDate.plusDays(1),
                movieProgress = movieProgress,
                exportedAt = boundary,
                now = boundary
            )
        }
    }

    @Test
    fun oldExportStillAcceptsLocalTodayPastAndAbsentPersonalDates() {
        listOf(today, today.minusDays(1), null).forEach { watchedDate ->
            listOf(true, false).forEach { movieProgress ->
                val result = BackupValidator.validate(
                    personalProgressDocument(
                        watchedDate,
                        instant,
                        movieProgress = movieProgress,
                        seriesProgress = !movieProgress
                    ),
                    today,
                    validationNow
                )
                assertTrue(
                    "$watchedDate must remain valid for movieProgress=$movieProgress",
                    result is BackupValidationResult.Success
                )
            }
        }
    }

    @Test
    fun maximumExportInstantDoesNotNeedConversionToRestoreLocalDate() {
        val boundary = Instant.parse("2026-11-28T10:00:00Z")
        val watchedDate = LocalDate.of(2026, 11, 29)
        val document = personalProgressDocument(
            watchedDate = watchedDate,
            exportedAt = Instant.MAX,
            movieProgress = true,
            seriesProgress = false
        )

        val result = BackupValidator.validate(document, LocalDate.of(2026, 11, 28), boundary)

        assertTrue(result is BackupValidationResult.Success)
        assertEquals(Instant.MAX, (result as BackupValidationResult.Success).plan.document.exportedAt)
    }

    @Test
    fun personalDatesBeforeUpdatedReleaseDatesSurviveBackupRoundTrip() {
        val watchedDate = today.minusDays(2)
        listOf(1, 2).forEach { version ->
            val data = baseData().copy(
                media = listOf(movie(), series()).map { it.copy(releaseDate = today) },
                movieProgress = listOf(BackupMovieProgress(movie().primaryRef, instant, watchedDate)),
                seriesProgress = listOf(BackupSeriesProgress(series().primaryRef, instant, watchedDate))
            )
            val original = document(data).copy(schemaVersion = version)
            val parsed = BackupJsonCodec.parse(BackupJsonCodec.encode(original)) as BackupParseResult.Success
            val result = validate(parsed.document)
            assertTrue(
                "v$version must preserve personal history after metadata changes",
                result is BackupValidationResult.Success
            )
            assertEquals(original, (result as BackupValidationResult.Success).plan.document)
        }
    }

    @Test
    fun futurePersonalDatesRemainInvalidForMoviesAndSeries() {
        val future = today.plusDays(1)
        val data = baseData().copy(media = listOf(movie(), series()))
        assertEquals(
            BackupFailureKind.VALIDATION,
            failure(data.copy(movieProgress = listOf(BackupMovieProgress(movie().primaryRef, instant, future))))
        )
        assertEquals(
            BackupFailureKind.VALIDATION,
            failure(data.copy(seriesProgress = listOf(BackupSeriesProgress(series().primaryRef, instant, future))))
        )
    }

    @Test
    fun acceptsSeasonZeroAndCrossReferenceGraph() {
        val data = baseData().copy(
            media = listOf(series()),
            seasons = listOf(season()),
            episodes = listOf(episode()),
            episodeProgress = listOf(BackupEpisodeProgress(ref("20001"), instant))
        )
        assertTrue(validate(document(data)) is BackupValidationResult.Success)
    }

    @Test
    fun acceptsPositiveTmdbId() {
        assertTrue(
            validate(
                document(baseData().copy(media = listOf(movieWithId("550"))))
            ) is BackupValidationResult.Success
        )
    }

    @Test
    fun rejectsZeroTmdbId() {
        assertTmdbIdRejected("0")
    }

    @Test
    fun rejectsWhitespaceTmdbId() {
        assertTmdbIdRejected("   ")
    }

    @Test
    fun rejectsNegativeTmdbId() {
        assertTmdbIdRejected("-10")
    }

    @Test
    fun rejectsAlphanumericTmdbId() {
        assertTmdbIdRejected("abc")
    }

    @Test
    fun rejectsDecimalTmdbId() {
        assertTmdbIdRejected("12.5")
    }

    @Test
    fun rejectsOverflowTmdbId() {
        assertTmdbIdRejected("999999999999999999999999999999")
    }

    @Test
    fun rejectsDuplicateMediaAndMissingReferences() {
        val duplicate = baseData().copy(media = listOf(movie(), movie()))
        assertEquals(
            BackupFailureKind.DUPLICATE_IDENTITY,
            failure(duplicate)
        )
        val missing = baseData().copy(
            library = listOf(BackupLibraryEntry(ref("99999"), instant))
        )
        assertEquals(BackupFailureKind.MISSING_REFERENCE, failure(missing))
    }

    @Test
    fun rejectsInvalidRatingAndMovieProgressOnSeries() {
        assertEquals(
            BackupFailureKind.VALIDATION,
            failure(
                baseData().copy(
                    media = listOf(movie()),
                    ratings = listOf(BackupRating(ref("550"), 11, instant, instant))
                )
            )
        )
        assertEquals(
            BackupFailureKind.CONFLICTING_REFERENCE,
            failure(
                baseData().copy(
                    media = listOf(series()),
                    movieProgress = listOf(BackupMovieProgress(ref("1399"), instant))
                )
            )
        )
    }

    @Test
    fun sameTmdbIdMovieAndSeriesNeedTypedReferences() {
        val pair = listOf(movieWithId("1399"), series())
        val typed = baseData().copy(
            media = pair,
            library = listOf(
                BackupLibraryEntry(ref("1399"), instant, MediaType.MOVIE),
                BackupLibraryEntry(ref("1399"), instant, MediaType.SERIES)
            ),
            ratings = listOf(BackupRating(ref("1399"), 8, instant, instant, MediaType.SERIES))
        )
        assertTrue(validate(document(typed)) is BackupValidationResult.Success)

        val untyped = baseData().copy(media = pair, library = listOf(BackupLibraryEntry(ref("1399"), instant)))
        assertEquals(BackupFailureKind.CONFLICTING_REFERENCE, failure(untyped))
        val untypedUnique = baseData().copy(
            media = listOf(movie()),
            library = listOf(BackupLibraryEntry(ref("550"), instant))
        )
        assertTrue(validate(document(untypedUnique)) is BackupValidationResult.Success)
        assertEquals(
            BackupFailureKind.VALIDATION,
            failure(baseData().copy(media = listOf(movie().copy(runtimeMinutes = 0))))
        )
    }

    @Test
    fun previewContainsIncomingAndCurrentCountsWithoutSensitiveState() {
        val plan = (
            validate(
                document(baseData().copy(media = listOf(movie())))
            ) as BackupValidationResult.Success
            ).plan
        val preview = BackupValidator.preview(plan, currentLibraryCount = 7)
        assertEquals(1, preview.mediaCount)
        assertEquals(1, preview.movieCount)
        assertEquals(7, preview.currentLibraryCount)
    }

    private fun failure(data: BackupData): BackupFailureKind =
        ((validate(document(data)) as BackupValidationResult.Failure).failure.kind)

    private fun validate(document: BackupDocument) = BackupValidator.validate(document, today, validationNow)

    private fun assertPersonalDateRejected(
        watchedDate: LocalDate,
        movieProgress: Boolean,
        exportedAt: Instant,
        now: Instant
    ) {
        val result = BackupValidator.validate(
            personalProgressDocument(
                watchedDate,
                exportedAt,
                movieProgress = movieProgress,
                seriesProgress = !movieProgress
            ),
            now.atZone(ZoneId.of("Pacific/Honolulu")).toLocalDate(),
            now
        )
        assertTrue(
            "$watchedDate must be rejected for movieProgress=$movieProgress",
            result is BackupValidationResult.Failure
        )
        assertEquals(BackupFailureKind.VALIDATION, (result as BackupValidationResult.Failure).failure.kind)
    }

    private fun personalProgressDocument(
        watchedDate: LocalDate?,
        exportedAt: Instant,
        movieProgress: Boolean = true,
        seriesProgress: Boolean = true
    ) = document(
        baseData().copy(
            media = listOf(movie(), series()),
            movieProgress = if (movieProgress) {
                listOf(BackupMovieProgress(movie().primaryRef, instant, watchedDate))
            } else {
                emptyList()
            },
            seriesProgress = if (seriesProgress) {
                listOf(BackupSeriesProgress(series().primaryRef, instant, watchedDate))
            } else {
                emptyList()
            }
        )
    ).copy(exportedAt = exportedAt)

    private fun assertTmdbIdRejected(id: String) {
        assertEquals(BackupFailureKind.VALIDATION, failure(baseData().copy(media = listOf(movieWithId(id)))))
    }

    private fun document(data: BackupData) = BackupDocument(BACKUP_FORMAT_ID, 1, instant, data)

    private fun baseData() = BackupData(
        emptyList(),
        emptyList(),
        emptyList(),
        emptyList(),
        emptyList(),
        emptyList(),
        emptyList(),
        BackupPreferences(1, true, true, true)
    )
    private fun ref(id: String) = BackupRef(MediaSource.TMDB, id)
    private fun movie() = movieWithId("550")
    private fun movieWithId(id: String) =
        BackupMedia(ref(id), listOf(ref(id)), MediaType.MOVIE, "Movie", null, null, null, null)
    private fun series() =
        BackupMedia(ref("1399"), listOf(ref("1399")), MediaType.SERIES, "Series", null, null, null, null)
    private fun season() = BackupSeason(ref("1399"), ref("10001"), 0, "Specials", null, null, null, 1)
    private fun episode() = BackupEpisode(ref("10001"), ref("20001"), 1, "Episode", null, null, null, null)
    private val instant = Instant.parse("2026-08-04T10:00:00Z")
}
