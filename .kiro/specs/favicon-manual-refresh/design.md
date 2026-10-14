# KeltKey — Design: manual favicon refresh on the credential detail page

Related: [requirements](requirements.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [site icon and display name design](../favicon-display-name/design.md) ("G1d §*n*", decisions "G1d-D*n*"/"G1d-T*n*") · [passkey-list polish design](../passkey-list-polish/design.md) ("G1b §*n*", decisions "G1b-M*n*"/"G1b-D*n*")

**Citation style.** This spec's own maintainer decisions are **M1–M12** and its technical decisions are **T1–T13**. Decisions of earlier specs are always qualified: `G1d-D9`, `G1d-D21`, `G1b-M9`, `G1b-D21`, `G1d-T16`. The two specs number independently, and the same number means different things in each: `G1d-D21` is favicon-display-name's **dark-theme disc** behind the favicon, while `G1b-D21` is passkey-list-polish's **one-function broken cue**. Both are cited here, and never interchangeably. **Two collisions to watch, because both appear in source comments this spec edits:** `G1b-M9` (the single-place broken cue) is not this spec's M9 (which *releases* that invariant), and `G1b-M12` — the whole-row touch target, cited in `CredentialRow`'s KDoc as a bare `M12` — is not this spec's M12 (the accepted 4 dp shift). Where an edited comment carries a bare id from an earlier spec, that id is left exactly as it is. Where an earlier decision is overridden, the override is stated here and the earlier spec folder stays unchanged.

## 0. Decision log (authority)

Each decision states its outcome and the earlier spec decision it overrules, or "—" if it overrules nothing.

### 0.1 Maintainer decisions (settled)

| # | Decision | Overrules |
|---|---|---|
| M1 | **Manual, never automatic.** One deliberate user step replaces every retry idea; it covers temporary failures, server-side fixes and changed icons alike. The registration path keeps exactly today's single fire-and-forget attempt (§5.1), and nothing automatic is added. | **G1d-D9** ("one attempt and no retries") and **G1d-R4.2**, **as a product rule only**: the icon can now be fetched **again**, by the user, after registration. Also G1d *Out of scope* ("Retrying, refreshing or re-fetching icons later"). |
| M2 | **The trigger is a plain single click on the icon chip** in the detail header. No long press, no double tap, no pull-to-refresh, no new control. | — |
| M3 | **The chip carries a refresh glyph badge**, visible in the idle state, at the chip's bottom-end corner in the avatar-edit idiom, so the affordance is visibly marked (the badge's design: T9). "Simple click" names the **gesture**; it does not mean the control is unmarked. In list rows the chip stays decorative. | **G1d-D14**, **G1d-R2.4** and **G1d-R2.7** (what occupies the icon slot; the chip is decorative), **for the detail header only**: there the slot is a control that carries a badge and a real content description. |
| M4 | **While fetching, a spinner** sized to the chip replaces the chip's content. That state is also the "ignore further taps" state. | — |
| M5 | **No snackbar, no error message, no user-facing outcome report at all.** Outcome reporting stays in `Log`, exactly as `FaviconService` already does it. Logcat is the only diagnosis path, and offline is deliberately indistinguishable from a server-side failure. | — |
| M6 | **A minimum visible spin.** An attempt that fails in ~30 ms must still show a perceptible spinner, so that "the spinner stopped" is feedback and a failure cannot be mistaken for a missed tap. | — |
| M7 | **A `NotFound` outcome never clears an already-stored icon.** Anything other than a successful fetch leaves the stored icon exactly as it was. | — |
| M8 | **Broken passkeys (`!item.hasKey`) are excluded from refresh**: the chip is not tappable and carries no refresh badge. Instead the chip shows a prohibition sign — a red circle with a diagonal line. | — |
| M9 | **The single-place broken-cue invariant is not binding on this spec.** `brokenCue()`'s claim to be the single place where the broken state's presentation is expressed is **feature-local** to passkey-list-polish (G1b §8.5), not a steering rule, so this spec may differ. That KDoc claim and its note that a flip to the `❌` variant changes nothing else in the codebase become false and are corrected in code (T12, task 5). | **G1b-M9**, **G1b-D21** |
| M10 | **The prohibition sign applies in the list view too, as a genuine broken-state cue whose job is to be louder than the strike-through.** It is a broken-state cue in both hosts, not a property of the refresh control, and its treatment is chosen for loudness (T10). | — |
| M11 | **All three existing broken-state cues are retained alongside the new overlay**: the struck-through display name, the detail page's `broken_pill`, and the a11y words. The chip's prohibition sign is a **supplement**, not a replacement. `brokenCue()`'s body is not changed (its `textDecoration` line stays), and R4.7 is a retention rule. | — |
| M12 | **The ~4 dp indent shift on the detail card is accepted**, and with it T8's way of reserving the 48 dp touch target. The detail card's icon column becomes `max(headerIconSize(), 48.dp)`, so its pills and property table start ~4 dp further in — at default and small font scales only (at large scale `headerIconSize()` already exceeds 48 dp and the `max` is a no-op), and on the detail card only (list rows pass `IconAction.None`). | **G1b-R4.7**, for the detail card only (T8, §7.2) |

### 0.2 Consequences recorded explicitly

- **Outcome reporting stays in `Log`** (M5). `FaviconService` keeps reporting hosts only, never paths or queries, with `TAG = "KeltKey"`. There is no UI surface for `NotFound`, for an exception, or for `setIcon` returning 0. A user who wants to know *why* a refresh produced nothing must read logcat; nobody else can tell offline from a 403 (§9).
- **Two cues on one chip, two mechanisms.** The prohibition sign is **data**-driven (`!item.hasKey`) and renders in both hosts; the refresh badge is **host**-driven (the `IconAction` parameter) and renders on the detail header only. They are deliberately **not** folded into one parameter (T7, T10).
- **The strike-through stays**, together with the `broken_pill` and the a11y words (M11). A broken passkey therefore carries four cues, by decision.
- **The detail card's ~4 dp indent shift is settled** (M12). It is the only geometric change this feature makes, and it is confined to the detail card at default and small font scales.
- **The build runs in this sandbox, and all four library questions are settled by evidence.** The Android SDK is installed and `assembleDebug` reaches `BUILD SUCCESSFUL` ([build environment](../../steering/keltkey-build-env.md)): `Icons.Filled.Refresh` **exists** in `material-icons-core`, `Icons.Filled.Block` **does not** (which is why T10 draws the sign), `minimumInteractiveComponentSize()` is **not** deprecated at the pinned Compose version, and `CardDefaults.cardColors().containerColor` **resolves** in a composable (§13.1). **No printed code in this design is an either/or** (R7.4). What remains unverified is only what needs a *measurement* or a *device*: the chip's exact dp, and every visual judgement (§13.2).

### 0.3 Design decisions (technical, made here)

