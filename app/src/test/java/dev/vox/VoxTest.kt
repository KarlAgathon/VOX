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
    @Test fun spokenCommands() {
        assertEquals(Request("bs","academic","Ovo je test."),request("Bosanski, ispravi akademski. Ovo je test.","bs"))
        assertEquals(Request("bs","grammar","Tekst"),request("Tekst, ispravi gramatiku.","bs"))
        assertEquals(Request("en","short","Hello there."),request("Shorten text, Hello there.","en"))
        assertEquals(Request("de","academic",""),request("Akademisch umformulieren.","de"))
        assertNull(request("Nemoj ispravi akademski pisati u tekstu.","bs"))
        assertNull(request("Fix grammar.","bs"))
    }
    @Test fun corrections() {
        assertEquals("Ja bih volio da mi bismo",proofread("Ja bi volio da mi bi smo","bs"))
        assertEquals("I don't think so!",proofread("i dont think so !","en"))
        assertEquals("Ich hoffe, dass du kommst.",proofread("Ich hoffe das du kommst.","de"))
        assertEquals("teh.io @teh",proofread("teh.io @teh","en"))
    }
    @Test fun validate() {
        val r=Request("bs","academic","Danas je 25.")
        assertNull(validateEdit(r,"Danas je 26."))
        assertNull(validateEdit(r,"<think>Danas je 25."))
        assertEquals("Danas je 25.",validateEdit(r,"Данас је 25."))
    }
    @Test fun selectedDraft() {
        assertEquals("dan",Selection("Dobar dan",9,6).selectedText())
        assertEquals("",Selection("Dobar dan",-1,-1).selectedText())
        assertEquals("",Selection("Dobar dan",0,0).selectedText())
    }
    @Test fun mixedBosnian() {
        val terms=MixedTerms(defaultTerms)
        assertEquals("Koristim editor i scanner, OK, good. Guten Tag!",
            terms.restore("Koristim editor i skener, okej, gud. Guten tak!"))
        assertEquals("skener.ba i skenerima",terms.restore("skener.ba i skenerima"))
        assertTrue(terms.hints.contains("scanner"))
        assertFalse(terms.retained("Otvori editor","Otvori uređivač"))
        assertEquals("Nova riječ",MixedTerms("nova rijec = nova riječ").restore("Nova rijec"))
    }
    @Test fun continuousDraft() {
        val empty=Selection("",0,0)
        val d=Draft(empty)
        d.expect("Prvo.")
        assertTrue(d.accept(empty))
        assertTrue(d.accept(Selection("Prvo.",5,5)))
        assertNull(d.pending)
        d.expect("Drugo.")
        assertEquals("Prvo. Drugo.",d.pending?.text)
        assertTrue(d.accept(Selection("Prvo. Drugo.",12,12)))
        assertTrue(d.accept(empty))
        d.expect("Treće")
        assertTrue(d.accept(Selection("Treće",5,5)))
        assertFalse(d.accept(Selection("Treće!",6,6)))
        assertFalse(d.accept(Selection("Treće",0,0)))
    }
    @Test fun draftRejectsUnrelatedChanges() {
        val d=Draft(Selection("tekst",5,5))
        assertFalse(d.accept(Selection("",0,0)))
        d.expect("test")
        assertFalse(d.accept(Selection("drugi tekst",11,11)))
    }
    @Test fun paragraphsAndLists() {
        assertEquals("Zdravo.\n\nDruga tema.",formatSpeech("Zdravo. Novi pasus. Druga tema.","bs"))
        assertEquals("- hljeb\n- mlijeko\n- jaja",formatSpeech("Prvo hljeb, drugo mlijeko, treće jaja.","bs"))
        assertEquals("Trebam kupiti:\n- hljeb\n- mlijeko\n- jaja",formatSpeech("Trebam kupiti hljeb, mlijeko i jaja.","bs"))
        assertEquals("- bread\n- milk",formatSpeech("1. bread, 2. milk","en"))
        assertEquals("- Brot\n- Milch",formatSpeech("Erstens Brot, zweitens Milch.","de"))
        assertEquals("Jedan dan dva sata",formatSpeech("Jedan dan dva sata","bs"))
        assertEquals("- hljeb\n- jaja",formatSpeech("Nova stavka hljeb nova stavka jaja","bs"))
    }
    @Test fun quotations() {
        assertEquals("Rekao je „Dobar dan“.",formatSpeech("Rekao je citiram Dobar dan kraj citata.","bs"))
        assertEquals("I said “hello”.",formatSpeech("I said open quote hello end quote.","en"))
        assertEquals("„Hallo“",formatSpeech("Ich zitiere Hallo Ende des Zitats","de"))
    }
    @Test fun paragraphAfterPause() {
        val d=Draft(Selection("",0,0))
        assertEquals("Prvi",d.nextPart("Prvi",true))
        d.expect("Prvi")
        assertTrue(d.accept(Selection("Prvi",4,4)))
        assertEquals("\n\nDrugi",d.nextPart("Drugi",true))
        assertEquals("Drugi",d.nextPart("Drugi",false))
        assertTrue(d.accept(Selection("",0,0)))
        assertEquals("Novi",d.nextPart("Novi",true))
    }

    @Test fun spokenLeadIn() {
        for (prefix in listOf("OK, ", "Okej. ", "")) {
            assertEquals(Request("bs","academic","Ja sam dobio pismo."),
                request(prefix+"ispravi akademski, Ja sam dobio pismo.","bs"))
        }
        assertNull(request("OK, sve je u redu.","bs"))
    }
    @Test fun editorWithoutCursor() {
        val d=Draft(Selection("AB",-1,-1))
        d.expect("X")
        assertTrue(d.waiting)
        assertFalse(d.accept(Selection("AXC",-1,-1)))
        assertTrue(d.accept(Selection("AXB",2,2)))
        assertFalse(d.waiting)
        assertTrue(d.accept(Selection("",0,0)))
    }
    @Test fun delayedCursor() {
        val d=Draft(Selection("",0,0))
        d.expect("Zdravo")
        assertTrue(d.accept(Selection("Zdravo",0,0)))
        assertTrue(d.waiting)
        assertTrue(d.accept(Selection("Zdravo",-1,-1)))
        assertTrue(d.accept(Selection("Zdravo",6,6)))
        assertFalse(d.waiting)
        assertFalse(d.accept(Selection("Zdravo",3,3)))
    }

    @Test fun silentTail() {
        val t=Transcript("bs",true)
        val message="""{"text":"Vidimo se.","start":0,"end":1.2}"""
        val ghost="""{"text":"Hvala.","start":2.04,"end":2.08}"""
        val newline="""{"text":"\n","start":2.04,"end":2.04}"""
        val spoken="""{"text":"Hvala!","start":2.04,"end":2.44}"""
        fun event(words:String,type:String="commit")="""[{"type":"$type","words":[$words]}]"""
        t.read(event(message))
        assertEquals("Vidimo se.",t.read(event(ghost),true))
        assertEquals("Vidimo se.",t.read(event("$message,$newline,$ghost","replace"),true))
        assertEquals("Vidimo se. Hvala!",t.read(event("$message,$spoken","replace"),true))
        assertEquals("Hvala.",Transcript("bs",true).read(event(ghost),true))
        assertEquals("Vidimo se. Hvala.",Transcript("de",true).read(event("$message,$ghost"),true))
        assertEquals("Vidimo se. Hvala.",Transcript("bs",true).read(event("$message,"+ghost.replace("2.04","1.24").replace("2.08","1.28")),true))
    }

    @Test fun everydayBosnian() {
        assertEquals("Kaže da je rekao da je lijepo vrijeme.",standardBosnian("Kae da je rek’o da je lipo vrime."))
        assertEquals("Rekao sam da ne znam, razumiješ?",standardBosnian("Reko sam da neznam , razumiš?"))
        assertEquals("Ja bih htio da djeca uvijek imaju mlijeko.",standardBosnian("Ja bi htjeo da deca uvik imaju mleko."))
        assertEquals("Gdje je dijete?",standardBosnian("Gde je dete?"))
        assertEquals("Rješenje je sljedeće.",standardBosnian("Rešenje je sledeće."))
    }
    @Test fun preserveMeaning() {
        val text="Ovi ljudi i oni. Guten Tag! OK, editor, scanner. @reko vreme.ba https://kae.ba REKO Video sam snimio."
        assertEquals(text,standardBosnian(text))
        assertEquals("Hvala, rekao sam.",standardBosnian("Hvala, rek'o sam."))
    }
}
