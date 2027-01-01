package dev.vox

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.text.InputType
import android.view.*
import android.view.WindowManager.LayoutParams
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo as Node
import android.view.accessibility.AccessibilityWindowInfo as Window
import android.widget.*
import kotlin.math.*

const val navy = 0xff081E42.toInt()
fun Context.locked() = getSystemService(KeyguardManager::class.java).isKeyguardLocked ||
    !getSystemService(PowerManager::class.java).isInteractive

fun sensitive(type: Int): Boolean {
    val variation = type and InputType.TYPE_MASK_VARIATION
    return when(type and InputType.TYPE_MASK_CLASS) {
        InputType.TYPE_CLASS_TEXT -> variation in listOf(InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)
        InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        else -> false
    }
}
fun Context.toast(message: String) = Toast.makeText(this,message,Toast.LENGTH_LONG).show()
fun Context.copyWords(words: String) {
    val clip = ClipData.newPlainText("VOX",words)
    clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE",true) }
    getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
    toast("Copied")
}
private fun Node.protectedField() = isPassword || sensitive(inputType) ||
    (Build.VERSION.SDK_INT >= 34 && isAccessibilityDataSensitive)

private fun Node.snapshot():Selection {
    val value=if (isShowingHintText) "" else text?.toString().orEmpty()
    return if (value.isEmpty()) Selection("",0,0) else Selection(value,textSelectionStart,textSelectionEnd)
}

