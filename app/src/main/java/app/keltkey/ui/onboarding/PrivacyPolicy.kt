package app.keltkey.ui.onboarding

import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import java.util.Locale
import app.keltkey.R
import app.keltkey.verification.PolicyAccess

/** How a policy text is drawn (app-privacy-policy §3.2; LIST_ITEM: network-on-request T20). */
internal enum class PolicyStyle { PARAGRAPH, SUBHEADING, LIST_ITEM, UPDATED }

/**
 * One text of the policy: the string [id] in [style]. With [developerArgs] it is the developer sentence, formatted with
 * the name and e-mail address of [PolicyAccess.Policy] (signed-build-policy T9). With [versionLink] its quoted
 * `info_version_heading` is the link to the block *Version* on the Info page (release-without-logging M19, T14).
 */
internal class PolicyText(
    @StringRes val id: Int,
    val style: PolicyStyle = PolicyStyle.PARAGRAPH,
    val developerArgs: Boolean = false,
    val versionLink: Boolean = false,
)

/** One part of the policy: its [heading] and its [texts]; a [muted] part is drawn in the lighter notice colour. */
internal class PolicySection(@StringRes val heading: Int, val texts: List<PolicyText>, val muted: Boolean = false)

/** The policy's parts after `app_privacy_intro`, in the order of app-privacy-policy M12 (§2.2). */
internal val POLICY_SECTIONS: List<PolicySection> = listOf(
    PolicySection(
        R.string.app_privacy_responsible_heading,
        listOf(PolicyText(R.string.app_privacy_open_source), PolicyText(R.string.app_privacy_responsible, developerArgs = true)),
    ),
    PolicySection(R.string.app_privacy_short_heading, listOf(PolicyText(R.string.app_privacy_short))),
    PolicySection(
        R.string.app_privacy_phone_heading,
        listOf(
            PolicyText(R.string.app_privacy_phone_only),
            PolicyText(R.string.app_privacy_phone_chip),
            PolicyText(R.string.app_privacy_phone_passkeys_heading, PolicyStyle.SUBHEADING),
            PolicyText(R.string.app_privacy_phone_passkeys),
            PolicyText(R.string.app_privacy_phone_codes_heading, PolicyStyle.SUBHEADING),
            PolicyText(R.string.app_privacy_phone_codes),
            PolicyText(R.string.app_privacy_phone_settings_heading, PolicyStyle.SUBHEADING),
            PolicyText(R.string.app_privacy_phone_settings),
            PolicyText(R.string.app_privacy_phone_deletion_heading, PolicyStyle.SUBHEADING),
            PolicyText(R.string.app_privacy_phone_backup),
            PolicyText(R.string.app_privacy_phone_trash),
        ),
    ),
    PolicySection(
        R.string.app_privacy_network_heading,
        listOf(
            // Grouped by purpose, site icons first (network-on-request M8, §8.3).
            PolicyText(R.string.app_privacy_network_intro),
            PolicyText(R.string.app_privacy_network_icons_heading, PolicyStyle.SUBHEADING),
            PolicyText(R.string.app_privacy_network_icons),
            PolicyText(R.string.app_privacy_network_icons_tap, PolicyStyle.LIST_ITEM),
            PolicyText(R.string.app_privacy_network_icons_list, PolicyStyle.LIST_ITEM),
            PolicyText(R.string.app_privacy_network_icons_code, PolicyStyle.LIST_ITEM),
            PolicyText(R.string.app_privacy_network_icons_where),
            PolicyText(R.string.app_privacy_network_assetlinks_heading, PolicyStyle.SUBHEADING),
            PolicyText(R.string.app_privacy_network_assetlinks),
        ),
    ),
    PolicySection(
        R.string.app_privacy_passkeys_heading,
        listOf(
            PolicyText(R.string.app_privacy_passkeys_key),
            PolicyText(R.string.app_privacy_passkeys_counter),
            PolicyText(R.string.app_privacy_attestation_heading, PolicyStyle.SUBHEADING),
            PolicyText(R.string.app_privacy_attestation_chain),
            PolicyText(R.string.app_privacy_attestation_linkable),
            PolicyText(R.string.app_privacy_android_heading, PolicyStyle.SUBHEADING),
            PolicyText(R.string.app_privacy_android),
        ),
    ),
    PolicySection(
        R.string.app_privacy_secrets_heading,
        listOf(
            PolicyText(R.string.app_privacy_secrets_never),
            PolicyText(R.string.app_privacy_secrets_clipboard),
            PolicyText(R.string.app_privacy_secrets_screenshots),
            PolicyText(R.string.app_privacy_camera_heading, PolicyStyle.SUBHEADING),
            PolicyText(R.string.app_privacy_camera),
        ),
    ),
    PolicySection(
        R.string.app_privacy_log_heading,
        listOf(
            PolicyText(R.string.app_privacy_log_intro),
            PolicyText(R.string.app_privacy_log_normal, PolicyStyle.LIST_ITEM),
            PolicyText(R.string.app_privacy_log_testing, PolicyStyle.LIST_ITEM),
            PolicyText(R.string.app_privacy_log_check, versionLink = true),
            PolicyText(R.string.app_privacy_log_android),
        ),
    ),
    // The GDPR section at the end, before Changes (network-on-request M8, §8.2).
    PolicySection(
        R.string.app_privacy_controller_heading,
        listOf(
            PolicyText(R.string.app_privacy_controller_developer),
            PolicyText(R.string.app_privacy_controller_self),
            PolicyText(R.string.app_privacy_controller_org),
        ),
    ),
    PolicySection(
        R.string.app_privacy_changes_heading,
        listOf(PolicyText(R.string.app_privacy_updated, PolicyStyle.UPDATED)),
        muted = true,
    ),
)

