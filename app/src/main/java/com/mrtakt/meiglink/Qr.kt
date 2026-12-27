package com.mrtakt.meiglink

import kotlin.math.abs

// Pembuat kode QR (mode byte, koreksi galat M, versi 1-10), tanpa pustaka tambahan

object Qr {
    // per versi: koreksi galat per blok, jumlah blok, jumlah codeword seluruhnya
    private val ECC = intArrayOf(10, 16, 26, 18, 24, 16, 18, 22, 22, 26)
    private val BLOCKS = intArrayOf(1, 1, 1, 2, 2, 4, 4, 4, 5, 5)
    private val TOTAL = intArrayOf(26, 44, 70, 100, 134, 172, 196, 242, 292, 346)

    /** Isi QR untuk menyambung Wi-Fi; dipahami kamera Android dan iPhone. */
    fun wifi(ssid: String, password: String, open: Boolean, hidden: Boolean): String {
        fun safe(value: String) = buildString {
            for (ch in value) {
                if (ch == '\\' || ch == ';' || ch == ',' || ch == ':' || ch == '"') append('\\')
                append(ch)
            }
        }
        val auth = if (open) "T:nopass;S:${safe(ssid)};" else "T:WPA;S:${safe(ssid)};P:${safe(password)};"
        return "WIFI:$auth" + (if (hidden) "H:true;" else "") + ";"
    }

    private fun multiply(a: Int, b: Int): Int {
        var result = 0
        for (i in 7 downTo 0) {
            result = (result shl 1) xor ((result ushr 7) * 0x11D)
            result = result xor (((b ushr i) and 1) * a)
        }
        return result and 0xFF
    }

    private fun errorCodes(data: IntArray, degree: Int): IntArray {
        val divisor = IntArray(degree)
        divisor[degree - 1] = 1
        var root = 1
        for (i in 0 until degree) {
            for (j in 0 until degree) {
                divisor[j] = multiply(divisor[j], root)
                if (j + 1 < degree) divisor[j] = divisor[j] xor divisor[j + 1]
            }
            root = multiply(root, 2)
        }
        val result = IntArray(degree)
        for (value in data) {
            val factor = value xor result[0]
            for (i in 0 until degree - 1) result[i] = result[i + 1]
            result[degree - 1] = 0
            for (i in 0 until degree) result[i] = result[i] xor multiply(divisor[i], factor)
        }
        return result
    }