class CompanionService : AccessibilityService() {
    private val wm by lazy { getSystemService(WindowManager::class.java) }
    private val ui = Handler(Looper.getMainLooper())
    private var target: Node? = null
    private var generation = 0L
    private var writeId=0L
    private var verifying:Selection? = null
    private var anchorX = 0
    private var dismissed = false
    private var turn: Turn? = null
    private var original: Selection? = null
    private var draft: Draft? = null
    private var menu = false
    private var fallback: String? = null
    private var preview = ""
    private var reveal:android.animation.ValueAnimator?=null
    private lateinit var panel: LinearLayout
    private lateinit var icon: FrameLayout
    private lateinit var label: TextView
    @android.annotation.SuppressLint("RtlHardcoded") // Persist absolute display coordinates.
    private val params = LayoutParams(-2,-2,LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCH_MODAL or LayoutParams.FLAG_SECURE,
        PixelFormat.TRANSLUCENT).apply {
        gravity = Gravity.TOP or Gravity.LEFT
        softInputMode = LayoutParams.SOFT_INPUT_ADJUST_NOTHING
    }
    private fun dp(n: Int) = (resources.displayMetrics.density*n).roundToInt()
    private val poll = object: Runnable {
        override fun run() {
            sync()
            if (target != null || dismissed) ui.postDelayed(this,if (verifying!=null) 60 else 250)
        }
    }
    override fun onServiceConnected() {
        panel = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addOnLayoutChangeListener { _,_,_,_,_,_,_,_,_ -> clamp() }
        }
        refresh()
    }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) { refresh() }
    private fun refresh() {
        if (!::panel.isInitialized) return
        ui.removeCallbacks(poll)
        ui.post(poll)
    }

    private fun focused(list: List<Window>): Node? {
        val window = list.firstOrNull { it.type == Window.TYPE_APPLICATION && it.isFocused && it.isActive } ?: return null
        val node = findFocus(Node.FOCUS_INPUT) ?: return null
        return node.takeIf {
            it.windowId == window.id && it.isFocused && it.isEnabled && it.isVisibleToUser &&
            it.isEditable && !it.protectedField()
        }
    }

    private fun sync() {
        val list = windows
        val ime = list.firstOrNull { it.type == Window.TYPE_INPUT_METHOD &&
            Rect().also(it::getBoundsInScreen).let { rect -> !rect.isEmpty } }
        if (ime == null) dismissed = false
        val node = if (ime != null && !dismissed && !locked() && !VoiceIme.visible) focused(list) else null
        if (node == null || node != target || node.packageName != target?.packageName) {
            hide()
            if (node == null) return
            target = node
            val bounds = Rect().also { ime!!.getBoundsInScreen(it) }
            anchorX = prefs.getInt("x",resources.displayMetrics.widthPixels-dp(68))
            params.y = prefs.getInt("y",(bounds.top-dp(104)).coerceAtLeast(0))
            render()
        } else if (turn!=null || verifying!=null) {
            if (!node.refresh() || !node.isFocused || node.protectedField()) { hide(); return }
            val current=node.snapshot()
            if (verifying!=null && current.text!=verifying?.text) {
                Diagnostics.status(writeId,"Promjena polja zabilježena")
                verifying=null
                generation++
            }
            if (turn!=null && ::label.isInitialized) status()
            if (turn==null || original==current && draft?.waiting!=true) return
            if (draft?.accept(current)==true) original=current
            else {
                cancel()
                render()
                toast("Field changed. Dictation stopped.")
            }
        } else if (panel.isAttachedToWindow) clamp()
    }

    private fun cancel() {
        verifying=null
        generation++
        turn?.cancel()
        turn = null
        draft = null
        original = null
        preview = ""
    }
    private fun hide() {
        reveal?.cancel()
        generation++
        cancel()
        menu = false
        fallback = null
        target = null
        if (::panel.isInitialized && panel.parent != null) wm.removeViewImmediate(panel)
    }
    override fun onInterrupt() = hide()
    override fun onDestroy() {
        ui.removeCallbacksAndMessages(null)
        hide()
        super.onDestroy()
    }

    private fun clamp() {
        val dm = resources.displayMetrics
        val x = params.x
        val y = params.y
        params.x = (anchorX-icon.left).coerceIn(0,max(0,dm.widthPixels-panel.width))
        params.y = y.coerceIn(0,max(0,dm.heightPixels-panel.height-dp(28)))
        if (panel.parent != null && (x!=params.x || y!=params.y)) wm.updateViewLayout(panel,params)
    }
    private fun chip(title: String, action: (() -> Unit)? = null) = TextView(this).apply {
        text = title
        maxLines = 3
        maxWidth = dp(195)
        minHeight = dp(48)
        minWidth = dp(48)
        textSize = 15f
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        setPadding(dp(9),0,dp(9),0)
        background = GradientDrawable().apply { setColor(navy); cornerRadius = dp(12).toFloat() }
        if (action!=null) setOnClickListener { action() }
        panel.addView(this)
    }

    private fun status() {
        val session=turn ?: return
        val recording=!session.stop
        val title=when {
            !recording -> getString(R.string.finishing)
            preview.isNotBlank() && prefs.getBoolean("preview",true) -> preview
            else -> "Listening"
        }
        val mode=if (recording) (session.language.ifEmpty {
            prefs.getString("lang","auto") ?: "auto"
        }).uppercase()+"  " else ""
        val value=mode+title
        if (label.text!=value) label.text=value
        if (label.tag!=recording) {
            label.tag=recording
            val dot=GradientDrawable().apply {
                shape=GradientDrawable.OVAL
                setColor(if (recording) 0xffff6464.toInt() else 0xffc2ccda.toInt())
                setSize(dp(10),dp(10))
            }
            label.setCompoundDrawablesRelativeWithIntrinsicBounds(dot,null,null,null)
        }
    }

    private fun render() {
        reveal?.cancel()
        panel.clipBounds=null
        panel.removeAllViews()
        panel.background=null
        val size = prefs.getInt("size",44)
        val touch = dp(max(size,48))
        icon = FrameLayout(this).apply {
            alpha = prefs.getInt("opacity",100)/100f
            contentDescription = if (turn == null) "Start dictation" else "Stop dictation"
            addView(ImageView(context).apply { setImageResource(R.drawable.vox) },
                FrameLayout.LayoutParams(dp(size),dp(size),Gravity.CENTER))
            setOnClickListener { tap() }
            setOnLongClickListener {
                if (turn!=null) cancel()
                fallback = null
                menu = !menu
                render()
                true
            }
            setOnTouchListener(Drag())
        }
        val right=anchorX > resources.displayMetrics.widthPixels/2
        if (!right) panel.addView(icon,touch,touch)
        when {
            fallback != null -> {
                chip("Copy text") { fallback?.let { copyWords(it) }; fallback=null; render() }
                chip("×") { fallback=null; render() }
            }
            menu -> {
                languages.keys.forEach { lang ->
                    chip(lang.uppercase()) {
                        prefs.edit().putString("lang",lang).apply()
                        menu=false
                        render()
                    }
                }
                chip("Hide") { dismissed=true; hide() }
            }
            turn != null -> {
                panel.background=GradientDrawable().apply {
                    setColor(navy)
                    cornerRadius=touch/2f
                }
                label=chip("").apply {
                    background=null
                    width=minOf(dp(154),maxOf(dp(64),resources.displayMetrics.widthPixels/2-touch))
                    setSingleLine()
                    ellipsize=android.text.TextUtils.TruncateAt.START
                    compoundDrawablePadding=dp(7)
                    gravity=Gravity.CENTER_VERTICAL or Gravity.START
                    textSize=14f
                }
                chip("×") { cancel(); render() }.apply {
                    background=null
                    contentDescription="Cancel dictation"
                    textSize=22f
                }
                status()
            }
        }
        if (right) panel.addView(icon,touch,touch)
        if (panel.parent == null) {
            try { wm.addView(panel,params) }
            catch (_: WindowManager.BadTokenException) { hide(); return }
        }
        if (turn!=null && android.animation.ValueAnimator.areAnimatorsEnabled()) {
            reveal=android.animation.ValueAnimator.ofFloat(0f,1f).apply {
                duration=145
                addUpdateListener {
                    val t=it.animatedValue as Float
                    val w=panel.width
                    val visible=touch+((w-touch)*t).roundToInt()
                    val left=if (right) w-visible else 0
                    panel.clipBounds=if (t>=1f) null else Rect(left,0,left+visible,panel.height)
                }
                start()
            }
        }
        panel.post { clamp() }
    }

    // Unconsumed taps use View.onTouchEvent for click, long click and accessibility.
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private inner class Drag : View.OnTouchListener {
        private var dx = 0f
        private var dy = 0f
        private var moving = false
        override fun onTouch(v: View, e: MotionEvent): Boolean {
            when(e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    moving = false
                    dx = params.x-e.rawX
                    dy = params.y-e.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    val x = (dx+e.rawX).roundToInt()
                    val y = (dy+e.rawY).roundToInt()
                    if (!moving && hypot((x-params.x).toDouble(),(y-params.y).toDouble()) >
                        ViewConfiguration.get(this@CompanionService).scaledTouchSlop.coerceAtLeast(dp(12))) {
                        moving=true
                        v.cancelLongPress()
                        v.isPressed=false
                    }
                    if (moving) {
                        anchorX=x+icon.left
                        params.y=y
                        clamp()
                        if (panel.parent != null) wm.updateViewLayout(panel,params)
                    }
                }
                MotionEvent.ACTION_UP -> if (moving) {
                    v.isPressed=false
                    prefs.edit().putInt("x",params.x+icon.left).putInt("y",params.y).apply()
                    return true
                }
            }
            return false
        }
    }

    private fun tap() {
        if (menu) { menu=false; render(); return }
        fallback=null
        if (prefs.getBoolean("buzz",true)) icon.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        turn?.let { it.finishNow()
            status()
            return }
        sync()
        val node = target ?: return
        if (!node.refresh() || node.protectedField()) { hide(); return }
        val before = node.snapshot()
        generation++
        verifying=null
        original = before
        fun formatted(words:String) =
            draft?.nextPart(words,prefs.getBoolean("paragraphPause",false)) ?: words
        val session = Turn({ words ->
            preview=words.takeLast(90)
            status()
        }) { words,error ->
            sync()
            if (turn == null || node != target) return@Turn
            val current=original ?: return@Turn
            val report=turn?.resultId ?: 0L
            val continuous=draft!=null
            val waiting=draft?.waiting==true
            val output=words?.let { formatted(it) }
            turn=null
            draft=null
            original=null
            preview=""
            when {
                error!=null -> toast(error)
                words.isNullOrBlank() -> if (!continuous) toast("No speech detected")
                waiting || !insert(node,current,output ?: words,report) -> {
                    Diagnostics.status(report,"Ponuđen Copy")
                    fallback=words
                }
            }
            render()
        }
        if (prefs.getBoolean("quick",false) && prefs.getBoolean("continuous",false)) {
            val state=Draft(before)
            draft=state
            session.segment=part@{ raw ->
                sync()
                if (turn!==session || node!=target) return@part
                val current=original ?: return@part
                val words=formatted(raw)
                if (state.waiting || !insert(node,current,words,session.resultId)) {
                    Diagnostics.status(session.resultId,"Ponuđen Copy")
                    cancel()
                    fallback=words
                    render()
                    return@part
                }
                state.expect(words)
                refresh()
            }
        }
        turn=session
        render()
        Dictation.start(this,session)
    }

    private fun insert(node: Node, before: Selection, words: String, report:Long): Boolean {
        if (!node.refresh() || !node.isFocused || !node.isEditable || node.protectedField() ||
            node.snapshot()!=before || locked()) return false
        val edit = before.insert(words)
        if (edit != null && node.maxTextLength in 1 until edit.first.length) return false
        // Android 13+ can commit at the editor's own cursor alongside the active keyboard.
        if (Build.VERSION.SDK_INT >= 33) {
            val method = inputMethod
            val editor = method?.currentInputEditorInfo
            val connection = method?.currentInputConnection
            if (editor != null && connection != null && method.currentInputStarted) {
                if (editor.packageName != node.packageName?.toString() ||
                    sensitive(editor.inputType) || editor.inputType == 0) return false
                val addition = before.addition(words) ?: words
                connection.commitText(addition,1,null)
                // commitText is asynchronous. Never retry a write that might still arrive.
                val ticket = ++generation
                writeId=report
                Diagnostics.status(report,"commitText zatražen")
                verifying=before
                refresh()
                ui.postDelayed({
                    if (ticket != generation) return@postDelayed
                    verifying=null
                    if (target == node && !menu && !locked() &&
                        node.refresh() && node.isFocused && !node.protectedField() &&
                        node.snapshot() == before && edit?.first != before.text) {
                        Diagnostics.status(report,"Unos nije potvrđen · Copy")
                        if (draft!=null) cancel()
                        fallback = words
                        render()
                    }
                },1400)
                return true
            }
        }
        val (updated,cursor) = edit ?: return false
        if (!node.actionList.contains(Node.AccessibilityAction.ACTION_SET_TEXT)) return false
        if (!node.performAction(Node.ACTION_SET_TEXT,Bundle().apply {
            putCharSequence(Node.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,updated)
        })) return false
        Diagnostics.status(report,"ACTION_SET_TEXT prihvaćen")
        if (node.refresh() && node.isFocused && node.text?.toString()==updated)
            node.performAction(Node.ACTION_SET_SELECTION,Bundle().apply {
                putInt(Node.ACTION_ARGUMENT_SELECTION_START_INT,cursor)
                putInt(Node.ACTION_ARGUMENT_SELECTION_END_INT,cursor)
            })
        return true
    }
}
