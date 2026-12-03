package br.com.sentinela

import android.content.Context
import java.util.concurrent.Executors
import org.json.JSONObject

data class Execution(val ok: Boolean, val detail: String)
class Engine(private val context: Context) {
    private val repo = Repository.get(context)
    private val effects = Effects(context)
    @Synchronized fun execute(command: Command, auth: Authority): Execution = try {
        val previous = repo.dao.state() ?: SavedState(state = ProtectionState.DESARMADO.name)
        val decision = StateMachine.apply(ProtectionState.valueOf(previous.state), command, auth)
        val now = System.currentTimeMillis()
        val deadline = when(decision.state) {
            ProtectionState.AFASTAMENTO_SUSPEITO -> if (previous.state == decision.state.name) previous.deadline else now + repo.vault.config("grace", "12").toLong().coerceIn(5,120)*1000
            ProtectionState.CONTAGEM_REGRESSIVA -> if (previous.state == decision.state.name) previous.deadline else now + repo.vault.config("countdown", "30").toLong().coerceIn(10,300)*1000
            else -> 0
        }
        repo.db.runInTransaction {
            repo.dao.save(SavedState(state = decision.state.name, deadline = deadline, changed = now))
            repo.log("transition", "${previous.state} → ${decision.state}; ${command.name}; ${auth.origin}")
        }
        val results = decision.effects.map { effects.perform(it) }.toMutableList()
        if (command == Command.ROUBADO && repo.vault.config("autoAlarm", "false") == "true") results.add(effects.perform("alarm"))
        if (results.any { !it.ok }) Execution(false, results.joinToString("; ") { it.detail }) else Execution(true, results.joinToString("; ") { it.detail }.ifBlank { decision.state.name })
    } catch (e: Exception) { repo.log("rejected", "${command.name}: ${e.javaClass.simpleName}"); Execution(false, e.message ?: "Falha") }
    @Synchronized fun tick() {
        val saved = repo.dao.state() ?: return
        if (saved.deadline > 0 && System.currentTimeMillis() >= saved.deadline) {
            val command = if (saved.state == ProtectionState.AFASTAMENTO_SUSPEITO.name) Command.CONFIRMAR_AFASTAMENTO else if (saved.state == ProtectionState.CONTAGEM_REGRESSIVA.name) Command.ROUBADO else return
            execute(command, Authority(Origin.AUTOMATIC, true))
        }
    }
    fun simulate(command: Command): String {
        val state = ProtectionState.PROTEGIDO
        val auth = Authority(if (command in setOf(Command.AFASTAMENTO,Command.CONFIRMAR_AFASTAMENTO)) Origin.AUTOMATIC else Origin.LOCAL, true, true, true)
        return try { val start = if(command == Command.CONFIRMAR_AFASTAMENTO) ProtectionState.AFASTAMENTO_SUSPEITO else state; val result = StateMachine.apply(start, command, auth); "SIMULAÇÃO: $start → ${result.state}; ações previstas: ${result.effects.joinToString()}. Nenhuma ação executada." } catch(e: Exception) { "SIMULAÇÃO: ${e.message}" }
    }
    companion object {
        val worker = Executors.newSingleThreadExecutor()
        @Volatile private var instance: Engine? = null
        fun get(context: Context) = instance ?: synchronized(this) { instance ?: Engine(context.applicationContext).also { instance = it } }
    }
}
