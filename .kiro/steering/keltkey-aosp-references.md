---
inclusion: auto
name: keltkey-aosp-references
description: Vendor-neutral references for KeltKey. Use when writing or changing user-visible strings, menu paths, UI labels, instructions, README or docs, or a spec — especially when a text names Android settings, screens or labels, or a phone vendor (OEM).
---

# AOSP References Only

KeltKey targets plain Android. Instructions, menu paths, quoted UI labels and examples reference **AOSP**
(the standard Android UI, as on a Google Pixel) only.

- **In examples, only provide references to AOSP.** Menu paths ("Settings › Passwords, passkeys & accounts"),
  quoted labels ("Save another way", "Clear storage") and screen names use the AOSP wording, in each language
  the AOSP translation.
- **No OEM-specific variants.** Do not add a vendor's menu path, label or screen (Samsung One UI, Xiaomi
  HyperOS, Huawei, …) next to the AOSP one. Covering one OEM would require equivalent sections for *all* OEMs
  that deviate from AOSP.
- **No OEM-specific device checks.** Device tests run against AOSP behaviour; do not add checks or open items for
  a particular vendor's build.
- **OEMs only in product references.** Naming an OEM's product is fine where it is an example of a product
  category, for example supported browsers ("Samsung Internet"), password managers ("Samsung Pass") or physical
  security keys.
- Earlier specs are historical records and stay unchanged (see `keltkey-specs.md`); this rule applies to the
  product, steering and the current spec.
