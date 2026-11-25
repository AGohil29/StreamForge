package dev.streamforge.core.security

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class LogRedactionTest {
    @Test
    fun `redacts bearer tokens, jwts, emails and secret json fields`() {
        val raw = """Authorization: Bearer eyJhbGciOi.eyJzdWIiOiIxIn0.sig {"refresh_token":"abc","email":"a.b@example.com"} url?token=xyz&x=1"""
        val out = LogRedaction.redact(raw)
        assertThat(out).doesNotContain("eyJ")
        assertThat(out).doesNotContain("abc")
        assertThat(out).doesNotContain("a.b@example.com")
        assertThat(out).doesNotContain("xyz")
        assertThat(out).contains("x=1")
    }
}
