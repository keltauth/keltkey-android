# KeltKey — Design: app ID `app.keltkey`

Related: [requirements](requirements.md) · [spec conventions](../../steering/keltkey-specs.md) · [setup step, Settings tab and Info tabs design](../setup-settings-info-tabs/design.md) ("G1i M*n*")

**Citation style.** This spec's maintainer decisions are **M1–M4**. Decisions of earlier specs are always qualified (`G1i M20`).

## 0. Decision log (authority)

| # | Decision | Overrules |
|---|---|---|
| M1 | **The app ID is `app.keltkey`, the debug build's `app.keltkey.dev`.** | **G1i M20** as far as the debug build's package stays `net.keltsch.keltkey.dev` |
| M2 | **The namespace and all Kotlin packages move to `app.keltkey`** in the same change, before any release. | — |
| M3 | **No migration:** builds under the old app ID are uninstalled; their passkeys and codes are lost. | — |
| M4 | **`keltkey.app` is the documentation's domain;** the app does not depend on it. | — |

The design (§1 onwards) is written in the design step, against these decisions and the [requirements](requirements.md).
