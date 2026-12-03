package com.calin.antenamundo

import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.calin.antenamundo.data.Library
import com.calin.antenamundo.data.PodcastApi
import com.calin.antenamundo.data.RadioApi
import com.calin.antenamundo.data.USER_AGENT
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AntenaApp : Application(), ImageLoaderFactory {

    lateinit var api: RadioApi
        private set
    lateinit var library: Library
        private set
    lateinit var podcasts: PodcastApi
        private set
    private lateinit var http: OkHttpClient

    override fun onCreate() {
        super.onCreate()
        http = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                chain.proceed(chain.request().newBuilder().header("User-Agent", USER_AGENT).build())
            }
            .build()
        api = RadioApi(http)
        podcasts = PodcastApi(http)
        library = Library(this)
    }

    /** Coil descarga los logos oficiales de cada emisora con el mismo cliente HTTP. */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient { http }
            .crossfade(true)
            .build()
}

val Context.app: AntenaApp get() = applicationContext as AntenaApp
