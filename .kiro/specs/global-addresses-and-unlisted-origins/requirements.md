# Requirements: globally reachable addresses only; no passkeys for browsers not on the list

Related: [design](design.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md)

## Introduction

This change closes two gaps that earlier changes left partly open.

**Addresses.** Without a proxy, KeltKey checks every address a host name resolves to before it downloads a site
icon, a code's `image` picture or a site's list of allowed apps (`assetlinks.json`). The merged rule (okhttp M1)
refuses loopback, private, link-local, CGNAT, multicast and a few other blocks, but allows other blocks that are
not globally reachable, such as `198.18.0.0/15`, `192.0.0.0/24` and `240.0.0.0/4`. It also allows every address in
the NAT64 prefixes `64:ff9b::/96` and `64:ff9b:1::/48`, including one that embeds a private IPv4 address: on an
IPv6-only network with NAT64, `64:ff9b::a00:1` reaches `10.0.0.1`. After this change KeltKey refuses every block
that the IANA Special-Purpose Address Registries mark as not globally reachable, and decides an IPv6 address that
embeds an IPv4 address by that IPv4 address. Two forms are decided differently: the whole `64:ff9b:1::/48` is
refused, and a Teredo address is refused when either of its two IPv4 addresses is refused.

**Browsers not on the list.** Android passes a passkey request to KeltKey in two phases. In the query phase, KeltKey
returns the entries the system sheet shows, with their account names. In the selection phase, after the user tapped
an entry or on a create request, KeltKey signs or creates. Until now the query phase listed a site's passkeys to
every caller that set a web origin, without checking the pinned list of trusted browsers; only the selection phase
checked it and refused with `error_untrusted_browser`. A caller that sets an origin is a browser. After this change a
browser that is not on the list gets no entry in the query phase, and KeltKey tells the user with a notification
when it holds a passkey the request could use. The selection phase is unchanged.

`android.permission.CREDENTIAL_MANAGER_SET_ORIGIN`, the permission an app needs to set an origin, has the protection
level *normal* (design §4.1). Android grants it at install to every app that declares it, so any installed app can
set an origin.

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log-authority), which is
the authority.

## Glossary

