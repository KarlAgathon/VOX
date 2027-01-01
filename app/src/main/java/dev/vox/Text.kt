package dev.vox

import org.json.JSONArray
import java.util.Locale

val languages = linkedMapOf("auto" to "Auto", "bs" to "Bosanski", "en" to "English", "de" to "Deutsch")

private val latin = "абвгдђежзијклљмнњопрстћуфхцчџшѕќѓйыэёюящьъ".toList().zip(
    listOf("a","b","v","g","d","đ","e","ž","z","i","j","k","l","lj","m","n","nj",
        "o","p","r","s","t","ć","u","f","h","c","č","dž","š","dz","ć","đ","j","i","e","jo","ju","ja","št","","")
).toMap()

fun bosnian(text: String) = buildString {
    text.forEachIndexed { i, c ->
        val value = latin[c.lowercaseChar()]
        when {
            value == null -> if (Character.UnicodeScript.of(c.code) != Character.UnicodeScript.CYRILLIC) append(c)
            !c.isUpperCase() -> append(value)
            text.getOrNull(i+1)?.isUpperCase() == true ||
                (text.getOrNull(i-1)?.isUpperCase() == true && text.getOrNull(i+1)?.isLowerCase()!=true) ->
                append(value.uppercase(Locale.ROOT))
            else -> append(value.replaceFirstChar { it.uppercaseChar() })
        }
    }
}

data class Selection(val text: String, val start: Int, val end: Int) {
    fun selectedText():String =
        if (start in 0..text.length && end in 0..text.length) text.substring(minOf(start,end),maxOf(start,end)) else ""

    fun addition(words: String): String? {
        if (start !in 0..text.length || end !in 0..text.length || words.isBlank()) return null
        val left = minOf(start,end)
        val right = maxOf(start,end)
        val prefix = if (text.getOrNull(left-1)?.let { it.isLetterOrDigit() || it in ".,!?;:…" }==true && words.first().isLetterOrDigit()) " " else ""
        val suffix = if (text.getOrNull(right)?.isLetterOrDigit()==true && !words.last().isWhitespace()) " " else ""
        return prefix + words + suffix
    }

    fun insert(words: String): Pair<String,Int>? {
        if (text.isEmpty() && start == -1 && end == -1 && words.isNotBlank()) return words to words.length
        val add = addition(words) ?: return null
        val left = minOf(start,end)
        val right = maxOf(start,end)
        return text.replaceRange(left,right,add) to left + add.length
    }
}

class Transcript(private val lang: String, private val punctuation: Boolean, private val polish: Boolean = false) {
    private val fixed = mutableListOf<String>()
    private var partial = emptyList<String>()
    private var lastEnd = Double.NaN

    // TinyASR sometimes decodes a silent tail as a one-frame Bosnian closing.
    // TinyPar can replay the same tail in a full-session replacement.
    private fun words(a: JSONArray?, commit:Boolean=false):List<String> {
        if (a==null) return emptyList()
        val out=mutableListOf<String>()
        var previous=lastEnd
        var hasWords=fixed.isNotEmpty()
        for (i in 0 until a.length()) {
            val word=a.getJSONObject(i)
            val value=word.getString("text")
            if (value.isBlank()) { out.add(value); continue }
            val start=word.optDouble("start")
            val end=word.optDouble("end")
            if (lang=="bs" && hasWords && start-previous>=0.24 &&
                end-start in 0.039..0.041 &&
                bosnian(value.trim().trimEnd('.',',','!','?','…')).equals("hvala",true)) continue
            previous=end
            hasWords=true
            out.add(value)
        }
        if (commit) lastEnd=previous
        return out
    }

    fun read(json: String, final: Boolean = false): String {
        val events = JSONArray(json)
        for (i in 0 until events.length()) {
            val e = events.getJSONObject(i)
            when(e.getString("type")) {
                "commit", "replace" -> {
                    if (e.getString("type") == "replace") { fixed.clear(); lastEnd=Double.NaN }
                    fixed.addAll(words(e.optJSONArray("words"),true))
                    partial = emptyList()
                }
                "partial" -> partial = words(e.optJSONArray("open")) + words(e.optJSONArray("tail"))
            }
        }
        var result = (if (final) fixed else fixed + partial).joinToString(" ").trim()
        if (lang == "bs") result = bosnian(result)
        if (final && lang == "bs" && polish) result = polishBosnian(result)
        if (!punctuation) result = result.replace(Regex("[.,!?…:;]"), "")
        return result
    }
}

// Restrict replacements to standalone words, leaving links, names and identifiers alone.
private val corrections = mapOf("neznam" to "ne znam", "neznaš" to "ne znaš",
    "neznamo" to "ne znamo", "nemogu" to "ne mogu", "nemože" to "ne može",
    "nemožemo" to "ne možemo", "samnom" to "sa mnom", "ne ću" to "neću",
    "ne ćemo" to "nećemo", "ne ćeš" to "nećeš")
private val spelling = Regex("""(?<!\S)(?:${corrections.keys.joinToString("|")})(?=$|\s|[.,!?:;]+(?:\s|$))""", RegexOption.IGNORE_CASE)

fun polishBosnian(text: String): String {
    val clean = text.replace(Regex(""" +([,!?;:.])(?=\s|$)"""), "$1")
    return spelling.replace(clean) { match ->
        val word = match.value
        val lower = word.lowercase()
        val corrected = corrections[lower] ?: return@replace word
        when (word) {
            lower -> corrected
            lower.replaceFirstChar { it.uppercaseChar() } -> corrected.replaceFirstChar { it.uppercaseChar() }
            else -> word
        }
    }
}
