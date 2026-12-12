package io.github.bortokox.xiaomiutilitytool.translate

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Reads and rewrites the string pool of Android's binary resource formats: `resources.arsc`
 * (its global value pool) and compiled XML (AndroidManifest.xml, res/layout/...).
 *
 * Only the pool is rebuilt; every other chunk refers to strings by index, so it stays valid.
 * Strings that are not changed keep their exact original bytes. Strings with style spans
 * (bold/links inside the text) are never changed, since the spans point at character offsets.
 */
object StringPool {
    private const val RES_STRING_POOL = 0x0001
    private const val RES_TABLE = 0x0002
    private const val RES_XML = 0x0003
    private const val FLAG_SORTED = 0x1
    private const val FLAG_UTF8 = 0x100

    private class Pool(
        val start: Int,          // offset of the pool chunk in the file
        val size: Int,
        val flags: Int,
        val styleCount: Int,
        val raw: List<ByteArray>, // encoded strings incl. length prefix and terminator
        val strings: List<String?>,
        val styleOffsets: ByteArray,
        val styleData: ByteArray,
    )

    /** Whether [bytes] look like a file this class understands. */
    fun supports(bytes: ByteArray): Boolean = bytes.size >= 8 &&
        u16(bytes, 0).let { it == RES_TABLE || it == RES_XML }

    /** Strings in the file's main pool that may be translated (no style spans). */
    fun strings(bytes: ByteArray): List<String> {
        val p = find(bytes) ?: return emptyList()
        return p.strings.filterIndexed { i, s -> s != null && i >= p.styleCount }.filterNotNull()
    }

    /**
     * Returns a copy of [bytes] with strings replaced by [replace] (return null to keep one),
     * or null when nothing changed.
     */
    fun rewrite(bytes: ByteArray, replace: (String) -> String?): ByteArray? {
        val p = find(bytes) ?: return null
        val utf8 = p.flags and FLAG_UTF8 != 0
        var changed = false
        val encoded = p.raw.mapIndexed { i, raw ->
            val s = p.strings[i]
            val r = if (s != null && i >= p.styleCount) replace(s) else null
            if (r != null && r != s) encode(r, utf8)?.also { changed = true } ?: raw else raw
        }
        if (!changed) return null

        val count = encoded.size
        val headerSize = 28
        val stringsStart = headerSize + 4 * count + p.styleOffsets.size
        val data = ByteArrayOutputStream()
        val offsets = IntArray(count)
        encoded.forEachIndexed { i, e -> offsets[i] = data.size(); data.write(e) }
        while (data.size() % 4 != 0) data.write(0)
        val stylesStart = if (p.styleCount > 0) stringsStart + data.size() else 0
        var total = stringsStart + data.size() + p.styleData.size
        val pad = (4 - total % 4) % 4
        total += pad

        val chunk = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
        chunk.putShort(RES_STRING_POOL.toShort()).putShort(headerSize.toShort()).putInt(total)
        chunk.putInt(count).putInt(p.styleCount).putInt(p.flags and FLAG_SORTED.inv())
        chunk.putInt(stringsStart).putInt(stylesStart)
        offsets.forEach { chunk.putInt(it) }
        chunk.put(p.styleOffsets)
        chunk.put(data.toByteArray())
        chunk.put(p.styleData)
        val newPool = chunk.array()

        val out = ByteArray(bytes.size - p.size + newPool.size)
        System.arraycopy(bytes, 0, out, 0, p.start)
        System.arraycopy(newPool, 0, out, p.start, newPool.size)
        System.arraycopy(bytes, p.start + p.size, out, p.start + newPool.size, bytes.size - p.start - p.size)
        // The pool is a direct child of the root chunk: fix the root size.
        putU32(out, 4, u32(bytes, 4) - p.size + newPool.size)
        return out
    }

    private fun find(b: ByteArray): Pool? {
        if (!supports(b)) return null
        val rootHeader = u16(b, 2)
        if (u32(b, 4) > b.size) return null
        var off = rootHeader
        // The pool is the first child in files written by aapt/aapt2; tolerate a few others before it.
        repeat(4) {
            if (off + 8 > b.size) return null
            val type = u16(b, off)
            val size = u32(b, off + 4)
            if (size < 8 || off + size > b.size) return null
            if (type == RES_STRING_POOL) return parse(b, off, size)
            off += size
        }
        return null
    }

    private fun parse(b: ByteArray, start: Int, size: Int): Pool? {
        val headerSize = u16(b, start + 2)
        if (headerSize < 28) return null
        val count = u32(b, start + 8)
        val styleCount = u32(b, start + 12)
        val flags = u32(b, start + 16)
        val stringsStart = u32(b, start + 20)
        val stylesStart = u32(b, start + 24)
        if (count < 0 || styleCount < 0 || start + headerSize + 4L * (count + styleCount) > start + size) return null
        val utf8 = flags and FLAG_UTF8 != 0
        val stringsEnd = if (stylesStart != 0) stylesStart else size
        val raw = ArrayList<ByteArray>(count)
        val strings = ArrayList<String?>(count)
        for (i in 0 until count) {
            val o = u32(b, start + headerSize + 4 * i)
            val at = start + stringsStart + o
            val r = runCatching { if (utf8) readUtf8(b, at, start + stringsEnd) else readUtf16(b, at, start + stringsEnd) }.getOrNull()
                ?: return null
            raw += b.copyOfRange(at, at + r.second)
            strings += r.first
        }
        val so = start + headerSize + 4 * count
        val styleOffsets = b.copyOfRange(so, so + 4 * styleCount)
        val styleData = if (stylesStart != 0) b.copyOfRange(start + stylesStart, start + size) else ByteArray(0)
        return Pool(start, size, flags, styleCount, raw, strings, styleOffsets, styleData)
    }

