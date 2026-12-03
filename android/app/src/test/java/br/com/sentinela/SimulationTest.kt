package br.com.sentinela
import org.junit.Assert.*
import org.junit.Test
class SimulationTest {
    @Test fun `interferencia temporaria nao dispara protocolo`() { val trace=Simulation.scenario("Desconexão temporária");assertTrue(trace.contains("estado preservado"));assertFalse(trace.contains("lock")) }
    @Test fun `sem internet mantem plano de sos e fila local`() { val trace=Simulation.scenario("Sem internet");assertTrue(trace.contains("PROTEGIDO → SOS"));assertTrue(trace.contains("mantidos localmente")) }
    @Test fun `furto exige escalada por contagem`() { val trace=Simulation.scenario("Furto");assertTrue(trace.indexOf("CONTAGEM_REGRESSIVA")<trace.indexOf("→ ROUBADO"));assertTrue(trace.contains("Nenhuma ação real executada")) }
    @Test fun `sms falsificado nao tem efeitos`() { assertTrue(Simulation.scenario("SMS inválido").contains("estado preservado")) }
}