| # | Decision | Overrules | § |
|---|---|---|---|
| T1 | **Nothing in the fetch path caches, so the manual path needs no bypass** — established from code, with quotations: `conn.useCaches = false` per connection, no `ResponseCache` installed anywhere, the User-Agent as the only request header, no conditional request and no 304 path, and per-call-only mutable state. No cache-busting header is added either. | — | §4 |
| T2 | **The fetch is re-used unchanged.** `FaviconFetcher`, `UrlPolicy`, `IconLinks`, `IconScaling`, `ReadAtMost`, `BitmapIconDecoder` and `UrlConnectionHttpsGetter` are **not modified**. A refresh is a second `fetch(rpId)` on the existing singleton, which is stateless and thread-safe (G1d-T19). | — | §5 |
| T3 | **`FaviconService` gains one `suspend fun refresh(credentialId, rpId)`**, whose body runs in `withContext(Dispatchers.IO + NonCancellable)`. Suspending gives the caller a completion signal (which `fetchAfterRegistration` cannot provide, because it discards its `Job`); `NonCancellable` keeps a decoded icon from being thrown away when the UI that started the refresh goes away, which matters because `FaviconFetcher.fetch` is blocking and not cooperatively cancellable. | — | §5.2, §5.3 |
| T4 | **The manual path is distinguishable in logcat**: one `label` parameter prefixes the attempt's log lines, `"Favicon"` for the registration path (byte-identical to today's lines) and `"Favicon refresh"` for a manual one. Since logcat is the only diagnosis path (M5), the two must be tellable apart. | — | §5.2, §9 |
| T5 | **In-flight state lives in `CredentialListViewModel` as `StateFlow<Set<String>>` keyed by credential id.** The ViewModel is activity-scoped and backs both the list and the detail screen, so the spinner survives rotation and a trip back to the list; composable state would not. This is the app's first `MutableStateFlow`. | — | §6 |
| T6 | **The minimum visible spin is `MIN_SPIN_MS = 450`**, enforced where the state lives (the ViewModel), not where the fetch lives, through the pure helper `minSpinRemaining(elapsed)` in the new `favicon/MinSpin.kt` — the one new piece of JVM-testable logic. | — | §6.2 |
| T7 | **A sibling sealed type, `IconAction { None; Refresh(refreshing, onClick) }`**, carries the host difference into the shared header, exactly as `HeaderTrailing` does for the trailing slot (G1d-T6). Two variants, not three: a broken passkey's detail header passes `None`, because M8 leaves it with no refresh affordance at all. | — | §7.1 |
| T8 | **The 48 dp touch target is reserved by an explicit, readable square**, `headerIconColumnWidth(action) = max(headerIconSize(), 48.dp)` for `Refresh` and `headerIconSize()` otherwise, which the detail card's content indent uses as well, **with the chip pinned at the column's top-start** so that only the text indent moves and the chip does not. `Modifier.minimumInteractiveComponentSize()` is not used for the chip: it would express the number only through `LocalMinimumInteractiveComponentSize`, which the indent would have to re-derive, and would centre the chip inside it (which would move the chip). `Pills` keeps using it, untouched. On the detail card the width becomes `max(G1b-R4.7's width, 48.dp)` and the card's indent follows it, so R4.7's **alignment** requirement is preserved; the list row keeps R4.7's width exactly (`IconAction.None`). The resulting ~4 dp indent shift is accepted (M12). | **G1b-R4.7** ("width equals the combined height of the two header lines"), for the detail card only | §7.2 |
| T9 | **The refresh badge** is `Icons.Filled.Refresh` on a **new** disc of its own in the card's default container colour, at `max(16.dp, chip × 0.36)`, in the chip's bottom-end corner, decorative. The glyph and the colour accessor are verified (§13.1 V1, V4), so no drawable fallback and no new dependency is needed. **No existing colour changes:** `CredentialIconChip`'s dark-theme disc behind the favicon (`G1d-D21`) is untouched in both themes and both hosts (§7.3, §10). | — | §7.3 |
| T10 | **The prohibition sign is a full-chip `Canvas` drawing**: a ring and a diagonal bar in `colorScheme.error` at `chip × 0.10` stroke width, drawn over the chip and identical over a stored favicon and over the KeltKey fallback. It is drawn because `material-icons-core` contains no prohibition glyph (§13.1 V2) and `material-icons-extended` is forbidden (AC 15). | — | §7.4, §7.5 |
| T11 | **M7 is structural, not a check**: there is no API anywhere that can clear `icon` (`CredentialDao` offers only `updateIcon(id, png: ByteArray)`), and the `NotFound` branch performs no write. The invariant is owned by the data layer's shape, and the service's branch merely cannot violate it. | — | §5.2, §10 |
| T12 | **Broken presentation is split, on purpose, and the split is declared in code.** `brokenCue()` keeps owning the **name line** (strike-through and markers); the new file-private `BrokenChipOverlay` owns the **chip**. Both live in `CredentialHeader.kt`, so the new single place is *that file*, and the old KDoc claim is corrected there (M9). | — | §7.4, §7.6 |
| T13 | **No new dependency, no schema change, no instrumented test.** The only new JVM test is `MinSpinTest`; everything visual is judged by device checks 44–51. | — | §11, §12 |

### 0.4 Open decisions

None.

## 1. Overview

The change is small and has four layers.

**Service.** `FaviconService` gains a second entry point, `suspend fun refresh(credentialId, rpId)`, next to today's `fetchAfterRegistration`. Both run the *same* private `attempt` body — fetch, store a `Found`, log the outcome — differing only in a `label` that prefixes the log lines and in how they are scheduled: the registration path keeps its fire-and-forget `scope.launch` on the app-lifetime scope, while a refresh suspends the caller so the UI can show a spinner, inside `withContext(Dispatchers.IO + NonCancellable)`. No file under `favicon/` other than `FaviconService.kt` is modified, and one new pure file, `favicon/MinSpin.kt`, is added.

**ViewModel.** `CredentialListViewModel` gains the `FaviconService` as a third constructor dependency, a `StateFlow<Set<String>>` of credential ids whose refresh is in flight, and `fun refreshIcon(entity)`, which ignores a tap while that credential is already in flight, runs the attempt on `viewModelScope` + `Dispatchers.IO`, and holds the spinner for the remainder of the 450 ms minimum spin before clearing the id. Because the ViewModel is activity-scoped and backs both screens, the spinner survives rotation and list↔detail navigation.

**UI.** The shared two-line header takes one new parameter, `IconAction`, in the spirit of `HeaderTrailing`: list rows pass `None` and render exactly as today; the detail header of a healthy passkey passes `Refresh(refreshing, onClick)`, which makes the chip a button with a 48 dp target, a corner refresh badge when idle and a chip-sized spinner while in flight. Independently of the host, and driven purely by `!item.hasKey`, a broken passkey's chip gets the full-chip prohibition sign in **both** hosts. The detail card's content indent is derived from the same width function as the header's icon column, so the pills and the property table stay aligned.

**Plumbing.** `onRefreshIcon` and the in-flight set are threaded `MainActivity → CredentialsRoute → CredentialDetailScreen` exactly as `onRename` already is, and two strings are added.

The success path needs no new plumbing at all: `setIcon` → Room `observeAll()` → the ViewModel's `map` → a new `CredentialItem.icon` → recomposition is an existing, committed chain (G1d §4.2).

## 2. Technology stack (locked)

Unchanged from the app's current stack, with **no additions**: Kotlin 2.4.21, Jetpack Compose with the BOM `2026.09.00` (Material 3, `material-icons-core`), `androidx.lifecycle` ViewModel + `collectAsStateWithLifecycle`, kotlinx-coroutines 1.11.0 (`MutableStateFlow`, `withContext`, `NonCancellable`, `delay`), Room 2.8.5 (reads and the existing `updateIcon` only), `android.util.Log`, Compose `Canvas`/`drawBehind` for the prohibition sign, JUnit 4.13.2 on the JVM for the one new unit test. **Not added:** `material-icons-extended`, OkHttp, Coil, WorkManager, Robolectric, any Compose UI-test or instrumentation dependency. `gradle/libs.versions.toml`, `app/build.gradle.kts`, `versionCode` and `app/schemas/**` are untouched.

## 3. Files

| File | Change | § |
|---|---|---|
| `favicon/FaviconService.kt` | adds `suspend fun refresh`; the shared private `attempt(…, label)`; the registration path's lines stay byte-identical | 5.2 |
| `favicon/MinSpin.kt` | **new**, pure: `MIN_SPIN_MS`, `minSpinRemaining` | 6.2 |
| `ui/credentials/CredentialListViewModel.kt` | `FaviconService` + clock in the constructor, `refreshing: StateFlow<Set<String>>`, `refreshIcon(entity)` | 6 |
| `ui/credentials/CredentialHeader.kt` | `IconAction`, `headerIconColumnWidth`, `HeaderIcon`, `RefreshBadge`, `BrokenChipOverlay`, one new parameter on `CredentialHeader`, corrected `brokenCue` KDoc **and** its call-site comment (line 165) | 7, 7.5 |
| `ui/credentials/CredentialDetailScreen.kt` | `refreshing` + `onRefreshIcon` parameters, the `IconAction` mapping, the indent via `headerIconColumnWidth` | 7.2, 8 |
| `ui/credentials/CredentialListScreen.kt` | passes `IconAction.None` (one argument), and `CredentialRow`'s KDoc is corrected — the row's broken cue is no longer the strike-through alone | 7.1, 7.5 |
| `ui/credentials/CredentialsRoute.kt`, `ui/MainActivity.kt` | thread `onRefreshIcon` and the in-flight set | 8 |
| `res/values/strings.xml` | two new strings | 8.3 |
| `app/src/test/java/net/keltsch/keltkey/favicon/MinSpinTest.kt` | **new** | 12 |
| `README.md` | checks 44–51, the refresh description, the privacy note | 11 |
| `ROADMAP.md` | one item for this feature | 11 |
| `.kiro/steering/keltkey-build-env.md` | committed as it stands (steering, not a spec file; §13, task 2) | 13 |

**Not changed** (the diff must be empty): every other file under `favicon/` — `FaviconFetcher.kt`, `UrlPolicy.kt`, `IconLinks.kt`, `IconScaling.kt`, `ReadAtMost.kt`, `HttpsGetter.kt`, `IconDecoder.kt`, `UrlConnectionHttpsGetter.kt`, `BitmapIconDecoder.kt`; `data/*` (including `CredentialDao.kt`, `CredentialRepository.kt`, `CredentialEntity.kt`, `KeltKeyDatabase.kt`, `NormalizedName.kt`, `DisplayNameRules.kt`); `authenticator/*`; `provider/*`; `verification/*`; `keystore/*`; `webauthn/*`; `ui/credentials/DisplayNameDialog.kt`; `ui/credentials/PillExplanation.kt`; `ui/theme/*`; `res/values/colors.xml`; `app/schemas/**`; `AndroidManifest.xml`; `app/build.gradle.kts`; `gradle/libs.versions.toml`; and every file under `.kiro/specs/favicon-display-name/` and `.kiro/specs/passkey-list-polish/`.

