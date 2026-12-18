package io.github.luffy016.rtr

/** Unicode normalization (NFC/NFD), which the common standard library doesn't offer. */
internal expect object Unicode {
    fun nfc(s: String): String
    fun nfd(s: String): String
}
