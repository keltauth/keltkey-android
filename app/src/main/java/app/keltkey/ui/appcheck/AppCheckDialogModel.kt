package app.keltkey.ui.appcheck

/** What the Check dialog shows above its explanation (app-check-on-use M12). */
enum class DialogWarning { NONE, HINT, SEVERE }

/** The hint from 2 sites, the severe warning from 4 sites or beyond the cap; the warning replaces the hint (M12). */
fun warningFor(sites: Int, more: Boolean): DialogWarning = when {
    more || sites > 3 -> DialogWarning.SEVERE
    sites > 1 -> DialogWarning.HINT
    else -> DialogWarning.NONE
}

/** One site's result after *Download*. */
enum class SiteResult { LINKED, NOT_LINKED, UNAVAILABLE }

/** The Check dialog's states (app-check-on-use T10, §7.3); closed is `null`. */
sealed interface AppCheckDialogModel {
    /** The snapshot's sites with the explanation, *Download* and *Reject*. */
    data class Explain(val sites: List<String>, val more: Boolean) : AppCheckDialogModel

    /** The downloads of the snapshot's sites are running. */
    data class Working(val sites: List<String>, val more: Boolean) : AppCheckDialogModel

    /** One result per site, in the snapshot's order. */
    data class Results(val results: List<Pair<String, SiteResult>>) : AppCheckDialogModel
}

/** What happens to the dialog. */
sealed interface AppCheckEvent {
    data object Download : AppCheckEvent

    /** Every site's result; a site without one counts as [SiteResult.UNAVAILABLE], so it stays pending. */
    data class Outcomes(val outcomes: Map<String, SiteResult>) : AppCheckEvent
    data object Reject : AppCheckEvent
    data object Close : AppCheckEvent
}

/** The dialog's transitions (§7.3); any other event leaves the state as it is. */
fun next(state: AppCheckDialogModel?, event: AppCheckEvent): AppCheckDialogModel? = when (event) {
    AppCheckEvent.Download -> if (state is AppCheckDialogModel.Explain) AppCheckDialogModel.Working(state.sites, state.more) else state
    is AppCheckEvent.Outcomes -> if (state is AppCheckDialogModel.Working) {
        AppCheckDialogModel.Results(state.sites.map { it to (event.outcomes[it] ?: SiteResult.UNAVAILABLE) })
    } else {
        state
    }
    AppCheckEvent.Reject -> if (state is AppCheckDialogModel.Explain) null else state
    AppCheckEvent.Close -> null
}

/** The sites that leave the pending list after Download: every site with a result except UNAVAILABLE (M12). */
fun leaving(results: List<Pair<String, SiteResult>>): Set<String> =
    results.filter { it.second != SiteResult.UNAVAILABLE }.map { it.first }.toSet()