## 4. The caching question, answered from code (T1)

**Finding: nothing in the fetch path caches, so a manual refresh always performs real requests and there is nothing to bypass.** Four pieces of evidence, all read in the worktree.

**(a) The platform response cache is off, per connection.** `favicon/UrlConnectionHttpsGetter.kt`, in `get(url, maxBytes, truncate, deadlineMillis)`, before `conn.responseCode` is read:

```kotlin
conn.connectTimeout = timeout
conn.readTimeout = timeout
conn.instanceFollowRedirects = false
conn.useCaches = false
conn.setRequestProperty("User-Agent", USER_AGENT)
```

The class KDoc states the same contract: *"No redirect following, no caches, no cookies. Nothing here logs."*

**(b) No process-wide cache is installed.** A repository-wide search for `ResponseCache|HttpResponseCache|useCaches|setDefaultUseCaches` finds the single line above plus prose in the committed `favicon-display-name` spec. `KeltKeyApplication.kt` — the only place a process-wide `ResponseCache` could be installed — has no `onCreate()` at all:

```kotlin
class KeltKeyApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
```

There is also no third-party HTTP or image cache: the only HTTP client is the platform's, and no OkHttp, Coil, Glide or `LruCache` appears in `gradle/libs.versions.toml` or in `app/src`.

**(c) No conditional requests, hence no stale revalidation.** The only request header ever set is the User-Agent (quoted above); a case-insensitive search of `app/src/main` for `etag|if-none-match|if-modified-since|last-modified` finds nothing. Besides the status line and `Content-Length` (read at `UrlConnectionHttpsGetter.kt:44` for the early `TooLarge` guard), the only response header read is `Location`; no validator (`ETag`, `Last-Modified`) is read or sent. A 304 is not special-cased — it falls into the generic failure branch:

```kotlin
when (val code = conn.responseCode) {
    200 -> Unit
    301, 302, 303, 307, 308 -> return HttpResponse.Redirect(conn.getHeaderField("Location"))
    else -> return HttpResponse.Status(code) // body not read
}
```

which `FaviconFetcher.Run.follow` turns into `Fetched.Failed("HTTP ${r.code}")`. Since no conditional header is sent, a well-behaved server has no reason to answer 304.

**(d) No memoisation of hosts, negative results or bitmaps.** `FaviconFetcher` is documented and built as stateless (G1d-T19); its only collections live in a per-call object:

```kotlin
    /** One fetch's state. Created per call, never stored, never shared. */
    private inner class Run(val deadline: Long) {
        /** Start URLs of tryIcon calls only (not redirect hops, not the HTML root). */
        val tried = HashSet<String>()
        val attempts = ArrayList<Attempt>()
```

`tried` de-duplicates **within one fetch** (it produces the `"already tried"` attempt reason) and cannot survive a call. `BitmapIconDecoder` holds no field and recycles its bitmaps; `UrlConnectionHttpsGetter`'s only fields are the watchdog executor and the injected clock, neither of which is cached response state. On the display side, `CredentialListViewModel.kt`'s file-private `decodeIcon` decodes on every emission with no memo, so a newly written PNG yields a new `ImageBitmap` without any invalidation step. The remaining five fetch-path files hold no response state either, which is what makes T1's conclusion categorical rather than a check of four files out of nine: `UrlPolicy`, `IconLinks` and `IconScaling` are `internal object`s whose every mutable value is function-local — the only object-level properties among them are immutable and input-independent (`IconLinks`'s four compiled `Regex`es and `ASCII_WS_CHARS`, `IconScaling`'s three `const` limits), i.e. parsing tools, not memos keyed by host or URL; `readAtMost`'s `total` is a loop counter and its `CHUNK` a file-private `const`; and `HttpsGetter.kt` declares only the `fun interface`, the sealed `HttpResponse`, the `TIME_BUDGET` constant (`const val TIME_BUDGET = "TimeBudget"`, line 18) and `monotonicMillis` — no response state among them.

**Consequences for this design.** The manual refresh is not a lie: a second `fetch(rpId)` re-runs the same three sources and can only return what the servers return now. No bypass code, no `Cache-Control: no-cache` and no cache-busting query parameter is added — adding a request header would be a behaviour change beyond this spec, and a query parameter would change URLs the site may serve differently. **One residual, outside the code:** an origin server, a CDN edge or a transparent proxy can still answer with bytes older than the site's current icon. That is not knowable from this codebase and not fixable in it; it is recorded here and in the requirements' *Assumptions*, and the device test judges a real changed icon (check 45).

## 5. Service layer

### 5.1 What stays exactly as it is

The registration path is untouched in behaviour: `Authenticator.startFaviconFetch` still calls `fetchAfterRegistration`, which still only calls `scope.launch` on the app-lifetime scope and returns at once, so no work is added to a registration (G1d-D9, G1d §5). Its four log-line shapes keep their wording and their `"Favicon: "` prefix, so device checks 38 and 39 of the G1d device test still read true.

The wiring stays as it is, and it is the right wiring for a UI-triggered refresh. `AppContainer`:

```kotlin
    /** App-lifetime background work (favicon fetch). Never cancelled; dies with the process. */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val faviconService: FaviconService by lazy {
        FaviconService(FaviconFetcher(UrlConnectionHttpsGetter(), BitmapIconDecoder()), repository, appScope)
    }
```

`FaviconService` is a lazy process-wide singleton reachable from the UI through `KeltKeyApplication.kt`'s `val Context.appContainer`, exactly as `MainActivity` already reaches `container.repository` and `container.keyStore`. `appScope` is a `SupervisorJob` on `Dispatchers.IO`, never cancelled (nothing calls `appScope.cancel()`), and it keeps serving the registration path unchanged. A manual refresh does **not** use `appScope` (see T3's reasoning in §5.3); the service's `scope` property therefore keeps exactly its current role.

### 5.2 The new entry point (T3, T4, T11)

`FaviconService.kt` becomes:

```kotlin
    /** Returns at once; the fetch runs on [scope]. */
    fun fetchAfterRegistration(credentialId: String, rpId: String) {
        scope.launch { attempt(credentialId, rpId, REGISTRATION) }
    }

    /**
     * One manual refresh of a passkey's icon (favicon-manual-refresh M1, T3). Suspends until the
     * attempt is over, so the caller can show a spinner for exactly that long; never throws into the
     * caller; reports the outcome only to logcat, like the registration path (M5).
     *
     * NonCancellable: [FaviconFetcher.fetch] is blocking and not cooperatively cancellable, so
     * cancelling the caller would not stop the network work — it would only throw away an icon that
     * may already be decoded. The write therefore always happens, and the icon shows up the next time
     * the passkey is displayed (T3).
     */
    suspend fun refresh(credentialId: String, rpId: String) {
        withContext(Dispatchers.IO + NonCancellable) { attempt(credentialId, rpId, REFRESH) }
    }

    /** Fetch, store a Found, log the outcome. [label] names the path in logcat (T4). */
    private suspend fun attempt(credentialId: String, rpId: String, label: String) {
        try {
            when (val o = fetcher.fetch(rpId)) {
                is FaviconOutcome.Found ->
                    if (repository.setIcon(credentialId, o.icon.png) == 0) {
                        Log.i(TAG, "$label: ${credentialId.take(8)} gone; icon for $rpId discarded")
                    } else {
                        Log.i(TAG, "$label: $rpId from ${o.source}, ${o.icon.width}x${o.icon.height}, ${o.icon.png.size} B")
                    }
                // No write, ever: a failed attempt leaves the stored icon untouched (M7, T11).
                is FaviconOutcome.NotFound ->
                    Log.i(TAG, "$label: none for $rpId: " + o.attempts.joinToString { "${it.source}@${it.host}: ${it.reason}" })
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "$label: fetch for $rpId failed", e)
        }
    }

    private companion object {
        const val TAG = "KeltKey"
        const val REGISTRATION = "Favicon"
        const val REFRESH = "Favicon refresh"
    }
```

The body is today's body, moved verbatim into `attempt` with `"Favicon"` replaced by `"$label"`. With `label = REGISTRATION` every line is byte-identical to today's; with `label = REFRESH` the lines read `Favicon refresh: github.com from FAVICON_ICO, 128x128, 4711 B`, so logcat separates the two paths (T4).

`CancellationException` is still rethrown. Inside `refresh` the body cannot be cancelled, so that branch is reachable only on the registration path; it is kept because `attempt` serves both.

### 5.3 Why `suspend` + `NonCancellable`, and what was rejected

Four options were on the table during this spec's fetch-path investigation. The UI needs exactly two things: *started* (which the caller knows) and *finished* (which nothing exposes today, because `fetchAfterRegistration` discards its `Job`). It needs **no** outcome, because M5 forbids reporting one.

