package io.github.electivedev.chaturbateandroid.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.InvalidAlgorithmParameterException

/**
 * The diagnostics are what turned "setup did not complete" into the real cause,
 * so their formatting is pinned here: a short, secret-free, single-line detail.
 */
class BiometricDiagnosticsTest {

    @Test
    fun describeNamesTheExceptionClassAndMessage() {
        val described = BiometricDiagnostics.describe(
            InvalidAlgorithmParameterException("Caller-provided IV not permitted"),
        )

        assertEquals(
            "InvalidAlgorithmParameterException: Caller-provided IV not permitted",
            described,
        )
    }

    @Test
    fun describeWithoutAMessageIsJustTheClassName() {
        assertEquals("IllegalStateException", BiometricDiagnostics.describe(IllegalStateException()))
        assertEquals("IllegalStateException", BiometricDiagnostics.describe(IllegalStateException("")))
    }

    @Test
    fun describeKeepsTheDetailOnOneLine() {
        val described = BiometricDiagnostics.describe(IllegalStateException("first\nsecond"))

        assertFalse(described.contains("\n"))
        assertTrue(described.endsWith("first second"))
    }

    @Test
    fun describeTrimsLongMessages() {
        val described = BiometricDiagnostics.describe(IllegalStateException("x".repeat(500)))

        assertTrue("detail must stay short: ${described.length}", described.length < 200)
    }

    @Test
    fun errorNameMapsTheCodesThePromptCanReport() {
        assertEquals("ERROR_LOCKOUT", BiometricDiagnostics.errorName(7))
        assertEquals("ERROR_LOCKOUT_PERMANENT", BiometricDiagnostics.errorName(9))
        assertEquals("ERROR_NEGATIVE_BUTTON", BiometricDiagnostics.errorName(13))
        assertEquals("ERROR_NO_BIOMETRICS", BiometricDiagnostics.errorName(11))
        assertEquals("ERROR_32", BiometricDiagnostics.errorName(32))
    }
}
