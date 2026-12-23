package com.jarvis.assistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class JarvisAccess : AccessibilityService() {
    class UiEl(val id: Int, val label: String, val kind: String, val node: AccessibilityNodeInfo)

    companion object {
        @Volatile
        var instance: JarvisAccess? = null

        private val FORCE = listOf(
            "forçar parada", "forçar encerramento", "forçar paragem", "force stop", "force close",
            "forzar detención", "forzar detencion", "detener", "forcer l'arrêt", "forcer l’arrêt",
            "beenden erzwingen", "anhalten erzwingen"
        )
        private val OK = listOf(
            "ok", "forçar parada", "forçar encerramento", "force stop", "sim", "yes", "aceptar",
            "forzar detención", "forzar detencion", "detener"
        )
    }

    private val h = Handler(Looper.getMainLooper())
    private var pending: String? = null
    private var stage = 0
    private var deadline = 0L
    private var els: List<UiEl> = emptyList()

    override fun onServiceConnected() {
        instance = this
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onInterrupt() {}

    fun global(action: Int): Boolean = performGlobalAction(action)

    // ---------- fechar app (Forçar parada) ----------

    fun beginForceStop(pkg: String) {
        pending = pkg
        stage = 0
        deadline = SystemClock.uptimeMillis() + 8000
        h.postDelayed({
            if (pending == pkg) {
                pending = null
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
        }, 8500)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (pending == null) return
        if (SystemClock.uptimeMillis() > deadline) return
        val root = rootInActiveWindow ?: return
        val n = findText(root, if (stage == 0) FORCE else OK) ?: return
        if (clickUp(n)) {
            if (stage == 0) {
                stage = 1
            } else {
                pending = null
                h.postDelayed({ performGlobalAction(GLOBAL_ACTION_HOME) }, 700)
            }
        }
    }

    private fun findText(n: AccessibilityNodeInfo?, words: List<String>): AccessibilityNodeInfo? {
        if (n == null) return null
        val t = n.text?.toString()?.trim()?.lowercase()
        if (t != null && n.isVisibleToUser && words.contains(t)) return n
        for (i in 0 until n.childCount) {
            val r = findText(n.getChild(i), words)
            if (r != null) return r
        }
        return null
    }

    private fun clickUp(n: AccessibilityNodeInfo): Boolean {
        var x: AccessibilityNodeInfo? = n
        while (x != null) {
            if (x.isClickable) {
                return x.isEnabled && x.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            x = x.parent
        }
        return false
    }

    // ---------- tocar automaticamente (ex.: botão Enviar do WhatsApp) ----------

    fun autoTap(words: List<String>, pkgPrefix: String?, timeoutMs: Long, onResult: ((Boolean) -> Unit)? = null) {
        val end = SystemClock.uptimeMillis() + timeoutMs
        val tick = object : Runnable {
            override fun run() {
                if (SystemClock.uptimeMillis() > end) {
                    onResult?.invoke(false)
                    return
                }
                val root = rootInActiveWindow
                if (root != null) {
                    val pk = root.packageName?.toString() ?: ""
                    if (pkgPrefix == null || pk.startsWith(pkgPrefix)) {
                        val n = findLabel(root, words, false)
                        if (n != null && clickUp(n)) {
                            onResult?.invoke(true)
                            return
                        }
                    }
                }
                h.postDelayed(this, 600)
            }
        }
        h.postDelayed(tick, 1500)
    }

    // ainda há esse texto digitado em algum campo? (se sim, a mensagem não saiu)
    fun hasEditableText(snippet: String): Boolean {
        if (snippet.isBlank()) return false
        val root = rootInActiveWindow ?: return false
        return editableHas(root, snippet.lowercase())
    }

    private fun editableHas(n: AccessibilityNodeInfo?, s: String): Boolean {
        if (n == null) return false
        if (n.isEditable && (n.text?.toString()?.lowercase()?.contains(s) == true)) return true
        for (i in 0 until n.childCount) {
            if (editableHas(n.getChild(i), s)) return true
        }
        return false
    }

    private fun labelOfNode(n: AccessibilityNodeInfo): String {
        val t = n.text?.toString()?.trim() ?: ""
        if (t.isNotEmpty()) return t
        return n.contentDescription?.toString()?.trim() ?: ""
    }

    // procura um item visível cujo texto/descrição combine com alguma palavra
    private fun findLabel(n: AccessibilityNodeInfo?, words: List<String>, contains: Boolean): AccessibilityNodeInfo? {
        if (n == null) return null
        if (n.isVisibleToUser) {
            val l = Wake.norm(labelOfNode(n))
            if (l.isNotEmpty()) {
                for (w in words) {
                    if (w.isEmpty()) continue
                    if (l == w || l.startsWith("$w ") || (contains && l.contains(w))) return n
                }
            }
        }
        for (i in 0 until n.childCount) {
            val r = findLabel(n.getChild(i), words, contains)
            if (r != null) return r
        }
        return null
    }

    fun clickLabel(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val n = findLabel(root, listOf(Wake.norm(text)), true) ?: return false
        return clickNode(n)
    }

    // ---------- ver e mexer na tela (modo agente) ----------

    fun describe(): String {
        val root = rootInActiveWindow ?: return "(tela indisponível)"
        val list = ArrayList<UiEl>()
        collect(root, list)
        els = list
        val sb = StringBuilder()
        sb.append("app: ").append(root.packageName).append('\n')
        for (e in list) sb.append(e.id).append(" | ").append(e.kind).append(" | ").append(e.label).append('\n')
        return sb.toString()
    }

    private fun collect(n: AccessibilityNodeInfo?, out: MutableList<UiEl>) {
        if (n == null || out.size >= 70) return
        if (n.isVisibleToUser) {
            val txt = n.text?.toString()?.trim() ?: ""
            val desc = n.contentDescription?.toString()?.trim() ?: ""
            var label = if (txt.isNotEmpty()) txt else desc
            if (label.isEmpty()) {
                val vid = n.viewIdResourceName
                if (vid != null) label = vid.substringAfterLast('/')
            }
            val kind = when {
                n.isPassword -> "senha"
                n.isEditable -> "campo"
                n.isCheckable -> if (n.isChecked) "opção(marcada)" else "opção"
                n.isClickable -> "botão"
                n.isScrollable -> "lista"
                else -> "texto"
            }
            val interesting = n.isClickable || n.isEditable || n.isScrollable || txt.isNotEmpty() || desc.isNotEmpty()
            if (interesting && (label.isNotEmpty() || kind != "texto")) {
                out.add(UiEl(out.size, label.take(80), kind, n))
            }
        }
        for (i in 0 until n.childCount) collect(n.getChild(i), out)
    }

    fun labelOf(id: Int): String = els.getOrNull(id)?.label ?: ""

    private fun clickNode(n: AccessibilityNodeInfo): Boolean {
        if (clickUp(n)) return true
        val r = Rect()
        n.getBoundsInScreen(r)
        if (r.width() > 0 && r.height() > 0) return tapAt(r.exactCenterX(), r.exactCenterY())
        return false
    }

    fun clickId(id: Int): Boolean {
        val el = els.getOrNull(id) ?: return false
        try { el.node.refresh() } catch (e: Exception) { }
        return clickNode(el.node)
    }

    private fun tapAt(x: Float, y: Float): Boolean {
        if (Build.VERSION.SDK_INT < 24) return false
        val path = Path()
        path.moveTo(x, y)
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 60L))
            .build()
        return dispatchGesture(g, null, null)
    }

    private fun findEditable(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (n == null) return null
        if (n.isVisibleToUser && n.isEditable && !n.isPassword) return n
        for (i in 0 until n.childCount) {
            val r = findEditable(n.getChild(i))
            if (r != null) return r
        }
        return null
    }

    private fun findScrollable(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (n == null) return null
        if (n.isVisibleToUser && n.isScrollable) return n
        for (i in 0 until n.childCount) {
            val r = findScrollable(n.getChild(i))
            if (r != null) return r
        }
        return null
    }

    // Digita no campo indicado (ou no primeiro campo de texto da tela). Nunca em campo de senha.
    fun typeId(id: Int, text: String): Boolean {
        val chosen: AccessibilityNodeInfo? = els.getOrNull(id)?.node
        var node: AccessibilityNodeInfo? = if (chosen != null && chosen.isEditable) chosen else null
        if (node == null) node = findEditable(rootInActiveWindow)
        val target = node ?: return false
        if (target.isPassword) return false
        try { target.refresh() } catch (e: Exception) { }
        target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle()
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun scroll(down: Boolean): Boolean {
        val n = findScrollable(rootInActiveWindow) ?: return false
        return n.performAction(
            if (down) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        )
    }

    fun readScreen(): String {
        val root = rootInActiveWindow ?: return ""
        val sb = StringBuilder()
        gather(root, sb)
        return sb.toString().take(700)
    }

    private fun gather(n: AccessibilityNodeInfo?, sb: StringBuilder) {
        if (n == null || sb.length > 700) return
        if (n.isVisibleToUser && !n.isPassword) {
            val t = n.text?.toString()?.trim() ?: ""
            if (t.isNotEmpty()) sb.append(t).append(". ")
        }
        for (i in 0 until n.childCount) gather(n.getChild(i), sb)
    }
}
