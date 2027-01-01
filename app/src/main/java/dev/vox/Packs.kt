package dev.vox

import android.content.Context
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

val Context.prefs get() = getSharedPreferences("vox",Context.MODE_PRIVATE)
val Context.home get() = File(filesDir,"models-1")
val packs = mapOf("bs" to "bg-sr-hr-bs-sl-mk.tzf","de" to "fr-de.tzf","en" to "en-ru-uk.tzf")
const val para = "tinypar.tpar"
const val vad = "silero_vad.onnx"
const val lid = "tinylid.bin"

object Packs {
    val progress = MutableStateFlow(0)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    fun ready(c: Context) = File(c.home,"complete").exists() &&
        (packs.values + vad + lid + para).all { File(c.home,it).length() > 0 }

    @Synchronized fun install(c: Context) {
        // Retired editor cache only. Never touch the user's source file in Downloads.
        scope.launch {
            for (name in listOf("editor.gguf","editor.tmp")) File(c.noBackupFilesDir,name).delete()
        }
        if (progress.value in 1..99) return
        if (ready(c)) { progress.value = 100; return }
        progress.value = 1
        scope.launch {
            try {
                c.home.mkdirs()
                File(c.home,"complete").delete()
                val files = c.assets.open("models.lock").bufferedReader().use { it.readLines().drop(1) }
                files.forEachIndexed { i, line ->
                    val (hash,_,name) = line.split(' ')
                    val tmp = File(c.home,"importing")
                    PackImport.extract(c.assets.open("packs/$name.pack"),tmp,hash)
                    check(tmp.renameTo(File(c.home,name.removeSuffix(".gz"))))
                    progress.value = 1 + (i+1)*98/files.size
                }
                File(c.home,"complete").writeText("1")
                progress.value = 100
            } catch (_: Exception) {
                File(c.home,"importing").delete()
                progress.value = -1
            }
        }
    }
}