- **Chosen — a suspending service function, awaited by the ViewModel.** The service stays the single owner of "fetch + store + log hosts only", so the logging contract and the no-write-on-`NotFound` invariant stay in one file; the ViewModel gets a clean completion signal; the minimum spin is a `delay` in the calling coroutine. `NonCancellable` removes the one real cost of running in the caller's scope — that a destroyed activity would discard a decoded icon — and it is honest about the fetcher, which cannot be interrupted anyway.
- **Rejected — the ViewModel calls `FaviconFetcher` itself.** It would duplicate the store-and-log step outside the service, which is where the "hosts only, never paths" rule and M7 live.
- **Rejected — the service keeps launching on `appScope` and exposes a hot flow of in-flight ids / outcomes.** It would put UI-facing state into a non-UI singleton that has none today, add the app's first `MutableSharedFlow` with its replay questions, and still need a ViewModel-side mirror for Compose. The only thing it buys over the chosen option is survival of a *fetch* past activity destruction — which `NonCancellable` already provides.
- **Rejected — returning the `Job` to the ViewModel.** A `Job` carries no outcome, is not Compose-observable, and would tie the UI to coroutine internals for no gain.

## 6. In-flight state and the minimum spin

### 6.1 Where the state lives (T5)

`CredentialListViewModel` is the app's only ViewModel. It is created with `viewModel { … }` under `ComponentActivity.setContent`, so it lives in the **activity's** `ViewModelStore`; `MainActivity` declares no `android:configChanges`, so a rotation recreates the activity and the retained store hands back the *same* ViewModel. `CredentialsRoute` swaps composables inside one composition rather than using a navigation library, and the detail screen finds its subject by `items?.firstOrNull { it.entity.credentialId == selectedId }`. A set of credential ids in that ViewModel therefore lines up exactly with how the detail screen identifies its subject, and it outlives both rotation and a trip back to the list — which `remember`/`rememberSaveable` inside `CredentialDetailScreen` would not.

```kotlin
class CredentialListViewModel(
    private val repository: CredentialRepository,
    private val keyStore: HardwareKeyStore,
    private val favicons: FaviconService,
    private val clock: () -> Long = monotonicMillis,
) : ViewModel() {

    private val _refreshing = MutableStateFlow(emptySet<String>())

    /** Credential ids whose manual icon refresh is in flight: the detail header's spinner (T5). */
    val refreshing: StateFlow<Set<String>> = _refreshing.asStateFlow()
```

`monotonicMillis` is the favicon package's `internal val` (`System.nanoTime() / 1_000_000`), visible to the ViewModel because both are in the same Gradle module; injecting it keeps the arithmetic honest under a changed wall clock and keeps the parameter available for a future test.

### 6.2 `refreshIcon` and the 450 ms minimum spin (T6)

```kotlin
    /**
     * One manual refresh (M1, M2), called on the main thread by the detail header's chip. A tap while
     * the same credential is in flight is ignored — the spinner is that state (M4). Different
     * credentials refresh independently; the fetcher is stateless and thread-safe (G1d-T19).
     */
    fun refreshIcon(entity: CredentialEntity) {
        val id = entity.credentialId
        if (id in _refreshing.value) return                    // main thread; see below
        _refreshing.update { it + id }
        viewModelScope.launch(Dispatchers.IO) {
            val started = clock()
            try {
                favicons.refresh(id, entity.rpId)              // never throws; logs the outcome
            } finally {
                delay(minSpinRemaining(clock() - started))     // the spinner must have been seen (M6)
                _refreshing.update { it - id }                 // atomic: see below
            }
        }
    }
```

**Both mutations go through `MutableStateFlow.update` (`kotlinx.coroutines.flow.update`), not through `value = value ± id`.** The removal runs in the `finally` block on `Dispatchers.IO`, and R2.6 deliberately allows refreshes of *different* passkeys to run at the same time (device check 47 exercises it), so two `finally` blocks can interleave. A plain read-modify-write would then lose one removal, and the consequence is not cosmetic: that credential would stay in the in-flight set, its chip would spin for ever and the guard would reject every later tap for the lifetime of the activity. `update` applies the change as a compare-and-set loop, so no concurrent removal or addition can be lost.

Check-and-add for the **same** credential is one main-thread step before the coroutine starts, so two taps cannot both pass the guard: Compose delivers both clicks on the main thread, and `refreshIcon` returns before the second arrives. The set's consistency under concurrency is carried by `update`, as above; `clickable(enabled = !refreshing)` in the UI (§7.2) is a second, independent guard against the same-credential case.

`favicon/MinSpin.kt`, new and pure:

```kotlin
/** The minimum time a manual refresh's spinner must be visible (favicon-manual-refresh M6, T6). */
const val MIN_SPIN_MS = 450L

/**
 * How much longer the spinner must stay after an attempt that took [elapsedMillis]. Clamped at both
 * ends: an elapsed time beyond the minimum gives 0, and a clock that jumped backwards yields at most
 * [MIN_SPIN_MS] — never more, and never a negative delay. A backwards clock must not *shorten* the
 * spin, which is why the lower end is the full minimum rather than 0.
 */
fun minSpinRemaining(elapsedMillis: Long): Long = (MIN_SPIN_MS - elapsedMillis).coerceIn(0L, MIN_SPIN_MS)
```

**Why 450 ms.** The acceptable band is ~400–500 ms; one value must be picked, and it is **450**, the middle of that band. The reasoning: a visual change under ~100 ms is not reliably perceived as an event at all, and ~200 ms is the floor at which a short animation registers as deliberate rather than as a glitch, so 450 ms is comfortably above the "did anything happen?" threshold — the Material indeterminate circular indicator sweeps roughly a third of a rotation in that time, which is unmistakable movement. At the other end, ~1 s is where a delay starts to feel like waiting; 450 ms stays well below it, so the common case (a fast success or a fast offline failure) still feels immediate. The middle of the band also leaves room in both directions if the device check says otherwise: the constant is one line in one pure file.

**The spinner's end and the icon's arrival are independent, and that is accepted.** The minimum spin clears the id from `_refreshing`, while the new bitmap travels its own route — `setIcon` → Room's `observeAll()` → the `items` flow's `map`/`decodeIcon` — so on a fast success the chip can show the **old** icon for a frame or two after the spinner stops. Nothing is serialised between the two, deliberately: making the spinner wait for the bitmap would mean the UI observing the write it just caused, which is a second state machine for a cosmetic frame. R3.2 is satisfied by the new icon appearing without an app restart, not by appearing in the same frame the spinner ends; device check 45 records the lag as **not** a defect.

The delay sits in the **ViewModel**, not in the service, because the state it protects lives there (T5); putting it in the service would make a refresh started by any future caller pay for a UI concern, and would leave the state honest only by coincidence across rotation.

**On cancellation:** if `viewModelScope` is cancelled (the activity is finally destroyed) the `delay` in `finally` throws and the id is never removed — which is unobservable, because the ViewModel and its `StateFlow` die with it. The fetch and the write still complete (T3), so the icon appears next time. This is deliberate.

## 7. UI

### 7.1 `IconAction`: the host difference (T7)

`CredentialHeader.kt` gains a sibling of `HeaderTrailing`:

```kotlin
/**
 * What the header's icon slot is, per host (favicon-manual-refresh T7; the HeaderTrailing precedent,
 * favicon-display-name T6): list rows show the plain chip, the detail header of a healthy passkey
 * makes it the manual-refresh control. A broken passkey's detail header passes [None] — it has no
 * refresh affordance at all (M8). The broken *overlay* is not expressed here: it is data-driven and
 * appears in both hosts (M10, §7.4).
 */
sealed interface IconAction {
    data object None : IconAction

    class Refresh(val refreshing: Boolean, val onClick: () -> Unit) : IconAction
}
```

and the shared header takes it as a required parameter, so neither host can forget to choose:

```kotlin
@Composable
fun CredentialHeader(
    item: CredentialItem,
    trailing: HeaderTrailing,
    iconAction: IconAction,
    modifier: Modifier = Modifier,
) {
```

`CredentialListScreen.CredentialRow` passes `IconAction.None` as its third argument and is otherwise unchanged, so a list row has no clickable inside the row-level `clickable(onClick = onOpen)` and its geometry is identical to today's. `CredentialDetailScreen` maps the data to the action in **one** place:

```kotlin
    // Broken passkeys are excluded from refresh (M8): no badge, no click. The prohibition sign is
    // not decided here — it follows !item.hasKey inside the header, in the list too (M10).
    val iconAction = if (item.hasKey) IconAction.Refresh(refreshing, onRefreshIcon) else IconAction.None
    …
    CredentialHeader(item, HeaderTrailing.Edit { editing = true }, iconAction)
```

### 7.2 The chip as a control, and the 48 dp target (T8)

