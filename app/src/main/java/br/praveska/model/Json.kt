package br.praveska.model

/**
 * JSON mínimo, puro Kotlin (sem Android), para a serialização versionada do
 * Praveska ser testável na JVM e não depender de biblioteca externa.
 * Valores: null, Boolean, Double, String, List<Any?>, Map<String, Any?>.
 */
object Json {

    fun stringify(value: Any?): String {
        val sb = StringBuilder()
        write(value, sb)
        return sb.toString()
    }

    private fun write(value: Any?, sb: StringBuilder) {
        when (value) {
            null -> sb.append("null")
            is Boolean -> sb.append(value.toString())
            is Number -> {
                val d = value.toDouble()
                if (d == d.toLong().toDouble() && !d.isInfinite()) sb.append(d.toLong().toString())
                else sb.append(d.toString())
            }
            is String -> writeString(value, sb)
            is List<*> -> {
                sb.append('[')
                value.forEachIndexed { i, item ->
                    if (i > 0) sb.append(',')
                    write(item, sb)
                }
                sb.append(']')
            }
            is Map<*, *> -> {
                sb.append('{')
                var first = true
                for ((k, v) in value) {
                    if (!first) sb.append(',')
                    first = false
                    writeString(k.toString(), sb)
                    sb.append(':')
                    write(v, sb)
                }
                sb.append('}')
            }
            else -> throw IllegalArgumentException("Tipo não serializável em JSON: ${value.javaClass}")
        }
    }

    private fun writeString(s: String, sb: StringBuilder) {
        sb.append('"')
        for (c in s) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> if (c < ' ') sb.append("\\u%04x".format(c.code)) else sb.append(c)
            }
        }
        sb.append('"')
    }

    fun parse(text: String): Any? {
        val p = Parser(text)
        p.skipWs()
        val v = p.readValue()
        p.skipWs()
        require(p.atEnd()) { "JSON com conteúdo extra na posição ${p.pos}" }
        return v
    }

    private class Parser(private val s: String) {
        var pos = 0
        fun atEnd() = pos >= s.length
        fun skipWs() { while (pos < s.length && s[pos] in " \t\n\r") pos++ }

        fun readValue(): Any? {
            require(pos < s.length) { "JSON truncado" }
            return when (s[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> { expect("true"); true }
                'f' -> { expect("false"); false }
                'n' -> { expect("null"); null }
                else -> readNumber()
            }
        }

        private fun expect(lit: String) {
            require(s.startsWith(lit, pos)) { "JSON inválido na posição $pos" }
            pos += lit.length
        }

        private fun readObject(): Map<String, Any?> {
            val map = LinkedHashMap<String, Any?>()
            pos++ // {
            skipWs()
            if (pos < s.length && s[pos] == '}') { pos++; return map }
            while (true) {
                skipWs()
                val key = readString()
                skipWs()
                require(pos < s.length && s[pos] == ':') { "Esperado ':' na posição $pos" }
                pos++
                skipWs()
                map[key] = readValue()
                skipWs()
                require(pos < s.length) { "JSON truncado em objeto" }
                when (s[pos]) {
                    ',' -> pos++
                    '}' -> { pos++; return map }
                    else -> throw IllegalArgumentException("Esperado ',' ou '}' na posição $pos")
                }
            }
        }

        private fun readArray(): List<Any?> {
            val list = ArrayList<Any?>()
            pos++ // [
            skipWs()
            if (pos < s.length && s[pos] == ']') { pos++; return list }
            while (true) {
                skipWs()
                list.add(readValue())
                skipWs()
                require(pos < s.length) { "JSON truncado em lista" }
                when (s[pos]) {
                    ',' -> pos++
                    ']' -> { pos++; return list }
                    else -> throw IllegalArgumentException("Esperado ',' ou ']' na posição $pos")
                }
            }
        }

        private fun readString(): String {
            require(pos < s.length && s[pos] == '"') { "Esperada string na posição $pos" }
            pos++
            val sb = StringBuilder()
            while (pos < s.length) {
                val c = s[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        require(pos < s.length) { "Escape truncado" }
                        when (val e = s[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'u' -> {
                                require(pos + 4 <= s.length) { "Escape \\u truncado" }
                                sb.append(s.substring(pos, pos + 4).toInt(16).toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Escape inválido: \\$e")
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw IllegalArgumentException("String JSON não fechada")
        }

        private fun readNumber(): Double {
            val start = pos
            if (pos < s.length && s[pos] == '-') pos++
            while (pos < s.length && s[pos] in "0123456789.eE+-") pos++
            require(pos > start) { "Valor JSON inválido na posição $start" }
            return s.substring(start, pos).toDouble()
        }
    }
}

// Acessores tolerantes para leitura de mapas JSON (campos ausentes = padrão,
// o que permite o formato evoluir sem migração destrutiva).
@Suppress("UNCHECKED_CAST")
fun Any?.asMap(): Map<String, Any?> = (this as? Map<String, Any?>) ?: emptyMap()

@Suppress("UNCHECKED_CAST")
fun Any?.asList(): List<Any?> = (this as? List<Any?>) ?: emptyList()

fun Map<String, Any?>.str(key: String, default: String = ""): String =
    (this[key] as? String) ?: default

fun Map<String, Any?>.strOrNull(key: String): String? = this[key] as? String

fun Map<String, Any?>.num(key: String, default: Double = 0.0): Double =
    (this[key] as? Number)?.toDouble() ?: default

fun Map<String, Any?>.int(key: String, default: Int = 0): Int =
    (this[key] as? Number)?.toInt() ?: default

fun Map<String, Any?>.bool(key: String, default: Boolean = false): Boolean =
    (this[key] as? Boolean) ?: default

fun Map<String, Any?>.long(key: String, default: Long = 0L): Long =
    (this[key] as? Number)?.toLong() ?: default
