package nl.sbase.photos

import kotlin.math.abs

/** A QR code (ISO 18004) for text in bytes with error correction level M, which survives a smudge or a reflection. */
class Qr private constructor(val version: Int) {
    val size = version * 4 + 17
    private val dark = Array(size) { BooleanArray(size) }
    private val fixed = Array(size) { BooleanArray(size) }

    operator fun get(x: Int, y: Int) = dark[y][x]

    private fun set(x: Int, y: Int, on: Boolean) {
        dark[y][x] = on
        fixed[y][x] = true
    }

    private fun patterns() {
        for (i in 0 until size) {
            set(6, i, i % 2 == 0)
            set(i, 6, i % 2 == 0)
        }
        for ((cx, cy) in listOf(3 to 3, size - 4 to 3, 3 to size - 4)) for (dy in -4..4) for (dx in -4..4) {
            val distance = maxOf(abs(dx), abs(dy))
            if (cx + dx in 0 until size && cy + dy in 0 until size) set(cx + dx, cy + dy, distance != 2 && distance != 4)
        }
        val centres = alignment(version)
        for (x in centres) for (y in centres) {
            val corner = x == 6 && y == 6 || x == 6 && y == size - 7 || x == size - 7 && y == 6
            if (!corner) for (dy in -2..2) for (dx in -2..2) set(x + dx, y + dy, maxOf(abs(dx), abs(dy)) != 1)
        }
        format(0)
        if (version >= 7) {
            var rest = version
            repeat(12) { rest = (rest shl 1) xor ((rest ushr 11) * 0x1F25) }
            val bits = (version shl 12) or rest
            for (i in 0 until 18) {
                set(size - 11 + i % 3, i / 3, bits shr i and 1 == 1)
                set(i / 3, size - 11 + i % 3, bits shr i and 1 == 1)
            }
        }
    }

    private fun format(mask: Int) {
        // Level M has the bits 00, so only the mask is left.
        var rest = mask
        repeat(10) { rest = (rest shl 1) xor ((rest ushr 9) * 0x537) }
        val bits = ((mask shl 10) or rest) xor 0x5412
        fun bit(i: Int) = bits shr i and 1 == 1
        for (i in 0..5) set(8, i, bit(i))
        set(8, 7, bit(6))
        set(8, 8, bit(7))
        set(7, 8, bit(8))
        for (i in 9..14) set(14 - i, 8, bit(i))
        for (i in 0..7) set(size - 1 - i, 8, bit(i))
        for (i in 8..14) set(8, size - 15 + i, bit(i))
        set(8, size - 8, true)
    }

