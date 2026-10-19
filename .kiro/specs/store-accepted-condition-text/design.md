# KeltKey — Design: store the accepted condition text

Related: [requirements](requirements.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [welcome gate requirements](../welcome-gate-info-page/requirements.md) ("G1g-R*n*") · [welcome gate design](../welcome-gate-info-page/design.md) ("G1g M*n*", "G1g T*n*")

## 0. Decision log

### 0.1 Maintainer decisions

| # | Decision | Overrules |
|---|---|---|
| M1 | **On acceptance three values are stored together:** `acceptedAt` (epoch milliseconds), `acceptedText` (the condition text exactly as displayed, in the locale active at acceptance) and `acceptedReferenceHash` (the reference hash of the en_US condition text). | **G1g M4** and **G1g T1** (only the moment is stored; accepted exactly while a moment is stored); **G1g-R1.1** |
| M2 | **The condition text is only the checkbox statement** (`welcome_confirm` with `app_name`), not the Welcome page's heading, intro or warning paragraphs. | — |
| M3 | **The reference hash is SHA-256 over the UTF-8 bytes of the en_US condition text, truncated to 16 lowercase hex characters (64 bits).** The text is resolved under `Locale.US` independent of the app's locale and formatted exactly as displayed in en_US. | — |
| M4 | **The gate passes only while all three values are present and the stored hash equals the hash of the current en_US condition text.** Every change of the en_US text, typo fixes included, asks for acceptance again; a change of another locale's translation does not. | **G1g M4** (accepted exactly while a moment is stored) |
| M5 | **A repeated Welcome visit looks exactly like the first one:** no hint that the condition changed, no new string. | — |
| M6 | **A new acceptance overwrites the record; a mismatch never clears it.** Until a new acceptance is made, the old record stays intact and can still be read and validated. No history. A current acceptance is kept as it is when Continue is pressed again (R1.4). | **G1g T1** and **G1g-R1.3** (an already stored moment is kept, so the date never changes) for a record that no longer matches: its moment is replaced by a new acceptance. |
| M7 | **The Info page shows the stored `acceptedText` and `acceptedAt`**, never the current string resource; a later locale change does not change the shown statement. | **G1g M19**, **G1g T15** and **G1g-R5.3** (the confirmed statement is the checkbox label from the same string resource) |
| M8 | **No migration, no backfill, no legacy handling.** A record lacking any of the three values means "show the gate". | — |
| M9 | **A unit test pins the reference hash of the current en_US condition text** as a hex string constant, so any edit of the en_US text fails the build until the constant is updated; the hash function and the gate logic are unit-tested too. | — |
| M10 | **The date line stands above the confirmed statement**: "Confirmed on {date}:" (`welcome_confirmed_on`), in italics, flush with the section's start edge (start-aligned, so it mirrors in right-to-left layouts), starting with a capital letter where the language capitalizes and ending with the language's colon; the checkmarked statement follows below it. | **G1g M19** and **G1g-R5.3** (the line "confirmed on {date}" directly below the statement, starting where the statement's text starts); **G1g T15** (the date line below the statement row with `padding(start = 36.dp)`) |

### 0.2 Design decisions

| # | Decision | Overrules | § |
|---|---|---|---|
| T1 | **The record stays in SharedPreferences `app_settings`**, next to `send_attestation`, with the keys `welcome_accepted_at` (`Long`, unchanged name), `welcome_accepted_text` (`String`) and `welcome_accepted_reference_hash` (`String` matching `^[0-9a-f]{16}$`). The acceptance has never been in Room, so `KeltKeyDatabase`, its version and `app/schemas/…/1.json` are untouched. | — | §3 |
| T2 | **Atomic write and snapshot read.** One `prefs.edit()` with three `put…` calls and one `commit()`; one `prefs.all` snapshot for reading, so a reader never sees a mix of two records. | — | §3 |
| T3 | **The rules are pure Kotlin in `data/WelcomeAcceptance.kt`**: `Acceptance`, `conditionReferenceHash`, `acceptanceOf`, the `AcceptanceStorage` interface and the class `WelcomeAcceptance`. `AppSettings` supplies the SharedPreferences storage and the reference hash. | — | §4 |
| T4 | **"Accepted" means a current acceptance for every reader.** `AppSettings.welcomeAccepted` keeps its name and is `welcomeAcceptance != null`, so the create query and `Authenticator` follow the new gate without code changes. | — | §5 |
| T5 | **The displayed text comes from the Welcome page's own composition**: `WelcomeScreen` resolves `welcome_confirm` once, shows it as the label and passes the same `String` to `onContinue`. | — | §6 |
| T6 | **The reference hash is computed lazily once per process in `AppSettings`** from `appContext.createConfigurationContext(config with Locale.US)`. | — | §4.3 |
| T7 | **The acceptance log line carries the reference hash** (`MainActivity: welcome accepted (reference $hash)`), so a device check can compare it with the pinned constant. | — | §6 |
| T8 | **The pin test resolves the text from the resource files** of both source sets and pins one constant per build: release (`values/` `app_name` "KeltKey") and debug (`src/debug/res/values/` `app_name` "KeltKey Dev"). | — | §8 |
| T9 | **TalkBack reads the accepted statement as one element in the visual order**, "Confirmed on {date}: Accepted, {statement}": the `Column` sets `clearAndSetSemantics { contentDescription = "$confirmed $accepted, $statement" }` and the check icon has `contentDescription = null`, so the order does not depend on how merged children are joined. | **G1g T15** (merged children read as "Accepted, …, confirmed on …") | §6 |

## 1. Overview

The acceptance is a small record in the `app_settings` SharedPreferences file, read and written only through `AppSettings` (G1g T1). This change widens it from one `Long` to three values, moves the decision "is the user accepted?" into a pure, unit-tested class, and makes the Info page render the stored values, with the date line above the statement (M10). No screen or navigation rule changes, and the only string change is the text of `welcome_confirmed_on`: `shownScreen`, `startScreen`, `createOffer` and `Authenticator` keep consuming the same `Boolean`, which now means "a complete record whose reference hash matches this build".

## 2. Technology stack (locked)

Kotlin, Android SharedPreferences (`Context.getSharedPreferences`, `Editor.commit`, `getAll`), `java.security.MessageDigest` ("SHA-256", guaranteed on every Java/Android platform), `Context.createConfigurationContext`, Jetpack Compose. Tests: JUnit 4 on the JVM, `javax.xml.parsers` for the resource files as in `TranslationCatalogTest`. No new dependency, no Robolectric, no DataStore, no Room change.

## 3. Where the acceptance lives

`app/src/main/java/net/keltsch/keltkey/data/AppSettings.kt`, SharedPreferences file `app_settings` (`MODE_PRIVATE`), excluded from backup and transfer by `allowBackup="false"` and `data_extraction_rules.xml` (unchanged). `KeltKeyDatabase` holds only credentials; it is not touched, so there is no version bump, no `Migration` and no regenerated schema.

| Key | Type | Value |
|---|---|---|
| `welcome_accepted_at` | `Long` | `acceptedAt`, epoch milliseconds, > 0 |
| `welcome_accepted_text` | `String` | `acceptedText`, non-blank |
| `welcome_accepted_reference_hash` | `String` | `acceptedReferenceHash`, exactly 16 lowercase hex characters (`^[0-9a-f]{16}$`) |

**Atomicity.** `SharedPreferencesImpl.EditorImpl.commit()` applies all pending puts to the in-memory map in one locked step (`commitToMemory`) and then writes the whole file by write-to-backup-and-rename, so a crash leaves either the old or the new file. `getAll()` returns a copy of the map taken under the same lock, so one snapshot never mixes old and new values; three separate `getLong`/`getString` calls could interleave with a commit and are not used. A build of `main` wrote only `welcome_accepted_at`; such a file is an incomplete record and shows the gate (M8).

## 4. `data/WelcomeAcceptance.kt` (new, pure)

```kotlin
/** One acceptance of the Welcome condition (store-accepted-condition-text M1). */
data class Acceptance(val acceptedAt: Long, val acceptedText: String, val acceptedReferenceHash: String)

/** Where the record is kept; one implementation over SharedPreferences in AppSettings, a map in tests. */
interface AcceptanceStorage {
    /** A consistent copy of every stored value (SharedPreferences.getAll). */
    fun snapshot(): Map<String, *>
    /** Replaces all three values in one atomic write; false if it was not persisted. */
    fun write(acceptance: Acceptance): Boolean
}

const val KEY_ACCEPTED_AT = "welcome_accepted_at"
const val KEY_ACCEPTED_TEXT = "welcome_accepted_text"
const val KEY_ACCEPTED_REFERENCE_HASH = "welcome_accepted_reference_hash"

private val REFERENCE_HASH = Regex("^[0-9a-f]{16}$")

/** First 8 bytes of SHA-256 over the UTF-8 bytes of [text], as 16 lowercase hex chars (M3). */
fun conditionReferenceHash(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        .take(8).joinToString("") { String.format(Locale.ROOT, "%02x", it.toInt() and 0xFF) }

/** The complete record in [values], or null if any value is missing or malformed (M8, R1.3). */
fun acceptanceOf(values: Map<String, *>): Acceptance? {
    val at = (values[KEY_ACCEPTED_AT] as? Long)?.takeIf { it > 0L } ?: return null
    val text = (values[KEY_ACCEPTED_TEXT] as? String)?.takeIf { it.isNotBlank() } ?: return null
    val hash = (values[KEY_ACCEPTED_REFERENCE_HASH] as? String)?.takeIf { REFERENCE_HASH.matches(it) } ?: return null
    return Acceptance(at, text, hash)
}

/** The gate (M4, M6). [referenceHash] is the reference hash of the running build. */
class WelcomeAcceptance(private val storage: AcceptanceStorage, private val referenceHash: () -> String) {
    /** The stored record as it is, also when it no longer matches; reading never changes it (M6). */
    val stored: Acceptance? get() = acceptanceOf(storage.snapshot())

    /** The stored record if it is complete and matches the current en_US condition text, else null. */
    val current: Acceptance? get() = stored?.takeIf { it.acceptedReferenceHash == referenceHash() }

    /**
     * Records an acceptance of [displayedText] at [now]. A current acceptance is kept as it is;
     * otherwise all three values are replaced in one write (M6). Returns the acceptance in effect and
     * whether a write failed.
     */
    fun accept(displayedText: String, now: Long): AcceptResult {
        current?.let { return AcceptResult(it, writeFailed = false) }
        val acceptance = Acceptance(now, displayedText, referenceHash())
        return AcceptResult(acceptance, writeFailed = !storage.write(acceptance))
    }
}

data class AcceptResult(val acceptance: Acceptance, val writeFailed: Boolean)
```

The file imports nothing from `android.*` (only `java.security.MessageDigest` and `java.util.Locale`), so it runs in plain JVM tests (`android.util.Log` is not available there; `AppSettings` logs). The keys are public `const val`s so that `AppSettings`' storage and the tests use the same names. `take(8)` keeps the first 8 of the 32 digest bytes; `it.toInt() and 0xFF` makes each byte unsigned, so `%02x` prints its two lowercase hex digits (e.g. `-78` → `b2`), and the result is always 16 characters. The explicit `Locale.ROOT` follows the existing hex helpers (`DigitalAssetLinks.fingerprint`, `ClientDataJson`) and keeps lint's `DefaultLocale` check quiet. The comparison in `current` is plain `String` equality.

`displayedText` is not validated by `accept`: it comes from a string resource and is never blank. Should it ever be blank, the record is written but `acceptanceOf` rejects it, so the gate is shown again — the fail-closed side.

### 4.1 `AppSettings` changes

`welcomeAcceptedAt` and the old `acceptWelcome(): Long` are replaced by:

```kotlin
class AppSettings(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = …  // unchanged

    /** The reference hash of this build's en_US condition text (M3, T6); computed once. */
    private val referenceHash: String by lazy { conditionReferenceHash(referenceConditionText()) }

    private val acceptance = WelcomeAcceptance(
        object : AcceptanceStorage {
            override fun snapshot(): Map<String, *> = prefs.all
            override fun write(acceptance: Acceptance): Boolean = prefs.edit()
                .putLong(KEY_ACCEPTED_AT, acceptance.acceptedAt)
                .putString(KEY_ACCEPTED_TEXT, acceptance.acceptedText)
                .putString(KEY_ACCEPTED_REFERENCE_HASH, acceptance.acceptedReferenceHash)
                .commit()
        },
        referenceHash = { referenceHash },
    )

    /** The current acceptance, or null: the Welcome gate (M4). Read by MainActivity. */
    val welcomeAcceptance: Acceptance? get() = acceptance.current

    /** Whether a current acceptance exists (M4, T4). Read by MainActivity, the create query and Authenticator. */
    val welcomeAccepted: Boolean get() = welcomeAcceptance != null

    /** Stores the acceptance of [displayedText] (M1, M6) and returns the acceptance in effect. */
    fun acceptWelcome(displayedText: String): Acceptance {
        val result = acceptance.accept(displayedText, System.currentTimeMillis())
        if (result.writeFailed) Log.w(TAG, "AppSettings: cannot save the welcome acceptance")
        return result.acceptance
    }

    /** The reference hash of this build, for the acceptance log line (T7). */
    val welcomeReferenceHash: String get() = referenceHash
}
```

`KEY_WELCOME_ACCEPTED_AT` is removed from the companion (it is `KEY_ACCEPTED_AT` now). `AppContainer` already passes the application context. The class KDoc keeps its text; the KDoc of each member cites this spec's ids instead of G1g M4/T1. There is no member that removes or edits a record.

### 4.2 Gate decision

| Stored | `stored` | `current` | Screen | Create entry |
|---|---|---|---|---|
| nothing, or a `main`-era file with only `welcome_accepted_at` | `null` | `null` | Welcome | none |
| any value missing, of another type, `acceptedAt` ≤ 0, blank text or a hash that is not 16 lowercase hex characters | `null` | `null` | Welcome | none |
| complete, hash ≠ reference hash | the record | `null` | Welcome (identical to the first visit) | none |
| complete, hash = reference hash | the record | the record | as `startScreen` / `shownScreen` decide (G1g T6) | as `createOffer` decides |

### 4.3 Reference text

```kotlin
private fun referenceConditionText(): String {
    val config = Configuration(appContext.resources.configuration).apply { setLocale(Locale.US) }
    val us = appContext.createConfigurationContext(config)
    return us.getString(R.string.welcome_confirm, us.getString(R.string.app_name))
}
```

- `setLocale(Locale.US)` sets the configuration's locale list to `en-US` alone, so neither the per-app language nor the system language takes part. `Resources.getString(id, args)` formats with the resources' own locale, i.e. `Locale.US`.
- If `lintDebug` reports `AppBundleLocaleChanges` for this call, it is a warning only and is left as it is (no suppression): the en_US text is in `values/`, which every split contains.
- `en-US` resolves to `values/`, not to `values-en-rGB/` or `values-en-rCA/`: there is no `values-en-rUS/`, and Android prefers the default folder for a locale close to US English. Device check 100 of the i18n-more-languages spec confirmed this on the Pixel 7 (`--locales en-US` shows the texts of `values/`).
- `welcome_confirm` has the placeholder `%1$s` twice, filled with `app_name`. `app_name` is `translatable="false"` and overridden in `app/src/debug/res/values/strings.xml` ("KeltKey Dev"), so the debug reference text and hash differ from the release ones. That is acceptable: the debug build has its own application id (`net.keltsch.keltkey.dev`) and data, so a record never moves between the builds. Renaming the app would also ask for acceptance again.
- Current values (computed with `sha256sum` over the resolved texts; the pin test is the authority): release `b2c204250bc855d2`, debug `32abd2443e1880ea`.

## 5. Readers

`MainActivity` replaces `welcomeAcceptedAt: Long?` by `private var acceptance by mutableStateOf<Acceptance?>(null)`, set from `settings.welcomeAcceptance` in `onCreate` and `onResume`; `startScreen` and `shownScreen` receive `acceptance != null`. `KeltKeyCredentialProviderService.readWelcomeAccepted()` and `Authenticator.generateRegistrationKey` keep reading `settings.welcomeAccepted` unchanged — their meaning follows M4 through T4, so a mismatched record withholds the create entry and refuses a stale selection-phase intent exactly as no record does (G1g M5). Their comments citing "welcome-gate M5, T4" stay correct. Sign-in still reads nothing (G1g T5).

## 6. UI

- **`WelcomeScreen(onContinue: (String) -> Unit)`**: `val statement = stringResource(R.string.welcome_confirm, appName)` is the checkbox label, and the button calls `onContinue(statement)`. Nothing else changes: the page has no branch for a repeated visit (M5).
- **`MainActivity`**, Continue handler: `acceptance = container.settings.acceptWelcome(it)`, then `Log.i(TAG, "MainActivity: welcome accepted (reference ${container.settings.welcomeReferenceHash})")`, then `requested = AppScreen.INFO`.
- **`InfoScreen`**: the parameter `acceptedAtMillis: Long` becomes `acceptance: Acceptance`, passed as `checkNotNull(acceptance) { "Info page shown without acceptance" }` (the invariant of G1g T6 is unchanged). The Warning section calls `AcceptedStatement(acceptance.acceptedText, acceptanceDate(acceptance.acceptedAt, ZoneId.systemDefault(), LocalConfiguration.current.locales[0]))`.
- **`AcceptedStatement(statement: String, confirmedOn: String)`** in `InfoParts.kt` shows `statement` instead of `stringResource(R.string.welcome_confirm, appName)`; its `appName` local goes. The date line comes first (M10, T9):

  ```kotlin
  val confirmed = stringResource(R.string.welcome_confirmed_on, confirmedOn)
  val accepted = stringResource(R.string.warning_accepted)
  Column(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "$confirmed $accepted, $statement" }) {
      // Flush with the section's start edge, above the statement, which may be in another language (M10).
      Text(confirmed, fontStyle = FontStyle.Italic)
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(CheckSize))
          Spacer(Modifier.width(CheckGap))
          Text(statement, Modifier.weight(1f))
      }
  }
  ```

  The date line has no padding and the `Column`'s default `Alignment.Start`, so it starts at the section's start edge, on the right in a right-to-left layout; it keeps the italics and body style of G1g T16 and no extra spacing. The statement row is as G1g T15 (24 dp icon, 12 dp gap). KDoc: "The date the Welcome statement was confirmed on, then the confirmed statement, checkmarked, at the end of the Info page's Warning section (store-accepted-condition-text M10, T9); one TalkBack element read as "Confirmed on …: Accepted, …". [statement] is the stored text as accepted, never the current resource (store-accepted-condition-text M7)."

A statement accepted in a right-to-left language and shown under a left-to-right locale (or the reverse) is laid out by Compose's per-paragraph bidi detection; no code is needed. The date line is a separate `Text` in the app's language, so its direction and alignment follow the app's layout direction, independent of the statement.

## 7. Strings and catalog

No string resource is added or removed, and `welcome_confirm` is unchanged (M5). The one changed text is `welcome_confirmed_on` (M10), per the i18n steering's "Change the English text": `values/strings.xml` and every catalog folder of `i18n/LANGUAGES.md` in the same change, so `git diff main -- app/src/main/res` shows exactly one changed line, `welcome_confirmed_on`, in each of the 35 `strings.xml` files.

| Folder | `welcome_confirmed_on` |
|---|---|
| `values/`, `values-en-rGB/`, `values-en-rCA/` | `Confirmed on %1$s:` |
| `values-de-rDE/`, `values-de-rCH/` | `Bestätigt am %1$s:` |
| `values-fr-rFR/`, `values-fr-rCA/` | `Confirmé le %1$s :` (U+00A0 before the colon; both registry rows require it before `:`) |
| `values-it-rIT/` | `Confermato il %1$s:` |
| `values-es-rES/`, `values-es-rUS/` | `Confirmado el %1$s:` |
| `values-ca-rES/` | `Confirmat el %1$s:` |
| `values-pt-rPT/`, `values-pt-rBR/` | `Confirmado em %1$s:` |
| `values-nb-rNO/` | `Bekreftet %1$s:` |
| `values-da-rDK/` | `Bekræftet den %1$s:` |
| `values-sv-rSE/` | `Bekräftat den %1$s:` |
| `values-nl-rNL/` | `Bevestigd op %1$s:` |
| `values-fi-rFI/` | `Vahvistettu %1$s:` |
| `values-pl-rPL/` | `Potwierdzono %1$s:` |
| `values-cs-rCZ/` | `Potvrzeno %1$s:` |
| `values-sk-rSK/` | `Potvrdené %1$s:` |
| `values-uk-rUA/` | `Підтверджено %1$s:` |
| `values-ro-rRO/` | `Confirmat pe %1$s:` |
| `values-hu-rHU/` | `Megerősítve %1$s:` (the colon after "Megerősítve" goes, so the line has one colon) |
| `values-tr-rTR/` | `%1$s tarihinde onaylandı:` (starts with the date; no capital needed) |
| `values-el-rGR/` | `Επιβεβαιώθηκε στις %1$s:` |
| `values-ja-rJP/` | `%1$s に確認済み：` (full-width colon, as the registry and `label_created`) |
| `values-ko-rKR/` | `%1$s에 확인함:` (half-width colon, as `label_created` "생성일:") |
| `values-zh-rCN/` | `已于 %1$s 确认：` (full-width colon) |
| `values-zh-rTW/`, `values-zh-rHK/` | `已於 %1$s 確認：` (full-width colon) |
| `values-in-rID/` | `Dikonfirmasi pada %1$s:` |
| `values-vi-rVN/` | `Đã xác nhận vào ngày %1$s:` |
| `values-ar/` | `تم التأكيد بتاريخ %1$s:` (the colon at the logical end resolves to the right-to-left paragraph and shows at its left end) |
| `values-iw-rIL/` | `אושר ב-%1$s:` (as Arabic) |

Every translation keeps its words and its placeholder position; only the capital, the colon and (Hungarian) the inner colon change. Where the date is not last (Japanese, Korean, Chinese, Turkish) the colon still follows the whole phrase.

In `i18n/TRANSLATION_KEYS.md`:

- `welcome_confirmed_on`: English text `Confirmed on %1$s:`; the context says that the line stands above the stored statement, flush with the section's start edge, starts with a capital and ends with the language's colon, and that TalkBack reads "Confirmed on <date>: Accepted, <statement>".
- `warning_accepted`: use (2) is the word TalkBack speaks for the checkmark, read as "Confirmed on <date>: Accepted, <statement>", the first word after the colon.
- `welcome_confirm`: use (2) is replaced, in full, by

  ```text
  (2) on the Info page, at the end of the Warning section, the stored copy of the statement the user accepted, in the language it was accepted in, shown with a checkmark as already confirmed below the line `welcome_confirmed_on`, read by TalkBack as "Confirmed on <date>: Accepted, <statement>".
  ```

  and this sentence is appended at the end of the context:

  ```text
  Changing the English text asks every user to accept again (store-accepted-condition-text M4); a translation change does not.
  ```

`TranslationCatalogTest` checks that the catalog's English text of `welcome_confirmed_on` equals the resource and that every translation keeps `%1$s`.

## 8. Testability

JVM unit tests, JUnit 4:

**`app/src/test/java/net/keltsch/keltkey/data/WelcomeAcceptanceTest.kt`** with a `FakeStorage(values: MutableMap<String, Any?>)` that counts `write` calls and puts the three keys on write (or returns false when told to fail).

- Hash function: `conditionReferenceHash("") == "e3b0c44298fc1c14"`; `conditionReferenceHash("abc") == "ba7816bf8f01cfea"` (FIPS 180-2 vector; its first byte `0xba` is negative as a `Byte`, which pins the unsigned two-digit formatting); `conditionReferenceHash("Größe") == "aedc3f80989a6546"` (UTF-8; the Latin-1 bytes would give `"5c464adc1c224fc5"`). Every result matches `^[0-9a-f]{16}$`.
- `anEmptyStoreIsNotAccepted`: `stored` and `current` are null.
- `eachMissingValueShowsTheGate`: a complete matching record with one of the three keys removed, for each key → `current == null`, `stored == null`.
- `malformedValuesShowTheGate`: `acceptedAt` as `Int`, `0`, `-1`; text `""`, `"  "`, a `Long`; hash as a `Long`, as uppercase `"BA7816BF8F01CFEA"`, with 15 or 17 characters, or with a non-hex character (`"ba7816bf8f01cfeg"`) → null.
- `aMainEraRecordShowsTheGate`: only `welcome_accepted_at` → null.
- `aMismatchShowsTheGateAndKeepsTheRecord`: record with hash `"0000000000000001"`, reference `"0000000000000002"` → `current == null`, `stored` equals the record, the map equals its copy taken before, zero writes.
- `aMatchPasses`: `current` equals the record.
- `acceptingWritesAllThreeValuesInOneWrite`: empty store, `accept("text", 1000L)` → one write; the map holds `1000L`, `"text"`, the reference hash.
- `acceptingAfterAMismatchOverwritesTheRecord`: old record with hash `"0000000000000001"`, reference `"0000000000000002"`, `accept("new", 5000L)` → one write; `current == Acceptance(5000L, "new", "0000000000000002")`.
- `acceptingWhileCurrentKeepsTheRecord`: matching record → zero writes, the old record returned.
- `aFailedWriteIsReported`: failing storage → `writeFailed == true`, the new acceptance returned.

**`app/src/test/java/net/keltsch/keltkey/data/ConditionReferenceHashPinTest.kt`**: constants `RELEASE_REFERENCE_HASH = "b2c204250bc855d2"` and `DEBUG_REFERENCE_HASH = "32abd2443e1880ea"`, with a KDoc saying: "Changing the en_US `welcome_confirm` or `app_name` asks every user to accept again (store-accepted-condition-text M4). If this fails, make sure that is intended, then update the constant to the value in the failure message." Two tests, `theReleaseConditionTextIsPinned` and `theDebugConditionTextIsPinned`, each assert with a message that prints the actual hash string. The text is resolved like Android does:

- read `welcome_confirm` from `src/main/res/values/strings.xml` and `app_name` from `src/main/res/values/strings.xml` (release) or `src/debug/res/values/strings.xml` (debug), with a `DocumentBuilderFactory` configured as in `TranslationCatalogTest` (paths relative to `app/`, the Gradle test working directory);
- decode the resource text as aapt2 does for an unquoted string: `\'`, `\"`, `\\`, `\@`, `\?` → the character, `\n` → newline, `\t` → tab, runs of whitespace → one space, trimmed. If the raw text contains an element child, an unescaped `"` or a `\u` escape, the test fails with "welcome_confirm uses resource syntax this test does not resolve; extend the test" — a resolution the test cannot do is never pinned silently;
- format with `String.format(Locale.US, template, appName)`.

This test, not the device, is what proves that the build's en_US text is the one hashed; device check 120 (logcat) proves that the app's runtime resolution under a non-English locale gives the same value.

Not JVM-testable (no Robolectric, no Compose UI tests) and covered by the device checks: the SharedPreferences storage and its atomic commit, `createConfigurationContext` with `Locale.US`, `WelcomeScreen` passing its label, the Info page rendering the stored values with the date line above the statement (check 121), its TalkBack reading (check 127), and the identical repeated Welcome page. Existing tests (`InfoRulesTest`, `CreateOfferTest`) are unchanged: the screens still take a `Boolean`.

## 9. Error handling, per operation

| Operation | Failure | Recoverable? | Caller receives | Logged |
|---|---|---|---|---|
| `welcomeAcceptance` / `welcomeAccepted` | no record, incomplete or malformed record | yes (accept) | `null` / `false`: gate | — (the expected state after install or a `main`-era file) |
| `welcomeAcceptance` / `welcomeAccepted` | hash mismatch | yes (accept again) | `null` / `false`: gate; the record stays | — |
| `acceptWelcome` | `commit()` returns false | yes | the new acceptance; SharedPreferences' in-memory map already holds it, so this process counts as accepted; the next process start shows the gate again (as G1g §0.2) | WARN `AppSettings: cannot save the welcome acceptance` |
| reference hash (lazy) | `createConfigurationContext` or `getString` throws (cannot happen for a compiled resource id) | no — programming error | the exception propagates: `MainActivity` crashes; the create query's existing `runCatching` returns no entry; in `Authenticator.generateRegistrationKey` the exception ends the registration through the existing handling of unexpected exceptions in `CreatePasskeyActivity` (`catch (e: Exception)` → `fail(AuthenticatorException(Reason.Internal, …))`, the `error_internal` dialog); no key is generated, because the check runs first | `AndroidRuntime` / WARN `Service: welcome state unreadable; no create entry` (existing) / `ProviderErrors.log("CreatePasskeyActivity", …)` (existing) |
| `MessageDigest.getInstance("SHA-256")` | `NoSuchAlgorithmException` (every Java platform must provide SHA-256) | no — programming error | as the previous row | as the previous row |
| Info page | shown without a current acceptance (impossible: `shownScreen` shows INFO only while accepted) | no | `IllegalStateException` from `checkNotNull` (existing) | `AndroidRuntime` |

## 10. Validation and invariants

**Inputs.** The only external input is the stored file: `welcome_accepted_at` required `Long` > 0; `welcome_accepted_text` required non-blank `String`, no length limit (it is a resource text); `welcome_accepted_reference_hash` required `String` of exactly 16 characters matching `^[0-9a-f]{16}$` (lowercase only). Any failure → no acceptance, gate shown, nothing logged, nothing written. The displayed text is produced by the app, not the user.

| Invariant | Owner | Why there |
|---|---|---|
| The three values are written together or not at all | `AcceptanceStorage.write` over one `Editor.commit()` | SharedPreferences' commit is the atomic unit; one call site |
| A reader never sees a mix of two records | `snapshot()` = `prefs.all` | one locked copy instead of three reads |
| One definition of "accepted" for every reader | `WelcomeAcceptance.current` behind `AppSettings.welcomeAccepted` / `welcomeAcceptance` | the activity, the create query and `Authenticator` all read `AppSettings` (T4) |
| A mismatch never clears or alters the record | `WelcomeAcceptance` (reads only) + `AppSettings` (no remove API) | the only code with access to the file; tested with the fake storage |
| A current acceptance is never overwritten | `WelcomeAcceptance.accept` | tested |
| The hash depends only on the en_US text and `app_name` | `referenceConditionText()` with `Locale.US` | the single place resolving it; pinned by the test |
| The Info page shows what was accepted | `InfoScreen` takes `Acceptance`, `AcceptedStatement` takes a `String` | no string resource of the statement is reachable from the Info page |

## 11. Files

Paths under `app/src/main/java/net/keltsch/keltkey/` unless stated otherwise.

| File | Change |
|---|---|
| `data/WelcomeAcceptance.kt` | **new**, pure (§4) |
| `data/AppSettings.kt` | storage, reference hash, `welcomeAcceptance`, `welcomeAccepted`, `acceptWelcome(String)`, `welcomeReferenceHash`; `welcomeAcceptedAt` removed (§4.1, §4.3) |
| `ui/MainActivity.kt` | `acceptance` state, Continue handler and log line (§5, §6) |
| `ui/onboarding/WelcomeScreen.kt` | `onContinue: (String) -> Unit` (§6) |
| `ui/onboarding/InfoScreen.kt` | `acceptance: Acceptance` parameter (§6) |
| `ui/onboarding/InfoParts.kt` | `AcceptedStatement(statement, confirmedOn)`: date line first, start-aligned; one TalkBack description (§6) |
| `app/src/test/…/data/WelcomeAcceptanceTest.kt`, `app/src/test/…/data/ConditionReferenceHashPinTest.kt` | **new** (§8) |
| `app/src/main/res/values*/strings.xml` (all 35) | `welcome_confirmed_on` only (§7) |
| `i18n/TRANSLATION_KEYS.md` | `welcome_confirmed_on` text and context; `warning_accepted` and `welcome_confirm` contexts (§7) |
| `README.md` | §12 |
| `ROADMAP.md` | §12 |

**Not changed:** every string resource other than `welcome_confirmed_on`, `KeltKeyDatabase.kt`, `app/schemas/`, `AppContainer.kt`, `KeltKeyCredentialProviderService.kt`, `Authenticator.kt`, `CreateOffer.kt`, `InfoRules.kt`, the manifest and backup rules, every earlier spec folder.

## 12. Documentation

`README.md`:

- *Backups*, last sentence: "KeltKey asks you to confirm this on its welcome page before it offers to create any passkey, and again whenever the English wording of that confirmation changes."
- The **Info** page bullet (README line 95): replace `ending in the statement you confirmed, with a checkmark and the date you confirmed it on.` with `ending in the date you confirmed it on, followed by the statement you confirmed, with a checkmark, exactly as you accepted it and in the language you accepted it in.`
- *Maintainer-verified checks*: in the summary paragraph add a sentence on checks 120–127 for the stored acceptance (details in the [stored acceptance device test](.kiro/specs/store-accepted-condition-text/device-test.md)) with their results as recorded in `device-test.md`; append items 120–127 with the titles and one-line summaries of `device-test.md`, ✅ for a passed check and ⬜ for one not run. Earlier checks are not reworded; checks 70, 74 and 76 get a short note that the date line "Confirmed on …:" now stands above the statement and is read first (M10, T9).

`ROADMAP.md`: directly after item 1g (after its "Implemented in code; …" paragraph, before goal 2), add this item; item 1g is not reworded:

```markdown
   - ◩ **1h. Stored acceptance** — the Welcome acceptance stores the confirmed statement as shown, in the language it was accepted in, together with its date and a short hash of the English statement; the Info page shows the stored statement below the date it was confirmed on, and a changed English statement must be accepted again on a Welcome page that looks like the first one (no database or schema change). Implemented in code; device checks **120** and **122–126** pass, **121** and **127** are still to be run (see the [device-test checklist](.kiro/specs/store-accepted-condition-text/device-test.md)).
```
