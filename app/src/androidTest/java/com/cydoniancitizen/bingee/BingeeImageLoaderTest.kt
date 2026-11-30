package com.cydoniancitizen.bingee

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.request.SuccessResult
import com.cydoniancitizen.bingee.feature.widget.loadWidgetPoster
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BingeeImageLoaderTest {
    @Test
    fun widgetPosterUsesPlaceholderForUnsupportedImage() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()

        assertNull(loadWidgetPoster(context, "widget-placeholder"))
    }

    @Test
    fun sharedLoaderRejectsUnsupportedImageBeforeFetching() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val application = context.applicationContext as BingeeApplication
        val loader = application.newImageLoader(context)
        val sourceBitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val errorBitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val errorImage = errorBitmap.asImage(shareable = false)
        val fetchCount = AtomicInteger()
        val fetcherFactory = CountingBitmapFetcherFactory(fetchCount, sourceBitmap)
        val unsupportedUrl = "https://example.invalid/poster.jpg"

        fun request(url: String) = ImageRequest.Builder(context)
            .data(url)
            .fetcherFactory(fetcherFactory)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .error(errorImage)
            .build()

        try {
            val rejected = loader.execute(request(unsupportedUrl))

            assertEquals("unsupported URL reached the request fetcher", 0, fetchCount.get())
            assertTrue("unsupported URL should produce ErrorResult", rejected is ErrorResult)
            rejected as ErrorResult
            assertSame(errorImage, rejected.image)
            assertFalse(rejected.throwable.message.orEmpty().contains(unsupportedUrl))

            val accepted = loader.execute(request("https://image.tmdb.org/t/p/w342/poster.jpg"))
            assertTrue("canonical URL should produce SuccessResult", accepted is SuccessResult)
            assertEquals(1, fetchCount.get())
        } finally {
            sourceBitmap.recycle()
            errorBitmap.recycle()
        }
    }

    private class CountingBitmapFetcherFactory(private val fetchCount: AtomicInteger, private val bitmap: Bitmap) :
        Fetcher.Factory<Any> {
        override fun create(data: Any, options: Options, imageLoader: ImageLoader): Fetcher = Fetcher {
            fetchCount.incrementAndGet()
            ImageFetchResult(
                image = bitmap.asImage(shareable = false),
                isSampled = false,
                dataSource = DataSource.NETWORK
            )
        }
    }
}
