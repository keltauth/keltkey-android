# release-without-logging T3: R8 for release builds. No obfuscation, so stack traces stay readable (the source is open
# anyway). Keep rules only for a failure seen in the release build or on the emulator, each naming class and failure.
-dontobfuscate
