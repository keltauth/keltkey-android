package net.keltsch.keltkey.ui.codes

import androidx.compose.ui.graphics.ImageBitmap
import net.keltsch.keltkey.data.TotpEntity
import net.keltsch.keltkey.ui.credentials.PasskeyState

/** One row of the Codes list (totp-codes §8.1), a plain class like `CredentialItem`. */
class CodeItem(val entity: TotpEntity, val hasKey: Boolean, val icon: ImageBitmap?) {
    /** Working, broken, ghost or broken ghost: the passkey states apply unchanged (T18). */
    val state: PasskeyState get() = PasskeyState.of(hasKey, entity.deletedAt)
}
