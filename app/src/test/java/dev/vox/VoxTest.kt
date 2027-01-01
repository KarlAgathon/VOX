package dev.vox

import org.junit.Assert.*
import org.junit.Test

class VoxTest {
    @Test fun digraphCase() {
        assertEquals("Ljiljan, Džem i Njemačka. LJETO NJEGA DŽEP",bosnian("Љиљан, Џем и Њемачка. ЉЕТО ЊЕГА ЏЕП"))
    }
    @Test fun mixedScript() {
        assertEquals("Čć šđž, Sarajevo! 123",bosnian("Чћ шђж, Sarajevo! 123"))
    }
    @Test fun cursor() {
        assertEquals("one two three" to 8,Selection("one three",4,4).insert("two"))
        assertEquals("A! BC" to 2,Selection("A BC",1,1).insert("!"))
    }
    @Test fun selection() {
        assertEquals("a VOX!" to 5,Selection("a test!",6,2).insert("VOX"))
        assertEquals("Hello" to 5,Selection("",0,0).insert("Hello"))
        assertNull(Selection("text",-1,3).insert("bad"))
        assertNull(Selection("text",0,5).insert("bad"))
        assertNull(Selection("text",0,4).insert(" "))
    }
    @Test fun streaming() {
        val t = Transcript("bs",true)
        assertEquals("Dobar",t.read("""[{"type":"partial","open":[{"text":"Добар"}],"tail":[]}]"""))
        assertEquals("Dobar dan!",t.read("""[{"type":"commit","words":[{"text":"Dobar"}]},{"type":"partial","tail":[{"text":"дан!"}]}]"""))
        assertEquals("Dobar dan.",t.read("""[{"type":"commit","words":[{"text":"дан."}]}]""",true))
    }
    @Test fun punctuation() {
        val t = Transcript("de",false)
        assertEquals("Grüße",t.read("""[{"type":"commit","words":[{"text":"Grüße!"}]}]""",true))
    }
    @Test fun passwords() {
        listOf(0x81,0x91,0xe1,0x12,0x80081).forEach { assertTrue(sensitive(it)) }
        assertFalse(sensitive(1))
        assertFalse(sensitive(2))
    }
    @Test fun directCommit() {
        assertEquals(" dva ",Selection("ab",1,1).addition("dva"))
        assertEquals("Zdravo" to 6,Selection("",-1,-1).insert("Zdravo"))
        assertNull(Selection("tekst",-1,-1).insert("Zdravo"))
    }
    @Test fun spellingRules() {
        assertEquals("Ne znam, ne mogu sa mnom!",polishBosnian("Neznam , nemogu samnom !"))
        assertEquals("NEZNAM neznam.ba @neznam",polishBosnian("NEZNAM neznam.ba @neznam"))
    }
    @Test fun onlyPolishBosnianFinalsWhenEnabled() {
        val json = """[{"type":"commit","words":[{"text":"Незнам."}]}]"""
        val t = Transcript("bs",true,true)
        assertEquals("Neznam.",t.read(json))
        assertEquals("Ne znam.",t.read("[]",true))
        assertEquals("Neznam.",Transcript("bs",true).read(json,true))
        assertEquals("Незнам.",Transcript("de",true,true).read(json,true))
    }
}
