package com.dm.filemanager

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder

class App : Application(), ImageLoaderFactory {
    override fun onCreate() { super.onCreate(); com.dm.filemanager.core.Log.start(filesDir); if (MainVM.testRoots == null) Thread { runCatching { com.dm.filemanager.ui.ThumbCache.trim(this) } }.start() }
    override fun newImageLoader() = ImageLoader.Builder(this).components { add(VideoFrameDecoder.Factory()); add(com.dm.filemanager.ui.ThumbCache.Factory()); add(com.dm.filemanager.ui.ThumbCache.Key()) }.crossfade(MainVM.testRoots == null).build()
}
