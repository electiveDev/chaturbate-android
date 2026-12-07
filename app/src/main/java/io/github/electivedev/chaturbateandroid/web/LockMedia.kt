package io.github.electivedev.chaturbateandroid.web

/**
 * Stops the page's own player when the app locks.
 *
 * The script only calls `pause()` on the media elements the site already
 * created; it does not rewrite the page, replace controls or change how the
 * site behaves. It is a separate constant so the instrumentation test can
 * exercise exactly the script the app runs.
 */
object LockMedia {

    const val PAUSE_MEDIA: String =
        "(function(){var v=document.querySelectorAll('video');" +
            "for(var i=0;i<v.length;i++){try{v[i].pause()}catch(e){}}})()"
}
