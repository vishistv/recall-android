package dev.vishistv.recall.storage

import java.security.MessageDigest

/** SHA-256 of the UTF-8 text as lowercase hex. Used to skip re-embedding chunks whose text did not change. */
internal fun textHash(text: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
    return digest.joinToString("") { byte -> "%02x".format(byte) }
}
