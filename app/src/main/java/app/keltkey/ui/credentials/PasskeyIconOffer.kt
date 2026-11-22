package app.keltkey.ui.credentials

/** One passkey as the list of missing site icons sees it (network-on-request §3.3). */
class OfferCandidate(
    val credentialId: String,
    val rpId: String,
    val hasIcon: Boolean,
    val inTrash: Boolean,
    val hasKey: Boolean,
)

/** One site of the list: one download, stored on every listed passkey of the site (T3). */
class OfferSite(val rpId: String, val credentialIds: List<String>)

/** The state of the row *All*: every site ticked, none, or some (network-on-request M2). */
enum class AllState { ALL, NONE, SOME }

/** The icon Snackbar is due while passkeys were added since it last ended (network-on-request M2, T1). */
fun snackbarDue(added: Long, snackbarShown: Long): Boolean = added > snackbarShown

/**
 * The sites of the list: eligible = not in the trash, key present, no icon (M2); one [OfferSite] per
 * rpId, sorted by rpId; the ids in input order.
 */
fun iconOfferSites(candidates: List<OfferCandidate>): List<OfferSite> =
    candidates
        .filter { !it.inTrash && it.hasKey && !it.hasIcon }
        .groupBy { it.rpId }
        .map { (rpId, list) -> OfferSite(rpId, list.map { it.credentialId }) }
        .sortedBy { it.rpId }

/** The number of eligible passkeys: the Settings count (network-on-request M5). */
fun missingCount(sites: List<OfferSite>): Int = sites.sumOf { it.credentialIds.size }

/** [AllState.ALL] if every rpId of [sites] is in [selected], NONE if none is, else SOME. Only the rpIds of [sites] count. */
fun allState(sites: List<OfferSite>, selected: Set<String>): AllState {
    val ticked = sites.count { it.rpId in selected }
    return when (ticked) {
        sites.size -> AllState.ALL
        0 -> AllState.NONE
        else -> AllState.SOME
    }
}

/** A tap on *All*: from ALL every site is cleared (empty set); from NONE or SOME every site of [sites] is ticked. */
fun toggleAll(sites: List<OfferSite>, selected: Set<String>): Set<String> =
    if (allState(sites, selected) == AllState.ALL) emptySet() else sites.map { it.rpId }.toSet()

/** A tap on a site's row: [rpId] removed if ticked, added if not. */
fun toggleSite(selected: Set<String>, rpId: String): Set<String> =
    if (rpId in selected) selected - rpId else selected + rpId
