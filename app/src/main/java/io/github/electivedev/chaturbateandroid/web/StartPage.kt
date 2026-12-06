package io.github.electivedev.chaturbateandroid.web

/** Page the app opens on launch and after deleting browsing data. */
enum class StartPage(val url: String) {
    HOME(SitePolicy.HOME_URL),
    FOLLOWED_CAMS(SitePolicy.FOLLOWED_CAMS_URL),
}
