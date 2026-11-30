package com.cydoniancitizen.bingee.data.tmdb.search

import com.cydoniancitizen.bingee.data.tmdb.TmdbImageUrlResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class TmdbImageUrlResolverTest {
    @Test
    fun resolvesOnlySupportedPathsAtListSize() {
        val url = TmdbImageUrlResolver.listPoster("/poster.webp")

        assertEquals("https://image.tmdb.org/t/p/w342/poster.webp", url)
        assertFalse(requireNotNull(url).contains("/original/"))
        assertNull(TmdbImageUrlResolver.listPoster(null))
        assertNull(TmdbImageUrlResolver.listPoster("https://example.com/poster.jpg"))
        assertNull(TmdbImageUrlResolver.listPoster("/poster.svg"))
        assertNull(TmdbImageUrlResolver.listPoster("/../poster.jpg"))
    }

    @Test
    fun returnsCanonicalImageUrlsUnchanged() {
        listOf(
            "https://image.tmdb.org/t/p/w300/still.jpg",
            "https://image.tmdb.org/t/p/w342/poster.jpeg",
            "https://image.tmdb.org/t/p/w500/poster.png",
            "https://image.tmdb.org/t/p/w780/backdrop.webp"
        ).forEach { url ->
            assertSame(url, TmdbImageUrlResolver.canonicalUrlOrNull(url))
        }
    }

    @Test
    fun rejectsNonCanonicalImageUrls() {
        listOf(
            null,
            "",
            "http://image.tmdb.org/t/p/w342/poster.jpg",
            "https://example.invalid/t/p/w342/poster.jpg",
            "https://image.tmdb.org/t/p/original/poster.jpg",
            "https://image.tmdb.org/t/p/w342/poster.gif",
            "https://image.tmdb.org/t/p/w342/poster.jpg?size=large",
            "https://image.tmdb.org/t/p/w342/poster.jpg#cover",
            " https://image.tmdb.org/t/p/w342/poster.jpg",
            "https://image.tmdb.org/t/p/w342/poster.jpg "
        ).forEach { url ->
            assertNull("Expected rejection for $url", TmdbImageUrlResolver.canonicalUrlOrNull(url))
        }
    }
}