```kotlin
/** The Material minimum touch target. The chip is just under it at the default font scale (§13). */
private val MIN_TOUCH = 48.dp

/**
 * The header's icon column. A list row keeps the chip's own size; the detail header of a healthy
 * passkey widens it to the touch minimum, because there the chip is a button (R1.4). It never
 * shrinks the chip: at large font scales `headerIconSize()` is already the larger value.
 *
 * The detail card's content indent uses this same function (R5.3), so the pills and the property
 * table stay aligned with the header's text. That is why the number is explicit here rather than
 * left to `minimumInteractiveComponentSize()`, which would express it only through
 * `LocalMinimumInteractiveComponentSize` and would centre the chip inside the enforced size (T8).
 */
@Composable
fun headerIconColumnWidth(action: IconAction): Dp =
    if (action is IconAction.Refresh) maxOf(headerIconSize(), MIN_TOUCH) else headerIconSize()
```

The icon slot itself:

```kotlin
@Composable
private fun HeaderIcon(item: CredentialItem, action: IconAction) {
    val size = headerIconSize()
    val broken = !item.hasKey                                   // the same signal the name line uses
    val refresh = action as? IconAction.Refresh                 // bound once; null for a list row
    val busy = refresh?.refreshing == true
    val desc = refresh?.let {
        stringResource(if (it.refreshing) R.string.refresh_icon_busy else R.string.refresh_icon)
    }
    Box(
        Modifier
            .size(headerIconColumnWidth(action))
            .then(
                if (refresh == null || desc == null) Modifier
                else Modifier
                    // Disabled while in flight: the spinner is the "ignore further taps" state (M4).
                    .clickable(enabled = !refresh.refreshing, role = Role.Button, onClick = refresh.onClick)
                    .semantics(mergeDescendants = true) { contentDescription = desc },
            ),
        // TopStart, not Center: the 48 dp column is wider and taller than the 44 dp chip, and
        // centring it would draw the chip ~2 dp down and ~2 dp in from where it sits today. The
        // extra pointer area therefore extends past the chip's end and bottom edges only (§7.2).
        contentAlignment = Alignment.TopStart,
    ) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            if (busy) {
                // Replaces the chip's content for the duration of the fetch (M4).
                CircularProgressIndicator(Modifier.size(size))
            } else {
                CredentialIconChip(item.icon, size)             // unchanged: full size, unclipped (G1d-D19)
                // Data-driven, both hosts (M10, §7.4).
                if (broken) BrokenChipOverlay(size)
                else if (refresh != null) RefreshBadge(size, Modifier.align(Alignment.BottomEnd))
            }
        }
    }
}
```

and `CredentialHeader`'s icon call site becomes `HeaderIcon(item, iconAction)` in place of `CredentialIconChip(item.icon, headerIconSize())`.

Three consequences, stated plainly:

- **The chip's own drawing is untouched.** `CredentialIconChip` keeps its signature, its `ContentScale.Fit`, its dark-theme disc and its `contentDescription = null`; the badge, the spinner and the overlay are siblings in the inner `Box`, and the later children draw on top. Nothing is clipped, so G1d-D19 survives.
- **The detail header's text column shifts by ~4 dp**, and that is the *only* geometric change. It is settled (M12). At the default font scale the icon column goes 44 → 48 dp; at large font scales `headerIconSize()` is already ≥ 48 dp and nothing moves at all. The detail card's indent moves with the column, because `CredentialDetailScreen` changes `Modifier.padding(start = headerIconSize() + HEADER_GAP)` to `Modifier.padding(start = headerIconColumnWidth(iconAction) + HEADER_GAP)`, so pills and property table stay aligned with the header text. The **list row is unaffected** (it passes `None`, so its column is `headerIconSize()` exactly as today).
  **This widening of the detail card's icon column supersedes `G1b-R4.7`** — passkey-list-polish's *"width equals the combined height of the two header lines"* — **for the detail card only**: the width becomes `max(that, 48.dp)`, and because the card's indent is derived from the very same function, R4.7's actual purpose, the alignment of the pills and the property table with the header's text, is preserved rather than broken. The **list row keeps R4.7's width exactly**, since it passes `IconAction.None`. The earlier spec folder is not edited (T8).
  The **chip itself does not move or change size**, and that is a property of `contentAlignment = Alignment.TopStart` above, not an accident: the widened column grows towards the row's end and bottom, and the chip stays pinned where it is drawn today — the header `Row` uses `verticalAlignment = Alignment.Top`, so the chip's top is the row's top in both the old and the new layout. `Alignment.Center` would have shifted it ~2 dp down and ~2 dp in, and `Modifier.minimumInteractiveComponentSize()` would do exactly the same (it centres its content inside the enforced 48 dp), which is a second reason T8 does not use it.
  **The detail header's row height does not change either**, on one premise worth stating: `HeaderTrailing.Edit` renders an `IconButton`, which already reserves a 48 dp target, so the detail header's `Row` is already ≥ 48 dp tall and the 48 dp icon column fits inside it. The premise is recorded in §13 item 9; if it proves false the row grows by ≤ 4 dp at the default font scale, which device check 44 explicitly allows rather than treats as a defect.
  A custom layout modifier that reports the chip's size while letting a 48 dp pointer area overflow into the card's padding is not used, because it depends on hit-testing outside a parent's bounds, which is not a documented guarantee. Device check 48 judges the **alignment** (that pills and table start exactly under the name at both font scales), not the 4 dp shift (M12).
- **A broken passkey's detail header uses the narrow column** (`None`), i.e. the same geometry as a list row. Two detail screens are never seen side by side, and the indent follows the same function, so alignment holds within each screen.

### 7.3 The refresh badge (T9, M3)

```kotlin
/** The refresh badge's diameter: proportional to the chip, never below the ~16 dp the maintainer named. */
private const val BADGE_SCALE = 0.36f
private val BADGE_MIN = 16.dp

/**
 * The avatar-edit idiom (M3): a small refresh glyph at the chip's bottom-end corner, on a disc in the
 * card's own container colour, so it reads over a light favicon, a dark one and the KeltKey chip
 * alike. Decorative — the chip's own node carries the description (§7.6).
 */
@Composable
private fun RefreshBadge(chip: Dp, modifier: Modifier = Modifier) {
    val badge = maxOf(BADGE_MIN, chip * BADGE_SCALE)
    Box(
        modifier
            .size(badge)
            .clip(CircleShape)
            .background(CardDefaults.cardColors().containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Refresh, contentDescription = null, Modifier.size(badge * GLYPH_SCALE))
    }
}
```

with `private const val GLYPH_SCALE = 0.8f`. At the default font scale the badge is ≈ 16 dp (44 × 0.36 = 15.8, floored at 16) and it grows with the chip at larger font scales. The disc colour is read from `CardDefaults.cardColors().containerColor` — the **default** card container colour, which is the colour of the `Card` the header sits in because neither host overrides `Card`'s `colors` (both are a bare `Card(Modifier.fillMaxWidth())`: `CredentialListScreen.kt:148` and `CredentialDetailScreen.kt:116`; if one ever does, the badge's disc colour must be passed in instead). That keeps the badge readable in both themes without naming a colour. The glyph sits on a filled disc in the card's container colour, with no separate border: wherever the badge overlaps the favicon, the card's colour separates the two. If a device check finds the badge's edge indistinct over a busy favicon, the single-line remedy is `Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)` on the same `Box` (check 44). The accessor is verified in the pinned material3 (§13.1 V4), so there is no fallback branch. The glyph takes `LocalContentColor`, which the `Card` sets to `onSurface` — the same colour as the name, matching the dark-theme disc idiom.

**Two unrelated things are called "disc", and this spec changes neither of the existing ones.** The word names (1) the **existing dark-theme disc behind the favicon** in `CredentialIconChip` — `drawBehind { drawCircle(disc, radius = size.minDimension / 2 - DISC_INSET.toPx()) }` with `val disc = if (isSystemInDarkTheme()) LocalContentColor.current else null` (`CredentialHeader.kt:93–103`), i.e. a disc in the dark theme and none in the light one (**G1d-D21**) — and (2) the **badge's own backing disc** printed above, which is a **new** element introduced by this spec. **This spec does not touch the existing favicon disc**: not its colour, not its `DISC_INSET`, not its theme condition, in either theme and in either host. `CredentialIconChip` is in §3's *Not changed* list for its body and is left unchanged by task 5 (§10 states the same as an invariant). Consequently **no existing colour changes anywhere**: the badge adds a colour where there was no element before.

The badge is drawn **inside** the chip's square (bottom-end corner, no offset), so it cannot overflow the icon column and cannot affect layout.

**Glyph availability.** `Icons.Filled.Refresh` belongs to the `material-icons-core` set the project already depends on, as every icon in use today does (`Edit`, `Delete`, `Info`, `Search`, `Clear`, `ArrowBack`, `KeyboardArrowRight`): `androidx/compose/material/icons/filled/RefreshKt.class` is present in `material-icons-core-android/1.7.8` (§13.1 V1). **No drawable fallback is needed, and no dependency is added** — `material-icons-extended` is forbidden (AC 15).

