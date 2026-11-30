package com.cydoniancitizen.bingee

import android.app.Application
import android.content.Context
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.intercept.Interceptor
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ErrorResult
import com.cydoniancitizen.bingee.app.StartupWorkCoordinator
import com.cydoniancitizen.bingee.data.importexport.BackupShareFileStore
import com.cydoniancitizen.bingee.data.imports.tvtime.AndroidTvTimeZipGateway
import com.cydoniancitizen.bingee.data.tmdb.TmdbImageUrlResolver
import com.cydoniancitizen.bingee.feature.widget.BingeeWidgetUpdater
import dagger.hilt.android.HiltAndroidApp
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

@HiltAndroidApp
class BingeeApplication :
    Application(),
    SingletonImageLoader.Factory,
    Configuration.Provider {
    @Inject
    lateinit var okHttpClient: OkHttpClient

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    internal lateinit var startupWorkCoordinator: StartupWorkCoordinator

    @Inject
    internal lateinit var backupShareFileStore: BackupShareFileStore

    @Inject
    internal lateinit var tvTimeZipGateway: AndroidTvTimeZipGateway

    @Inject
    internal lateinit var widgetUpdater: BingeeWidgetUpdater

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        applicationScope.launch(Dispatchers.IO) {
            listOf(backupShareFileStore::cleanupStale, tvTimeZipGateway::cleanupAbandonedCopies).forEach { cleanup ->
                try {
                    cleanup()
                } catch (_: Exception) {
                    // Temporary cleanup is best effort and must not block or crash startup.
                }
            }
        }
        applicationScope.launch { startupWorkCoordinator.reconcile() }
        applicationScope.launch { widgetUpdater.keepWidgetsCurrent() }
    }

    override fun onTerminate() {
        applicationScope.cancel()
        super.onTerminate()
    }

    override fun newImageLoader(context: Context): ImageLoader {
        val imageClient = okHttpClient.newBuilder()
            .followRedirects(false)
            .build()
        return ImageLoader.Builder(context)
            .components {
                add(
                    Interceptor { chain ->
                        val data = chain.request.data
                        if (data is String && TmdbImageUrlResolver.canonicalUrlOrNull(data) == null) {
                            ErrorResult(
                                image = chain.request.error(),
                                request = chain.request,
                                throwable = IOException("Unsupported image URL")
                            )
                        } else {
                            chain.proceed()
                        }
                    }
                )
                add(OkHttpNetworkFetcherFactory(callFactory = imageClient))
            }.build()
    }
}
