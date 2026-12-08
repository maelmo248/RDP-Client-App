package com.example.rdpclient.rdp

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.example.rdpclient.RdpApp
import com.example.rdpclient.data.Device
import com.example.rdpclient.data.ResolutionMode
import com.example.rdpclient.session.SessionService
import com.freerdp.freerdpcore.services.LibFreeRDP
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.CompletableFuture
import kotlin.concurrent.thread

/** Demande faite à l'utilisateur pendant la connexion (le thread natif attend la réponse). */
sealed class UserPrompt {
    class Certificate(
        val host: String,
        val port: Long,
        val commonName: String,
        val subject: String,
        val issuer: String,
        val fingerprint: String,
        val changed: Boolean,
        val oldFingerprint: String?,
    ) : UserPrompt() {
        internal val answer = CompletableFuture<Int>()
        fun respond(result: Int) = answer.complete(result)
    }

    class Credentials(
        val gateway: Boolean,
        val username: String,
        val domain: String,
    ) : UserPrompt() {
        internal val answer = CompletableFuture<Creds?>()
        fun respond(creds: Creds?) = answer.complete(creds)
    }

    data class Creds(val username: String, val domain: String, val password: String)
}

/** Reçoit l'image et le curseur du bureau distant (appelé depuis le thread natif). */
interface FrameListener {
    fun onFramebufferChanged(bitmap: Bitmap?)
    fun onFrameUpdated()
    fun onCursorChanged(cursor: Bitmap?, hotX: Int, hotY: Int, visible: Boolean)
}

/** Une connexion RDP vers un ordinateur. */
class RdpSession(private val appContext: Context, val device: Device) {

    enum class State { IDLE, CONNECTING, CONNECTED, RECONNECTING, DISCONNECTED, FAILED }

    private val _state = MutableStateFlow(State.IDLE)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _prompt = MutableStateFlow<UserPrompt?>(null)
    val prompt: StateFlow<UserPrompt?> = _prompt.asStateFlow()

    /** Image du bureau distant ; écrite par FreeRDP, lue par la vue. */
    val bitmapLock = Any()
    @Volatile var bitmap: Bitmap? = null
        private set

    @Volatile var frameListener: FrameListener? = null
        set(value) {
            field = value
            value?.onFramebufferChanged(bitmap)
            value?.onCursorChanged(cursor, cursorHotX, cursorHotY, cursorVisible)
        }

    @Volatile private var cursor: Bitmap? = null
    @Volatile private var cursorHotX = 0
    @Volatile private var cursorHotY = 0
    @Volatile private var cursorVisible = true

    @Volatile private var instance = 0L
    @Volatile private var userCancelled = false
    @Volatile private var wasConnected = false
    private var lastRequestedSize: Pair<Int, Int>? = null
    private var lastClipboardFromRemote: String? = null
    private val main = Handler(Looper.getMainLooper())

    val isActive: Boolean
        get() = when (_state.value) {
            State.CONNECTING, State.CONNECTED, State.RECONNECTING -> true
            else -> false
        }

    // ------------------------------------------------------------------ cycle de vie

    /** Lance la connexion ; la taille de la zone d'affichage sert à choisir la résolution. */
    fun connect(viewWidth: Int, viewHeight: Int) {
        if (_state.value != State.IDLE) return
        if (!LibFreeRdpInfo.available) {
            fail(
                "Le moteur RDP (bibliothèques FreeRDP) n'est pas inclus dans cette version de l'appli.\n\n" +
                    "Récupère-les avec la commande python native/get-freerdp-libs.py (voir native/README.md), " +
                    "puis relance la compilation dans Android Studio."
            )
            return
        }
        if (device.host.isBlank()) {
            fail("Aucune adresse n'est renseignée pour cet appareil.")
            return
        }
        userCancelled = false
        val size = RdpArguments.desktopSize(device, viewWidth, viewHeight)
        lastRequestedSize = size
        _state.value = State.CONNECTING

        val inst = LibFreeRDP.newInstance(appContext)
        if (inst == 0L) {
            fail("Impossible d'initialiser FreeRDP.")
            return
        }
        instance = inst
        SessionManager.register(inst, this)

        val args = RdpArguments.build(appContext, device, RdpApp.instance.settings.settings.value, size.first, size.second)
        if (!LibFreeRDP.parseArguments(inst, args)) {
            fail("Paramètres de connexion refusés par FreeRDP.")
            release()
            return
        }
        if (!LibFreeRDP.connect(inst)) {
            fail("Impossible de démarrer la connexion.")
            release()
        }
    }

