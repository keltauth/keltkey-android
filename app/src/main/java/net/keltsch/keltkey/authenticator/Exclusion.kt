package net.keltsch.keltkey.authenticator

import net.keltsch.keltkey.data.CredentialEntity
import net.keltsch.keltkey.data.inTrash

/** A stored credential blocks a registration iff it is for [rpId] and not in the trash (passkey-trash M12). */
internal fun isExcluded(row: CredentialEntity?, rpId: String): Boolean = row != null && row.rpId == rpId && !row.inTrash
