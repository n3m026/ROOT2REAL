package io.github.luffy016.apply

/** Raw DEFLATE (no zlib header) to exactly [size] bytes; each platform uses its own zlib. */
internal expect fun inflateRaw(data: ByteArray, size: Int): ByteArray

/**
 * Just enough ZIP for .xlsx files: read stored or deflated entries, write stored ones.
 * shortcut: no ZIP64 (files over 4 GB) and no encryption; workbooks are a few hundred KB.
 */
internal object Zip {
    fun read(bytes: ByteArray): Map<String, ByteArray> {
        var eocd = bytes.size - 22
        while (eocd >= 0 && u32(bytes, eocd) != 0x06054b50L) eocd--
        require(eocd >= 0) { "This file isn't an Excel workbook (.xlsx)." }
        val count = u16(bytes, eocd + 10)
        var p = u32(bytes, eocd + 16).toInt()
        val out = LinkedHashMap<String, ByteArray>()
        repeat(count) {
            require(u32(bytes, p) == 0x02014b50L) { "The workbook's file list is damaged." }
            val method = u16(bytes, p + 10)
            val packed = u32(bytes, p + 20).toInt()
            val size = u32(bytes, p + 24).toInt()
            val nameLen = u16(bytes, p + 28); val extraLen = u16(bytes, p + 30); val commentLen = u16(bytes, p + 32)
            val local = u32(bytes, p + 42).toInt()
            val name = bytes.decodeToString(p + 46, p + 46 + nameLen)
            val data = local + 30 + u16(bytes, local + 26) + u16(bytes, local + 28)
            val raw = bytes.copyOfRange(data, data + packed)
            out[name] = when (method) {
                0 -> raw
                8 -> inflateRaw(raw, size)
                else -> error("The workbook uses an unsupported compression ($method).")
            }
            p += 46 + nameLen + extraLen + commentLen
        }
        return out
    }

    /** Uncompressed (stored) entries: every spreadsheet app opens them. */
    fun write(entries: List<Pair<String, ByteArray>>): ByteArray {
        val out = Bytes(); val central = Bytes()
        for ((name, data) in entries) {
            val n = name.encodeToByteArray(); val crc = crc32(data); val offset = out.size
            out.u32(0x04034b50); out.u16(20); out.u16(0x0800); out.u16(0); out.u16(0); out.u16(0x21) // UTF-8 names; 1980-01-01
            out.u32(crc); out.u32(data.size.toLong()); out.u32(data.size.toLong()); out.u16(n.size); out.u16(0); out.add(n); out.add(data)
            central.u32(0x02014b50); central.u16(20); central.u16(20); central.u16(0x0800); central.u16(0); central.u16(0); central.u16(0x21)
            central.u32(crc); central.u32(data.size.toLong()); central.u32(data.size.toLong()); central.u16(n.size); central.u16(0); central.u16(0)
            central.u16(0); central.u16(0); central.u32(0); central.u32(offset.toLong()); central.add(n)
        }
        val start = out.size; out.add(central.bytes())
        out.u32(0x06054b50); out.u16(0); out.u16(0); out.u16(entries.size); out.u16(entries.size)
        out.u32(central.size.toLong()); out.u32(start.toLong()); out.u16(0)
        return out.bytes()
    }

    private fun u16(b: ByteArray, i: Int) = (b[i].toInt() and 0xFF) or ((b[i + 1].toInt() and 0xFF) shl 8)
    private fun u32(b: ByteArray, i: Int) = u16(b, i).toLong() or (u16(b, i + 2).toLong() shl 16)

    private val CRC = LongArray(256) { n -> var c = n.toLong(); repeat(8) { c = if (c and 1L != 0L) 0xEDB88320L xor (c ushr 1) else c ushr 1 }; c }
    fun crc32(data: ByteArray): Long { var c = 0xFFFFFFFFL; for (b in data) c = CRC[((c xor b.toLong()) and 0xFF).toInt()] xor (c ushr 8); return c xor 0xFFFFFFFFL }

    private class Bytes {
        private var buf = ByteArray(1 shl 16); var size = 0; private set
        private fun room(n: Int) { if (size + n > buf.size) buf = buf.copyOf(maxOf(buf.size * 2, size + n)) }
        fun add(b: ByteArray) { room(b.size); b.copyInto(buf, size); size += b.size }
        fun u16(v: Int) { room(2); buf[size++] = v.toByte(); buf[size++] = (v shr 8).toByte() }
        fun u32(v: Long) { u16((v and 0xFFFF).toInt()); u16(((v shr 16) and 0xFFFF).toInt()) }
        fun bytes() = buf.copyOf(size)
    }
}

/** A .zip of [entries] (path inside the zip to bytes), uncompressed, for exporting files out of the app. */
fun zipOf(entries: List<Pair<String, ByteArray>>): ByteArray = Zip.write(entries)
