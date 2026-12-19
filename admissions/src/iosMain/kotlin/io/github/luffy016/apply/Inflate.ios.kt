package io.github.luffy016.apply

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import platform.zlib.Z_FINISH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.inflate
import platform.zlib.inflateEnd
import platform.zlib.inflateInit2_
import platform.zlib.zlibVersion
import platform.zlib.z_stream

@OptIn(ExperimentalForeignApi::class)
internal actual fun inflateRaw(data: ByteArray, size: Int): ByteArray {
    val out = ByteArray(size)
    if (size == 0) return out
    memScoped {
        val s = alloc<z_stream>()
        data.usePinned { src ->
            out.usePinned { dst ->
                s.next_in = src.addressOf(0).reinterpret()
                s.avail_in = data.size.convert()
                s.next_out = dst.addressOf(0).reinterpret()
                s.avail_out = size.convert()
                require(inflateInit2_(s.ptr, -15, zlibVersion(), sizeOf<z_stream>().convert()) == Z_OK) { "Couldn't read the workbook." }
                val r = inflate(s.ptr, Z_FINISH)
                inflateEnd(s.ptr)
                require(r == Z_STREAM_END) { "A part of the workbook is damaged." }
            }
        }
    }
    return out
}
