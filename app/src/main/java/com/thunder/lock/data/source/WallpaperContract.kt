package com.thunder.lock.data.source

object WallpaperContract {
    const val ACTION_REQUEST_VIEW = "com.thunder.lock.action.REQUEST_WALLPAPER_VIEW"
    const val ACTION_VIEW = "com.thunder.lock.action.WALLPAPER_VIEW"
    const val EXTRA_VIEW = "view"
    const val SEPARATOR = ","
    const val LIVE_BACKDROP_FILE = "live_backdrop.webp"
    const val DEPTH_FILE = "depth_subject.png"
    const val ACTION_FRAME = "com.thunder.lock.action.LOCKSCREEN_FRAME"
    const val EXTRA_KEY = "key"
    const val EXTRA_SCALE = "scale"
    const val ACTION_REQUEST_FRAME = "com.thunder.lock.action.REQUEST_LOCKSCREEN_FRAME"
    const val FRAME_URI = "content://com.thunder.lock.frame/frame"
    const val FRAME_FILE = "lockscreen_frame_incoming.png"
}