    /** Matriks [baris][kolom], true = kotak gelap. Null bila teks terlalu panjang. */
    fun encode(text: String): Array<BooleanArray>? {
        val bytes = text.toByteArray(Charsets.UTF_8)
        var version = 0
        var capacity = 0
        for (v in 1..10) {
            capacity = TOTAL[v - 1] - ECC[v - 1] * BLOCKS[v - 1]
            val header = if (v < 10) 12 else 20
            if (header + bytes.size * 8 <= capacity * 8) {
                version = v
                break
            }
        }
        if (version == 0) return null

        // susun bit data
        val bits = StringBuilder()
        fun put(value: Int, length: Int) {
            for (i in length - 1 downTo 0) bits.append((value ushr i) and 1)
        }
        put(4, 4)
        put(bytes.size, if (version < 10) 8 else 16)
        for (b in bytes) put(b.toInt() and 0xFF, 8)
        put(0, minOf(4, capacity * 8 - bits.length))
        while (bits.length % 8 != 0) bits.append('0')
        var pad = 0xEC
        while (bits.length < capacity * 8) {
            put(pad, 8)
            pad = pad xor 0xFD
        }
        val data = IntArray(capacity) { bits.substring(it * 8, it * 8 + 8).toInt(2) }

        // bagi ke blok, hitung koreksi galat, lalu selang-seling
        val blocks = BLOCKS[version - 1]
        val degree = ECC[version - 1]
        val short = capacity / blocks
        val longFrom = blocks - capacity % blocks
        val parts = ArrayList<IntArray>()
        var at = 0
        for (i in 0 until blocks) {
            val length = short + if (i >= longFrom) 1 else 0
            parts.add(data.copyOfRange(at, at + length))
            at += length
        }
        val checks = parts.map { errorCodes(it, degree) }
        val stream = ArrayList<Int>()
        for (i in 0..short) for (part in parts) if (i < part.size) stream.add(part[i])
        for (i in 0 until degree) for (check in checks) stream.add(check[i])

        val size = version * 4 + 17
        val grid = Array(size) { BooleanArray(size) }
        val fixed = Array(size) { BooleanArray(size) }
        fun set(x: Int, y: Int, dark: Boolean) {
            grid[y][x] = dark
            fixed[y][x] = true
        }

        // garis waktu, tiga penanda sudut, dan penanda perataan
        for (i in 0 until size) {
            set(6, i, i % 2 == 0)
            set(i, 6, i % 2 == 0)
        }
        for ((cx, cy) in listOf(3 to 3, size - 4 to 3, 3 to size - 4)) {
            for (dy in -4..4) for (dx in -4..4) {
                val x = cx + dx
                val y = cy + dy
                val ring = maxOf(abs(dx), abs(dy))
                if (x in 0 until size && y in 0 until size) set(x, y, ring != 2 && ring != 4)
            }
        }
        if (version > 1) {
            val last = size - 7
            val places = if (version < 7) listOf(6, last) else listOf(6, (6 + last) / 2, last)
            for (cy in places) for (cx in places) {
                if ((cx == 6 && cy == 6) || (cx == 6 && cy == last) || (cx == last && cy == 6)) continue
                for (dy in -2..2) for (dx in -2..2) set(cx + dx, cy + dy, maxOf(abs(dx), abs(dy)) != 1)
            }
        }
        if (version >= 7) {
            var rest = version
            for (i in 0 until 12) rest = (rest shl 1) xor ((rest ushr 11) * 0x1F25)
            val info = (version shl 12) or rest
            for (i in 0 until 18) {
                val dark = ((info ushr i) and 1) != 0
                set(size - 11 + i % 3, i / 3, dark)
                set(i / 3, size - 11 + i % 3, dark)
            }
        }

        fun format(mask: Int) {
            var rest = mask // bit tingkat M bernilai 00
            for (i in 0 until 10) rest = (rest shl 1) xor ((rest ushr 9) * 0x537)
            val info = ((mask shl 10) or rest) xor 0x5412
            fun bit(i: Int) = ((info ushr i) and 1) != 0
            for (i in 0..5) set(8, i, bit(i))
            set(8, 7, bit(6))
            set(8, 8, bit(7))
            set(7, 8, bit(8))
            for (i in 9..14) set(14 - i, 8, bit(i))
            for (i in 0..7) set(size - 1 - i, 8, bit(i))
            for (i in 8..14) set(8, size - 15 + i, bit(i))
            set(8, size - 8, true)
        }
        format(0) // tandai tempatnya sebelum data ditulis

        var index = 0
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right = 5
            for (step in 0 until size) {
                for (j in 0..1) {
                    val x = right - j
                    val y = if (((right + 1) and 2) == 0) size - 1 - step else step
                    if (!fixed[y][x] && index < stream.size * 8) {
                        grid[y][x] = ((stream[index / 8] ushr (7 - index % 8)) and 1) != 0
                        index++
                    }
                }
            }
            right -= 2
        }

        fun apply(mask: Int) {
            for (y in 0 until size) for (x in 0 until size) {
                if (fixed[y][x]) continue
                val flip = when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> (x / 3 + y / 2) % 2 == 0
                    5 -> x * y % 2 + x * y % 3 == 0
                    6 -> (x * y % 2 + x * y % 3) % 2 == 0
                    else -> ((x + y) % 2 + x * y % 3) % 2 == 0
                }
                if (flip) grid[y][x] = !grid[y][x]
            }
        }

        // pilih pola masker dengan penalti terkecil
        fun penalty(): Int {
            var score = 0
            for (vertical in listOf(false, true)) for (a in 0 until size) {
                var run = 0
                var previous = false
                for (b in 0 until size) {
                    val dark = if (vertical) grid[b][a] else grid[a][b]
                    if (b > 0 && dark == previous) run++ else run = 1
                    if (run == 5) score += 3 else if (run > 5) score++
                    previous = dark
                }
            }
            for (y in 0 until size - 1) for (x in 0 until size - 1) {
                val c = grid[y][x]
                if (c == grid[y][x + 1] && c == grid[y + 1][x] && c == grid[y + 1][x + 1]) score += 3
            }
            var darkCount = 0
            for (row in grid) for (cell in row) if (cell) darkCount++
            return score + abs(darkCount * 100 / (size * size) - 50) / 5 * 10
        }
        var best = 0
        var lowest = Int.MAX_VALUE
        for (mask in 0..7) {
            apply(mask)
            format(mask)
            val score = penalty()
            if (score < lowest) {
                lowest = score
                best = mask
            }
            apply(mask) // kembalikan
        }
        apply(best)
        format(best)
        return grid
    }
}
