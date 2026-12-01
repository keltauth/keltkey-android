package app.keltkey.provider

import app.keltkey.R
import app.keltkey.authenticator.AuthenticatorException
import app.keltkey.authenticator.AuthenticatorException.Reason
import app.keltkey.authenticator.Refusal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** The error dialog's text and arguments per caller refusal (network-on-request M13, T18, §5.7). */
class ProviderErrorsTest {

    private fun text(reason: Reason, refusal: Refusal? = null): ErrorText? =
        ProviderErrors.message(AuthenticatorException(reason, "test", refusal = refusal))

    private fun assertText(expectedId: Int, expectedArgs: List<String>, actual: ErrorText?) {
        assertNotNull(actual)
        assertEquals(expectedId, actual!!.id)
        assertEquals(expectedArgs, actual.args)
    }

    @Test
    fun untrustedBrowserNamesThePackage() {
        assertText(
            R.string.error_untrusted_browser, listOf("com.example.browser"),
            text(Reason.CallerNotVerified, Refusal.UntrustedBrowser("com.example.browser")),
        )
    }

    @Test
    fun originOutsideSiteNamesHostAndSite() {
        assertText(
            R.string.error_origin_outside_site, listOf("login.example.net", "example.com"),
            text(Reason.OriginMismatch, Refusal.OriginOutsideSite("login.example.net", "example.com")),
        )
    }

    @Test
    fun severalSignersNamesThePackage() {
        assertText(
            R.string.error_several_signers, listOf("com.example.app"),
            text(Reason.CallerNotVerified, Refusal.SeveralSigners("com.example.app")),
        )
    }

    @Test
    fun appNotLinkedNamesPackageAndSite() {
        assertText(
            R.string.error_app_not_linked, listOf("com.paypal.android.p2pmobile", "paypal.com"),
            text(Reason.CallerNotVerified, Refusal.AppNotLinked("com.paypal.android.p2pmobile", "paypal.com")),
        )
    }

    @Test
    fun appListUnavailableNamesTheSite() {
        assertText(
            R.string.error_asset_links_unavailable, listOf("paypal.com"),
            text(Reason.AssetLinksUnavailable, Refusal.AppListUnavailable("paypal.com")),
        )
    }

    @Test
    fun withoutRefusalTheSafetyNet() {
        assertText(R.string.error_caller_not_verified, emptyList(), text(Reason.CallerNotVerified))
        assertText(R.string.error_caller_not_verified, emptyList(), text(Reason.OriginMismatch))
        assertText(R.string.error_internal, emptyList(), text(Reason.AssetLinksUnavailable))
    }

    @Test
    fun otherReasonsKeepTheirTextWithoutArguments() {
        assertText(R.string.error_no_screen_lock, emptyList(), text(Reason.NoScreenLock))
        assertText(R.string.error_internal, emptyList(), text(Reason.Internal))
    }

    @Test
    fun aClosedTeeGateHasItsOwnText() {
        assertText(R.string.error_tee_unavailable, emptyList(), text(Reason.TeeUnavailable))
    }

    @Test
    fun cancellationsShowNoDialog() {
        assertNull(text(Reason.UserCancelled))
        assertNull(text(Reason.UserCancelled, Refusal.AppListUnavailable("paypal.com")))
    }

    @Test
    fun aPrunedOperationShowsTheInternalError() {
        // The activities prompt again once; a second prune is Internal (app-check-on-use §5.2). The safety net:
        assertText(R.string.error_internal, emptyList(), text(Reason.OperationExpired))
    }
}
