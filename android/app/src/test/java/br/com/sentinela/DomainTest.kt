package br.com.sentinela

import org.junit.Assert.*
import org.junit.Test

class DomainTest {
    private val local=Authority(Origin.LOCAL,true,true)
    private val auto=Authority(Origin.AUTOMATIC,true)
    private val sms=Authority(Origin.SMS,true)
    private fun denied(block: ()->Unit) { try { block();fail("Deveria rejeitar") } catch(_: IllegalArgumentException) { } }
    @Test fun `afastamento tem tolerancia e contagem antes de furto`() {
        var s=StateMachine.apply(ProtectionState.DESARMADO,Command.ARMAR,local).state
        s=StateMachine.apply(s,Command.AFASTAMENTO,auto).state;assertEquals(ProtectionState.AFASTAMENTO_SUSPEITO,s)
        s=StateMachine.apply(s,Command.CONFIRMAR_AFASTAMENTO,auto).state;assertEquals(ProtectionState.CONTAGEM_REGRESSIVA,s)
        assertEquals(ProtectionState.ROUBADO,StateMachine.apply(s,Command.ROUBADO,auto).state)
    }
    @Test fun `cancelamento autenticado preserva protecao`() { assertEquals(ProtectionState.PROTEGIDO,StateMachine.apply(ProtectionState.CONTAGEM_REGRESSIVA,Command.CANCELAR,local).state) }
    @Test fun `sms nao cancela contagem`() { denied {StateMachine.apply(ProtectionState.CONTAGEM_REGRESSIVA,Command.CANCELAR,sms)} }
    @Test fun `desarmado nao detecta afastamento`() { denied {StateMachine.apply(ProtectionState.DESARMADO,Command.AFASTAMENTO,auto)} }
    @Test fun `local nao injeta evento automatico`() {denied {StateMachine.apply(ProtectionState.PROTEGIDO,Command.AFASTAMENTO,local)} }
    @Test fun `comando sem autenticacao rejeitado`() {denied {StateMachine.apply(ProtectionState.PROTEGIDO,Command.ROUBADO,Authority(Origin.SMS,false))} }
    @Test fun `sos nao inicia alarme automaticamente`() {val d=StateMachine.apply(ProtectionState.PROTEGIDO,Command.SOS,sms);assertEquals(ProtectionState.SOS,d.state);assertFalse(d.effects.contains("alarm")) }
    @Test fun `furto silencioso por padrao`() {assertFalse(StateMachine.apply(ProtectionState.PROTEGIDO,Command.ROUBADO,sms).effects.contains("alarm")) }
    @Test fun `silencio mantem modo roubado`() {assertEquals(ProtectionState.ROUBADO,StateMachine.apply(ProtectionState.ROUBADO,Command.SILENCIO,sms).state) }
    @Test fun `mestre exige reforco`() {denied {StateMachine.apply(ProtectionState.ROUBADO,Command.VINGANCA,local)} }
    @Test fun `mestre nunca automatico ou ble ou sms`() {for(origin in listOf(Origin.BLE,Origin.SMS,Origin.AUTOMATIC)) denied {StateMachine.apply(ProtectionState.ROUBADO,Command.VINGANCA,Authority(origin,true,true,true))} }
    @Test fun `mestre exige proprietario`() {denied {StateMachine.apply(ProtectionState.ROUBADO,Command.VINGANCA,Authority(Origin.WEB,true,false,true))} }
    @Test fun `mestre local confirmado permitido`() {assertEquals(ProtectionState.VINGANCA,StateMachine.apply(ProtectionState.ROUBADO,Command.VINGANCA,local.copy(reinforced=true)).state) }
    @Test fun `sms nao recupera mestre`() {denied {StateMachine.apply(ProtectionState.VINGANCA,Command.PARAR,sms)} }
    @Test fun `comandos simultaneos subsequentes nao removem mestre`() {for(c in listOf(Command.ROUBADO,Command.SOS)) assertEquals(ProtectionState.VINGANCA,StateMachine.apply(ProtectionState.VINGANCA,c,sms).state) }
    @Test fun `recuperacao mestre exige local`() {assertEquals(ProtectionState.RECUPERADO,StateMachine.apply(ProtectionState.VINGANCA,Command.RECUPERAR,local).state) }
    @Test fun `hmac interopera vetor firmware hello`() {
        val key=WireAuth.hex("000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f")
        assertEquals("a3b45534d3a718fa909c79751899903504166250f95ee3f7e4ed8ed1cdfadc3f",WireAuth.hmac(key,"HELLO|00112233445566778899aabbccddeeff"))
    }
    @Test fun `hmac rejeita falsificacao e troca de comando`() {
        val key=ByteArray(32) {it.toByte()};val body="S1|1|BLOQUEAR";val tag=WireAuth.hmac(key,body)
        assertTrue(WireAuth.verify(key,body,tag));assertFalse(WireAuth.verify(key,"S1|1|PARAR",tag));assertFalse(WireAuth.verify(ByteArray(32),body,tag));assertFalse(WireAuth.verify(key,body,"garbage"))
    }
    @Test fun `chave valida tamanho estrito`() {denied { WireAuth.hex("1234") };assertEquals(32,WireAuth.hex("ab".repeat(32)).size) }
}
