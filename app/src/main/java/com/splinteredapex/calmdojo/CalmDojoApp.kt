package com.splinteredapex.calmdojo

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.splinteredapex.calmdojo.sync.Notifier
import com.splinteredapex.calmdojo.sync.SyncScheduler

class CalmDojoApp : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
        Notifier.createChannels(this)
        if (Graph.vault.hasSession) SyncScheduler.schedule(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { Graph.api.client })) }
            .crossfade(true)
            .build()
}