    /** (decoded string or null if not valid UTF-8, encoded length incl. prefix and terminator) */
    private fun readUtf8(b: ByteArray, at: Int, end: Int): Pair<String?, Int> {
        var p = at
        p += if (b[p].toInt() and 0x80 != 0) 2 else 1          // UTF-16 length, unused
        val len: Int
        if (b[p].toInt() and 0x80 != 0) {
            len = ((b[p].toInt() and 0x7F) shl 8) or (b[p + 1].toInt() and 0xFF); p += 2
        } else {
            len = b[p].toInt() and 0xFF; p += 1
        }
        require(p + len < end + 1)
        val bytes = b.copyOfRange(p, p + len)
        return decodeUtf8(bytes) to (p + len + 1 - at)
    }

    private fun readUtf16(b: ByteArray, at: Int, end: Int): Pair<String?, Int> {
        var p = at
        val c0 = u16(b, p); p += 2
        val len = if (c0 and 0x8000 != 0) { val c1 = u16(b, p); p += 2; ((c0 and 0x7FFF) shl 16) or c1 } else c0
        require(p + 2 * len <= end)
        val chars = CharArray(len) { u16(b, p + 2 * it).toChar() }
        return String(chars) to (p + 2 * len + 2 - at)
    }

    private fun encode(s: String, utf8: Boolean): ByteArray? {
        val o = ByteArrayOutputStream()
        if (utf8) {
            val bytes = encodeUtf8(s)
            if (s.length > 0x7FFF || bytes.size > 0x7FFF) return null
            writeLen8(o, s.length); writeLen8(o, bytes.size)
            o.write(bytes); o.write(0)
        } else {
            if (s.length > 0x7FFF) return null
            o.write(s.length and 0xFF); o.write(s.length shr 8 and 0xFF)
            s.forEach { o.write(it.code and 0xFF); o.write(it.code shr 8 and 0xFF) }
            o.write(0); o.write(0)
        }
        return o.toByteArray()
    }

    /**
     * UTF-8 as aapt2 writes it: characters outside the BMP are stored as two 3-byte surrogates
     * ("modified UTF-8"), which every Android version reads back correctly.
     */
    private fun encodeUtf8(s: String): ByteArray {
        val o = ByteArrayOutputStream(s.length * 3)
        for (c in s) {
            val v = c.code
            when {
                v in 1..0x7F -> o.write(v)
                v < 0x800 -> { o.write(0xC0 or (v shr 6)); o.write(0x80 or (v and 0x3F)) }
                else -> { o.write(0xE0 or (v shr 12)); o.write(0x80 or (v shr 6 and 0x3F)); o.write(0x80 or (v and 0x3F)) }
            }
        }
        return o.toByteArray()
    }

    /** Decodes standard and modified UTF-8; null if the bytes are not valid. */
    private fun decodeUtf8(b: ByteArray): String? {
        val sb = StringBuilder(b.size)
        var i = 0
        fun cont(k: Int): Int {
            if (k >= b.size || b[k].toInt() and 0xC0 != 0x80) throw IllegalArgumentException()
            return b[k].toInt() and 0x3F
        }
        try {
            while (i < b.size) {
                val c = b[i].toInt() and 0xFF
                when {
                    c < 0x80 -> { sb.append(c.toChar()); i++ }
                    c shr 5 == 0x6 -> { sb.append((((c and 0x1F) shl 6) or cont(i + 1)).toChar()); i += 2 }
                    c shr 4 == 0xE -> { sb.append((((c and 0x0F) shl 12) or (cont(i + 1) shl 6) or cont(i + 2)).toChar()); i += 3 }
                    c shr 3 == 0x1E -> {
                        val cp = ((c and 0x07) shl 18) or (cont(i + 1) shl 12) or (cont(i + 2) shl 6) or cont(i + 3)
                        sb.appendCodePoint(cp); i += 4
                    }
                    else -> return null
                }
            }
        } catch (e: IllegalArgumentException) {
            return null
        }
        return sb.toString()
    }

    private fun writeLen8(o: ByteArrayOutputStream, n: Int) {
        if (n > 0x7F) { o.write(0x80 or (n shr 8)); o.write(n and 0xFF) } else o.write(n)
    }

    private fun u16(b: ByteArray, o: Int) = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)
    private fun u32(b: ByteArray, o: Int) = u16(b, o) or (u16(b, o + 2) shl 16)
    private fun putU32(b: ByteArray, o: Int, v: Int) {
        b[o] = v.toByte(); b[o + 1] = (v shr 8).toByte(); b[o + 2] = (v shr 16).toByte(); b[o + 3] = (v shr 24).toByte()
    }
}
