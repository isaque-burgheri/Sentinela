package br.com.sentinela

object SmsSyntax {
    fun plain(body: String): Command? {
        val text=java.text.Normalizer.normalize(body.trim(),java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"),"").uppercase(java.util.Locale.ROOT)
        return runCatching {Command.valueOf(text)}.getOrNull()?.takeIf {it in setOf(Command.STATUS,Command.LOCALIZAR,Command.BLOQUEAR,Command.ESCANDALO,Command.SILENCIO,Command.ROUBADO,Command.SOS)}
    }
    fun number(value: String): String {
        val n=value.replace(Regex("[\\s()\\-]"),"")
        return when {
            n.matches(Regex("[0-9]{10,11}")) -> "+55$n"
            n.matches(Regex("55[0-9]{10,11}")) -> "+$n"
            n.matches(Regex("\\+[1-9][0-9]{7,14}")) -> n
            else -> "invalid:$n"
        }
    }
}
