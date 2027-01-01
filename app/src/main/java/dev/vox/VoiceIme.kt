package dev.vox

import android.inputmethodservice.InputMethodService
import android.view.inputmethod.*
import android.widget.*
import android.graphics.Color

// Only runs if the user explicitly enables and selects this separate input method.
class VoiceIme : InputMethodService() {
    companion object { var visible = false; private set }
    private var turn: Turn? = null
    private lateinit var button: Button
    private var pending: String? = null
    private fun reset() {
        turn?.cancel()
        turn=null
        pending=null
        if (::button.isInitialized) button.setText(R.string.tap)
    }
    override fun onCreateInputView() = LinearLayout(this).apply {
        setBackgroundColor(navy)
        button=Button(context).apply {
            setBackgroundColor(navy)
            setTextColor(Color.WHITE)
            setText(R.string.tap)
            setOnClickListener { tap() }
        }
        addView(button,LinearLayout.LayoutParams(0,-2,1f))
        addView(Button(context).apply {
            setText(R.string.keyboards)
            setOnClickListener {
                reset()
                getSystemService(InputMethodManager::class.java).showInputMethodPicker()
            }
        })
    }
    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info,restarting)
        visible=true
        reset()
        button.isEnabled = !sensitive(info.inputType) && info.inputType!=0
        if (!button.isEnabled) button.setText(R.string.disabled)
    }
    override fun onFinishInputView(finishingInput: Boolean) {
        reset()
        visible=false
        super.onFinishInputView(finishingInput)
    }
    override fun onFinishInput() { reset(); super.onFinishInput() }
    override fun onDestroy() { reset(); visible=false; super.onDestroy() }
    override fun onUpdateSelection(a:Int,b:Int,c:Int,d:Int,e:Int,f:Int) {
        super.onUpdateSelection(a,b,c,d,e,f)
        if (a!=c || b!=d) reset()
    }
    private fun tap() {
        if (locked() || sensitive(currentInputEditorInfo.inputType)) return
        pending?.let { copyWords(it); reset(); return }
        turn?.let { it.finishNow(); return }
        val connection = currentInputConnection ?: return
        fun contextText() = listOf(connection.getTextBeforeCursor(256,0)?.toString(),
            connection.getSelectedText(0)?.toString(),connection.getTextAfterCursor(256,0)?.toString())
        val initial = contextText()
        val session = Turn({ button.text=it.takeLast(70).ifBlank { "Listening…" } }) { words,error ->
            val report=turn?.resultId ?: 0L
            reset()
            if (!visible || locked() || connection !== currentInputConnection || sensitive(currentInputEditorInfo.inputType)) return@Turn
            if (words.isNullOrBlank()) toast(error ?: "No speech detected")
            else if (initial!=contextText() || !connection.commitText(words,1)) {
                Diagnostics.status(report,"IME · Copy")
                pending=words
                button.setText(R.string.copy)
            } else Diagnostics.status(report,"IME · commitText prihvaćen")
        }
        turn=session
        button.setText(R.string.listening)
        Dictation.start(this,session)
    }
}
