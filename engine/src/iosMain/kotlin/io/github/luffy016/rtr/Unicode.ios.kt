package io.github.luffy016.rtr

import platform.Foundation.NSString
import platform.Foundation.decomposedStringWithCanonicalMapping
import platform.Foundation.precomposedStringWithCanonicalMapping

@Suppress("CAST_NEVER_SUCCEEDS")
internal actual object Unicode {
    actual fun nfc(s: String): String = (s as NSString).precomposedStringWithCanonicalMapping
    actual fun nfd(s: String): String = (s as NSString).decomposedStringWithCanonicalMapping
}
