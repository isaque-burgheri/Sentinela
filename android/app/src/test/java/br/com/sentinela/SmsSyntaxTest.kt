package br.com.sentinela
import org.junit.Test
import org.junit.Assert.*
class SmsSyntaxTest {
    @Test fun simpleEmergencyCommands() {assertEquals(Command.STATUS,SmsSyntax.plain(" status "));assertEquals(Command.ESCANDALO,SmsSyntax.plain("escândalo"));assertEquals(Command.LOCALIZAR,SmsSyntax.plain("LOCALIZAR"))}
    @Test fun rejectDangerousAndEmbeddedText() {for(s in listOf("VINGANCA","PARAR","ARMAR","DESARMAR","oi STATUS","STATUS extra","S1|1|STATUS|bad")) assertNull(SmsSyntax.plain(s))}
    @Test fun exactBrazilianNumberComparison() {assertEquals(SmsSyntax.number("+55 (11) 99999-1234"),SmsSyntax.number("11999991234"));assertEquals(SmsSyntax.number("5511999991234"),SmsSyntax.number("+5511999991234"));assertNotEquals(SmsSyntax.number("+5511999991234"),SmsSyntax.number("+5521999991234"));assertNotEquals(SmsSyntax.number("+5511999991234"),SmsSyntax.number("999991234"))}
}