    private fun place(data: IntArray) {
        var bit = 0
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right = 5
            for (step in 0 until size) for (j in 0..1) {
                val x = right - j
                val y = if ((right + 1) and 2 == 0) size - 1 - step else step
                if (!fixed[y][x] && bit < data.size * 8) {
                    dark[y][x] = data[bit ushr 3] shr (7 - (bit and 7)) and 1 == 1
                    bit++
                }
            }
            right -= 2
        }
    }

    private fun mask(mask: Int) {
        for (y in 0 until size) for (x in 0 until size) {
            val flip = when (mask) {
                0 -> (x + y) % 2
                1 -> y % 2
                2 -> x % 3
                3 -> (x + y) % 3
                4 -> (x / 3 + y / 2) % 2
                5 -> x * y % 2 + x * y % 3
                6 -> (x * y % 2 + x * y % 3) % 2
                else -> ((x + y) % 2 + x * y % 3) % 2
            } == 0
            if (flip && !fixed[y][x]) dark[y][x] = !dark[y][x]
        }
    }

    private fun penalty(): Int {
        var total = 0
        val finder = listOf(true, false, true, true, true, false, true)
        for (line in 0 until size) for (across in listOf(true, false)) {
            fun at(i: Int) = if (i !in 0 until size) false else if (across) dark[line][i] else dark[i][line]
            var run = 1
            for (i in 1..size) {
                if (i < size && at(i) == at(i - 1)) run++ else {
                    if (run >= 5) total += run - 2
                    run = 1
                }
            }
            for (i in 0..size - 7) if (finder.indices.all { at(i + it) == finder[it] }) {
                if ((1..4).all { !at(i - it) }) total += 40
                if ((7..10).all { !at(i + it) }) total += 40
            }
        }
        for (y in 0 until size - 1) for (x in 0 until size - 1) {
            if (dark[y][x] == dark[y][x + 1] && dark[y][x] == dark[y + 1][x] && dark[y][x] == dark[y + 1][x + 1]) total += 3
        }
        val share = dark.sumOf { row -> row.count { it } } * 20 - size * size * 10
        return total + (abs(share) + size * size - 1) / (size * size) * 10 - 10
    }

    companion object {
        private val eccPerBlock = intArrayOf(0, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24, 28, 28, 26, 26, 26)
        private val blocks = intArrayOf(0, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8, 9, 9, 10, 10, 11, 13, 14, 16)

        private fun alignment(version: Int): List<Int> {
            if (version == 1) return emptyList()
            val count = version / 7 + 2
            val step = (version * 8 + count * 3 + 5) / (count * 4 - 4) * 2
            return listOf(6) + List(count - 1) { version * 4 + 10 - it * step }.reversed()
        }

        private fun capacity(version: Int): Int {
            var bits = (16 * version + 128) * version + 64
            if (version >= 2) {
                val count = version / 7 + 2
                bits -= (25 * count - 10) * count - 55
                if (version >= 7) bits -= 36
            }
            return bits / 8
        }

        private fun dataSize(version: Int) = capacity(version) - eccPerBlock[version] * blocks[version]

        /** [mask] is chosen by the rules of the standard unless a test asks for one. */
        fun of(text: String, mask: Int? = null): Qr {
            val bytes = text.toByteArray()
            val version = (1..20).first { dataSize(it) * 8 >= 4 + (if (it < 10) 8 else 16) + bytes.size * 8 }
            val bits = ArrayList<Boolean>()
            fun add(value: Int, length: Int) = (length - 1 downTo 0).forEach { bits += value shr it and 1 == 1 }
            add(4, 4)
            add(bytes.size, if (version < 10) 8 else 16)
            bytes.forEach { add(it.toInt() and 255, 8) }
            val room = dataSize(version) * 8
            add(0, minOf(4, room - bits.size))
            add(0, (8 - bits.size % 8) % 8)
            val data = bits.chunked(8).map { it.fold(0) { value, on -> value * 2 + if (on) 1 else 0 } }.toMutableList()
            var pad = 0xEC
            while (data.size < room / 8) {
                data += pad
                pad = pad xor 0xEC xor 0x11
            }
            val code = Qr(version)
            code.patterns()
            code.place(withEcc(data, version))
            val best = mask ?: (0..7).minBy { option ->
                code.mask(option)
                code.format(option)
                code.penalty().also { code.mask(option) }
            }
            code.mask(best)
            code.format(best)
            return code
        }

        private fun withEcc(data: List<Int>, version: Int): IntArray {
            val count = blocks[version]
            val ecc = eccPerBlock[version]
            val total = capacity(version)
            val short = count - total % count
            val shortData = total / count - ecc
            val divisor = divisor(ecc)
            var at = 0
            val parts = List(count) { index ->
                val size = shortData + if (index < short) 0 else 1
                data.subList(at, at + size).also { at += size }
            }
            val checks = parts.map { remainder(it, divisor) }
            val result = ArrayList<Int>(total)
            for (i in 0..shortData) parts.forEach { part -> part.getOrNull(i)?.let(result::add) }
            for (i in 0 until ecc) checks.forEach { result += it[i] }
            return result.toIntArray()
        }

        private fun multiply(a: Int, b: Int): Int {
            var result = 0
            for (i in 7 downTo 0) {
                result = (result shl 1) xor ((result ushr 7) * 0x11D)
                result = result xor ((b ushr i and 1) * a)
            }
            return result
        }

        private fun divisor(degree: Int): IntArray {
            val result = IntArray(degree).also { it[degree - 1] = 1 }
            var root = 1
            repeat(degree) {
                for (j in result.indices) {
                    result[j] = multiply(result[j], root)
                    if (j + 1 < degree) result[j] = result[j] xor result[j + 1]
                }
                root = multiply(root, 2)
            }
            return result
        }

        private fun remainder(data: List<Int>, divisor: IntArray): IntArray {
            val result = IntArray(divisor.size)
            for (byte in data) {
                val factor = byte xor result[0]
                System.arraycopy(result, 1, result, 0, result.size - 1)
                result[result.size - 1] = 0
                for (i in result.indices) result[i] = result[i] xor multiply(divisor[i], factor)
            }
            return result
        }
    }
}
