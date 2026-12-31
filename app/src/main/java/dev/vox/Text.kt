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
    fun insert(words: String): Pair<String,Int>? {
        if (start !in 0..text.length || end !in 0..text.length || words.isBlank()) return null
        val left = minOf(start,end)
        val right = maxOf(start,end)
        val prefix = if (text.getOrNull(left-1)?.isLetterOrDigit()==true && words.first().isLetterOrDigit()) " " else ""
        val suffix = if (text.getOrNull(right)?.isLetterOrDigit()==true && !words.last().isWhitespace()) " " else ""
        val add = prefix + words + suffix
        return text.replaceRange(left,right,add) to left + add.length
    }
}

class Transcript(private val lang: String, private val punctuation: Boolean) {
    private val fixed = mutableListOf<String>()
    private var partial = emptyList<String>()
    private fun words(a: JSONArray?) = List(a?.length() ?: 0) { a!!.getJSONObject(it).getString("text") }

    fun read(json: String, final: Boolean = false): String {
        val events = JSONArray(json)
        for (i in 0 until events.length()) {
            val e = events.getJSONObject(i)
            when(e.getString("type")) {
                "commit", "replace" -> {
                    if (e.getString("type") == "replace") fixed.clear()
                    fixed.addAll(words(e.optJSONArray("words")))
                    partial = emptyList()
                }
                "partial" -> partial = words(e.optJSONArray("open")) + words(e.optJSONArray("tail"))
            }
        }
        var result = (if (final) fixed else fixed + partial).joinToString(" ").trim()
        if (lang == "bs") result = bosnian(result)
        if (!punctuation) result = result.replace(Regex("[.,!?…:;]"), "")
        return result
    }
}