- **Download:** an HTTPS request for a site icon (including the site's start page and its icon links), for the
  picture of a code's `image` parameter, or for a site's list of allowed apps (`assetlinks.json`).
- **Direct connection:** a download hop for which the system proxy setting names no proxy (okhttp M4).
- **Registries:** the IANA IPv4 Special-Purpose Address Registry and the IANA IPv6 Special-Purpose Address Registry,
  as last updated on 2025-10-09 (design §3.1).
- **Refused address:** an address that design §3.2–§3.4 refuses.
- **Embedded form:** an IPv6 address format that carries an IPv4 address at a fixed position (design §3.4).
- **Browser:** a caller whose `CallingAppInfo` has a populated origin (`isOriginPopulated()` is true).
- **Trusted-browser list:** the pinned copy of Google's privileged-browser list in `res/raw/privileged_apps.json`,
  which names each browser by package name and signing certificate.
- **Listed browser:** a browser on the trusted-browser list.
- **Unlisted browser:** a browser not on the trusted-browser list (`getOrigin(list)` throws
  `IllegalStateException`).
- **Native app:** a caller with `CallingAppInfo` and no populated origin.
- **Untrusted-browser notification:** the notification of Requirement 3, whose text is `error_untrusted_browser`.
- **Holds a usable passkey:** for one option of a request: KeltKey has a passkey for the option's rpId that is not in
  the trash, whose Keystore key exists and that the option's `allowCredentials` admits (empty admits all). The same
  condition decides the app notification of app-check-on-use M2.
- **Query phase, selection phase:** as in app-check-on-use; a create request reaches KeltKey's activity in the
  selection phase.

## Requirements

### Requirement 1: Only globally reachable addresses

1. WHEN a download makes a direct connection, THE app SHALL refuse the host name, before any connection, if any
   address it resolves to is a refused address (M1–M4).
2. THE app SHALL refuse every address in a block that the registries mark as not globally reachable, where the most
   specific registry entry that contains the address decides (M1, T1).
3. THE app SHALL keep refusing the blocks of okhttp M1 that the registries do not list: multicast `224.0.0.0/4` and
   `ff00::/8`, and site-local `fec0::/10` (T2).
4. WHEN an IPv6 address is in one of the embedded forms IPv4-mapped, IPv4-compatible, NAT64 `64:ff9b::/96` or 6to4
   `2002::/16`, THE app SHALL refuse it exactly when its embedded IPv4 address is refused, and SHALL allow it
   otherwise, also where the registries mark the form's whole block as not globally reachable (M2, T3).
5. THE app SHALL refuse every address in `64:ff9b:1::/48`, whatever IPv4 address it may embed (M3).
6. WHEN an IPv6 address is a Teredo address (`2001::/32`), THE app SHALL refuse it when its server address (bytes
   4–7, as is) or its client address (bytes 12–15, every bit inverted) is a refused IPv4 address, and SHALL allow it
   otherwise (M4).
7. A refused host SHALL count as a failed download, exactly as today: an icon or picture download logs
   `PrivateAddress` and shows no message; an app check shows the existing error for a list that cannot be
   downloaded (okhttp T6, unchanged).
8. WHEN an HTTP or SOCKS proxy is configured for the hop, THE app MAY keep the documented behaviour: it neither
   resolves nor checks the target, and resolving the name and protecting internal hosts are the proxy's job (M6).

### Requirement 2: Query phase for an unlisted browser

1. WHEN an unlisted browser asks in the query phase, THE service SHALL return no entry for any option, and SHALL
   return that answer before it reads any passkey row, so the answer is the one for a site without a passkey and its
   content and timing do not depend on whether a passkey exists (M7).
2. THE service SHALL NOT record anything on an app's pending list for an unlisted browser, and SHALL NOT read or
   download a list of allowed apps for it (M7, M8).
3. WHEN a browser asks in the query phase while the trusted-browser list cannot be read, THE service SHALL return no
   entry and post no notification (T7).
4. THE service SHALL NOT log the origin an unlisted browser set (T9).

### Requirement 3: The untrusted-browser notification

1. WHEN the service has answered an unlisted browser's query and KeltKey holds a usable passkey for at least one
   option of that request, THE app SHALL post one notification for that request; it SHALL post none when KeltKey
   holds no usable passkey for any option (M8).
2. The notification's text SHALL be exactly the existing `error_untrusted_browser` text in KeltKey's language (the
   per-app language if one is set, else the device's), with the browser's package name for `%1$s` (M8).
3. Each such request SHALL get its own notification; a later request from the same browser SHALL NOT replace or
   merge into an earlier one (M8).
4. The notification SHALL alert like the app notification of app-check-on-use M3 (sound and pop-up as the channel
   `app_checks` sets them), SHALL be posted on that channel ("Passkey requests from apps"), SHALL have no action
   button and no tap action, and SHALL be possible to swipe away (M8).
5. WHILE notifications are off (app-check-on-use M3: `POST_NOTIFICATIONS` not granted, or the app's notifications or
   the channel turned off), THE app SHALL NOT read passkey rows for this purpose and SHALL post nothing (M8, T8).
6. A waiting per-app notification of app-check-on-use SHALL be posted before any waiting untrusted-browser
   notification, and all of KeltKey's posts SHALL stay 250 ms apart, so that Android's rate limit does not shed an
   update of a per-app notification (T8).

### Requirement 4: Unchanged behaviour

1. In the selection phase an unlisted browser SHALL be refused exactly as today, with `Refusal.UntrustedBrowser`
   and `error_untrusted_browser`; this also holds for a create request (M9).
2. `error_untrusted_browser` SHALL stay in `values/strings.xml` and in every catalog folder, with its text
   unchanged (M9).
3. A listed browser SHALL keep today's behaviour in both phases: the origin and rpId checks, the public-suffix rule,
   the browser prompt titles, no download and no notification (M10).
4. A native app SHALL keep today's behaviour in both phases: the cached list decides the query phase, the
   downloaded list decides the selection phase, and its notification follows app-check-on-use M2 and M3 (M10).
5. The privacy texts (`app_privacy_*` in every language) and the README's privacy bullet SHALL NOT change (M11).

### Requirement 5: Texts

1. No user-visible string SHALL be added, removed or changed in any language (M8, M9, M11).
2. `i18n/TRANSLATION_KEYS.md` SHALL describe the new usage in the contexts of `error_untrusted_browser` and
   `app_check_notification_channel`, and every catalog folder's translation of these two keys SHALL be checked to
   still fit that usage (T14, keltkey-i18n.md). A translation that does not fit SHALL be put to the maintainer before
   it is changed.
3. Every edit of `values*/strings.xml` or `i18n/TRANSLATION_KEYS.md` in this change, contexts included, SHALL be made
   on model `claude-opus-5.5` (T14).

### Requirement 6: The probe test app and the device checks

1. The probe test app SHALL declare `android.permission.CREDENTIAL_MANAGER_SET_ORIGIN` and SHALL set the origin of
   its *Origin* field on every request it sends, when the field is not empty (M12, T11).
2. The probe test app SHALL send a sign-in request through `getCredential`, the call that shows the system sheet
   when a provider offers an entry and ends with an error without a sheet when none does, and a create request
   without `excludeCredentials` (T11).
3. The device checks of [device-test.md](device-test.md) SHALL be in `TESTS.md` with the status *not run*, and
   `TESTS.md` check 319 SHALL point to the check that repeats its probe with an origin set (M12, T12).

### Requirement 7: Documentation

1. `TECHNICAL.md` *Security model*, in the bullet on browsers and apps, SHALL state that any app can set an origin
   (a normal permission), that a caller that sets an origin is a browser, that an unlisted browser gets no entry in
   the query phase and the untrusted-browser notification when KeltKey holds a usable passkey, and that the
   selection phase refuses it as before; its sentence on a site whose name resolves to a private address SHALL name
   an address the address rule refuses instead (M13).
2. `TECHNICAL.md` *Site icons* SHALL describe the address rule of Requirement 1, and SHALL state that a NAT64 prefix
   a network operator chose itself is not recognised, and that an operator that uses its own NAT64 prefix runs its own
   DNS64 service and is responsible for DNS rebinding protection there (M5, M13). It SHALL also state that on a
   network whose DNS64 uses a prefix inside `64:ff9b:1::/48`, icons, code pictures and app checks fail for every site
   that has no IPv6 address of its own (M3, M13).
3. `TECHNICAL.md` *Specs* SHALL list this spec (keltkey-docs.md).
4. `README.md` *Using a passkey in an app* SHALL say in one or two sentences that a browser not on KeltKey's list of
   trusted browsers is offered nothing and that KeltKey shows a notification when you have a passkey for the site
   (M13).
5. `tools/test-apps/README.md` SHALL describe the probe's *Origin* field, its sheet sign-in and the create request
   without `excludeCredentials`, and list the new checks (M12).
6. `TECHNICAL.md` *Behaviour reference › Passkeys in apps* SHALL describe the untrusted-browser notification (one per
   request, alerting like the per-app notification, no button, no tap action, it can be swiped away, nothing while notifications
   are off), and its bullet on the channel *Passkey requests from apps* SHALL say that the channel carries both
   notifications (M8, M13).

### Requirement 8: Gate

1. `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug` and
   `LOGGING=off ./gradlew --no-daemon assembleDev` SHALL pass, with no new lint baseline or suppression.
2. The probe test app SHALL build with `./gradlew -p tools/test-apps/probe assembleDebug`.
3. CI on the pull request SHALL pass.

## Non-functional requirements

1. The query phase SHALL stay offline, and SHALL read no passkey row and post nothing before it answers an unlisted
   browser (app-check-on-use M2; M7).
2. The address check SHALL make no network request and SHALL not depend on Android framework classes, so JVM unit
   tests cover it completely.
3. No new permission, dependency, database schema, stored setting or notification channel SHALL be added to the app.

## Acceptance criteria

1. `AddressPolicyTest` shows refused: `198.18.0.1`, `240.0.0.1`, and the first and last address of every refused
   block of design §3.2 and §3.3; allowed: the globally reachable exceptions of §3.2 and §3.3 (for example
   `192.0.0.9`, `2001:20::1`) and, for each new block, the nearest address on each side that lies in no refused
   block, where one exists (the list of design §7).
2. `AddressPolicyTest` shows, for each embedded form of Requirement 1.4, one address that embeds a refused IPv4
   address (refused) and one that embeds a public IPv4 address (allowed), among them `64:ff9b::a00:1` refused,
   `64:ff9b::808:808` allowed, `::ffff:198.18.0.1` refused and `::ffff:8.8.8.8` allowed.
3. `AddressPolicyTest` shows `64:ff9b:1::`, `64:ff9b:1::808:808` and `64:ff9b:1:ffff:ffff:ffff:ffff:ffff` refused,
   and `64:ff9b:0:ffff:ffff:ffff:ffff:ffff` and `64:ff9b:2::` allowed.
4. `AddressPolicyTest` shows the Teredo address `2001:0:808:808::f7f7:fbfb` (server 8.8.8.8, client 8.8.4.4)
   allowed, `2001:0:808:808::f5ff:fffe` (client 10.0.0.1) refused and `2001:0:a00:1::f7f7:fbfb` (server 10.0.0.1)
   refused.
5. `CheckingDnsTest` shows that a name answering one public A record and the AAAA record `64:ff9b::a00:1` is refused
   with `PrivateAddressException`.
6. `QueryListingTest` shows: an unlisted browser gets no entry and the untrusted-browser outcome for every
   combination of signers and cache; a listed browser is listed; a list that cannot be read and a request without
   `CallingAppInfo` give nothing; a native app keeps its three outcomes; `originCheck` gives each result of design
   §4.2 and does not read the origin when none is populated.
7. `AppCheckNotificationsTest` shows that two untrusted-browser posts of the same package stay two posts and that a
   queued per-app post is taken before them.
8. `ProviderErrorsTest` and `TranslationCatalogTest` pass unchanged.
9. The gate of Requirement 8 passes locally and in CI.
10. The probe test app builds, and `TESTS.md` lists checks 400–403 as not run, with 319 pointing to 401.
11. The pull request's body lists the device checks the maintainer still has to run on a phone: 400–403, with merged
    check 319 right before 401.

## Out of scope

- Reading a network's NAT64 prefix from Android.
- Automatic updates of the address blocks when IANA changes a registry.
- Checking the target or the proxy's own address when a proxy is configured.
- Any change to the selection phase, to listed browsers, to native apps, to the list cache, to the per-app
  notification or to the Check dialog.
- IP literals in download addresses, which `UrlPolicy` already refuses.