/**
 * Every text of the policy as shown, for the comparison of app-privacy-policy T6: the section title
 * (`info_privacy_heading`), the binding
 * notice's three parts, the AI notice, `app_privacy_intro` and [POLICY_SECTIONS] (§2.1 items 2–4 without `_show`).
 */
internal val POLICY_TEXT_IDS: List<Int> = listOf(
    R.string.info_privacy_heading,
    R.string.app_privacy_notice_binding_start,
    R.string.app_privacy_notice_binding_link,
    R.string.app_privacy_notice_binding_end,
    R.string.app_privacy_notice_ai,
    R.string.app_privacy_intro,
) + POLICY_SECTIONS.flatMap { section -> listOf(section.heading) + section.texts.map { it.id } }

/** The German screen's texts are marked as German for TalkBack (app-privacy-policy M10, T7). */
private val GERMAN = LocaleList("de-DE")

/** Where `app_privacy_log_check` shows the Info button's icon (release-without-logging §6.1). */
internal const val INFO_ICON_TOKEN = "{info_icon}"
internal const val INFO_ICON_ID = "infoIcon"

/** The icon is decorative: a space, since an empty alternate text is not allowed (release-without-logging M10, T15). */
internal const val INFO_ICON_ALT = " "
internal val INFO_ICON_CONTENT = mapOf(
    INFO_ICON_ID to InlineTextContent(Placeholder(1.2.em, 1.2.em, PlaceholderVerticalAlign.TextCenter)) {
        // Decorative: no description, and the alternate text is a space (M10, T15).
        Icon(Icons.Filled.Info, contentDescription = null, Modifier.fillMaxSize())
    },
)

private const val QUOTE_MARKS = "\"'«»‹›„“”‚‘’「」『』"
private const val QUOTE_SPACES = " \u00a0\u202f"

/**
 * Where [word] first stands in [text] between quotation marks, or -1 (release-without-logging T14): the nearest
 * characters before and after it, skipping spaces and no-break spaces, are both quotation marks of some folder.
 */
internal fun quotedAt(text: String, word: String): Int {
    if (word.isEmpty()) return -1
    var at = text.indexOf(word)
    while (at >= 0) {
        val before = text.substring(0, at).trimEnd { it in QUOTE_SPACES }.lastOrNull()
        val after = text.substring(at + word.length).trimStart { it in QUOTE_SPACES }.firstOrNull()
        if (before != null && after != null && before in QUOTE_MARKS && after in QUOTE_MARKS) return at
        at = text.indexOf(word, at + 1)
    }
    return -1
}