### 7.4 The prohibition sign (T10, T12, M8, M10)

It is drawn, not iconised:

```kotlin
/** The prohibition sign's stroke, as a fraction of the chip: ≈4.4 dp at a 44 dp chip. */
private const val BROKEN_STROKE = 0.10f

/** cos 45° = sin 45°: the diagonal bar's half-length along each axis. */
private const val DIAGONAL = 0.7071f

/**
 * The broken passkey's prohibition sign (M8, M10): a ring and a diagonal bar over the chip, in the
 * scheme's error colour, so it is louder than the name's strike-through — which the maintainer
 * called "not very loud" — and tone-correct in both themes (R4.6).
 *
 * Driven by `!item.hasKey`, so it appears in the list row **and** in the detail header. Decorative
 * and non-interactive: it only draws, so the list row's own click still opens the detail screen
 * (R4.5), and "broken" is announced once, by `nameA11y` (§7.6).
 */
@Composable
private fun BrokenChipOverlay(chip: Dp, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.error
    Canvas(modifier.size(chip)) {
        val stroke = size.minDimension * BROKEN_STROKE
        val centre = Offset(size.width / 2, size.height / 2)
        val radius = size.minDimension / 2 - stroke / 2
        drawCircle(ink, radius = radius, center = centre, style = Stroke(stroke))
        val d = radius * DIAGONAL
        drawLine(
            ink,
            // top-left to bottom-right (Canvas coordinates; the sign is layout-direction independent)
            Offset(centre.x - d, centre.y - d),
            Offset(centre.x + d, centre.y + d),
            strokeWidth = stroke,
        )
    }
}
```

**Why this treatment, judged against M10's own criterion — "louder than a strike-through".** A ~16 dp corner badge would be too timid as the primary broken cue, because at list-row size a 16 dp mark competes with the `🪪` marker and loses. The chosen treatment is loud by two independent means at once: it spans the chip's **whole width** (≈44 dp, the largest single element in the row), and it uses the scheme's **error** colour, which no other element of a list row uses. The ring-and-bar shape is the universally read "not allowed" sign, and a 10 % stroke (≈4.4 dp) is heavy enough to survive a busy favicon underneath and a 1 px-ish hairline at low density.

**One drawing for both chip kinds.** The ring is inscribed in the chip's `size(chip)` square, so it sits on the KeltKey fallback's clipped disc and over a stored favicon alike, and the drawing never leaves the chip's own bounds. `BrokenChipOverlay` therefore takes neither the icon nor its shape: a square favicon, a round one, a fitted non-square one and the KeltKey chip all get the same ring and bar, with the chip itself left as `CredentialIconChip` draws it. The sign reads over a real favicon (the 4.4 dp stroke survives a busy icon), over the KeltKey chip (the chip is light in both themes, so the error ink contrasts), and in the dark theme (where `error` is the scheme's light-on-dark variant). Device check 49 judges both chip kinds separately, in both themes.

**`Canvas` rather than a glyph, because it is the only route that does not add a dependency.** The resolved `material-icons-core-android/1.7.8` artifact carries 49 `filled` classes, and **none** of them is a prohibition symbol: `androidx/compose/material/icons/filled/BlockKt.class` is absent, as are `Cancel`, `DoNotDisturb` and `NotInterested` (§13.1 V2). The glyph route would therefore require `material-icons-extended`, which AC 15 forbids. Drawing it also keeps the two things that actually decide whether M10 is satisfied — stroke weight and exact scheme colour — in one place each that a device check can tune (T10); the in-file precedent is `CredentialIconChip`'s `drawBehind { drawCircle(…) }`.

**Scope.** Both hosts, every broken passkey, nothing else: a healthy passkey never shows it, and the sign says nothing about the refresh control. On the detail page of a broken passkey it simply replaces where the badge would have been drawn, because `IconAction.None` draws no badge.

### 7.5 Interaction with the existing broken cues (T12, M11)

Today's cues stay, by decision (**M11**): the struck-through name, the detail page's `broken_pill`, and the a11y words. The new overlay is a fourth, deliberately louder one, and `G1b-M9`/`G1b-D21`'s single-**function** guarantee — passkey-list-polish's, which put the cue in `brokenCue()` and said a flip to `❌` is an edit to that function alone — does not survive it (M9). This spec therefore declares a new, weaker but true invariant:

> **Broken-state presentation lives in `CredentialHeader.kt`, in exactly two adjacent file-private functions:** `brokenCue()` owns the **name line** (the strike-through today, an `❌` marker if that is ever flipped), and `BrokenChipOverlay()` owns the **chip**. No other file expresses broken presentation, except the detail page's `broken_pill`, which `Pills` has owned since passkey-list-polish and which this spec does not touch.

**Three source comments become false once `BrokenChipOverlay` renders in both hosts, and all three change in task 5:**

- **`CredentialHeader.kt`, `brokenCue()`'s KDoc** — *"THE single place where the broken state's presentation is expressed (M9, D21)"*, whose `M9, D21` are passkey-list-polish's `G1b-M9`/`G1b-D21`. It becomes a statement that it is the single place for the **name line**, that the chip's overlay is its sibling in this file (favicon-manual-refresh M9, M10, T12), and that flipping to the `❌` variant is still a one-line change **there** — but no longer the only broken-state edit in the codebase.
- **`CredentialHeader.kt:165`**, the call-site comment `val cue = brokenCue(…)   // §8.5 — the one place`, three lines above the header's icon call in the same file. It becomes:

  ```kotlin
  // §8.5 — the one place for the name line (the chip's cue is BrokenChipOverlay, T12)
  ```

- **`CredentialListScreen.kt:144`**, in `CredentialRow`'s KDoc: *"(D7, M12). A broken passkey is recognisable here alone — its name is struck through (§8.5)."* After this change the row's **primary** cue is the prohibition sign, so "recognisable here alone — its name is struck through" tells the next reader the opposite of what M10 decided. It becomes:

  ```kotlin
  * (D7, M12). A broken passkey is recognisable from the row alone: the prohibition sign over its
  * chip (favicon-manual-refresh M10) and its struck-through name (§8.5).
  ```

Two comments in the same area are **deliberately left as they are**, and task 5 says so explicitly so that neither is "tidied" by accident:

- **`CredentialHeader`'s own KDoc** (line 156) — *"The two-line passkey block: site icon · stored display name (struck through when broken) + marker / username · trailing control. The only copy …"*. It stays a **layout-level summary** of the block's four slots, and it remains true: the badge, the spinner and the overlay are all *inside* the "site icon" slot, which `HeaderIcon` now owns, and enumerating them here would duplicate `IconAction`'s and `HeaderIcon`'s own KDocs in a comment whose job is to name the slots. Only the function's **signature** changes (the new `iconAction` parameter), which the sealed type documents itself.
- **`CredentialDetailScreen`'s top-bar comment**, which explains that the title is not struck through because `brokenCue()` is private to `CredentialHeader.kt`. It stays true and keeps its wording; the title is unaffected by the overlay (G1b-M17).

### 7.6 Semantics (M3, M10, R4.5)

- **The tappable chip** gets a real content description — `refresh_icon` ("Refresh site icon") when idle, `refresh_icon_busy` ("Refreshing site icon") while in flight — with `role = Role.Button` and `mergeDescendants = true` on the clickable node, so TalkBack announces one button. While in flight `clickable(enabled = false)` makes it announce as disabled, which is honest.
- **In a list row** nothing changes: `IconAction.None` adds no clickable and no semantics, so the chip stays decorative and the row keeps announcing as one actionable element (G1b-R2.10).
- **The name row's merged node is untouched.** Its `Modifier.semantics(mergeDescendants = true) { contentDescription = nameForA11y }` covers the name row only — the icon slot is a **sibling** inside the header `Row`, not a descendant — so the new button cannot be swallowed by it and cannot change what it announces. This is nonetheless a device-test item (check 51), because merged semantics have surprised this codebase before.
- **The badge and the overlay are decorative** (`contentDescription = null`, no node of their own). Broken is announced exactly once, by `nameA11y`'s "*name*, broken"; no second announcement is added (R4.5). M10 made the sign a **visual** cue for a fact that is already spoken, so adding a second announcement would say "broken" twice and nothing new.

## 8. Plumbing and strings

### 8.1 Threading, following `onRename` (G1d §8.5)

`CredentialDetailScreen` gains two parameters:

```kotlin
fun CredentialDetailScreen(
    item: CredentialItem,
    onBack: () -> Unit,
    onDelete: (CredentialEntity) -> Unit,
    onRename: (String) -> Unit,
    refreshing: Boolean,
    onRefreshIcon: () -> Unit,
)
```

`CredentialsRoute` gains `refreshing: Set<String>` and `onRefreshIcon: (CredentialEntity) -> Unit` and narrows both for the selected credential, exactly as it already narrows `onRename`:

