package io.github.luffy016.rtr

import java.text.Normalizer

internal actual object Unicode {
    actual fun nfc(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFC)
    actual fun nfd(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD)
}
