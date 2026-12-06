package io.github.electivedev.chaturbateandroid.web

import android.webkit.WebViewClient

/** Coarse classification of a failed page load, used to pick a human readable message. */
enum class LoadErrorKind {
    NO_CONNECTION,
    TIMEOUT,
    TLS,
    HTTP_STATUS,
    BLOCKED,
    RENDERER_GONE,
    UNKNOWN,
}

/** A page load failure that should be surfaced to the user. */
data class LoadError(
    val kind: LoadErrorKind,
    val description: String,
    val failingUrl: String? = null,
    val httpStatus: Int? = null,
)

/** Maps WebView error codes to [LoadError]. Kept free of Android calls for unit tests. */
object LoadErrorClassifier {

    fun fromWebViewError(code: Int, description: String?, failingUrl: String?): LoadError = LoadError(
        kind = kindOf(code, description.orEmpty()),
        description = description.orEmpty().ifBlank { "Error " + code },
        failingUrl = failingUrl,
    )

    /** HTTP errors arrive through a separate callback; only real failures are interesting. */
    fun fromHttpStatus(statusCode: Int, failingUrl: String?): LoadError? {
        if (statusCode < 400) return null
        return LoadError(
            kind = LoadErrorKind.HTTP_STATUS,
            description = "HTTP " + statusCode,
            failingUrl = failingUrl,
            httpStatus = statusCode,
        )
    }

    fun kindOf(code: Int, description: String): LoadErrorKind = when (code) {
        WebViewClient.ERROR_HOST_LOOKUP,
        WebViewClient.ERROR_CONNECT,
        WebViewClient.ERROR_IO,
        WebViewClient.ERROR_PROXY_AUTHENTICATION,
        -> LoadErrorKind.NO_CONNECTION

        WebViewClient.ERROR_TIMEOUT -> LoadErrorKind.TIMEOUT

        WebViewClient.ERROR_FAILED_SSL_HANDSHAKE -> LoadErrorKind.TLS

        WebViewClient.ERROR_UNSUPPORTED_SCHEME,
        WebViewClient.ERROR_BAD_URL,
        WebViewClient.ERROR_FILE_NOT_FOUND,
        WebViewClient.ERROR_REDIRECT_LOOP,
        WebViewClient.ERROR_UNSAFE_RESOURCE,
        -> LoadErrorKind.BLOCKED

        else -> if (description.contains("ERR_CERT", ignoreCase = true)) {
            LoadErrorKind.TLS
        } else {
            LoadErrorKind.UNKNOWN
        }
    }
}
