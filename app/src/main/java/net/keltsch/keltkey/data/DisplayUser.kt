package net.keltsch.keltkey.data

/** The user label shown everywhere: name, else display name, else [unnamed] ("Unnamed account"). */
fun displayUser(userName: String, userDisplayName: String, unnamed: String): String =
    userName.ifBlank { userDisplayName.ifBlank { unnamed } }

fun CredentialEntity.displayUser(unnamed: String): String = displayUser(userName, userDisplayName, unnamed)
