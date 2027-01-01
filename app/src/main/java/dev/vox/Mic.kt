package dev.vox

import android.Manifest.permission.RECORD_AUDIO
import android.annotation.SuppressLint
import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.media.*
import android.os.*
import java.io.File
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

const val blocked = "Microphone unavailable. Check access or use VOX voice input in Settings."
const val failed = "Could not recognize speech. Check models and try again."

class Turn(val update: (String) -> Unit, val done: (String?, String?) -> Unit) {
    @Volatile var stop = false
    @Volatile var cancelled = false
    var segment: ((String)->Unit)? = null
    var selected = ""
    @Volatile var language = ""
    var terms:MixedTerms? = null
    @Volatile var editing: AtomicBoolean? = null
    fun finishNow() { stop = true; editing?.set(true) }
    fun cancel() { cancelled = true; finishNow() }
}

// Do not make the microphone or a new turn wait for an uninterruptible native model load.
private object Rewrite {
    private val worker = ScheduledThreadPoolExecutor(1)
    private val busy = AtomicBoolean()
    private var eviction: Future<*>? = null

    fun run(path:String, prompt:String, skip:AtomicBoolean, seconds:Int):String? {
        if (!busy.compareAndSet(false,true)) return null
        val job = worker.submit(Callable {
            try {
                eviction?.cancel(false)
                val editor = Editor()
                try {
                    editor.generate(path,prompt.encodeToByteArray(),skip)?.decodeToString()
                } finally {
                    eviction = worker.schedule({ editor.release() },60,TimeUnit.SECONDS)
                }
            } finally { busy.set(false) }
        })
        val until = System.nanoTime()+TimeUnit.SECONDS.toNanos(seconds.toLong())
        while (!skip.get() && System.nanoTime()<until) {
            try { return job.get(80,TimeUnit.MILLISECONDS) }
            catch (_:TimeoutException) { /* Check for a tap during prompt evaluation. */ }
            catch (_:ExecutionException) { return null }
        }
        skip.set(true)
        return null
    }
}

