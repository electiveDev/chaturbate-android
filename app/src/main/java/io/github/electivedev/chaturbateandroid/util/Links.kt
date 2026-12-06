package io.github.electivedev.chaturbateandroid.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import io.github.electivedev.chaturbateandroid.BuildConfig

/** The only outbound links the app ever offers. */
object Links {

    const val SITE_TERMS: String = "https://chaturbate.com/terms/"

    fun sourceCodeUrl(): String = "https://github.com/" + BuildConfig.GITHUB_REPO

    fun openHttps(context: Context, url: String): Boolean {
        if (!url.startsWith("https://")) return false
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    /** Release pages come from the GitHub API, so only GitHub URLs are accepted. */
    fun openGitHubRelease(context: Context, url: String): Boolean {
        if (!url.startsWith("https://github.com/")) return false
        return openHttps(context, url)
    }
}
