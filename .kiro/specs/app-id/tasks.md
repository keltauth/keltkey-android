# Tasks: app ID `app.keltkey`

Related: [requirements](requirements.md) · [design](design.md) · [device test](device-test.md)

Every Gradle command runs with the environment of [`keltkey-build-env.md`](../../steering/keltkey-build-env.md). Stage files by name; never commit `local.properties` or anything under `.agents/`.

- [ ] 1. **Move** — `git mv` the main and test source trees and the schema folder as design §2; remove the empty `net/` folders. (R2.2, R2.3; T1)
- [ ] 2. **Rewrite** — `package`, `import` and fully qualified names in every `.kt` file; the literals of T2; `res/xml/provider.xml`; `namespace` and `applicationId` in `app/build.gradle.kts`. (R1, R2.1, R2.4, R2.5; M1, M2; T2)
- [ ] 3. **Documents** — `README.md` (packages, the uninstall note, every `adb` command), `.kiro/steering/keltkey-i18n.md`, current text of `ROADMAP.md` (design §2). (R3.2, R4)
- [ ] 4. **Gate** — `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` passes; the `git grep` of design §3 finds only the intended README note; the debug APK's application ID reads `app.keltkey.dev`. (R2.6, R4.2)
