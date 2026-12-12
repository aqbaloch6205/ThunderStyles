package com.thunder.lock.data.source

import com.thunder.lock.BuildConfig

object AppWidgetContract {
    const val ACTION_SETUP = "com.thunder.lock.action.APP_WIDGET_SETUP"
    const val ACTION_SETUP_RESULT = "com.thunder.lock.action.APP_WIDGET_SETUP_RESULT"
    const val EXTRA_KEY = "key"
    const val EXTRA_PROVIDER = "provider"
    const val EXTRA_SENDER = "sender"
    const val PERMISSION = BuildConfig.APPLICATION_ID + ".permission.APP_WIDGETS"
    const val SENDER_PERMISSION = "android.permission.STATUS_BAR_SERVICE"
    const val HOST_ID = 0x584D
    const val GRANT_COMMAND = "appwidget grantbind --package com.android.systemui --user 0"
}
