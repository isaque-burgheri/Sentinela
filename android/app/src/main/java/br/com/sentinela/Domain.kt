package br.com.sentinela

enum class ProtectionState { DESARMADO, PROTEGIDO, AFASTAMENTO_SUSPEITO, CONTAGEM_REGRESSIVA, ROUBADO, SOS, VINGANCA, RECUPERADO, SIMULACAO }
enum class Command { ARMAR, DESARMAR, AFASTAMENTO, CONFIRMAR_AFASTAMENTO, CANCELAR, ROUBADO, SOS, ESCANDALO, SILENCIO, LOCALIZAR, BLOQUEAR, STATUS, PARAR, VINGANCA, RECUPERAR }
enum class Origin { LOCAL, BLE, SMS, WEB, AUTOMATIC }
data class Authority(val origin: Origin, val authenticated: Boolean, val owner: Boolean = false, val reinforced: Boolean = false)
data class Decision(val state: ProtectionState, val effects: List<String> = emptyList())
object StateMachine {
    fun apply(state: ProtectionState, command: Command, auth: Authority): Decision {
        require(auth.authenticated) { "Autenticação necessária" }
        if (state == ProtectionState.VINGANCA && command in setOf(Command.ROUBADO, Command.SOS, Command.ARMAR, Command.AFASTAMENTO, Command.CONFIRMAR_AFASTAMENTO)) return Decision(state)
        if (state == ProtectionState.VINGANCA && command in setOf(Command.PARAR, Command.CANCELAR, Command.DESARMAR, Command.RECUPERAR)) require(auth.owner && auth.origin == Origin.LOCAL) { "Recuperação mestre exige proprietário local" }
        if (command in setOf(Command.ARMAR, Command.DESARMAR, Command.CANCELAR, Command.RECUPERAR)) require(auth.owner && auth.origin == Origin.LOCAL) { "Operação local do proprietário" }
        return when(command) {
            Command.ARMAR -> { require(state in setOf(ProtectionState.DESARMADO, ProtectionState.RECUPERADO)); Decision(ProtectionState.PROTEGIDO) }
            Command.DESARMAR -> Decision(ProtectionState.DESARMADO, listOf("silence"))
            Command.AFASTAMENTO -> { require(state == ProtectionState.PROTEGIDO && auth.origin == Origin.AUTOMATIC); Decision(ProtectionState.AFASTAMENTO_SUSPEITO, listOf("lock", "locate")) }
            Command.CONFIRMAR_AFASTAMENTO -> { require(state == ProtectionState.AFASTAMENTO_SUSPEITO && auth.origin == Origin.AUTOMATIC); Decision(ProtectionState.CONTAGEM_REGRESSIVA) }
            Command.CANCELAR -> { require(state in setOf(ProtectionState.AFASTAMENTO_SUSPEITO, ProtectionState.CONTAGEM_REGRESSIVA)); Decision(ProtectionState.PROTEGIDO) }
            Command.ROUBADO -> Decision(ProtectionState.ROUBADO, listOf("lock", "locate", "alert"))
            Command.SOS -> Decision(ProtectionState.SOS, listOf("locate", "alert"))
            Command.ESCANDALO -> Decision(state, listOf("alarm"))
            Command.SILENCIO -> Decision(state, listOf("silence"))
            Command.LOCALIZAR -> Decision(state, listOf("locate"))
            Command.BLOQUEAR -> Decision(state, listOf("lock"))
            Command.STATUS -> Decision(state)
            Command.PARAR, Command.RECUPERAR -> { require(state != ProtectionState.DESARMADO); Decision(ProtectionState.RECUPERADO, listOf("silence")) }
            Command.VINGANCA -> { require(auth.owner && auth.reinforced && auth.origin in setOf(Origin.LOCAL, Origin.WEB)); Decision(ProtectionState.VINGANCA, listOf("lock", "locate", "alert")) }
        }
    }
}

object WireAuth {
    fun hmac(key: ByteArray, value: String): String = javax.crypto.Mac.getInstance("HmacSHA256").run {
        init(javax.crypto.spec.SecretKeySpec(key, "HmacSHA256")); doFinal(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
    fun hex(value: String): ByteArray { require(value.matches(Regex("[0-9a-fA-F]{64}"))); return value.chunked(2).map { it.toInt(16).toByte() }.toByteArray() }
    fun verify(key: ByteArray, value: String, tag: String): Boolean = tag.matches(Regex("[0-9a-f]{64}")) && java.security.MessageDigest.isEqual(hmac(key, value).toByteArray(), tag.toByteArray())
    fun randomHex(): String = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
}