/**
 * The body of the section *Privacy policy* and of the German screen, emitted into the caller's column
 * (app-privacy-policy M6, §3.2): the notices, `app_privacy_intro`, then each part's heading and texts, in `bodyMedium`
 * like the open-source licenses. The notices (binding notice, button *Show German version* ([onShowGerman]) and AI
 * notice) show unless every text equals `values-de-rDE`'s, so the German version starts with its intro (M8, T6); a
 * thin line separates them from the intro and goes with them (T14).
 * [textLocale], if given, marks every text with that locale (T7). Texts are read with `stringResource`, which drops
 * their markup (M4). The developer sentence takes the name and e-mail address of [access] as plain text
 * (signed-build-policy M14, T9). In a build that is not signed with a listed certificate ([access] is
 * [PolicyAccess.Stub]) the body is only the stub's three paragraphs, `app_privacy_open_source`, `app_privacy_stub` and
 * `app_privacy_stub_developer`, spaced like the policy's paragraphs: no notices, no button, no part of the policy
 * (signed-build-policy M3, M4, T8; fork-ready-builds T12).
 * [onShowVersion], if given, makes the quoted *Version* of `app_privacy_log_check` a link to the block *Version*
 * (release-without-logging M19); the German screen passes none.
 */
@Composable
internal fun PrivacyPolicyBody(
    access: PolicyAccess,
    onShowGerman: () -> Unit,
    textLocale: LocaleList? = null,
    onShowVersion: (() -> Unit)? = null,
) {
    if (access !is PolicyAccess.Policy) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val style = MaterialTheme.typography.bodyMedium
            PolicyTextLine(stringResource(R.string.app_privacy_open_source), textLocale, style = style)
            PolicyTextLine(stringResource(R.string.app_privacy_stub), textLocale, style = style)
            PolicyTextLine(stringResource(R.string.app_privacy_stub_developer), textLocale, style = style)
        }
        return
    }
    val shown = POLICY_TEXT_IDS.map { stringResource(it) }
    val german = rememberGermanResources()
    val germanVersion = shown == POLICY_TEXT_IDS.map { german.getString(it) }
    val noticeStyle = MaterialTheme.typography.bodyMedium
    val noticeColor = MaterialTheme.colorScheme.onSurfaceVariant
    val bodyStyle = MaterialTheme.typography.bodyMedium
    val versionHeading = stringResource(R.string.info_version_heading)
    if (!germanVersion) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // One text, so TalkBack reads one sentence (§3.3).
            PolicyTextLine(
                stringResource(R.string.app_privacy_notice_binding_start) +
                    stringResource(R.string.app_privacy_notice_binding_link) +
                    stringResource(R.string.app_privacy_notice_binding_end),
                textLocale,
                style = noticeStyle,
                color = noticeColor,
            )
            OutlinedButton(onClick = onShowGerman) { Text(stringResource(R.string.app_privacy_notice_binding_show)) }
            PolicyTextLine(stringResource(R.string.app_privacy_notice_ai), textLocale, style = noticeStyle, color = noticeColor)
        }
        HorizontalDivider()
    }
    PolicyTextLine(stringResource(R.string.app_privacy_intro), textLocale, style = bodyStyle)
    for (section in POLICY_SECTIONS) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PolicyHeading(stringResource(section.heading), textLocale, if (section.muted) noticeColor else Color.Unspecified)
            for (text in section.texts) {
                val value = if (text.developerArgs) {
                    stringResource(text.id, access.developer.name, access.developer.email)
                } else {
                    stringResource(text.id)
                }
                when (text.style) {
                    PolicyStyle.PARAGRAPH -> PolicyTextLine(
                        value,
                        textLocale,
                        style = bodyStyle,
                        linkText = if (text.versionLink && onShowVersion != null) versionHeading else null,
                        onLink = onShowVersion ?: {},
                    )
                    // Subheadings inside a part, unnumbered, like "MIT License · KeltKey" (T8).
                    PolicyStyle.SUBHEADING -> PolicyTextLine(
                        value,
                        textLocale,
                        Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleSmall,
                    )
                    PolicyStyle.LIST_ITEM -> PolicyListItem(value, textLocale, bodyStyle)
                    PolicyStyle.UPDATED -> PolicyTextLine(value, textLocale, style = noticeStyle, color = noticeColor)
                }
            }
        }
    }
}

/** A heading of a part of the policy, one step below the section header (app-privacy-policy T1), in [color]. */
@Composable
private fun PolicyHeading(text: String, textLocale: LocaleList?, color: Color = Color.Unspecified) {
    PolicyTextLine(text, textLocale, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = color)
}

