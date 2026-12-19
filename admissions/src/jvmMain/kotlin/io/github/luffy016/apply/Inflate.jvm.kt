package io.github.luffy016.apply

import java.util.zip.Inflater

internal actual fun inflateRaw(data: ByteArray, size: Int): ByteArray {
    val out = ByteArray(size)
    val inf = Inflater(true)
    try {
        inf.setInput(data)
        var n = 0
        while (n < size && !inf.finished()) { val k = inf.inflate(out, n, size - n); if (k == 0 && inf.needsInput()) break; n += k }
        require(n == size) { "A part of the workbook is damaged." }
    } finally { inf.end() }
    return out
}
