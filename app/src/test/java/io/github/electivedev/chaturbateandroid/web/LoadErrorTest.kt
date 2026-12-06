package io.github.electivedev.chaturbateandroid.web

import android.webkit.WebViewClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LoadErrorTest {

    @Test
    fun mapsConnectionFailures() {
        assertEquals(
            LoadErrorKind.NO_CONNECTION,
            LoadErrorClassifier.fromWebViewError(
                WebViewClient.ERROR_HOST_LOOKUP,
                "net::ERR_NAME_NOT_RESOLVED",
                "https://chaturbate.com/",
            ).kind,
        )
        assertEquals(
            LoadErrorKind.NO_CONNECTION,
            LoadErrorClassifier.fromWebViewError(
                WebViewClient.ERROR_CONNECT,
                "net::ERR_CONNECTION_REFUSED",
                null,
            ).kind,
        )
    }

    @Test
    fun mapsTimeoutsAndTlsFailures() {
        assertEquals(
            LoadErrorKind.TIMEOUT,
            LoadErrorClassifier.kindOf(WebViewClient.ERROR_TIMEOUT, "net::ERR_TIMED_OUT"),
        )
        assertEquals(
            LoadErrorKind.TLS,
            LoadErrorClassifier.kindOf(WebViewClient.ERROR_FAILED_SSL_HANDSHAKE, "handshake failed"),
        )
        assertEquals(
            LoadErrorKind.TLS,
            LoadErrorClassifier.kindOf(-99, "net::ERR_CERT_DATE_INVALID"),
        )
    }

    @Test
    fun ignoresNonErrorHttpStatuses() {
        assertNull(LoadErrorClassifier.fromHttpStatus(200, "https://chaturbate.com/"))
        assertNull(LoadErrorClassifier.fromHttpStatus(304, null))
        assertEquals(503, LoadErrorClassifier.fromHttpStatus(503, null)?.httpStatus)
    }
}