// Session ownership and UI callbacks are confined to the main looper.
object Dictation {
    var active: Turn? = null
        private set
    fun start(c: Context, turn: Turn) {
        if (active != null) return turn.done(null,"Still finishing a recording")
        if (!Packs.ready(c)) return turn.done(null,"Open VOX to install the models")
        if (c.checkSelfPermission(RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED) return turn.done(null,"Allow microphone access in VOX")
        active = turn
        try {
            c.startForegroundService(Intent(c,Mic::class.java))
        } catch (_: RuntimeException) {
            finish(turn,null,blocked)
        }
    }
    fun finish(turn: Turn, result: String?, error: String?) {
        if (active !== turn) return
        active = null
        if (!turn.cancelled) turn.done(result,error)
    }
}

class Mic : Service() {
    private val ui = Handler(Looper.getMainLooper())
    private var running: Turn? = null
    override fun onBind(intent: Intent?) = null
    override fun onStartCommand(intent: Intent?, flags: Int, id: Int): Int {
        val turn = Dictation.active
        if (intent?.action == "cancel") {
            turn?.stop = true
            if (turn == null) stopSelf()
            return START_NOT_STICKY
        }
        if (turn == null || turn.cancelled) {
            if (turn != null) Dictation.finish(turn,null,null)
            stopSelf()
            return START_NOT_STICKY
        }
        running = turn
        try {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel("mic","Voice typing",NotificationManager.IMPORTANCE_LOW))
            val stop = PendingIntent.getService(this,0,Intent(this,Mic::class.java).setAction("cancel"),
                PendingIntent.FLAG_IMMUTABLE)
            val note = Notification.Builder(this,"mic").setSmallIcon(R.drawable.vox)
                .setContentTitle("VOX • Dictating").setContentText("Tap to stop")
                .setOngoing(true).setContentIntent(stop).build()
            if (Build.VERSION.SDK_INT < 30) startForeground(1,note)
            else startForeground(1,note,ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            thread(name="VOX recognition") {
                val result = try { recognize(turn) to null }
                    catch (_: SecurityException) { null to blocked }
                    catch (_: Exception) { null to failed }
                    catch (_: LinkageError) { null to "Native library unavailable" }
                ui.post {
                    if (running === turn) {
                        running = null
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        Dictation.finish(turn,result.first,result.second)
                    }
                }
            }
        } catch (_: RuntimeException) {
            running = null
            stopSelf()
            Dictation.finish(turn,null,blocked)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running?.let { it.cancel(); Dictation.finish(it,null,null) }
        running = null
        super.onDestroy()
    }

    private val boundary=FloatArray(0)
    @SuppressLint("MissingPermission")
    private fun capture(turn: Turn, queue: ArrayBlockingQueue<FloatArray>) {
        val rate = 16000
        val mono = AudioFormat.CHANNEL_IN_MONO
        val format = AudioFormat.ENCODING_PCM_FLOAT
        val quick = prefs.getBoolean("quick",false)
        val timeout = if (quick) 0 else prefs.getInt("timeout",0)
        val native = Native()
        val frames = prefs.getInt("pause",22)
        var detector = 0L
        var quiet = 0
        var zeros = 0
        val record = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,rate,mono,format,
            maxOf(64000,AudioRecord.getMinBufferSize(rate,mono,format)))
        try {
            record.startRecording()
            if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) throw SecurityException()
            if (quick) {
                detector = native.detector(File(home,vad).readBytes())
                check(detector != 0L)
            }
            while (!turn.stop) {
                if (locked()) { throw SecurityException() }
                if (checkSelfPermission(RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED || record.activeRecordingConfiguration?.isClientSilenced == true)
                    throw SecurityException()
                val block = FloatArray(if (quick) 512 else 1600)
                val n = record.read(block,0,block.size,AudioRecord.READ_BLOCKING)
                if (n <= 0) throw SecurityException()
                val power = block.sumOf { (it*it).toDouble() } / n
                zeros = if (power == 0.0) zeros+n else 0
                if (zeros >= rate*3 && turn.segment==null) throw SecurityException()
                quiet = if (power < 0.00005) quiet+n else 0
                check(queue.offer(if (n==block.size) block else block.copyOf(n)))
                if (quick && native.pause(detector,block,frames)) {
                    if (turn.segment==null) turn.stop=true
                    else check(queue.offer(boundary))
                }
                if (timeout > 0 && quiet >= rate*timeout) turn.stop = true
            }
        } finally {
            record.release()
            if (detector != 0L) native.freeDetector(detector)
        }
    }

    private fun edit(turn:Turn, raw:String):String {
        if (turn.cancelled || raw.isBlank()) return ""
        val lang=turn.language
        val req=if (prefs.getBoolean("commands",false)) request(raw,lang) else null
        val standard=lang=="bs" && prefs.getBoolean("standardBs",true)
        if (req==null) return when {
            standard -> standardBosnian(raw)
            prefs.getBoolean("polish",false) -> proofread(raw,lang)
            else -> raw
        }
        val r=req.copy(body=req.body.ifBlank { turn.selected })
        fun notice(message:String) = ui.post { if (!turn.cancelled) toast(message) }
        if (r.body.isBlank()) {
            notice("Select text or say the message with the command")
            return ""
        }
        val fallback=if (standard) standardBosnian(r.body) else proofread(r.body,lang)
        if (OfflineEditor.installed(this)==null) {
            notice("Basic corrections only. Import Qwen3 in VOX for AI editing.")
            return if (req.body.isBlank() && req.style!="grammar") "" else fallback
        }
        if (r.body.length>1200 || r.body.contains("<|")) {
            notice("Text too long or unsupported. AI editing skipped.")
            return if (req.body.isBlank()) "" else fallback
        }
        val skip=AtomicBoolean()
        turn.editing=skip
        val result=try {
            if (turn.cancelled) return ""
            ui.post { if (!turn.cancelled && running===turn && turn.editing===skip)
                turn.update("Editing offline • Tap V to skip") }
            Native().trim()
            val seconds=if (prefs.getBoolean("longEdit",false)) 90 else 20
            Rewrite.run(OfflineEditor.file(this).path,prompt(r),skip,seconds)?.let { validateEdit(r,it) }
        } finally { turn.editing=null }
        if (skip.get() || result==null || turn.terms?.retained(r.body,result)==false) {
            notice(if (skip.get()) "AI edit skipped. Check the original text." else "AI edit unavailable. Check the original text.")
            return if (req.body.isBlank()) "" else fallback
        }
        val revised=if (standard) standardBosnian(result) else result
        return turn.terms?.restore(revised) ?: revised
    }

