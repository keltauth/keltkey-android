# Security policy

KeltKey is a FIDO2 passkey provider and TOTP authenticator for Android that keeps its keys in the phone's StrongBox or TEE. This file says how to report a security vulnerability in KeltKey. How KeltKey protects its keys, and where that protection ends, is described in the [security model](TECHNICAL.md#security-model) of the technical README.

## Reporting a vulnerability

Report vulnerabilities privately through GitHub: on this repository's *Security* tab, choose *Report a vulnerability* ([direct link](https://github.com/keltauth/keltkey-android/security/advisories/new)). Only you and the repository's maintainers can see the report.

Please do not report vulnerabilities in public issues, pull requests or discussions.

A helpful report includes:

- what an attacker can do, and what they need for it (for example another app on the phone, a website, or the unlocked phone in their hands);
- the steps to reproduce it;
- the KeltKey version (Info › *KeltKey* › *Version*) or the commit you built, and the phone model and Android version.

## Supported versions

KeltKey has no releases yet and is not in an app store. Only the latest version, built from `main`, receives security fixes.

## Scope

In scope:

- KeltKey's code in this repository;
- its build and CI configuration: the Gradle build and the GitHub Actions workflows in `.github/`;
- a vulnerability in a third-party library that KeltKey includes, when it affects KeltKey.

Out of scope:

- vulnerabilities in websites or apps that use KeltKey's passkeys or TOTP codes; please report them to the site or app;
- vulnerabilities in Android itself, in the phone's StrongBox or TEE, or in Google Play services, which handles the QR-code sign-in on a computer;
- vulnerabilities in other apps, such as browsers or password managers.
