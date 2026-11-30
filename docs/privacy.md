# Privacy notes

bingee is local-first and currently has no bingee account, proprietary backend, analytics, or crash-reporting service.

TMDB is the only runtime media provider. On each app opening, including a return from the background,
bingee queries the public GitHub latest-release endpoint for CydonianCitizen/Bingee over HTTPS.
The About screen also offers a manual check. These requests send no TMDB credential, library,
history, rating or other personal tracking data; GitHub receives normal connection metadata such
as the IP address. Automatic checks stop when the app leaves the foreground and time out after
10 seconds. Only a newer stable release triggers an in-app dialog; current versions, offline,
errors and invalid responses remain silent. Release information is held in memory, not added to
Room, preferences or backups. Opening the release page in a browser requires tapping its button.

## TMDB credential

bingee supports a user-supplied TMDB API Read Access Token. After TMDB validates it, bingee encrypts it locally with Android Keystore-backed key material and stores the ciphertext in Android's no-backup directory. The raw token is sent only to TMDB in the HTTPS Authorization header when an authenticated TMDB request is required.

The token is not stored in ordinary preferences, Room, navigation arguments, saved instance state, logs, screenshots, previews, or test fixtures. It is excluded from Android cloud backup, device transfer, and bingee JSON data exports. Removing it deletes the encrypted file and the dedicated Keystore key. Temporary network or TMDB service failures do not erase an existing token.

## Home screen widgets

The optional widgets display personal data on the launcher: the title and poster of the series in progress, its next episode, and upcoming releases from the cached calendar. Anyone who can see the home screen can see them; adding or removing the widgets is the user's control. Widgets read local Room data only and never call the TMDB API or use the credential. Posters come from the same public TMDB image URLs the app already loads, through the app's image cache. Marking an episode from a widget writes local progress only.

## TV Time import privacy

The experimental TV Time importer accepts only the documented JSON ZIP profile derived from `TVTIME-SAMPLE-001`. The selected SAF URI is used transiently, is never persisted or logged, and the archive is copied only to the app-private cache for bounded inspection before cleanup. No raw ZIP, extracted file, raw JSON, source path, provider response body, title history, or source record is persisted or logged. bingee never authenticates with TV Time and never uploads the archive to TV Time or bingee.

TMDB is contacted only after the user starts matching and only through the existing protected TMDB clients. Matching state contains safe source titles, qualified identifiers, candidates, warnings, and review actions; it contains no token, URI, Room ID, or raw JSON. The final confirmation is additive: it may create canonical metadata, Library membership, source-provenance references, required season/episode metadata, missing progress, and release-event projections. It never removes local data, overwrites existing progress timestamps or ratings, resets credentials, preferences, notification state, delivery history, or calendar refresh state, and it posts no notification. Ratings, favorites, custom lists, and rewatch counters/timelines are intentionally not imported.

## Current network behavior

bingee calls TMDB's `GET /3/authentication` endpoint when the user explicitly validates or retries a credential. Search uses separate `GET /3/search/movie` and `GET /3/search/tv` requests after a 350 ms debounce. Details use `GET /3/movie/{movie_id}` or `GET /3/tv/{series_id}` only when cache policy or manual refresh requires it. Expanding or manually refreshing a TV season may call `GET /3/tv/{series_id}/season/{season_number}`. Opening Home performs one bounded featured-discovery pass through the same protected TMDB client: at most one `GET /3/discover/movie` page and one `GET /3/discover/tv` page. It sends no personal tracking data, keeps at most twenty results per media type in memory, persists and logs nothing, and is skipped entirely when no credential is stored. Home's cached release calendar performs no automatic network work; its explicit refresh action calls the same protected detail and season repositories for active Library titles with bounded concurrency. bingee does not validate on every startup and performs no background credential checks.

Search query text is held only in current screen memory. bingee does not log it, persist search history, or cache result pages in long-lived storage. Normalized public title, season, and episode metadata plus fetch timestamps are cached in Room for offline use; raw provider responses are not persisted.

