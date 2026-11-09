package app.keltkey.totp

import app.keltkey.provider.UserConfirmed
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier

/**
 * The importer's API (import-confirmation T12, I1): no public function takes an export part, and every public
 * function that takes an export collection also takes the prompt's [UserConfirmed].
 */
class TotpImporterApiTest {

    private val methods = TotpImporter::class.java.methods
        .filter { it.declaringClass == TotpImporter::class.java && Modifier.isPublic(it.modifiers) }

    @Test
    fun noPublicFunctionTakesAMigrationPart() {
        val offenders = methods.filter { m -> m.parameterTypes.any { it == MigrationPart::class.java } }
        assertTrue(offenders.joinToString { it.name }, offenders.isEmpty())
    }

    @Test
    fun everyFunctionThatTakesAnExportCollectionTakesAUserConfirmed() {
        val withCollection = methods.filter { m -> m.parameterTypes.any { it == ExportCollection::class.java } }
        assertTrue("no function takes an ExportCollection", withCollection.isNotEmpty())
        val offenders = withCollection.filterNot { m -> m.parameterTypes.any { it == UserConfirmed::class.java } }
        assertTrue(offenders.joinToString { it.name }, offenders.isEmpty())
    }
}