```kotlin
        CredentialDetailScreen(
            selected,
            onBack = { selectedId = null },
            onDelete = onDelete,
            onRename = { onRename(selected.entity, it) },
            refreshing = selected.entity.credentialId in refreshing,
            onRefreshIcon = { onRefreshIcon(selected.entity) },
        )
```

`MainActivity` binds them to the ViewModel:

```kotlin
                    val vm = viewModel {
                        CredentialListViewModel(container.repository, container.keyStore, container.faviconService)
                    }
                    val items by vm.items.collectAsStateWithLifecycle()
                    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
                    CredentialsRoute(
                        items,
                        onDelete = vm::delete,
                        onRename = vm::setDisplayName,
                        onRefreshIcon = vm::refreshIcon,
                        refreshing = refreshing,
                        onOpenSetup = { showOnboarding = true },
                    )
```

`CredentialListScreen` is not given the set: list rows have no spinner (R5.1), so passing it would only invite one.

### 8.2 Recomposition cost

`refreshing` is a `Set<String>` collected at the activity level, so every refresh start and end recomposes `CredentialsRoute`. The list path is unaffected in output (rows take no refresh state) and the detail path is one header. This is the same shape as `items` and needs no optimisation.

### 8.3 Strings

In the "Credential list" block of `res/values/strings.xml`, both referenced by §7.2 in the same change (so `lintDebug` reports no `UnusedResources`):

```xml
<!-- Manual favicon refresh (favicon-manual-refresh R1.4) -->
<string name="refresh_icon">Refresh site icon</string>
<string name="refresh_icon_busy">Refreshing site icon</string>
```

No string is added for the prohibition sign: it is decorative, and "broken" is already announced by `name_broken_a11y` / `name_broken_attested_a11y` (R4.5, §7.6). An unreferenced string would also fail lint.

## 9. Error handling, per operation

Every failure of a refresh is **silent to the user** (M5) and leaves the stored icon alone (M7). "Logged" always means `android.util.Log` with `TAG = "KeltKey"`, hosts only.