Watched timestamps and integer title ratings are personal history stored locally in dedicated progress and rating tables. Derived date-only release events and last successful manual calendar-refresh time are stored in dedicated Room tables; they contain no watched state, rating, membership, credential, query, provider response body, or formatted label. Events for removed Library titles remain cached but are excluded from Home by a local membership join. Calendar history, ratings, and progress are not logged. These tables follow the same intended platform backup policy as the Room database. The protected TMDB credential remains separately excluded from backup and device transfer. Users can create a separate versioned plaintext JSON backup for portable personal data; its scope and exclusions are documented below.

Optional release notifications are disabled by default. Device-local enablement remains in Preferences DataStore. Portable lead time and movie/season/episode category choices are stored in Room and included in the versioned JSON backup. Theme, language, spoiler visibility, and the six collection display modes are also portable. Notification permission and device-local enablement remain specific to the device. Room stores a minimal delivery identity, deterministic notification ID, delivery timestamp, and a short-lived claim token and expiry while publication is in progress. Claims prevent concurrent workers and immediate retries from publishing the same event. After a crash or a Room failure following publication, an expired claim can be retried; delivery is at least once in that rare case, not guaranteed exactly once. It stores no rendered notification text, title, overview, watched state, rating, credential, or provider response. Delivery rows are technical state: they are excluded from JSON backup and cleared on portable restore.

The network-constrained calendar worker refreshes at most 20 active titles per run through existing protected repositories; no token enters WorkManager input, tags, state, logs, or notifications. The separate notification worker requires no network or credential and reads only cached active-Library events. Notification taps carry only parent provider, media type, and external ID. Android background timing is approximate; bingee uses no exact alarm, foreground service, Firebase, cloud message, analytics, or notification action that changes personal state.

Library search text, media/state filters, and sort selection exist only in current screen memory. Library queries are not logged, persisted, sent to TMDB, or added to search history. Local organization observes only active Library membership while retained non-member metadata, progress, and ratings remain private and available to title details.

Cached metadata and progress may belong to Library members or non-members and remain after Library removal or credential removal. Posters, backdrops, and episode stills pass through the shared Coil loader, which checks string URLs against the canonical TMDB image URL policy before reading the image cache or fetching. Values outside that policy, including URLs already stored in Room, use the existing app and widget placeholders and are not fetched. Coil owns image memory/disk caching.

## JSON backup privacy

Settings can save or share a versioned plaintext JSON backup through Android's Storage Access Framework and system Sharesheet. Current v3 exports may contain Library membership, watched timestamps, ratings, title metadata, portable notification categories, theme, language, spoiler visibility, and six collection display modes. The file is not encrypted or password protected. The TMDB credential, encrypted credential material, Keystore aliases, device permission and notification enablement state, WorkManager state, notification-delivery history, internal Room IDs, raw provider responses, search text, and file URI are excluded.

Each share creates a separate plaintext file in the app's private cache, exposed through a read-only URI. Files at least 24 hours old are deleted when another share is created; Android may clear cached files earlier. A recipient may save its own copy independently.

Restore accepts canonical bingee v1, v2, and v3 files. V1 and v2 remain valid and default v3 appearance, spoiler, and collection-view preferences to system theme, English, visible spoilers, and list mode. Within the existing 2,048-character URL limit, optional media posters, season posters, and episode stills are retained only when they match the canonical TMDB image URL policy. Unsupported values become null without rejecting the backup or changing other records. An over-limit URL remains a validation error. The complete document is bounded to 50 MiB and semantically validated before one replace transaction; failures leave prior portable Room state unchanged. Current Room v9 stores all portable preferences in the same transaction, including theme, language, spoiler visibility, six collection display modes, and notification categories. Introduced with Room v8, the one-time bridge copies existing DataStore appearance, spoiler, and display values, guarded by a separate Room marker; a completed restore sets the marker so those legacy values cannot overwrite restored settings. The device-specific notification-enable value and Android permissions remain unchanged. Release events are rebuilt locally without network calls or notifications. Exports above 50 MiB or beyond the supported media/season/episode counts are rejected rather than saved or shared. See [Backup v3](backup-format-v3.md).

## TMDB attribution

bingee uses TMDB and the TMDB APIs but is not endorsed, certified, or otherwise approved by TMDB. The TMDB logo shown in Settings/About is an approved TMDB attribution asset and remains less prominent than bingee branding.
