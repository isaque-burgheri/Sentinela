package br.com.sentinela

import android.content.*
import android.provider.Telephony
import org.json.JSONArray

class SmsReceiver: BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if(intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if(messages.isEmpty()) return
        val sender = messages[0].originatingAddress ?: return
        if(messages.any { it.originatingAddress != sender }) return
        val body = messages.joinToString("") { it.messageBody ?: "" }
        if(!body.startsWith("S1|") && SmsSyntax.plain(body)==null) return
        val pending = goAsync()
        Engine.worker.execute { try { process(context,sender,body) } finally { pending.finish() } }
    }
    companion object {
        fun normalize(number: String): String = SmsSyntax.number(number)
        fun process(context: Context, sender: String, body: String): Execution {
            val repo = Repository.get(context)
            try {
                require(body.length <= 220)
                val contacts = JSONArray(repo.vault.config("contacts","[]"))
                val contact = (0 until contacts.length()).map { contacts.getJSONObject(it) }.firstOrNull { normalize(it.getString("number")) == normalize(sender) } ?: return Execution(false,"Não autorizado")
                val minute=System.currentTimeMillis()/60000
                val bucket = "sms.attempt.${normalize(sender)}"
                val rate=org.json.JSONObject(repo.vault.get(bucket,"{}"))
                val attempts=if(rate.optLong("minute")==minute) rate.optInt("attempts") else 0
                require(attempts < 6) { "Limite de tentativas" }
                repo.vault.put(bucket,org.json.JSONObject().put("minute",minute).put("attempts",attempts+1).toString())
                val signed=body.startsWith("S1|")
                val parts=body.split('|')
                val command=if(signed) {require(parts.size==4);Command.valueOf(parts[2])} else SmsSyntax.plain(body) ?: error("Comando inválido")
                require(command in setOf(Command.ROUBADO,Command.SOS,Command.ESCANDALO,Command.LOCALIZAR,Command.BLOQUEAR,Command.STATUS,Command.SILENCIO,Command.PARAR))
                val allowed = contact.getJSONArray("commands"); require((0 until allowed.length()).any { allowed.getString(it)==command.name })
                if(signed) {
                    val counter=parts[1].toLong();require(counter>0)
                    require(WireAuth.verify(WireAuth.hex(contact.getString("key")), "S1|${parts[1]}|${parts[2]}",parts[3])) { "Assinatura inválida" }
                    require(repo.acceptCounter("sms:${normalize(sender)}",counter)) {"Comando repetido"}
                } else repo.log("sms_number_authorized","Comando simples autorizado pelo cadastro; sem autenticação criptográfica")
                val result = Engine.get(context).execute(command, Authority(Origin.SMS,true))
                runCatching { Effects(context).sendSms(sender,"SENTINELA: ${command.name}: ${result.ok}; ${result.detail}. ${Effects(context).statusText()}") }.onFailure { repo.log("sms_reply_failed",it.javaClass.simpleName) }
                return result
            } catch(e: Exception) { repo.log("sms_rejected",e.javaClass.simpleName); return Execution(false,"SMS rejeitado") }
        }
    }
}
class BootReceiver: BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if(intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending=goAsync()
        Engine.worker.execute { try { Repository.get(context).log("boot", "Primeiro desbloqueio concluído; abra o aplicativo para retomar monitoramento"); ProtectionService.notifyResume(context) } finally { pending.finish() } }
    }
}
