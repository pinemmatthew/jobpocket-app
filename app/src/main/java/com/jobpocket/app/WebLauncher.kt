package com.jobpocket.app

import android.content.Context
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent

object WebLauncher {
    fun open(context: Context, url: String) {
        CustomTabsIntent.Builder().build().launchUrl(context, Uri.parse(url))
    }
}
