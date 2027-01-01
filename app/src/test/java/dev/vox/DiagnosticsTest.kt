package dev.vox

import org.junit.Assert.*
import org.junit.Test

class DiagnosticsTest {
    @Test fun wordErrors() {
        assertNull(compareWords("","tekst"))
        assertNull(compareWords("tekst ".repeat(513),"tekst"))
        assertEquals(Score(0,3),compareWords("Čujem te, prijatelju!","čujem te prijatelju"))
        assertEquals(Score(1,3),compareWords("jedan dva tri","jedan tri"))
        assertEquals(Score(1,2),compareWords("jedan dva","jedan tri"))
        assertEquals(Score(1,2),compareWords("jedan dva","jedan dva hvala"))
        assertEquals(Score(1,1),compareWords("061","61"))
    }
    @Test fun consentAndExport() {
        Diagnostics.clear()
        Diagnostics.begin().complete("bs","ok","privatno","privatno")
        assertNull(Diagnostics.rows.value.first().raw)
        Diagnostics.until.value=Diagnostics.now()+900000
        val trace=Diagnostics.begin()
        trace.audio(FloatArray(1600) { 1f },2)
        trace.complete("bs","ok","privatno","privatno")
        Diagnostics.reference(trace.id,"referenca")
        val rows=Diagnostics.rows.value
        assertEquals(100L,rows.first().audioMs)
        assertEquals(1600L,rows.first().clips)
        val hidden=diagnosticReport(rows,false,"test")
        assertFalse(hidden.contains("privatno"))
        assertFalse(hidden.contains("referenca"))
        assertTrue(hidden.contains("WER 100.0%"))
        assertTrue(diagnosticReport(rows,true,"test").contains("privatno"))
        Diagnostics.clear()
    }
    @Test fun revokeAndClear() {
        Diagnostics.clear()
        Diagnostics.until.value=Diagnostics.now()+900000
        val t=Diagnostics.begin()
        Diagnostics.until.value=0
        t.complete("bs","ok","privatno","privatno")
        assertNull(Diagnostics.rows.value.first().raw)
        val old=Diagnostics.begin()
        Diagnostics.clear()
        old.complete("en","ok","private","private")
        assertTrue(Diagnostics.rows.value.isEmpty())
        repeat(44) { Diagnostics.begin().complete("de","ok") }
        assertEquals(40,Diagnostics.rows.value.size)
        Diagnostics.clear()
    }
}
