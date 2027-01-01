package dev.vox

import android.content.Context
import android.net.Uri
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

data class Model(val name:String,val size:Long,val hash:String,val url:String)
val options = listOf(
    Model("Qwen3 1.7B · 1.83 GB",1834426016L,"061b54daade076b5d3362dac252678d17da8c68f07560be70818cace6590cb1a",
        "https://huggingface.co/Qwen/Qwen3-1.7B-GGUF/resolve/90862c4b9d2787eaed51d12237eafdfe7c5f6077/Qwen3-1.7B-Q8_0.gguf?download=true"),
    Model("Qwen3 4B · 2.50 GB",2497280256L,"7485fe6f11af29433bc51cab58009521f205840f5b4ae3a32fa7f92e8534fdf5",
        "https://huggingface.co/Qwen/Qwen3-4B-GGUF/resolve/bc640142c66e1fdd12af0bd68f40445458f3869b/Qwen3-4B-Q4_K_M.gguf?download=true"),
    Model("Qwen3 0.6B · 397 MB",396705472L,"ac2d97712095a558e31573f62f466a3f9d93990898b0ec79d7c974c1780d524a",
        "https://huggingface.co/unsloth/Qwen3-0.6B-GGUF/resolve/50968a4468ef4233ed78cd7c3de230dd1d61a56b/Qwen3-0.6B-Q4_K_M.gguf?download=true")
)

object OfflineEditor {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    val status = MutableStateFlow("")
    fun file(c:Context) = File(c.noBackupFilesDir,"editor.gguf")
    fun installed(c:Context) = options.firstOrNull { it.size==file(c).length() }?.name
    @Synchronized fun install(c:Context,uri:Uri) {
        if (status.value.startsWith("Importing")) return
        status.value="Importing…"
        scope.launch {
            val tmp=File(c.noBackupFilesDir,"editor.tmp")
            try {
                val digest=MessageDigest.getInstance("SHA-256")
                var count=0L
                checkNotNull(c.contentResolver.openInputStream(uri)).use { input ->
                    tmp.outputStream().use { out ->
                        val buffer=ByteArray(262144)
                        var last=0L
                        while (true) {
                            val n=input.read(buffer)
                            if (n<0) break
                            count+=n
                            check(count<=options.maxOf { it.size })
                            digest.update(buffer,0,n)
                            out.write(buffer,0,n)
                            if (count-last>=10000000) {
                                status.value="Importing · ${count/1000000} MB"
                                last=count
                            }
                        }
                    }
                }
                val hash=digest.digest().joinToString("") { "%02x".format(it) }
                val match=options.single { it.size==count && it.hash==hash }
                check(tmp.renameTo(file(c)))
                status.value="Ready · "+match.name
            } catch (_:Exception) {
                tmp.delete()
                status.value="Import failed. Check free space and select a complete GGUF from the links above."
            }
        }
    }
}