    private fun recognize(turn: Turn): String {
        val queue = ArrayBlockingQueue<FloatArray>(if (turn.segment!=null) 3750 else if (prefs.getBoolean("quick",false)) 625 else 200)
        val end = FloatArray(0)
        var failure: Exception? = null
        val native = Native()
        val refine = prefs.getBoolean("refine",true)
        val punctuation = prefs.getBoolean("punct",true)
        val format = prefs.getBoolean("format",true)
        val configured = prefs.getString("lang","auto")!!
        var language = configured
        val vadFile = File(home,vad)
        var stream = 0L
        var text: Transcript? = null
        val reader = thread(name="VOX microphone") {
            try { capture(turn,queue) }
            catch (e: Exception) { failure = e }
            finally {
                if (!queue.offer(end)) {
                    failure = IllegalStateException()
                    queue.clear()
                    queue.offer(end)
                }
            }
        }
        try {
            val prefix = FloatArray(if (language=="auto") 16000*12 else 0)
            var count = 0
            var next = 48000
            while (!turn.cancelled) {
                val block = queue.take()
                if (turn.cancelled) return ""
                if (block === end) failure?.let { throw it }
                val finish=block===end || block===boundary
                if (finish && stream==0L && count==0) {
                    if (block===end) return ""
                    continue
                }
                var samples = block
                var n = block.size
                if (language == "auto") {
                    block.copyInto(prefix,count)
                    count += n
                    if (count < next && !finish) continue
                    if (count == 0) return ""
                    language = checkNotNull(native.detect(File(home,lid).readBytes(),vadFile.readBytes(),prefix,count))
                    if (language.isEmpty()) {
                        if (block === end) return ""
                        if (finish || count >= prefix.size-1600) {
                            if (turn.segment==null) return ""
                            count=0
                            next=48000
                            language=configured
                    turn.language=""
                            continue
                        }
                        language = "auto"
                        next = minOf(count+32000,prefix.size-1600)
                        continue
                    }
                    samples = prefix
                    n = count
                }
                if (stream == 0L) {
                    stream = native.open(File(home,packs.getValue(language)).path,vadFile.path,language,refine,if (format) File(home,para).path else null)
                    if (language=="bs" && prefs.getBoolean("mixed",true)) {
                        val terms=MixedTerms(prefs.getString("terms",defaultTerms) ?: defaultTerms)
                        turn.terms=terms
                        if (terms.hints.isNotBlank()) native.hint(stream,terms.hints)
                    }
                    turn.language = language
                    text = Transcript(language,punctuation)
                }
                if (n > 0) {
                    val events = native.feed(stream,samples,n).decodeToString()
                    if (events != "[]") {
                        val preview = text!!.read(events)
                        ui.post { if (!turn.cancelled && running === turn) turn.update(preview) }
                    }
                }
                if (finish) {
                    val final=text!!.read(native.feed(stream,null,0).decodeToString(),true)
                    native.close(stream)
                    stream=0L
                    val edited=edit(turn,turn.terms?.restore(final) ?: final)
                    val result=if (format) formatSpeech(edited,language) else edited
                    if (block===end) return result
                    turn.terms=null
                    turn.selected=""
                    language=configured
                    turn.language=""
                    count=0
                    next=48000
                    text=null
                    ui.post {
                        if (!turn.cancelled && running===turn) {
                            if (result.isNotBlank()) turn.segment?.invoke(result)
                            if (!turn.cancelled) turn.update("")
                        }
                    }
                }
            }
            return ""
        } finally {
            turn.stop = true
            reader.join()
            if (stream != 0L) native.close(stream)
        }
    }
}
