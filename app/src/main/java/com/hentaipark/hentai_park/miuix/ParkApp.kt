package com.hentaipark.hentai_park.miuix

import android.app.Application
import android.webkit.WebView
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.hentaipark.hentai_park.miuix.data.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ParkApp : Application(), SingletonImageLoader.Factory {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        container = AppContainer(this)
        val ua = runCatching { WebView(this).settings.userAgentString }.getOrNull()
        if (!ua.isNullOrBlank()) {
            container.httpService.userAgent = ua
        }
        appScope.launch(Dispatchers.IO) {
            container.initialize()
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                add(
                    OkHttpNetworkFetcherFactory(
                        callFactory = { container.httpService.mediaClient },
                    ),
                )
            }
            .build()
    }

    companion object {
        @Volatile
        lateinit var instance: ParkApp
            private set
    }
}