| Operation | Failure condition | Fatal? | What the caller receives | Logged |
|---|---|---|---|---|
| `fetcher.fetch(rpId)` | every source fails (offline, DNS, TLS, 403, 404, too large, undecodable, time budget) → `FaviconOutcome.NotFound` | recoverable: the user may tap again; one attempt, no auto-retry (M1) | nothing — `refresh` returns normally; the spinner stops | `I` `Favicon refresh: none for <rpId>: <SOURCE>@<host>: <reason>, …` |
| `fetcher.fetch(rpId)` | an unexpected exception (`RuntimeException`, `OutOfMemoryError`-free decoder paths, programming error) | recoverable; treated as a failed attempt | nothing; the spinner stops | `W` `Favicon refresh: fetch for <rpId> failed` + stack trace |
| `repository.setIcon` | returns `0`: the row is gone (deleted or replaced by `insertReplacing`) while the fetch ran | recoverable; the icon is discarded (G1d-R4.4) | nothing; the detail screen has already popped back to the list (`CredentialsRoute`'s `LaunchedEffect`) | `I` `Favicon refresh: <id8> gone; icon for <rpId> discarded` |
| `repository.setIcon` | throws (SQLite error, disk full) | recoverable; the stored icon is unchanged | nothing; the spinner stops | `W` `Favicon refresh: fetch for <rpId> failed` + stack trace |
| `favicons.refresh` | the coroutine is cancelled (activity finally destroyed) | not user-visible: the ViewModel dies with the activity | the fetch and the write still complete (`NonCancellable`); the icon appears next time the passkey is shown | the attempt's own line, as above |
| `refreshIcon` | a second tap while the same credential is in flight | not an error | ignored; nothing starts | **not** logged — a tap is not an event worth a line, and logging it would spam |
| `refreshIcon` | a manual refresh overlapping the **registration-path** attempt for the same credential (register, open the detail page, tap while the fire-and-forget attempt still runs) | not an error | both attempts write only `icon`; the later write wins and both values are legitimate icons. The in-flight set tracks the manual attempt only, and `appScope` is independent of `viewModelScope` | each attempt's own line, distinguishable by the `Favicon` vs `Favicon refresh` prefix (T4) |
| the chip | a tap on a broken passkey's chip | not an error | nothing happens: there is no clickable node (M8) | not logged |
| `FaviconFetcher` worst case | the fetch runs the full 30 s budget (G1d-T16) | accepted | the spinner spins for up to ~30 s; there is no cancel (R3.6) | the attempt's own line when it ends |

The service **never** throws into the ViewModel: `attempt` catches everything except `CancellationException`, and inside `refresh` the body is `NonCancellable`, so the only exception that can reach `refreshIcon` is the cancellation of its own coroutine, whose `finally` is covered above. The ViewModel therefore needs no `try`/`catch` of its own beyond the `finally` that clears the spinner.

## 10. Validation and invariants

**External inputs.** This feature adds **one** user input — a tap — and no text, no URL and no number the user can supply. The other inputs are unchanged and keep their existing validation:

| Input | Required / optional | Type and limits | On failure |
|---|---|---|---|
| The tap on the chip | the only new input | none: a click with no payload | ignored while in flight (`enabled = false` plus the ViewModel's set); impossible on a broken passkey (no clickable node) |
| `entity.rpId`, read from the row | required, non-null | already validated at registration by `RpIdValidator` (lower-case, ≥ 2 labels, not an IPv4 literal); each derived URL is re-checked by `UrlPolicy` on **every** hop | that source fails with an `Attempt` reason; unchanged behaviour |
| `entity.credentialId`, read from the row | required, non-null | the row's primary key | `setIcon` returns 0 → logged, icon discarded |
| the network response | n/a | unchanged: HTML ≤ 64 KB truncated, icon ≤ 32 KB rejected, ≤ 5 redirects, HTTPS only, 30 s budget, decoder guards 16–4096 px, stored ≤ 128×128 PNG | unchanged: an `Attempt` reason, then `NotFound` |

**Invariants and who owns each.**

| Invariant | Owner | Why that layer |
|---|---|---|
| A failed refresh never clears a stored icon (M7) | the **data layer's shape** (T11): `CredentialDao` exposes only `updateIcon(id, png: ByteArray)`; there is no `clearIcon` and no nullable-PNG write | structural beats a check: no branch anywhere *can* clear the column, so the invariant cannot be broken by a later edit to the service |
| A broken passkey is never refreshed (M8) | the **UI**, in one place: `CredentialDetailScreen`'s `IconAction` mapping, which is the only producer of a `Refresh` action | `hasKey` is a presentation-level signal the ViewModel computes once per emission from the Keystore; re-checking it in the ViewModel's `refreshIcon` would mean a second Keystore query for no gain, and a stray refresh of a broken passkey would be *harmless* anyway (it writes only `icon`). No second enforcement layer is added, deliberately |
| At most one refresh per credential at a time (M4, R2.6) | the **ViewModel**'s in-flight set (authoritative), with `clickable(enabled = !refreshing)` as the UI's own guard | the state must outlive the composable, so only the ViewModel can hold the authoritative answer |
| The spinner was visible for ≥ 450 ms (M6) | the **ViewModel**, where the state lives (T6) | a minimum enforced next to the fetch would not survive the state being reset by the UI lifecycle |
| Outcome reporting exists only in `Log` (M5) | **`FaviconService`**: it is the only place that sees an outcome, and it returns `Unit` | the ViewModel cannot report what it is never told; this makes "no snackbar" structural rather than a convention |
| Broken-state presentation lives in `CredentialHeader.kt`'s two functions (T12) | **`CredentialHeader.kt`**, by both functions being file-private | the one guarantee that survives M10; stated in code so a later reader is not misled by the old claim |
| The list row's geometry and gesture are unchanged (R5) | **`CredentialListScreen`**, by passing `IconAction.None` | the only screen that can introduce a row-level change |
| **No existing colour changes.** `CredentialIconChip`'s dark-theme disc behind the favicon (`G1d-D21`) keeps its colour, its `DISC_INSET` and its theme condition, in both themes and both hosts; the badge's backing disc is a **new** element and the only disc this spec introduces (§7.3) | **`CredentialHeader.kt`**, by `CredentialIconChip`'s body being left untouched (§3, task 5) | the two things called "disc" are unrelated. A diff of `CredentialIconChip` is the check |

## 11. Documentation

`README.md`: the *Maintainer-verified checks* list gains **checks 44–51**, all ⬜, worded as in [device-test.md](device-test.md), and the section intro's range is extended with a link to this device test. The passkey-list passage gains one sentence: on the detail page a tap on the site icon fetches it again, and a broken passkey shows a prohibition sign over its icon in the list as well. The *Security model and limitations* favicon bullet gains one sentence: besides the one-time fetch after a registration, the user can trigger the same single HTTPS fetch per passkey by tapping its icon, with the same hosts, the same exposure of the phone's IP address and timing, and still no third-party service.

`ROADMAP.md`: one new item for this feature in the established style, noting that it supersedes the "one attempt, no retry" statement of the site-icon item **as a product rule** (M1) while the registration path is unchanged; the earlier item's history is not rewritten.

`AndroidManifest.xml` is **not** changed: the INTERNET-permission comment already names the favicon fetch, and a manual refresh adds no new kind of network access.

## 12. Testability

**Unit-testable (JVM, JUnit 4, `app/src/test/java/…`).** Exactly one new piece of logic, by design:

- `MinSpinTest` for `minSpinRemaining`: `0 → 450`; `200 → 250`; `450 → 0`; `10_000 → 0`; `-5 → 450` (a clock that jumped backwards yields the full minimum — never more than `MIN_SPIN_MS`, and never a shortened spin, AC 13); and that the result is never negative. `favicon/MinSpin.kt` imports nothing from `android.*`, so it runs under the repo's existing unit-test setup (no `isReturnDefaultValues`).

**Not unit-testable, and why.** `FaviconService` imports `android.util.Log`, so by this repo's convention it is not a JVM-test subject; `CredentialListViewModel` needs `BitmapFactory`, `ViewModel` and a dispatcher harness; and the project has **no** `app/src/androidTest` and no Compose UI-test dependency (`README.md:107`: *"On-device behaviour is checked manually by the maintainer … there are no instrumented tests"*). Adding either would be a new dependency (AC 15). Therefore the badge, the spinner, the minimum spin, the touch target, the alignment, the prohibition sign, the themes and TalkBack are judged by **device checks 44–51**, and the compile gate `./gradlew assembleDebug testDebugUnitTest lintDebug` is the only automated verification of the rest.

**What keeps the untested parts honest.** The re-entrancy guard is one main-thread comparison (§6.2); the no-clear invariant is structural (T11); the no-report invariant is structural (§10); and the registration path's log lines are byte-identical to today's, so the existing G1d device checks remain valid evidence that nothing regressed there.

**A design that is hard to test, reconsidered.** The one place where testability pushed the design is §5.3: a service-owned hot flow of outcomes would have put UI state into an untestable singleton. The chosen shape keeps the only new *logic* pure and leaves the rest as thin, device-checked glue.

## 13. What is verified, and what is still to confirm

The build **runs in this sandbox**: the Android SDK is installed and `./gradlew --no-daemon assembleDebug` reaches `BUILD SUCCESSFUL` (AGP 9.4.1, Gradle 9.8.1, JDK 25, platform `android-37.0`, build-tools `37.0.0`). The environment and the gate command are documented once, in [`.kiro/steering/keltkey-build-env.md`](../../steering/keltkey-build-env.md), and are deliberately **not** repeated here. That file is **steering, not a spec file**, so it lives outside the four-file rule and is committed together with this spec (tasks.md task 2). The four library questions are answered below with their evidence, and what remains is only what needs a *measurement* or a *device*. No code was written to obtain this evidence: the artifacts were inspected and the existing source recompiled.

### 13.1 Settled here, by evidence

- **V1 — `Icons.Filled.Refresh` exists in `material-icons-core`.** `androidx/compose/material/icons/filled/RefreshKt.class` is present in the resolved `material-icons-core-android/1.7.8` artifact. The badge glyph (T9, §7.3) needs no drawable fallback and no new dependency, and task 1 carries no contingency for a missing glyph.
- **V2 — `material-icons-core` contains no prohibition glyph.** The same artifact holds 49 `filled` classes, and `filled/BlockKt.class` is **absent**, as are `Cancel`, `DoNotDisturb` and `NotInterested`. Drawing the sign with `Canvas` is therefore **the only route that does not add `material-icons-extended`**, which AC 15 forbids (T10, §7.4).
- **V3 — `minimumInteractiveComponentSize()` is not deprecated** at the project's pinned Compose version: `./gradlew --no-daemon :app:compileDebugKotlin --rerun-tasks` recompiles the whole module, including `Pills`'s three existing call sites, and emits **zero** Kotlin warnings. It does not affect T8, which declines the modifier because it centres its content and because the card's indent needs the number as a readable `Dp`.
- **V4 — `CardDefaults.cardColors().containerColor` resolves in a composable.** Inspected in the resolved `material3-android/1.4.0` artifact (behind BOM `2026.09.00`; `…/modules-2/files-2.1/androidx.compose.material3/material3-android/1.4.0/…/material3.aar`, `classes.jar`). `androidx/compose/material3/CardDefaults.class` declares

  ```
  public final androidx.compose.material3.CardColors cardColors(androidx.compose.runtime.Composer, int);
  ```

  — the `Composer, int` tail is the `@Composable` calling convention, so the no-argument `cardColors()` is callable from a composable — and `androidx/compose/material3/CardColors.class` declares

  ```
  public final long getContainerColor-0d7_KjU();
  ```

  which is the mangled accessor of the public `val containerColor: Color`. The badge's disc colour of §7.3 therefore compiles as printed, with **no fallback**, and no existing colour changes (§7.3, §10).

### 13.2 Still to confirm — at build time, or on the device

Items 1, 3 and 5 are settled in §13.1.

1. **`Icons.Filled.Refresh` resolves from `material-icons-core`** — **settled: yes** (V1).
2. **The chip is ≈44 dp at the default font scale**, hence just under 48 dp. Derived from the Material 3 **default type scale** (`titleMedium.lineHeight + bodyMedium.lineHeight`, and `KeltKeyTheme` sets no `Typography`) — **not measured, and not measurable here**: a working build does not yield the composed dp, and the project has no `androidTest` or Compose UI-test infrastructure to measure it with. The 44-vs-48 dp premise therefore stays **conditional**: if the chip is already ≥ 48 dp, `headerIconColumnWidth` widens nothing and the 4 dp shift of §7.2 never happens. **Device check 48 is its judge**, and the design is correct either way, because the width is a `max`.
3. **`CardDefaults.cardColors().containerColor` is readable in a composable** — **settled: yes** (V4). §7.3 has no fallback branch, and task 1 carries no probe for it.
4. **`CircularProgressIndicator(Modifier.size(size))` looks right at chip size** with the artifact's default stroke; the precedent use in `CredentialListScreen` passes no size. Device check 46 judges it; the stroke can be set explicitly if it is too thin or too heavy.
5. **`minimumInteractiveComponentSize()`'s deprecation status** — **settled: not deprecated** (V3), and irrelevant to T8 either way, because this design does not use it for the chip. `Pills` keeps its existing use, unchanged.
6. **Every import the printed code newly needs** resolves in the pinned BOM and coroutines version — assumed, confirmed by the compile. This is the compile gate's checklist. In `CredentialHeader.kt`: `androidx.compose.foundation.clickable`, `androidx.compose.foundation.Canvas`, `androidx.compose.ui.semantics.Role`, `androidx.compose.ui.geometry.Offset`, `androidx.compose.ui.graphics.drawscope.Stroke` (the two draw calls themselves — `drawCircle`, `drawLine` — are `DrawScope` members and need **no** import; only `Stroke` does), `androidx.compose.material3.CardDefaults`, `androidx.compose.material3.CircularProgressIndicator`, `androidx.compose.material.icons.filled.Refresh` (V1) — `Box`, `size`, `clip`, `background`, `Alignment`, `MaterialTheme`, `Icon`, `stringResource`, `semantics`, `contentDescription`, `CircleShape` and `Dp`/`dp` are already imported there. In `CredentialListViewModel.kt`: `kotlinx.coroutines.flow.MutableStateFlow`, `kotlinx.coroutines.flow.asStateFlow`, `kotlinx.coroutines.flow.update`, `kotlinx.coroutines.delay`, `net.keltsch.keltkey.favicon.FaviconService`, `net.keltsch.keltkey.favicon.minSpinRemaining` and `net.keltsch.keltkey.favicon.monotonicMillis` (`Dispatchers`, `StateFlow`, `launch` and `viewModelScope` are already imported there). In `FaviconService.kt`: `kotlinx.coroutines.NonCancellable` and `kotlinx.coroutines.withContext`.
7. **The prohibition sign's loudness and stroke weight** are design choices that only a device can judge (check 49). The geometry is two `private const val`s in one file, `BROKEN_STROKE` and `DIAGONAL`.
8. **Merged semantics** on the name row do not swallow the new button (§7.6) — reasoned from the code, confirmed by check 51.
9. **The detail header's row is already ≥ 48 dp tall**, because `HeaderTrailing.Edit`'s `IconButton` reserves a 48 dp target (the existing in-file comment says so: *"IconButton gives the 48 dp target"*). On that premise the 48 dp icon column changes no height. **Not measured**; if it is false, the detail header's row grows by ≤ 4 dp at the default font scale — allowed by check 44, not a defect. The list row cannot be affected either way: it passes `IconAction.None`.
