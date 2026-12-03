package br.com.sentinela

/** Isolated dry-run: no Android dependency, repository, SMS, BLE, or effect executor. */
object Simulation {
    fun scenario(name: String): String {
        var state=ProtectionState.PROTEGIDO
        val trace=mutableListOf("SIMULAÇÃO ISOLADA — estado inicial: $state")
        fun apply(c: Command,auth: Authority=Authority(Origin.LOCAL,true,true,true)) {
            val d=StateMachine.apply(state,c,auth)
            trace.add("$state → ${d.state}: $c; ações previstas ${d.effects.ifEmpty { listOf("nenhuma") }}")
            state=d.state
        }
        val automatic=Authority(Origin.AUTOMATIC,true)
        when(name) {
            "BLE perdido","Furto" -> {apply(Command.AFASTAMENTO,automatic);trace.add("Tolerância ultrapassada; contagem de 30s simulada");apply(Command.CONFIRMAR_AFASTAMENTO,automatic);apply(Command.ROUBADO,automatic)}
            "Desconexão temporária" -> trace.add("Heartbeat restaurado antes do timeout: estado preservado, nenhuma ação.")
            "Sem internet" -> {apply(Command.SOS);trace.add("Sincronização indisponível: eventos mantidos localmente; SMS exige SIM, cobertura e permissões.")}
            "Bateria baixa" -> trace.add("Bateria baixa é aviso de diagnóstico, sem transição que afirme furto. Lanterna limitada, localização sujeita ao sistema.")
            "SMS inválido" -> {
                val valid=WireAuth.verify(ByteArray(32),"S1|1|ROUBADO","0".repeat(64))
                check(!valid);trace.add("HMAC inválido rejeitado; estado preservado, nenhuma resposta sensível.")
            }
            "SOS" -> apply(Command.SOS)
            "VINGANCA" -> apply(Command.VINGANCA)
            else -> error("Cenário desconhecido")
        }
        return trace.joinToString("\n")+"\nNenhuma ação real executada."
    }
}
