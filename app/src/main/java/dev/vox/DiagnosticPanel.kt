package dev.vox

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*

@Composable
fun DiagnosticPanel() {
    val context=LocalContext.current
    val rows by Diagnostics.rows.collectAsState()
    val until by Diagnostics.until.collectAsState()
    val scope=rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var selected by remember { mutableLongStateOf(-1L) }
    var include by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<String?>(null) }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val content=pending
        pending=null
        if (uri!=null && content!=null) scope.launch {
            val ok=withContext(Dispatchers.IO) {
                try {
                    checkNotNull(context.contentResolver.openOutputStream(uri,"wt")).bufferedWriter(Charsets.UTF_8).use { it.write(content) }
                    true
                } catch (_:Exception) { false }
            }
            context.toast(if(ok) "TXT sačuvan" else "Izvoz nije uspio")
        } else if (uri!=null) context.toast("Ponovi izvoz")
    }
    LaunchedEffect(until) {
        if (until>0) {
            delay((until-Diagnostics.now()).coerceAtLeast(0))
            if (Diagnostics.until.value==until) Diagnostics.until.value=0
        }
    }
    OutlinedButton(onClick={open=!open},modifier=Modifier.fillMaxWidth()) {
        Text(if(open) "Zatvori dijagnostiku" else "Dijagnostika · TXT (${rows.size})")
    }
    if (!open) return
    Text("Zadnjih 40 segmenata u memoriji. Bez zvuka i sadržaja chata. Nakon gašenja procesa podaci nestaju.")
    Text("Za mjerenje tačnosti uključi test prije diktiranja. Tokom testa svi diktati do 4000 znakova ostaju u memoriji do brisanja ili gašenja procesa. Izbjegavaj privatne podatke.")
    val active=until>Diagnostics.now()
    Button(onClick={
        Diagnostics.until.value=if(active) 0 else Diagnostics.now()+900000L
        if (!active) selected=-1
    }) { Text(if(active) "Zaustavi bilježenje teksta" else "Bilježi tekst 15 minuta") }
    if (rows.isEmpty()) { Text("Pokreni diktiranje pa se vrati ovdje."); return }
    val pos=rows.indexOfFirst { it.id==selected }.coerceAtLeast(0)
    val row=rows[pos]
    Row {
        TextButton(enabled=pos<rows.lastIndex,onClick={selected=rows[pos+1].id}) { Text("Stariji") }
        TextButton(enabled=pos>0,onClick={selected=rows[pos-1].id}) { Text("Noviji") }
    }
    Text("#${row.id} · ${row.language} · ${row.status}")
    Text("Zvuk ${row.audioMs} ms · Obrada ${row.decodeMs} ms · Nakon kraja ${if(row.afterStopMs<0) "–" else row.afterStopMs.toString()+" ms"}")
    if (row.output!=null) {
        Text("Prepoznato → ${row.raw}")
        Text("Za unos → ${row.output}")
        key(row.id) {
            OutlinedTextField(value=row.reference,onValueChange={
                selected=row.id
                Diagnostics.reference(row.id,it)
            },label={ Text("Tačan tekst za poređenje") },modifier=Modifier.fillMaxWidth(),maxLines=5)
        }
        Text(compareWords(row.reference,row.output)?.toString() ?: "Tačnost nije mjerena. Unesi do 512 riječi. Interpunkcija se ne ocjenjuje.")
    }
    if (rows.any { it.raw!=null }) {
        Row {
            Checkbox(checked=include,onCheckedChange={include=it})
            Text("Uključi sve testne tekstove i reference u TXT. Pregledaj prije dijeljenja.")
        }
    }
    Button(onClick={
        pending=diagnosticReport(rows,include,"${Build.MANUFACTURER} ${Build.MODEL} · Android API ${Build.VERSION.SDK_INT}")
        picker.launch("VOX-${System.currentTimeMillis()}.txt")
        include=false
    },modifier=Modifier.fillMaxWidth()) { Text("Izvezi TXT") }
    TextButton(onClick={ Diagnostics.clear(); include=false; pending=null }) { Text("Obriši dijagnostiku") }
}
