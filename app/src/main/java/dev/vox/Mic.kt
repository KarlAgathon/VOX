package dev.vox

import android.Manifest.permission.RECORD_AUDIO
import android.annotation.SuppressLint
import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.media.*
import android.os.*
import java.io.File
import java.util.concurrent.ArrayBlockingQueue
import kotlin.concurrent.thread

const val blocked = "Microphone unavailable. Check access or use VOX voice input in Settings."
const val failed = "Could not recognize speech. Check models and try again."

class Turn(val update: (String) -> Unit, val done: (String?, String?) -> Unit) {
    @Volatile var stop = false
    @Volatile var cancelled = false
    fun cancel() { cancelled = true; stop = true }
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

    @SuppressLint("MissingPermission")
    private fun capture(turn: Turn, queue: ArrayBlockingQueue<FloatArray>) {
        val rate = 16000
        val mono = AudioFormat.CHANNEL_IN_MONO
        val format = AudioFormat.ENCODING_PCM_FLOAT
        val quick = prefs.getBoolean("quick",false)
        val timeout = if (quick) 0 else prefs.getInt("timeout",0)
        val native = Native()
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
                if (zeros >= rate*3) throw SecurityException()
                quiet = if (power < 0.00005) quiet+n else 0
                check(queue.offer(if (n==block.size) block else block.copyOf(n)))
                if (quick && native.pause(detector,block)) turn.stop = true
                if (timeout > 0 && quiet >= rate*timeout) turn.stop = true
            }
        } finally {
            record.release()
            if (detector != 0L) native.freeDetector(detector)
        }
    }

    private fun recognize(turn: Turn): String {
        val queue = ArrayBlockingQueue<FloatArray>(if (prefs.getBoolean("quick",false)) 625 else 200)
        val end = FloatArray(0)
        var failure: Exception? = null
        val native = Native()
        val refine = prefs.getBoolean("refine",true)
        val punctuation = prefs.getBoolean("punct",true)
        var language = prefs.getString("lang","auto")!!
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
            val prefix = FloatArray(16000*12)
            var count = 0
            var next = 48000
            while (!turn.cancelled) {
                val block = queue.take()
                if (turn.cancelled) return ""
                if (block === end) failure?.let { throw it }
                var samples = block
                var n = block.size
                if (language == "auto") {
                    block.copyInto(prefix,count)
                    count += n
                    if (count < next && block !== end) continue
                    if (count == 0) return ""
                    language = checkNotNull(native.detect(File(home,lid).readBytes(),vadFile.readBytes(),prefix,count))
                    if (language.isEmpty()) {
                        if (block === end || count >= prefix.size-1600) return ""
                        language = "auto"
                        next = minOf(count+32000,prefix.size-1600)
                        continue
                    }
                    samples = prefix
                    n = count
                }
                if (stream == 0L) {
                    stream = native.open(File(home,packs.getValue(language)).path,vadFile.path,language,refine)
                    text = Transcript(language,punctuation,prefs.getBoolean("polish",false))
                }
                if (n > 0) {
                    val events = native.feed(stream,samples,n).decodeToString()
                    if (events != "[]") {
                        val preview = text!!.read(events)
                        ui.post { if (!turn.cancelled && running === turn) turn.update(preview) }
                    }
                }
                if (block === end) {
                    return text!!.read(native.feed(stream,null,0).decodeToString(),true)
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
