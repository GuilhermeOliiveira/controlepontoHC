package com.example.meuprojeto

import com.example.meuprojeto.data.AuthDeepLinkParser
import com.example.meuprojeto.data.DeepLinkEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class AuthDeepLinkTest {
    @Test
    fun parsesPasswordRecoveryFragment() {
        val event = AuthDeepLinkParser.parse(
            "controlepontohc://login-callback#access_token=tok123&refresh_token=ref&type=recovery"
        )
        assertEquals(DeepLinkEvent.PasswordRecovery, event)
    }

    @Test
    fun parsesResetPasswordHost() {
        val event = AuthDeepLinkParser.parse("controlepontohc://reset-password?code=abc123")
        assertEquals(DeepLinkEvent.PasswordRecovery, event)
    }

    @Test
    fun parsesSignupConfirmationFragment() {
        val event = AuthDeepLinkParser.parse(
            "controlepontohc://login-callback#access_token=tok123&type=signup"
        )
        assertEquals(DeepLinkEvent.EmailConfirmed, event)
    }

    @Test
    fun parsesExpiredErrorFragment() {
        val event = AuthDeepLinkParser.parse(
            "controlepontohc://login-callback#error=access_denied&error_code=otp_expired&error_description=Email+link+is+invalid+or+has+expired"
        )
        assertEquals(
            DeepLinkEvent.Error(
                code = "otp_expired",
                description = "Email link is invalid or has expired"
            ),
            event
        )
    }

    @Test
    fun ignoresNullOrExternalUris() {
        assertEquals(DeepLinkEvent.None, AuthDeepLinkParser.parse(null))
        assertEquals(DeepLinkEvent.None, AuthDeepLinkParser.parse("https://example.com/callback"))
    }
}
