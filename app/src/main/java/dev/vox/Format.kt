package dev.vox

private data class Markers(
    val paragraph:String, val bullet:String, val quote:String, val endQuote:String,
    val order:List<String>, val list:String, val conjunction:String
)

private val syntax = mapOf(
    "bs" to Markers("novi pasus|novi odlomak","nova stavka|sljedeća stavka|nova crtica",
        "citiram|otvori navodnike|otvori navodnik","kraj citata|zatvori navodnike|zatvori navodnik",
        listOf("prvo|prva stavka|jedan","drugo|druga stavka|dva","treće|treća stavka|tri",
            "četvrto|četiri","peto|pet","šesto|šest","sedmo|sedam","osmo|osam","deveto|devet","deseto|deset"),
        "lista|spisak|popis|treba kupiti|trebam kupiti|nabrajanje","i"),
    "en" to Markers("new paragraph","new bullet|next item|bullet point","open quote|begin quote",
        "end quote|close quote",listOf("first|one","second|two","third|three","fourth|four",
            "fifth|five","sixth|six","seventh|seven","eighth|eight","ninth|nine","tenth|ten"),
        "list|shopping list|i need to buy","and"),
    "de" to Markers("neuer absatz","neuer stichpunkt|nächster punkt","zitat anfang|ich zitiere|anführungszeichen auf",
        "zitat ende|ende des zitats|anführungszeichen zu",listOf("erstens|eins","zweitens|zwei",
            "drittens|drei","viertens|vier","fünftens|fünf","sechstens|sechs","siebtens|sieben",
            "achtens|acht","neuntens|neun","zehntens|zehn"),"liste|einkaufsliste|ich muss kaufen","und")
)

private fun marker(words:String) = Regex("""(?<![\p{L}\p{N}_])(?:$words)(?![\p{L}\p{N}_])""",RegexOption.IGNORE_CASE)

private fun listLines(line:String, m:Markers):String {
    val hit=Regex("""^((?:${m.list}))\s*[:,.]?\s+(.+)$""", RegexOption.IGNORE_CASE).matchEntire(line)
    val body=hit?.groupValues?.get(2) ?: line
    val tokens=m.order.mapIndexed { i,word -> marker("$word|${i+1}") }
    val sections=mutableListOf<String>()
    var offset=0
    var first=-1
    for (token in tokens) {
        val found=token.find(body,offset) ?: break
        val pos=found.range.first
        if (first<0) {
            if (pos>0 && body.take(pos).trimEnd().lastOrNull() !in listOf(':','.',',',';')) break
            first=pos
        } else {
            val cardinal=found.value.lowercase() in listOf("dva","two","zwei","2")
            if (cardinal && hit==null && body.take(pos).trimEnd().lastOrNull() !in listOf(',', ';', '.')) return line
            val value=body.substring(offset,pos).trim(' ','.',',',':',';','-')
            if (value.isBlank()) break
            sections.add(value)
        }
        offset=found.range.last+1
    }
    if (sections.isNotEmpty()) {
        val last=body.substring(offset).trim(' ','.',',',':',';','-')
        if (last.isNotEmpty()) {
            sections.add(last)
            val title=hit?.groupValues?.get(1) ?: body.take(first).trimEnd(' ','.',',',':',';')
            return (if (title.isBlank()) "" else "$title:\n")+sections.joinToString("\n") { "- $it" }
        }
    }
    if (hit!=null && (',' in body || ';' in body)) {
        val items=body.trimEnd('.').split(Regex("""\s*[,;]\s*|\s+${m.conjunction}\s+""",RegexOption.IGNORE_CASE))
            .map { it.trim() }.filter { it.isNotBlank() }
        if (items.size>=2) return hit.groupValues[1]+":\n"+items.joinToString("\n") { "- $it" }
    }
    return line
}

fun formatSpeech(text:String,language:String):String {
    val m=syntax[language] ?: return text
    val quotes=Regex("""\b(?:${m.quote})\b[\s,:.]+(.+?)[\s,;:]+(?:${m.endQuote})\b""",RegexOption.IGNORE_CASE)
    val quoted=quotes.replace(text) {
        val value=it.groupValues[1].trim()
        if (language=="en") "“$value”" else "„$value“"
    }
    return quoted.replace(marker(m.paragraph),"\n\n")
        .replace(Regex("""\b(?:${m.bullet})\b[\s,:.]*""",RegexOption.IGNORE_CASE),"\n- ")
        .replace(Regex("""[ \t]+\n"""),"\n").replace(Regex("""\n[ \t,.:]+"""),"\n")
        .trim().lineSequence().joinToString("\n") { listLines(it.trim(),m) }
}

private class DigitSequence(cue:String, names:String) {
    val digits=names.split(' ').mapIndexed { i,name -> name to i.toString() }.toMap()
    private val item="""(?:[0-9]+|${digits.keys.joinToString("|")})(?![\p{L}\p{N}_])"""
    val pattern=Regex("""(?<!\S)$cue[:,]?\s+($item(?:,?\s+$item)*)""",RegexOption.IGNORE_CASE)
    val separator=Regex(""",?\s+""")
}
private val sequences=mapOf(
    "bs" to DigitSequence("cifre","nula jedan dva tri četiri pet šest sedam osam devet"),
    "en" to DigitSequence("digits","zero one two three four five six seven eight nine"),
    "de" to DigitSequence("ziffern","null eins zwei drei vier fünf sechs sieben acht neun")
)

fun dictateDigits(text:String,language:String):String {
    val seq=sequences[language] ?: return text
    return seq.pattern.replace(text) { match ->
        val number=match.groupValues[1].split(seq.separator).joinToString("") {
            seq.digits[it.lowercase()] ?: it
        }
        if (number.length>=2) number else match.value
    }
}