    fun disconnect() {
        userCancelled = true
        cancelPrompt()
        val inst = instance
        if (inst == 0L) {
            if (isActive || _state.value == State.IDLE) _state.value = State.DISCONNECTED
            return
        }
        LibFreeRDP.disconnect(inst)
    }

    /** Adapte le bureau distant à une nouvelle taille d'écran (rotation). */
    fun resize(viewWidth: Int, viewHeight: Int) {
        if (_state.value != State.CONNECTED) return
        if (!device.dynamicResolution || device.resolutionMode != ResolutionMode.FIT_SCREEN) return
        val size = RdpArguments.desktopSize(device, viewWidth, viewHeight)
        if (size == lastRequestedSize) return
        lastRequestedSize = size
        val inst = instance
        if (inst != 0L) LibFreeRDP.sendMonitorLayout(inst, size.first, size.second)
    }

    /** L'écran de session est-il visible ? En arrière-plan, l'image n'est plus recopiée (économie de batterie). */
    @Volatile private var visible = true

    fun setForeground(foreground: Boolean) {
        visible = foreground
        val inst = instance
        if (inst != 0L) LibFreeRDP.setForeground(inst, foreground)
        if (foreground && inst != 0L) {
            // De retour : on recopie l'image complète pour rattraper ce qui a changé entre-temps.
            synchronized(bitmapLock) {
                bitmap?.let { LibFreeRDP.updateGraphics(inst, it, 0, 0, it.width, it.height) }
            }
            frameListener?.onFrameUpdated()
        }
    }

    private fun fail(message: String) {
        _error.value = message
        _state.value = State.FAILED
    }

    private fun release() {
        val inst = instance
        if (inst == 0L) return
        instance = 0L
        cancelPrompt()
        main.post {
            stopClipboardWatch()
            SessionService.stop(appContext)
        }
        thread(name = "rdp-free") {
            try {
                LibFreeRDP.freeInstance(inst)
            } catch (t: Throwable) {
                Log.e(TAG, "freeInstance", t)
            }
            SessionManager.unregister(inst)
        }
    }

    private fun cancelPrompt() {
        when (val p = _prompt.value) {
            is UserPrompt.Certificate -> p.respond(LibFreeRDP.CERT_REJECT)
            is UserPrompt.Credentials -> p.respond(null)
            null -> Unit
        }
        _prompt.value = null
    }

    // ------------------------------------------------------------------ entrées

    private inline fun withInstance(block: (Long) -> Unit) {
        val inst = instance
        if (inst != 0L && _state.value == State.CONNECTED) block(inst)
    }

    fun sendMouse(x: Int, y: Int, flags: Int) = withInstance {
        LibFreeRDP.sendCursorEvent(it, x, y, flags)
    }

    fun sendVk(vk: Int, down: Boolean) = withInstance { LibFreeRDP.sendKeyEvent(it, vk, down) }

    fun tapVk(vk: Int) {
        sendVk(vk, true)
        sendVk(vk, false)
    }

    /** Envoie un caractère Unicode (toutes langues, accents, emoji). */
    fun sendCodePoint(codePoint: Int) = withInstance { inst ->
        val units = Character.toChars(codePoint)
        for (u in units) {
            LibFreeRDP.sendUnicodeKeyEvent(inst, u.code, true)
            LibFreeRDP.sendUnicodeKeyEvent(inst, u.code, false)
        }
    }

    /** Appuie une combinaison : modificateurs, touche, puis relâche dans l'ordre inverse. */
    fun sendCombo(stickyMods: Int, vk: Int) {
        val mods = modifierVks(stickyMods)
        mods.forEach { sendVk(it, true) }
        tapVk(vk)
        mods.asReversed().forEach { sendVk(it, false) }
    }

