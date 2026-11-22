package app.keltkey.ui.codes

import app.keltkey.data.registrableDomain
import app.keltkey.totp.DomainCheck
import app.keltkey.totp.EntryText
import java.net.URI
import java.net.URISyntaxException

/**
 * What the dialog *Code saved* offers for a new code's icon (totp-codes M48). Nothing is fetched or
 * written unless the user ticks it.
 *
 * [imageUrl] is the code's checked `image` address, or null when the offer comes from a domain-like
 * issuer. [iconHost] is the host the download would contact: the image's host, or the issuer's domain.
 * [domain] is what *Set the domain* would write, or null when the code has a domain already or none
 * can be derived.
 */
class IconOffer(val id: String, val imageUrl: String?, val iconHost: String, val domain: String?)

/** The dialog *Code saved* (M42, M48, network-on-request M15): the delete-the-picture [reminder] and the icon [offer], each optional. */
class AfterSave(val id: String, val reminder: Reminder, val offer: IconOffer?)

/**
 * The icon offer for a saved code, or null (M48). With an [imageUrl]: download that picture, and set
 * the domain to the registrable domain of its host. Without one: if [issuer] is a usable domain and the
 * code has no [domain] yet, download that domain's favicon and set the domain to it. A code that already
 * has a domain (typed with one) gets no domain offer, and without an image no offer at all: its icon
 * comes from a tap on it or the *Edit domain* checkbox (network-on-request M7).
 */
fun iconOffer(id: String, imageUrl: String?, issuer: String, domain: String?): IconOffer? {
    if (imageUrl != null) {
        val host = try {
            URI(imageUrl).host?.lowercase()
        } catch (e: URISyntaxException) {
            null
        } ?: return null
        val candidate = if (domain != null) null else (EntryText.domain(registrableDomain(host)) as? DomainCheck.Valid)?.host
        return IconOffer(id, imageUrl, host, candidate)
    }
    if (domain != null) return null
    val issuerHost = (EntryText.domain(issuer) as? DomainCheck.Valid)?.host ?: return null
    return IconOffer(id, null, issuerHost, issuerHost)
}

/** The action button of *Code saved* (network-on-request M15, T21). */
enum class AfterSaveAction { APPLY_DISABLED, APPLY, DOWNLOAD }

/**
 * The action button of *Code saved* for the ticks (network-on-request M15, T21): the icon ticked, with or without
 * the domain, gives *Download*; only the domain gives *Apply*; nothing ticked gives a disabled *Apply*.
 */
fun afterSaveAction(download: Boolean, setDomain: Boolean): AfterSaveAction = when {
    download -> AfterSaveAction.DOWNLOAD
    setDomain -> AfterSaveAction.APPLY
    else -> AfterSaveAction.APPLY_DISABLED
}
