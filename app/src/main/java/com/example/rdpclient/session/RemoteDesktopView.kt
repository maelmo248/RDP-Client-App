package com.example.rdpclient.session

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.InputType
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import com.example.rdpclient.data.InputMode
import com.example.rdpclient.rdp.FrameListener
import com.example.rdpclient.rdp.Vk
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Affiche le bureau distant et transforme les gestes en souris / clavier.
 *
 * Gestes communs :
 *  - 3 ou 4 doigts (appui bref)  : afficher / masquer le clavier
 *  - 3 doigts qui glissent        : déplacer la vue quand on a zoomé
 *  - pincer                       : zoomer
 *  - 2 doigts qui glissent        : molette (défilement)
 *  - appui bref à 2 doigts        : clic droit
 * Mode "pavé tactile" (comme Moonlight) : le pointeur ne saute pas sous le doigt, il reproduit le
 *   mouvement du doigt ; lever puis reposer le doigt ne le déplace pas. Toucher = clic gauche,
 *   appui long (ou double-toucher) puis glisser = glisser-déposer.
 * Mode "tactile direct" : toucher = clic à cet endroit, glisser = glisser-déposer, appui long = clic droit.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class RemoteDesktopView(context: Context) : View(context), FrameListener {

    interface Callbacks {
        fun onViewSizeChanged(width: Int, height: Int)
        fun onMouse(x: Int, y: Int, flags: Int)
        fun onToggleKeyboard()
        fun onCommitText(text: String)
        fun onSpecialKey(vk: Int)
        fun onHardwareKey(event: KeyEvent): Boolean
    }

    var callbacks: Callbacks? = null

    /** Vitesse du pointeur en mode pavé tactile (1 = vitesse normale). */
    var pointerSpeed = 1f
    var pointerAcceleration = true
    var invertScroll = false
    var haptics = true

    var inputMode: InputMode = InputMode.TOUCHPAD
        set(value) {
            field = value
            invalidate()
        }

    // ------------------------------------------------------------------ image et curseur
    @Volatile private var bitmap: Bitmap? = null
    private var cursorBitmap: Bitmap? = null
    private var cursorHotX = 0
    private var cursorHotY = 0
    private var cursorVisible = true
    private var cursorX = 0f
    private var cursorY = 0f

    // ------------------------------------------------------------------ zoom / position
    private var zoom = 1f
    private var offX = 0f
    private var offY = 0f
    private var bottomInset = 0

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val cursorPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val arrowFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
    private val arrowStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK; style = Paint.Style.STROKE; strokeWidth = 1.2f * density; strokeJoin = Paint.Join.ROUND
    }
    private val arrowPath = Path()
    private val tmpRect = RectF()

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        setBackgroundColor(Color.BLACK)
    }

    // ------------------------------------------------------------------ FrameListener (thread natif)

    override fun onFramebufferChanged(bitmap: Bitmap?) {
        post { setFramebuffer(bitmap) }
    }

    override fun onFrameUpdated() {
        postInvalidateOnAnimation()
    }

    override fun onCursorChanged(cursor: Bitmap?, hotX: Int, hotY: Int, visible: Boolean) {
        post {
            cursorBitmap = cursor
            cursorHotX = hotX
            cursorHotY = hotY
            cursorVisible = visible
            invalidate()
        }
    }

    private fun setFramebuffer(newBitmap: Bitmap?) {
        val old = bitmap
        bitmap = newBitmap
        if (newBitmap != null && (old == null || old.width != newBitmap.width || old.height != newBitmap.height)) {
            if (old == null) {
                cursorX = newBitmap.width / 2f
                cursorY = newBitmap.height / 2f
            } else {
                cursorX = cursorX.coerceIn(0f, newBitmap.width - 1f)
                cursorY = cursorY.coerceIn(0f, newBitmap.height - 1f)
            }
            resetZoom()
        }
        invalidate()
    }

    // ------------------------------------------------------------------ transformations

    private fun baseScale(): Float {
        val b = bitmap ?: return 1f
        if (width == 0 || height == 0) return 1f
        return min(width.toFloat() / b.width, height.toFloat() / b.height)
    }

    private fun scale() = baseScale() * zoom

    fun resetZoom() {
        val b = bitmap ?: return
        zoom = 1f
        val s = scale()
        offX = (width - b.width * s) / 2f
        offY = (height - b.height * s) / 2f
        clampOffsets()
        invalidate()
    }

    private fun clampOffsets() {
        val b = bitmap ?: return
        val s = scale()
        val cw = b.width * s
        val ch = b.height * s
        val availH = (height - bottomInset).coerceAtLeast(1).toFloat()
        offX = if (cw <= width) (width - cw) / 2f else offX.coerceIn(width - cw, 0f)
        offY = if (ch <= availH) (availH - ch) / 2f else offY.coerceIn(availH - ch, 0f)
    }

    /** Hauteur cachée en bas (clavier + barre de touches) : la vue peut défiler au-dessus. */
    fun setBottomInset(px: Int) {
        if (px == bottomInset) return
        bottomInset = px
        clampOffsets()
        if (px > 0) ensureCursorVisible()
        invalidate()
    }

    private fun remoteX(sx: Float): Float {
        val b = bitmap ?: return 0f
        return ((sx - offX) / scale()).coerceIn(0f, b.width - 1f)
    }

    private fun remoteY(sy: Float): Float {
        val b = bitmap ?: return 0f
        return ((sy - offY) / scale()).coerceIn(0f, b.height - 1f)
    }

    private fun ensureCursorVisible() {
        if (bitmap == null) return
        val s = scale()
        val sx = offX + cursorX * s
        val sy = offY + cursorY * s
        val margin = 48 * density
        val availH = (height - bottomInset).toFloat()
        if (sx < margin) offX += margin - sx else if (sx > width - margin) offX -= sx - (width - margin)
        if (sy < margin) offY += margin - sy else if (sy > availH - margin) offY -= sy - (availH - margin)
        clampOffsets()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        resetZoom()
        if (w > 0 && h > 0) callbacks?.onViewSizeChanged(w, h)
    }

    // ------------------------------------------------------------------ dessin

    override fun onDraw(canvas: Canvas) {
        val b = bitmap ?: return
        val s = scale()
        canvas.save()
        canvas.translate(offX, offY)
        canvas.scale(s, s)
        bitmapPaint.isFilterBitmap = abs(s - 1f) > 0.001f
        canvas.drawBitmap(b, 0f, 0f, bitmapPaint)
        canvas.restore()
        if (cursorVisible) drawCursor(canvas, s)
    }

    private fun drawCursor(canvas: Canvas, s: Float) {
        val sx = offX + cursorX * s
        val sy = offY + cursorY * s
        val c = cursorBitmap
        if (c != null) {
            val f = max(s, density * 0.5f)
            tmpRect.set(sx - cursorHotX * f, sy - cursorHotY * f, sx + (c.width - cursorHotX) * f, sy + (c.height - cursorHotY) * f)
            canvas.drawBitmap(c, null, tmpRect, cursorPaint)
        } else {
            // Flèche par défaut
            val u = density
            arrowPath.reset()
            arrowPath.moveTo(sx, sy)
            arrowPath.lineTo(sx, sy + 17 * u)
            arrowPath.lineTo(sx + 4.2f * u, sy + 13.2f * u)
            arrowPath.lineTo(sx + 7.2f * u, sy + 19.5f * u)
            arrowPath.lineTo(sx + 9.8f * u, sy + 18.3f * u)
            arrowPath.lineTo(sx + 6.9f * u, sy + 12.2f * u)
            arrowPath.lineTo(sx + 12f * u, sy + 12.2f * u)
            arrowPath.close()
            canvas.drawPath(arrowPath, arrowFill)
            canvas.drawPath(arrowPath, arrowStroke)
        }
    }

    // ------------------------------------------------------------------ souris

    private var heldButton = 0

    private fun sendMouse(flags: Int) {
        callbacks?.onMouse(cursorX.toInt(), cursorY.toInt(), flags)
    }

    private fun moveCursorTo(rx: Float, ry: Float) {
        cursorX = rx
        cursorY = ry
        sendMouse(PTR_MOVE)
        invalidate()
    }

    private fun click(button: Int) {
        sendMouse(button or PTR_DOWN)
        sendMouse(button)
    }

    private fun press(button: Int) {
        heldButton = button
        sendMouse(button or PTR_DOWN)
    }

    private fun releaseHeldButton() {
        if (heldButton != 0) {
            sendMouse(heldButton)
            heldButton = 0
        }
    }

    private fun sendWheel(delta: Int, horizontal: Boolean = false) {
        var flags = if (horizontal) PTR_HWHEEL else PTR_WHEEL
        if (delta < 0) flags = flags or PTR_WHEEL_NEGATIVE
        sendMouse(flags or (delta and 0xFF))
    }

    private fun movePad(dx: Float, dy: Float) {
        val b = bitmap ?: return
        val dist = hypot(dx, dy)
        val accel = (if (pointerAcceleration) 1f + min(dist / (10 * density), 1.5f) else 1f) * pointerSpeed
        val s = scale()
        cursorX = (cursorX + dx * accel / s).coerceIn(0f, b.width - 1f)
        cursorY = (cursorY + dy * accel / s).coerceIn(0f, b.height - 1f)
        sendMouse(PTR_MOVE)
        ensureCursorVisible()
        invalidate()
    }

    // ------------------------------------------------------------------ gestes

    private enum class G { NONE, SINGLE, DRAG, PAD_MOVE, PAD_DRAG, TWO, SCROLL, PINCH, MULTI, PAN }

    private var gesture = G.NONE
    private var maxPointers = 0
    private var downTime = 0L
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var startFx = 0f
    private var startFy = 0f
    private var lastFx = 0f
    private var lastFy = 0f
    private var startSpan = 0f
    private var lastSpan = 0f
    private var scrollAccum = 0f
    private var longPressFired = false
    private var padTapArmed = false
    private var lastTapUpTime = 0L
    private var lastTapX = 0f
    private var lastTapY = 0f

    private val longPress = Runnable {
        if (gesture != G.SINGLE) return@Runnable
        longPressFired = true
        if (haptics) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        if (inputMode == InputMode.TOUCHPAD) {
            // Pavé tactile : appui long = on "attrape" (clic gauche maintenu) pour glisser-déposer.
            press(PTR_LBUTTON)
            gesture = G.PAD_DRAG
        } else {
            moveCursorTo(remoteX(downX), remoteY(downY))
            click(PTR_RBUTTON)
        }
    }

    private fun focalX(e: MotionEvent, skip: Int = -1): Float {
        var sum = 0f; var n = 0
        for (i in 0 until e.pointerCount) if (i != skip) { sum += e.getX(i); n++ }
        return if (n > 0) sum / n else 0f
    }

    private fun focalY(e: MotionEvent, skip: Int = -1): Float {
        var sum = 0f; var n = 0
        for (i in 0 until e.pointerCount) if (i != skip) { sum += e.getY(i); n++ }
        return if (n > 0) sum / n else 0f
    }

    private fun span(e: MotionEvent, skip: Int = -1): Float {
        val fx = focalX(e, skip)
        val fy = focalY(e, skip)
        var sum = 0f; var n = 0
        for (i in 0 until e.pointerCount) if (i != skip) { sum += hypot(e.getX(i) - fx, e.getY(i) - fy); n++ }
        return if (n > 0) sum / n else 0f
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (bitmap == null) return true
        if (e.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE) return handlePhysicalMouse(e)

        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!hasFocus()) requestFocus()
                gesture = G.SINGLE
                maxPointers = 1
                downTime = e.eventTime
                downX = e.x; downY = e.y; lastX = e.x; lastY = e.y
                longPressFired = false
                padTapArmed = inputMode == InputMode.TOUCHPAD && e.eventTime - lastTapUpTime < DOUBLE_TAP_MS
                postDelayed(longPress, LONG_PRESS_MS)
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                removeCallbacks(longPress)
                maxPointers = max(maxPointers, e.pointerCount)
                releaseHeldButton()
                startFx = focalX(e); startFy = focalY(e)
                lastFx = startFx; lastFy = startFy
                startSpan = span(e); lastSpan = startSpan
                scrollAccum = 0f
                gesture = if (e.pointerCount >= 3) G.MULTI else G.TWO
            }

            MotionEvent.ACTION_MOVE -> onMove(e)

            MotionEvent.ACTION_POINTER_UP -> {
                // On recale le point central sur les doigts restants pour éviter un saut.
                lastFx = focalX(e, e.actionIndex)
                lastFy = focalY(e, e.actionIndex)
                lastSpan = span(e, e.actionIndex)
                // Les doigts ne se lèvent jamais exactement ensemble : sans ce recalage,
                // un appui à 3 doigts serait pris pour un glissement.
                if (gesture == G.MULTI || gesture == G.TWO) {
                    startFx = lastFx; startFy = lastFy; startSpan = lastSpan
                }
            }

            MotionEvent.ACTION_UP -> {
                removeCallbacks(longPress)
                onUp(e)
                gesture = G.NONE
            }

            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPress)
                releaseHeldButton()
                gesture = G.NONE
            }
        }
        return true
    }

    private fun onMove(e: MotionEvent) {
        val multi = e.pointerCount >= 2
        val fx = if (multi) focalX(e) else e.x
        val fy = if (multi) focalY(e) else e.y
        val sp = if (multi) span(e) else 0f

        when (gesture) {
            G.SINGLE -> if (hypot(e.x - downX, e.y - downY) > touchSlop) {
                removeCallbacks(longPress)
                if (longPressFired) {
                    gesture = G.NONE
                } else if (inputMode == InputMode.TOUCH) {
                    gesture = G.DRAG
                    moveCursorTo(remoteX(downX), remoteY(downY))
                    press(PTR_LBUTTON)
                    moveCursorTo(remoteX(e.x), remoteY(e.y))
                } else {
                    gesture = if (padTapArmed) {
                        press(PTR_LBUTTON); G.PAD_DRAG
                    } else G.PAD_MOVE
                    movePad(e.x - lastX, e.y - lastY)
                }
            }

            G.DRAG -> moveCursorTo(remoteX(e.x), remoteY(e.y))

            G.PAD_MOVE, G.PAD_DRAG -> movePad(e.x - lastX, e.y - lastY)

            G.TWO -> if (multi) {
                if (abs(sp - startSpan) > PINCH_SLOP_DP * density) {
                    gesture = G.PINCH
                } else if (hypot(fx - startFx, fy - startFy) > touchSlop) {
                    gesture = G.SCROLL
                    if (inputMode == InputMode.TOUCH) moveCursorTo(remoteX(startFx), remoteY(startFy))
                }
            }

            G.SCROLL -> if (multi) {
                scrollAccum += fy - lastFy
                val step = SCROLL_STEP_DP * density
                val dir = if (invertScroll) -1 else 1
                while (abs(scrollAccum) >= step) {
                    if (scrollAccum > 0) {
                        sendWheel(dir * WHEEL_DELTA); scrollAccum -= step
                    } else {
                        sendWheel(-dir * WHEEL_DELTA); scrollAccum += step
                    }
                }
            }

            G.PINCH -> if (multi && lastSpan > 0f) {
                val s0 = scale()
                val rx = (lastFx - offX) / s0
                val ry = (lastFy - offY) / s0
                zoom = (zoom * sp / lastSpan).coerceIn(1f, MAX_ZOOM)
                val s1 = scale()
                offX = fx - rx * s1
                offY = fy - ry * s1
                clampOffsets()
                invalidate()
            }

            G.MULTI -> if (hypot(fx - startFx, fy - startFy) > touchSlop * 2) gesture = G.PAN

            G.PAN -> if (multi) {
                offX += fx - lastFx
                offY += fy - lastFy
                clampOffsets()
                invalidate()
            }

            G.NONE -> Unit
        }

        lastX = e.x; lastY = e.y
        if (multi) {
            lastFx = fx; lastFy = fy; lastSpan = sp
        }
    }

    private fun onUp(e: MotionEvent) {
        val duration = e.eventTime - downTime
        when {
            maxPointers >= 3 -> {
                if (gesture == G.MULTI && duration < MULTI_TAP_MS) callbacks?.onToggleKeyboard()
            }

            maxPointers == 2 -> {
                if (gesture == G.TWO && duration < TWO_TAP_MS) {
                    if (inputMode == InputMode.TOUCH) moveCursorTo(remoteX(startFx), remoteY(startFy))
                    click(PTR_RBUTTON)
                }
            }

            else -> when (gesture) {
                G.SINGLE -> if (!longPressFired) {
                    if (inputMode == InputMode.TOUCH) {
                        // Double-toucher : on reclique exactement au même endroit, sinon Windows
                        // ne reconnaît pas le double-clic à cause du léger décalage du doigt.
                        val sameSpot = e.eventTime - lastTapUpTime < DOUBLE_TAP_MS + 100 &&
                            hypot(e.x - lastTapX, e.y - lastTapY) < touchSlop * 2
                        if (!sameSpot) moveCursorTo(remoteX(e.x), remoteY(e.y))
                        click(PTR_LBUTTON)
                        lastTapUpTime = e.eventTime
                        lastTapX = e.x; lastTapY = e.y
                    } else {
                        click(PTR_LBUTTON)
                        lastTapUpTime = if (padTapArmed) 0L else e.eventTime
                    }
                }

                G.DRAG, G.PAD_DRAG -> releaseHeldButton()
                else -> Unit
            }
        }
        releaseHeldButton()
    }

    // ------------------------------------------------------------------ souris physique (USB, Bluetooth, DeX)

    private var mouseButtons = 0

    private fun handlePhysicalMouse(e: MotionEvent): Boolean {
        moveCursorTo(remoteX(e.x), remoteY(e.y))
        val buttons = e.buttonState
        fun sync(androidMask: Int, rdpButton: Int) {
            val wasDown = (mouseButtons and androidMask) != 0
            val isDown = (buttons and androidMask) != 0
            if (isDown && !wasDown) sendMouse(rdpButton or PTR_DOWN)
            if (!isDown && wasDown) sendMouse(rdpButton)
        }
        sync(MotionEvent.BUTTON_PRIMARY, PTR_LBUTTON)
        sync(MotionEvent.BUTTON_SECONDARY, PTR_RBUTTON)
        sync(MotionEvent.BUTTON_TERTIARY, PTR_MBUTTON)
        mouseButtons = buttons
        return true
    }

    override fun onGenericMotionEvent(e: MotionEvent): Boolean {
        if (bitmap != null && e.isFromSource(InputDevice.SOURCE_CLASS_POINTER)) {
            when (e.actionMasked) {
                MotionEvent.ACTION_HOVER_MOVE -> {
                    moveCursorTo(remoteX(e.x), remoteY(e.y)); return true
                }
                MotionEvent.ACTION_SCROLL -> {
                    val v = e.getAxisValue(MotionEvent.AXIS_VSCROLL)
                    val h = e.getAxisValue(MotionEvent.AXIS_HSCROLL)
                    if (v != 0f) sendWheel(if (v > 0) WHEEL_DELTA else -WHEEL_DELTA)
                    if (h != 0f) sendWheel(if (h > 0) WHEEL_DELTA else -WHEEL_DELTA, horizontal = true)
                    return true
                }
            }
        }
        return super.onGenericMotionEvent(e)
    }

    // ------------------------------------------------------------------ clavier

    override fun onCheckIsTextEditor() = true

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or
            EditorInfo.IME_FLAG_NO_FULLSCREEN or
            EditorInfo.IME_ACTION_NONE
        return RemoteInputConnection()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
        callbacks?.onHardwareKey(event) == true || super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        callbacks?.onHardwareKey(event) == true || super.onKeyUp(keyCode, event)

    override fun onKeyMultiple(keyCode: Int, repeatCount: Int, event: KeyEvent): Boolean =
        callbacks?.onHardwareKey(event) == true || super.onKeyMultiple(keyCode, repeatCount, event)

    /** Reçoit le texte du clavier virtuel et le renvoie tel quel à l'ordinateur. */
    private inner class RemoteInputConnection : BaseInputConnection(this@RemoteDesktopView, false) {
        private var composing = ""

        override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
            replaceComposing(text?.toString().orEmpty())
            composing = ""
            return true
        }

        override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean {
            val t = text?.toString().orEmpty()
            replaceComposing(t)
            composing = t
            return true
        }

        override fun finishComposingText(): Boolean {
            composing = ""
            return true
        }

        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
            repeat(beforeLength.coerceIn(0, 64)) { callbacks?.onSpecialKey(Vk.BACK) }
            repeat(afterLength.coerceIn(0, 64)) { callbacks?.onSpecialKey(Vk.DELETE) }
            return true
        }

        override fun sendKeyEvent(event: KeyEvent): Boolean {
            callbacks?.onHardwareKey(event)
            return true
        }

        override fun performEditorAction(actionCode: Int): Boolean {
            callbacks?.onSpecialKey(Vk.RETURN)
            return true
        }

        private fun replaceComposing(newText: String) {
            val old = composing
            val common = old.commonPrefixWith(newText).length
            repeat(old.length - common) { callbacks?.onSpecialKey(Vk.BACK) }
            val added = newText.substring(common)
            if (added.isNotEmpty()) callbacks?.onCommitText(added)
        }
    }

    companion object {
        // Drapeaux souris RDP (TS_POINTER_EVENT)
        const val PTR_WHEEL_NEGATIVE = 0x0100
        const val PTR_WHEEL = 0x0200
        const val PTR_HWHEEL = 0x0400
        const val PTR_MOVE = 0x0800
        const val PTR_LBUTTON = 0x1000
        const val PTR_RBUTTON = 0x2000
        const val PTR_MBUTTON = 0x4000
        const val PTR_DOWN = 0x8000
        const val WHEEL_DELTA = 120

        private const val LONG_PRESS_MS = 550L
        private const val DOUBLE_TAP_MS = 300L
        private const val MULTI_TAP_MS = 600L
        private const val TWO_TAP_MS = 350L
        private const val PINCH_SLOP_DP = 24f
        private const val SCROLL_STEP_DP = 28f
        private const val MAX_ZOOM = 5f
    }
}
