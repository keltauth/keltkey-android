package app.keltkey.verification

import java.io.File

/** The bundled Public Suffix List; the unit tests run in the app module's directory. */
internal val bundledPublicSuffixes = PublicSuffixList { File("src/main/res/raw/public_suffix_list.dat").readText() }