    /** Texte venant du clavier virtuel ; [stickyMods] = modificateurs activés dans la barre. */
    fun typeText(text: String, stickyMods: Int) {
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            i += Character.charCount(cp)
            when {
                cp == '\n'.code -> sendCombo(stickyMods, Vk.RETURN)
                cp == '\t'.code -> sendCombo(stickyMods, Vk.TAB)
                stickyMods != 0 && cp < 0x10000 && Vk.fromChar(cp.toChar()) != 0 ->
                    sendCombo(stickyMods, Vk.fromChar(cp.toChar()))
                else -> sendCodePoint(cp)
            }
        }
    }

    fun sendCtrlAltDel() {
        sendVk(Vk.LCONTROL, true)
        sendVk(Vk.LMENU, true)
        sendVk(Vk.DELETE, true)
        sendVk(Vk.DELETE, false)
        sendVk(Vk.LMENU, false)
        sendVk(Vk.LCONTROL, false)
    }

    private fun modifierVks(mods: Int) = buildList {
        if ((mods and StickyMod.CTRL) != 0) add(Vk.LCONTROL)
        if ((mods and StickyMod.ALT) != 0) add(Vk.LMENU)
        if ((mods and StickyMod.SHIFT) != 0) add(Vk.LSHIFT)
        if ((mods and StickyMod.WIN) != 0) add(Vk.LWIN)
    }

    /** Copie le presse-papiers du téléphone vers l'ordinateur. */
    fun pushLocalClipboard() {
        if (!device.clipboard) return
        val cm = appContext.getSystemService(ClipboardManager::class.java) ?: return
        val text = runCatching {
            cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(appContext)?.toString()
        }.getOrNull() ?: return
        if (text.isEmpty() || text == lastClipboardFromRemote || text == lastClipboardSent) return
        withInstance {
            if (LibFreeRDP.sendClipboardData(it, text)) lastClipboardSent = text
        }
    }

    private var lastClipboardSent: String? = null
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener { pushLocalClipboard() }
    private var watchingClipboard = false

    /** Envoie aussi au PC ce qui est copié sur le téléphone pendant la session. */
    private fun startClipboardWatch() {
        if (watchingClipboard || !device.clipboard) return
        appContext.getSystemService(ClipboardManager::class.java)?.addPrimaryClipChangedListener(clipListener)
        watchingClipboard = true
    }

    private fun stopClipboardWatch() {
        if (!watchingClipboard) return
        appContext.getSystemService(ClipboardManager::class.java)?.removePrimaryClipChangedListener(clipListener)
        watchingClipboard = false
    }

    // ------------------------------------------------------------------ callbacks natifs

    internal fun onConnectionSuccess() {
        wasConnected = true
        _error.value = null
        _state.value = State.CONNECTED
        main.post {
            RdpApp.instance.devices.markConnected(device.id)
            SessionService.start(appContext, device.id, device.displayName)
        }
        main.postDelayed({
            pushLocalClipboard()
            startClipboardWatch()
        }, 500)
    }

    internal fun onConnectionFailure() {
        if (userCancelled) {
            _state.value = State.DISCONNECTED
        } else {
            val detail = LibFreeRDP.getLastErrorString(instance).orEmpty()
            fail(describeError(detail, wasConnected))
        }
        release()
    }

    internal fun onDisconnected() {
        if (_state.value != State.FAILED) _state.value = State.DISCONNECTED
        release()
    }

    internal fun onReconnecting() {
        _state.value = State.RECONNECTING
    }

    internal fun onFramebufferSize(width: Int, height: Int, bpp: Int) {
        val config = if (bpp > 16) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565
        val newBitmap: Bitmap?
        synchronized(bitmapLock) {
            val current = bitmap
            if (current == null || current.width != width || current.height != height || current.config != config) {
                bitmap = Bitmap.createBitmap(width, height, config)
            }
            newBitmap = bitmap
        }
        frameListener?.onFramebufferChanged(newBitmap)
    }

    internal fun onGraphicsUpdate(x: Int, y: Int, width: Int, height: Int) {
        val inst = instance
        if (inst == 0L || !visible) return
        synchronized(bitmapLock) {
            bitmap?.let { LibFreeRDP.updateGraphics(inst, it, x, y, width, height) }
        }
        frameListener?.onFrameUpdated()
    }

    internal fun onAuthenticate(
        gateway: Boolean,
        username: StringBuilder,
        domain: StringBuilder,
        password: StringBuilder,
    ): Boolean {
        if (userCancelled) return false
        val request = UserPrompt.Credentials(gateway, username.toString(), domain.toString())
        _prompt.value = request
        val creds = runCatching { request.answer.get() }.getOrNull()
        if (_prompt.value === request) _prompt.value = null
        if (creds == null) {
            userCancelled = true
            return false
        }
        username.setLength(0); username.append(creds.username)
        domain.setLength(0); domain.append(creds.domain)
        password.setLength(0); password.append(creds.password)
        return true
    }

    internal fun onVerifyCertificate(
        host: String?, port: Long, commonName: String?, subject: String?, issuer: String?,
        fingerprint: String?, changed: Boolean, oldFingerprint: String?,
    ): Int {
        if (userCancelled) return LibFreeRDP.CERT_REJECT
        val request = UserPrompt.Certificate(
            host.orEmpty(), port, commonName.orEmpty(), subject.orEmpty(), issuer.orEmpty(),
            fingerprint.orEmpty(), changed, oldFingerprint,
        )
        _prompt.value = request
        val result = runCatching { request.answer.get() }.getOrDefault(LibFreeRDP.CERT_REJECT)
        if (_prompt.value === request) _prompt.value = null
        if (result == LibFreeRDP.CERT_REJECT) userCancelled = true
        return result
    }

    internal fun onRemoteClipboard(data: String?) {
        if (!device.clipboard || data.isNullOrEmpty()) return
        main.post {
            lastClipboardFromRemote = data
            lastClipboardSent = null
            val cm = appContext.getSystemService(ClipboardManager::class.java)
            val ok = runCatching { cm?.setPrimaryClip(ClipData.newPlainText("RDP", data)) }.isSuccess
            // Android 13+ affiche déjà sa propre confirmation de copie.
            if (ok && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                Toast.makeText(appContext, "Copié depuis le PC", Toast.LENGTH_SHORT).show()
            }
        }
    }

    internal fun onPointerSet(pixels: IntArray, width: Int, height: Int, hotX: Int, hotY: Int) {
        if (width <= 0 || height <= 0) return
        val bmp = runCatching { Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888) }.getOrNull()
        cursor = bmp
        cursorHotX = hotX
        cursorHotY = hotY
        cursorVisible = true
        frameListener?.onCursorChanged(bmp, hotX, hotY, true)
    }

    internal fun onPointerVisibility(visible: Boolean, resetToDefault: Boolean) {
        if (resetToDefault) cursor = null
        cursorVisible = visible
        frameListener?.onCursorChanged(cursor, cursorHotX, cursorHotY, visible)
    }

    private fun describeError(detail: String, wasConnected: Boolean): String {
        val d = detail.lowercase()
        val hint = when {
            "logon" in d || "password" in d || "credentials" in d || "authentication" in d ->
                "Identifiant ou mot de passe refusé."
            "dns" in d || "name" in d && "resolve" in d ->
                "Adresse introuvable. Vérifie le nom d'hôte ou l'adresse IP."
            "security" in d || "negotiat" in d || "tls" in d || "nla" in d ->
                "La négociation de sécurité a échoué. Essaie un autre mode de sécurité dans les options de l'appareil."
            "cancel" in d -> "Connexion annulée."
            wasConnected -> "La connexion avec l'ordinateur a été perdue."
            else -> "Impossible de joindre l'ordinateur. Vérifie l'adresse, le port, le réseau, " +
                "et que le Bureau à distance est activé sur l'ordinateur."
        }
        return if (detail.isBlank()) hint else "$hint\n\nDétail : $detail"
    }

    private companion object {
        const val TAG = "RdpSession"
    }
}
