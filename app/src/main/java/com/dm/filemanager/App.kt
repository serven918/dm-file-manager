package com.dm.filemanager

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder

class App : Application(), ImageLoaderFactory {
    override fun onCreate() { super.onCreate(); com.dm.filemanager.core.Log.start(filesDir) }
    override fun newImageLoader() = ImageLoader.Builder(this).components { add(VideoFrameDecoder.Factory()) }.crossfade(MainVM.testRoots == null).build()
}
