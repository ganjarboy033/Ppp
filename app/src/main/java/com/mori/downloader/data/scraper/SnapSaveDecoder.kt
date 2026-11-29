package com.mori.downloader.data.scraper

object SnapSaveDecoder {
    private const val ALPHABET = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ+/"

    private fun decodeBase(d: String, e: Int, f: Int): Int {
        val g = ALPHABET.take(e)
        val h = ALPHABET.take(f)
        var j = 0L
        val reversed = d.reversed()
        for (c in reversed.indices) {
            val ch = reversed[c]
            val idx = g.indexOf(ch)
            if (idx != -1) {
                var pow = 1L
                repeat(c) { pow *= e }
                j += idx * pow
            }
        }
        var k = ""
        var num = j
        while (num > 0) {
            k = h[(num % f).toInt()] + k
            num /= f
        }
        return k.toIntOrNull() ?: 0
    }

    fun decodeSnapApp(args: List<String>): String {
        if (args.size < 6) return ""
        val h = args[0]
        val n = args[2]
        val t = args[3].toIntOrNull() ?: return ""
        val e = args[4].toIntOrNull() ?: return ""
        val sb = StringBuilder()
        var i = 0
        val delimiter = n.getOrNull(e) ?: return ""
        while (i < h.length) {
            val s = StringBuilder()
            while (i < h.length && h[i] != delimiter) {
                s.append(h[i])
                i++
            }
            var str = s.toString()
            for (j in n.indices) {
                str = str.replace(n[j].toString(), j.toString())
            }
            val code = decodeBase(str, e, 10) - t
            if (code in 0..0x10FFFF) {
                sb.append(code.toChar())
            }
            i++
        }
        return runCatching {
            java.net.URLDecoder.decode(sb.toString(), "UTF-8")
        }.getOrDefault(sb.toString())
    }

    fun getEncodedSnapApp(rawJs: String): List<String> {
        val marker = "}("
        val idx = rawJs.indexOf(marker)
        if (idx < 0) return emptyList()
        val after = rawJs.substring(idx + 2)
        val endIdx = after.indexOf("))")
        val inside = if (endIdx >= 0) after.substring(0, endIdx) else after.substringBeforeLast(")")
        val split = inside.split(",").map { part ->
            part.trim().removeSurrounding("\"").removeSurrounding("'")
        }
        if (split.size >= 6) return split.take(6)

        // Fallback regex extraction for quotes
        val quoted = Regex("""["']([^"']*)["']|(\d+)""").findAll(inside).map {
            it.groupValues[1].ifEmpty { it.groupValues[2] }
        }.toList()
        return if (quoted.size >= 6) quoted.take(6) else emptyList()
    }

    fun decodeObfuscatedHtml(rawJsOrHtml: String): String {
        if (rawJsOrHtml.contains("eval(function(h,u,n,t,e,r)")) {
            val args = getEncodedSnapApp(rawJsOrHtml)
            if (args.size == 6) {
                val decoded = decodeSnapApp(args)
                val htmlMatch = Regex("""innerHTML\s*=\s*["']([\s\S]*?)["'];""").find(decoded)
                val inner = htmlMatch?.groupValues?.getOrNull(1) ?: decoded
                return inner
                    .replace("\\\"", "\"")
                    .replace("\\'", "'")
                    .replace("\\/", "/")
                    .replace("\\n", "\n")
                    .replace("\\t", "\t")
            }
        }
        return rawJsOrHtml
            .replace("\\\"", "\"")
            .replace("\\/", "/")
    }
}
