package mio.lock.kill.core.iapp

/**
 * 从 libygsiyu.so 的只读数据段里扫描「动态密钥表」。
 *
 * 这类 APK 把 k_slky / k_xor 编译成随机字节数组放在 .rodata，
 * 运行时才组装。Python 版通过 ELF 符号表精确定位 burden 函数再反汇编；
 * 这里用更直接但同样有效的策略：扫描 .rodata 里高熵（不可打印比例高）的定长块，
 * 作为候选密钥两两组合，由调用方用已知文件名验证命中与否。
 */
object IappSoScanner {

    data class Section(val addr: Long, val offset: Long, val size: Long)

    /** 解析 ELF64 的节表，返回 .rodata / .data.rel.ro */
    private fun parseSections(so: ByteArray): Map<String, Section> {
        val out = HashMap<String, Section>()
        if (so.size < 64) return out
        if (!(so[0] == 0x7F.toByte() && so[1] == 'E'.code.toByte() &&
                    so[2] == 'L'.code.toByte() && so[3] == 'F'.code.toByte())
        ) return out

        val shoff = u64(so, 0x28)
        val shentSize = u16(so, 0x3A)
        val shnum = u16(so, 0x3C)
        val shstrndx = u16(so, 0x3E)
        if (shoff <= 0 || shnum <= 0 || shstrndx >= shnum) return out

        val strTabOff = u64(so, (shoff + shstrndx * shentSize).toInt() + 24)
        val strTabSize = u64(so, (shoff + shstrndx * shentSize).toInt() + 32)

        for (i in 0 until shnum) {
            val base = (shoff + i * shentSize).toInt()
            if (base + 64 > so.size) break
            val nameOff = u32(so, base)
            val addr = u64(so, base + 16)
            val offset = u64(so, base + 24)
            val size = u64(so, base + 32)

            val nameStart = strTabOff.toInt() + nameOff
            if (nameStart < 0 || nameStart >= so.size) continue
            val end = (nameStart..so.size).firstOrNull { so[it] == 0.toByte() } ?: continue
            val name = String(so, nameStart, end - nameStart, Charsets.ISO_8859_1)
            if (name == ".rodata" || name == ".data.rel.ro" || name == ".data") {
                out[name] = Section(addr, offset, size)
            }
        }
        return out
    }

    /**
     * 扫描高熵块。返回 (kslky候选, kxor候选)。
     *
     * 判定：块长度 16..200，不可打印字符占比 >= 25%。
     */
    fun dynamicKeys(so: ByteArray): Pair<List<ByteArray>, List<ByteArray>>? {
        val sections = parseSections(so)
        val target = sections[".rodata"] ?: sections[".data.rel.ro"] ?: sections[".data"]
        ?: return null

        val start = target.offset.toInt().coerceIn(0, so.size)
        val end = (start + target.size.toInt()).coerceIn(start, so.size)
        if (end - start < 16) return null

        val blocks = ArrayList<ByteArray>()
        var p = start
        while (p < end) {
            val nul = (p until end).firstOrNull { so[it] == 0.toByte() } ?: break
            val len = nul - p
            if (len in 16..200) {
                val blk = so.copyOfRange(p, nul)
                var ascii = 0
                for (b in blk) {
                    val v = b.toInt() and 0xFF
                    if (v in 0x20..0x7E) ascii++
                }
                val binRate = 1.0 - ascii.toDouble() / blk.size
                if (binRate >= 0.25) blocks.add(blk)
            }
            p = nul + 1
            if (blocks.size >= 64) break
        }
        if (blocks.isEmpty()) return null

        // 去重
        val uniq = ArrayList<ByteArray>()
        for (b in blocks) {
            if (uniq.none { it.contentEquals(b) }) uniq.add(b)
        }

        // 按「长度像密钥」排序：kxor 一般 20/32/48 字节，kslky 一般 16~20
        val kx = uniq.filter { it.size in 16..96 }.take(6)
        val ks = uniq.filter { it.size in 16..96 }.take(6)
        if (kx.isEmpty() || ks.isEmpty()) return null
        return ks to kx
    }

    private fun u16(d: ByteArray, o: Int) =
        (d[o].toInt() and 0xFF) or ((d[o + 1].toInt() and 0xFF) shl 8)

    private fun u32(d: ByteArray, o: Int) =
        (d[o].toInt() and 0xFF) or ((d[o + 1].toInt() and 0xFF) shl 8) or
                ((d[o + 2].toInt() and 0xFF) shl 16) or ((d[o + 3].toInt() and 0xFF) shl 24)

    private fun u64(d: ByteArray, o: Int): Long {
        var v = 0L
        for (i in 0 until 8) {
            v = v or ((d[o + i].toLong() and 0xFF) shl (8 * i))
        }
        return v
    }
}
