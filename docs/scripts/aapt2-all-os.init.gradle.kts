// The aapt2 jars of Linux, macOS and Windows (dependency-verification M3, T3, design §5.2). AGP resolves aapt2 only for
// the system it runs on, so docs/scripts/update-verification-metadata.sh runs this init script with
// --refresh-dependencies --write-verification-metadata sha256 -PkeltkeyAapt2Versions=‹v1›,‹v2› resolveAapt2AllOs, and
// Gradle records the SHA-256 of every jar like any other entry. The root project resolves through the repositories of
// dependencyResolutionManagement, so the jars come from google() through its filter.
rootProject {
    tasks.register("resolveAapt2AllOs") {
        description = "Resolves the aapt2 jars of all three systems for keltkeyAapt2Versions (dependency-verification M3)."
        val versions = (project.findProperty("keltkeyAapt2Versions") as String?).orEmpty().split(",")
        if (versions.any { !Regex("^[0-9A-Za-z.+-]+$").matches(it) }) {
            throw GradleException("keltkeyAapt2Versions must be a comma-separated list of aapt2 versions.")
        }
        val jars = versions.flatMap { version ->
            listOf("linux", "osx", "windows").map { os ->
                project.dependencies.create("com.android.tools.build:aapt2:$version:$os@jar")
            }
        }
        val configuration = project.configurations.detachedConfiguration(*jars.toTypedArray())
        doLast {
            configuration.resolve().forEach { println(it.name) }
        }
    }
}
