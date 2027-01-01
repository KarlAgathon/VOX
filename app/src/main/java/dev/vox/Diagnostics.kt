package dev.vox

import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

private val token=Regex("""[\p{L}\p{M}\p{N}]+""")
private fun tokens(s:String)=token.findAll(s.lowercase()).map { it.value }.toList()
fun percent(value:Double)=String.format(Locale.ROOT,"%.1f%%",value*100)

data class Score(val errors:Int,val words:Int) {
    val rate get()=errors.toDouble()/words
    override fun toString()="Tačnost ${percent((1-rate).coerceAtLeast(0.0))} · WER ${percent(rate)} · $errors grešaka / $words riječi"
}

// Levenshtein word errors, ignoring case and punctuation. Bound work for long drafts.
fun compareWords(reference:String,actual:String):Score? {
    val ref=tokens(reference)
    val got=tokens(actual)
    if (ref.isEmpty() || ref.size>512 || got.size>512) return null
    val costs=IntArray(got.size+1) { it }
    for ((i,word) in ref.withIndex()) {
        var diagonal=costs[0]
        costs[0]=i+1
        for (j in got.indices) {
            val old=costs[j+1]
            costs[j+1]=if (word==got[j]) diagonal else 1+minOf(old,diagonal,costs[j])
            diagonal=old
        }
    }
    return Score(costs.last(),ref.size)
}

data class Sample(
    val id:Long, val started:Long, val settings:String, val language:String,
    val audioMs:Long, val firstMs:Long, val decodeMs:Long, val finalMs:Long,
    val afterStopMs:Long, val totalMs:Long, val peak:Int, val clips:Long, val backlog:Int,
    val count:Int, val changed:Boolean, val status:String,
    val raw:String?=null, val output:String?=null, val reference:String="",val deliveryMs:Long=-1
) {
    fun report(include:Boolean)=buildString {
        appendLine("#$id · $language · $status")
        appendLine(settings)
        appendLine("ms · zvuk=$audioMs prvi_prikaz_modela=$firstMs obrada=$decodeMs završni_prolaz=$finalMs nakon_kraja=$afterStopMs ukupno=$totalMs od_rezultata_do_statusa=$deliveryMs")
        appendLine("Vrh=$peak% uzorci_≥99%=$clips red_blokova=$backlog riječi=$count izmijenjeno=$changed")
        if (raw!=null && output!=null) {
            appendLine("Prepoznavanje · ${compareWords(reference,raw) ?: "nije mjereno"}")
            appendLine("Nakon ispravki · ${compareWords(reference,output) ?: "nije mjereno"}")
            if (include) {
                appendLine("Prepoznato → $raw")
                appendLine("Za unos → $output")
                appendLine("Referenca → $reference")
            }
        } else appendLine("Tačnost nije mjerena")
    }
}

object Diagnostics {
    val rows=MutableStateFlow<List<Sample>>(emptyList())
    val until=MutableStateFlow(0L)
    private val ids=AtomicLong()
    private val epoch=AtomicLong()
    fun now()=System.nanoTime()/1000000
    fun begin()=Trace(ids.incrementAndGet(),epoch.get(),now(),until.value)
    fun clear() { epoch.incrementAndGet(); until.value=0; rows.value=emptyList() }
    fun status(id:Long,value:String) {
        rows.update { all -> all.map { if(it.id==id) it.copy(status=value,deliveryMs=(now()-it.started-it.totalMs).coerceAtLeast(0)) else it } }
    }
    fun reference(id:Long,value:String) {
        rows.update { all -> all.map { if(it.id==id) it.copy(reference=value.take(4000)) else it } }
    }

    class Trace(val id:Long,private val generation:Long,val start:Long,private val consent:Long) {
        var settings=""
        var samples=0L
        var clips=0L
        var peak=0f
        var backlog=0
        var processing=0L
        var first=-1L
        var finish=0L
        var endpoint=0L
        fun audio(data:FloatArray,queued:Int) {
            samples+=data.size
            backlog=maxOf(backlog,queued)
            for (v in data) {
                val a=kotlin.math.abs(v)
                peak=maxOf(peak,a)
                if (a>=0.99f) clips++
            }
        }
        fun complete(language:String,status:String,raw:String="",result:String="") {
            val t=now()
            val keep=consent!=0L && consent>t && consent==until.value && raw.isNotBlank() && raw.length<=4000 && result.length<=4000
            val row=Sample(id,start,settings,language,samples/16,first,processing,
                if(finish>0) t-finish else -1,if(endpoint>0) t-endpoint else -1,t-start,
                (peak*100).toInt(),clips,backlog,tokens(result).size,raw!=result,status,
                raw.takeIf { keep },result.takeIf { keep })
            rows.update { if(epoch.get()!=generation || it.any { r->r.id==id }) it else (listOf(row)+it).take(40) }
        }
    }
}

fun diagnosticReport(rows:List<Sample>,include:Boolean,device:String)=buildString {
    appendLine("VOX 0.1.5 · $device · TinyASR INT4 · Silero · TinyLID · 16 kHz mono")
    appendLine("Broj segmenata ${rows.size} · tekst ${if(include) "uključen" else "izostavljen"}")
    appendLine("Vrijeme do rezultata uključuje govor i pauzu. Obrada se preklapa sa snimanjem. -1 = nema mjerenja.")
    appendLine("WER broji zamjene, umetanja i izostavljanja prema ručnoj referenci. Tačnost = max(0, 1 − WER). Bez interpunkcije i razlike velikih i malih slova. Najviše 512 riječi.")
    for ((lang,group) in rows.groupBy { it.language }) {
        val scores=group.mapNotNull { r->r.output?.let { compareWords(r.reference,it) } }
        val times=group.map { it.afterStopMs }.filter { it>=0 }.sorted()
        appendLine("$lang · ${group.size} segmenata · medijan nakon kraja (ms) ${if(times.isEmpty()) "-" else (times[(times.size-1)/2]+times[times.size/2])/2}")
        if (scores.isNotEmpty()) appendLine("Ocijenjeno ${scores.size} · ${Score(scores.sumOf { it.errors },scores.sumOf { it.words })}")
    }
    for (row in rows) appendLine(row.report(include))
}
