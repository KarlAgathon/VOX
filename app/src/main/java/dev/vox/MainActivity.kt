package dev.vox

import android.Manifest.permission.RECORD_AUDIO
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlin.math.roundToInt

val blue = Color(0xFF081E42)
private val white = Color.White

class MainActivity : ComponentActivity() {
    private var service by mutableStateOf(false)
    private var allowed by mutableStateOf(false)
    private var lang by mutableStateOf("auto")
    override fun onResume() {
        super.onResume()
        service = getSystemService(AccessibilityManager::class.java)
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo.serviceInfo.packageName == packageName }
        allowed = checkSelfPermission(RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_GRANTED
        lang = prefs.getString("lang","auto")!!
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge()
        Packs.install(applicationContext)
        setContent {
            MaterialTheme(colorScheme=lightColorScheme(primary=blue,onPrimary=white,background=white,
                surface=white,onSurface=blue,onBackground=blue,primaryContainer=blue,onPrimaryContainer=white,
                secondaryContainer=blue,onSecondaryContainer=white,outline=blue,onSurfaceVariant=blue,
                surfaceTint=white,surfaceContainerHighest=white)) {
                Column(Modifier.fillMaxSize().background(blue).safeDrawingPadding()
                    .background(white).verticalScroll(rememberScrollState())) {
                    val progress by Packs.progress.collectAsState()
                    Row(Modifier.fillMaxWidth().background(blue).padding(20.dp),verticalAlignment=Alignment.CenterVertically) {
                        Image(painterResource(R.drawable.vox),null,Modifier.size(72.dp))
                        Column {
                            Text("VOX",fontSize=34.sp,fontWeight=FontWeight.Black,letterSpacing=5.sp,color=white)
                            Text(if (allowed && service && progress==100) "Ready for offline dictation" else "Offline voice typing",color=white)
                        }
                    }
                    Column(Modifier.padding(horizontal=22.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        val grant = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed=it }
                        var permissions by remember { mutableStateOf(false) }
                        if (allowed && service) {
                            TextButton(onClick={ permissions=!permissions }) {
                                Text(if (permissions) "Hide permissions" else "Microphone & accessibility  ·  On")
                            }
                        }
                        if (!allowed || !service || permissions) {
                        Heading("Permissions")
                        Text(stringResource(R.string.disclosure))
                        Button(onClick={
                            if (allowed) startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                android.net.Uri.parse("package:$packageName"))) else grant.launch(RECORD_AUDIO)
                        },modifier=Modifier.fillMaxWidth()) { Text(if (allowed) "Microphone allowed" else "Allow microphone") }
                        OutlinedButton(onClick={ startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                            modifier=Modifier.fillMaxWidth()) { Text(if (service) "VOX accessibility is on" else "Enable VOX in Accessibility") }
                        }
                        Heading("Language")
                        when(progress) {
                            100 -> Text("All three languages available offline")
                            -1 -> {
                                Text("Import failed. Check free space and retry.")
                                Button(onClick={ Packs.install(applicationContext) }) { Text("Retry import") }
                            }
                            else -> {
                                Text("Importing bundled models  •  $progress%")
                                LinearProgressIndicator(progress={progress/100f},modifier=Modifier.fillMaxWidth())
                            }
                        }
                        languages.entries.chunked(2).forEach { pair ->
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                pair.forEach { (key,title) ->
                                    FilterChip(selected=lang==key,onClick={
                                        lang=key
                                        prefs.edit().putString("lang",key).apply()
                                    },label={ Text(title) },modifier=Modifier.weight(1f))
                                }
                            }
                        }
                        Text("Auto selects one of these three languages after a few seconds. Bosnian uses Latin script.")
                        Toggle("standardBs","Standardni bosanski")
                        Text("Latinica i ijekavica · kae → kaže, rek’o → rekao, vrime → vrijeme. Radi offline.")
                        Heading("Chat")
                        var quick by remember { mutableStateOf(prefs.getBoolean("quick",false)) }
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text("Quick chat",Modifier.weight(1f),fontWeight=FontWeight.Bold)
                            Switch(checked=quick,onCheckedChange={ quick=it; prefs.edit().putBoolean("quick",it).apply() })
                        }
                        Text(if (quick) "Tap V and speak. After a short pause, VOX inserts the text. Only you can send it."
                            else "Tap V to speak and again to insert. Turn on Quick chat to finish automatically after a pause.")
                        if (quick) {
                            Text("Pause before inserting")
                            var pause by remember { mutableIntStateOf(prefs.getInt("pause",22)) }
                            pauses.entries.chunked(3).forEach { choices ->
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                    choices.forEach { (frames,title) ->
                                        FilterChip(selected=pause==frames,onClick={
                                            pause=frames
                                            prefs.edit().putInt("pause",frames).apply()
                                        },label={ Text(title) },modifier=Modifier.weight(1f))
                                    }
                                }
                            }
                            Toggle("continuous","Keep listening after insert",false)
                            Toggle("paragraphPause","New paragraph after each insert",false)
                            Text("With the floating V, each pause inserts another part. Tap V to finish or × to cancel the current part. Closing the keyboard or leaving the field stops recording. Only you send messages.")
                        }
                        Text("Drag V to move it. Hold for languages or Hide.")
                        Toggle("mixed","English & German in Bosnian")
                        Text("Keep original spellings in Bosnian. Choose Bosanski and keep the high-accuracy pass on for the strongest hints.")
                        var showTerms by remember { mutableStateOf(false) }
                        TextButton(onClick={ showTerms=!showTerms }) { Text("Personal dictionary") }
                        if (showTerms) {
                            var terms by remember { mutableStateOf(prefs.getString("terms",defaultTerms) ?: defaultTerms) }
                            Text("One phrase per line, or write a correction like skener = scanner. Saved automatically.")
                            OutlinedTextField(value=terms,onValueChange={
                                if (it.length<=2000 && it.lines().size<=80) {
                                    terms=it
                                    prefs.edit().putString("terms",it).apply()
                                }
                            },modifier=Modifier.fillMaxWidth(),minLines=4,maxLines=8)
                            TextButton(onClick={ terms=defaultTerms; prefs.edit().remove("terms").apply() }) { Text("Restore default terms") }
                        }
                        Heading("Floating icon")
                        Toggle("preview","Show live words while listening")
                        Text("Red means recording. Grey means finishing. Tap V to stop or × to cancel.")
                        var size by remember { mutableIntStateOf(prefs.getInt("size",44)) }
                        var opacity by remember { mutableIntStateOf(prefs.getInt("opacity",100)) }
                        Box(Modifier.fillMaxWidth().height(68.dp),contentAlignment=Alignment.Center) {
                            Image(painterResource(R.drawable.vox),"Preview",Modifier.size(size.dp).alpha(opacity/100f))
                        }
                        Text("Size   $size dp")
                        Slider(value=size.toFloat(),onValueChange={size=it.roundToInt()},valueRange=32f..64f,
                            onValueChangeFinished={prefs.edit().putInt("size",size).apply()})
                        Text("Opacity   $opacity%")
                        Slider(value=opacity.toFloat(),onValueChange={opacity=it.roundToInt()},valueRange=30f..100f,
                            onValueChangeFinished={prefs.edit().putInt("opacity",opacity).apply()})
                        TextButton(onClick={prefs.edit().remove("x").remove("y").apply(); toast("Position reset")}) { Text("Reset position") }
                        Heading("Dictation")
                        Toggle("punct","Punctuation")
                        Toggle("format","Paragraphs, lists & quotes")
                        Text("TinyPar formats longer speech. Say “novi pasus”, “prvo … drugo …” or “citiram … kraj citata”. English and German work too.")
                        Toggle("polish","Spelling & grammar rules",false)
                        Text("Quick corrections for Bosnian, English and German. No extra model needed.")
                        Toggle("refine","High-accuracy final pass")
                        Toggle("buzz","Vibrate on tap")
                        if (!quick) {
                            Text("Stop after silence")
                            var seconds by remember { mutableIntStateOf(prefs.getInt("timeout",0)) }
                            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                listOf(0,3,5,10).forEach { s ->
                                    FilterChip(selected=seconds==s,onClick={seconds=s;prefs.edit().putInt("timeout",s).apply()},
                                        label={ Text(if (s==0) "Off" else "$s s") })
                                }
                            }
                        }
                        var writing by remember { mutableStateOf(false) }
                        OutlinedButton(onClick={ writing=!writing },modifier=Modifier.fillMaxWidth()) {
                            Text(if (writing) "Hide writing tools" else "Voice commands & AI editing")
                        }
                        if (writing) {
                        Toggle("commands","Voice commands",false)
                        Toggle("longEdit","Allow up to 90 seconds for AI editing",false)
                        Text("Default limit is 20 seconds. Tap V during editing to stop and use the original dictation. A selected draft stays unchanged if skipped.")
                        Text("Say a command followed by your message in one turn, or select a draft and say the command alone. Review before sending.")
                        Text("BS   Ispravi akademski · Ispravi gramatiku · Skrati tekst\nEN   Rewrite academically · Fix grammar · Shorten text\nDE   Akademisch umformulieren · Grammatik korrigieren · Text kürzen")
                        Text("For AI editing download one Qwen3 model in your browser, then import the file. Larger models need more memory. Small models can change meaning or language. Normal dictation stays fast.")
                        val status by OfflineEditor.status.collectAsState()
                        val working=status.startsWith("Importing")
                        val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                            if (uri!=null) OfflineEditor.install(applicationContext,uri)
                        }
                        options.forEach { model ->
                            OutlinedButton(onClick={
                                try { startActivity(Intent(Intent.ACTION_VIEW,android.net.Uri.parse(model.url))) }
                                catch (_:android.content.ActivityNotFoundException) { toast("Open a browser to download the model") }
                            }, modifier=Modifier.fillMaxWidth()) { Text(model.name) }
                        }
                        Button(enabled=!working,onClick={ picker.launch(arrayOf("*/*")) }) { Text("Import GGUF") }
                        Text(status.ifEmpty { OfflineEditor.installed(this@MainActivity)?.let { "Ready · $it" } ?: "No editor model installed" })
                        if (!working && OfflineEditor.installed(this@MainActivity)!=null) {
                            TextButton(onClick={
                                if (OfflineEditor.file(this@MainActivity).delete()) OfflineEditor.status.value="Model removed"
                            }) { Text("Remove editor model") }
                        }
                        }
                        Heading("Optional voice input")
                        Text("If Android blocks the floating microphone, enable VOX • Voice only and select it temporarily. Use Keyboards to switch back.")
                        OutlinedButton(onClick={startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))}) { Text("Manage input methods") }
                        TextButton(onClick={getSystemService(InputMethodManager::class.java).showInputMethodPicker()}) { Text("Choose keyboard") }
                        Heading("Privacy & diagnostics")
                        Text("Recording starts only on tap. No audio files, network access or telemetry. Copy sends the result to your system clipboard only when you choose it.")
                        Text("VOX 0.1.5   •   ARM64   •   Android API ${android.os.Build.VERSION.SDK_INT}")
                        Text("Models  ${home.listFiles()?.sumOf { it.length() }?.div(1048576) ?: 0} MiB")
                        Text("Telegram TinyASR  •  Apache 2.0\nSilero VAD  •  MIT",fontSize=13.sp)
                        Spacer(Modifier.height(15.dp))
                    }
                }
            }
        }
    }

    @Composable private fun Toggle(key:String,title:String,default:Boolean=true) {
        var checked by remember { mutableStateOf(prefs.getBoolean(key,default)) }
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text(title,Modifier.weight(1f))
            Switch(checked=checked,onCheckedChange={ checked=it; prefs.edit().putBoolean(key,it).apply() })
        }
    }
}

@Composable private fun Heading(title:String) {
    HorizontalDivider(Modifier.padding(top=14.dp,bottom=8.dp),color=blue.copy(alpha=0.15f))
    Text(title,fontSize=22.sp,fontWeight=FontWeight.Bold)
}