/**
 * One item of a list in the policy (network-on-request T20): a dot in a marker column, then [text], so wrapped
 * lines align under the text. The dot is drawn, not text, and has no semantics, so TalkBack reads only the item.
 */
@Composable
private fun PolicyListItem(text: String, textLocale: LocaleList?, style: TextStyle) {
    // The dot is centred on the first line; 20 sp is bodyMedium's line height, for a style without one.
    val firstLine = with(LocalDensity.current) { (if (style.lineHeight.isSp) style.lineHeight else 20.sp).toDp() }
    Row(Modifier.fillMaxWidth().padding(start = 8.dp)) {
        Box(Modifier.width(16.dp).height(firstLine), contentAlignment = Alignment.Center) {
            Box(Modifier.size(5.dp).background(LocalContentColor.current, CircleShape))
        }
        PolicyTextLine(text, textLocale, Modifier.weight(1f), style = style)
    }
}

/**
 * [text], marked with [textLocale] over its whole length when given (app-privacy-policy T7), with the Info icon in
 * place of the first [INFO_ICON_TOKEN], decorative (release-without-logging M10, T15), and with the quoted [linkText]
 * as a link calling [onLink] (M19, T14); else plain.
 */
@Composable
private fun PolicyTextLine(
    text: String,
    textLocale: LocaleList?,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    linkText: String? = null,
    onLink: () -> Unit = {},
) {
    val iconAt = text.indexOf(INFO_ICON_TOKEN)
    val linkAt = if (linkText != null) quotedAt(text, linkText) else -1
    if (iconAt < 0 && linkAt < 0 && textLocale == null) {
        Text(text, modifier, color = color, overflow = overflow, maxLines = maxLines, style = style)
    } else {
        val linkStyles = if (linkAt >= 0) {
            TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline))
        } else {
            null
        }
        val annotated = buildAnnotatedString {
            // The icon and the link in the order they stand in the text.
            val marks = buildList {
                if (iconAt >= 0) add(iconAt)
                if (linkAt >= 0) add(linkAt)
            }.sorted()
            var from = 0
            for (at in marks) {
                append(text.substring(from, at))
                if (at == iconAt) {
                    appendInlineContent(INFO_ICON_ID, INFO_ICON_ALT)
                    from = at + INFO_ICON_TOKEN.length
                } else {
                    val link = linkText.orEmpty()
                    withLink(LinkAnnotation.Clickable(tag = "version", styles = linkStyles) { onLink() }) { append(link) }
                    from = at + link.length
                }
            }
            append(text.substring(from))
            if (textLocale != null) addStyle(SpanStyle(localeList = textLocale), 0, length)
        }
        Text(
            annotated,
            modifier,
            color = color,
            overflow = overflow,
            maxLines = maxLines,
            style = style,
            inlineContent = if (iconAt >= 0) INFO_ICON_CONTENT else emptyMap(),
        )
    }
}

/** The app's resources for German (Germany), whatever the device and app locale: `values-de-rDE` (app-privacy-policy M9, T5). */
@Composable
internal fun rememberGermanResources(): Resources {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(context, configuration) {
        val german = Configuration(configuration).apply { setLocale(Locale.GERMANY) }
        context.createConfigurationContext(german).resources
    }
}

/**
 * The German (Germany) policy on its own screen, opened by *Show German version* (app-privacy-policy M9, T9, §3.5):
 * a top bar with the back arrow, labelled in the app's language, and the German section title as title, then the
 * policy body. Left to right on every locale, every text marked as German (M10). [access] goes to the body, so a build
 * that is not signed with a listed certificate shows the German stub here too (signed-build-policy M5, T8).
 */
@OptIn(ExperimentalMaterial3Api::class)                                      // TopAppBar
@Composable
internal fun GermanPrivacyScreen(access: PolicyAccess, onBack: () -> Unit) {
    val backLabel = stringResource(R.string.back)            // the app's language, read outside the German provider
    val german = rememberGermanResources()
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        CompositionLocalProvider(LocalResources provides german) {
                            // No explicit style: the TopAppBar title style applies through LocalTextStyle.
                            PolicyTextLine(
                                stringResource(R.string.info_privacy_heading),
                                textLocale = GERMAN,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, backLabel) }
                    },
                )
            },
        ) { padding ->
            CompositionLocalProvider(LocalResources provides german) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PrivacyPolicyBody(access, onShowGerman = {}, textLocale = GERMAN)
                }
            }
        }
    }
}
