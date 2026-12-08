package com.example.rdpclient.session

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.rdpclient.RdpApp
import com.example.rdpclient.data.InputMode
import com.example.rdpclient.data.OrientationMode
import com.example.rdpclient.rdp.RdpSession
import com.example.rdpclient.rdp.SessionManager
import com.example.rdpclient.rdp.StickyMod
import com.example.rdpclient.rdp.UserPrompt
import com.example.rdpclient.rdp.Vk
import com.example.rdpclient.ui.theme.RdpTheme
import kotlinx.coroutines.launch

/** Écran plein écran d'une session de bureau à distance. */
class SessionActivity : ComponentActivity(), RemoteDesktopView.Callbacks, SessionActions {

    private lateinit var session: RdpSession
    private lateinit var desktop: RemoteDesktopView
    private val ui = SessionUiState()
    private val handler = Handler(Looper.getMainLooper())
    private var pendingSize: Pair<Int, Int>? = null

    // Android 13+ : autorisation d'afficher la notification « Connecté à … ».
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val rotationObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            ui.autoRotate = readAutoRotate()
        }
    }

    private val connectRunnable = Runnable {
        val (w, h) = pendingSize ?: return@Runnable
        if (session.state.value == RdpSession.State.IDLE) session.connect(w, h)
    }

    private val resizeRunnable = Runnable {
        val (w, h) = pendingSize ?: return@Runnable
        session.resize(w, h)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val device = intent.getStringExtra(EXTRA_DEVICE_ID)?.let { RdpApp.instance.devices.get(it) }
        if (device == null) {
            finish()
            return
        }

        val settings = RdpApp.instance.settings.settings.value
        if (settings.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        session = SessionManager.obtain(this, device)
        ui.orientationMode =
            if (device.orientation == OrientationMode.DEFAULT) settings.defaultOrientation else device.orientation
        ui.inputMode = device.inputMode
        ui.autoRotate = readAutoRotate()
        ui.isPortrait = resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        contentResolver.registerContentObserver(
            Settings.System.getUriFor(Settings.System.ACCELEROMETER_ROTATION), false, rotationObserver,
        )
        applyOrientation()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        desktop = RemoteDesktopView(this).apply {
            inputMode = device.inputMode
            pointerSpeed = settings.pointerSensitivity / 100f
            pointerAcceleration = settings.pointerAcceleration
            invertScroll = settings.invertScroll
            haptics = settings.haptics
            callbacks = this@SessionActivity
        }
        session.frameListener = desktop

        onBackPressedDispatcher.addCallback(this) {
            if (session.isActive) ui.showExitDialog = true else close()
        }

        setContent {
            RdpTheme(darkTheme = true) {
                SessionScreen(session = session, desktop = desktop, ui = ui, actions = this)
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                session.state.collect { state ->
                    if (state == RdpSession.State.DISCONNECTED) close()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (::session.isInitialized) session.setForeground(true)
    }

    override fun onStop() {
        super.onStop()
        if (::session.isInitialized) session.setForeground(false)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
            // Android n'autorise la lecture du presse-papiers qu'avec le focus.
            if (::session.isInitialized) session.pushLocalClipboard()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        ui.isPortrait = newConfig.orientation != Configuration.ORIENTATION_LANDSCAPE
        hideSystemBars()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Retour depuis la notification ou l'accueil : même ordinateur = on reprend simplement la session.
        val id = intent.getStringExtra(EXTRA_DEVICE_ID)
        if (::session.isInitialized && id != null && id != session.device.id) {
            setIntent(intent)
            recreate()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        if (!::session.isInitialized) return
        contentResolver.unregisterContentObserver(rotationObserver)
        if (session.frameListener === desktop) session.frameListener = null
        if (isFinishing) {
            session.disconnect()
            SessionManager.clearCurrent(session)
        }
    }

    // ------------------------------------------------------------------ fenêtre

    private fun hideSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun readAutoRotate(): Boolean =
        Settings.System.getInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1

    private fun applyOrientation() {
        requestedOrientation = when (ui.orientationMode) {
            // Suit le téléphone, en respectant le verrouillage de rotation du système.
            OrientationMode.AUTO, OrientationMode.DEFAULT -> ActivityInfo.SCREEN_ORIENTATION_FULL_USER
            OrientationMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            // Paysage forcé, même si la rotation automatique est désactivée.
            OrientationMode.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    // ------------------------------------------------------------------ SessionActions (UI)

    override fun toggleKeyboard() {
        val controller = WindowCompat.getInsetsController(window, desktop)
        if (ui.keyboardVisible) {
            controller.hide(WindowInsetsCompat.Type.ime())
        } else {
            desktop.requestFocus()
            controller.show(WindowInsetsCompat.Type.ime())
            getSystemService(InputMethodManager::class.java)?.showSoftInput(desktop, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    override fun quickRotate() {
        ui.orientationMode = if (ui.isPortrait) OrientationMode.LANDSCAPE else OrientationMode.PORTRAIT
        applyOrientation()
    }

    override fun cycleOrientation() {
        ui.orientationMode = when (ui.orientationMode) {
            OrientationMode.AUTO, OrientationMode.DEFAULT -> OrientationMode.PORTRAIT
            OrientationMode.PORTRAIT -> OrientationMode.LANDSCAPE
            OrientationMode.LANDSCAPE -> OrientationMode.AUTO
        }
        applyOrientation()
    }

    override fun toggleInputMode() {
        ui.inputMode = if (ui.inputMode == InputMode.TOUCH) InputMode.TOUCHPAD else InputMode.TOUCH
        desktop.inputMode = ui.inputMode
        // Le choix est mémorisé pour cet ordinateur.
        val repo = RdpApp.instance.devices
        repo.get(session.device.id)?.let { repo.upsert(it.copy(inputMode = ui.inputMode)) }
    }

    override fun resetZoom() = desktop.resetZoom()

    override fun sendCtrlAltDel() = session.sendCtrlAltDel()

    override fun sendShortcut(mods: Int, vk: Int) {
        if (vk == 0) session.tapVk(Vk.LWIN) else session.sendCombo(mods, vk)
    }

    override fun sendKey(vk: Int) {
        val mods = ui.stickyMods
        ui.stickyMods = 0
        session.sendCombo(mods, vk)
    }

    override fun toggleSticky(mod: Int) {
        if ((ui.stickyMods and mod) != 0) {
            // Deuxième appui : envoie la touche seule (ex. Win -> menu Démarrer).
            ui.stickyMods = ui.stickyMods and mod.inv()
            val vk = when (mod) {
                StickyMod.CTRL -> Vk.LCONTROL
                StickyMod.ALT -> Vk.LMENU
                StickyMod.SHIFT -> Vk.LSHIFT
                else -> Vk.LWIN
            }
            session.tapVk(vk)
        } else {
            ui.stickyMods = ui.stickyMods or mod
        }
    }

    override fun onImeChanged(visible: Boolean, hiddenBottomPx: Int) {
        ui.keyboardVisible = visible
        desktop.setBottomInset(hiddenBottomPx)
    }

    override fun answerCertificate(prompt: UserPrompt.Certificate, result: Int) {
        prompt.respond(result)
    }

    override fun answerCredentials(prompt: UserPrompt.Credentials, creds: UserPrompt.Creds?, remember: Boolean) {
        if (creds != null && remember && !prompt.gateway) {
            val repo = RdpApp.instance.devices
            repo.get(session.device.id)?.let {
                repo.upsert(it.copy(username = creds.username, domain = creds.domain, password = creds.password))
            }
        }
        prompt.respond(creds)
    }

    override fun disconnect() {
        ui.showExitDialog = false
        if (session.isActive) session.disconnect() else close()
    }

    override fun retry() {
        val id = session.device.id
        SessionManager.clearCurrent(session)
        finish()
        startActivity(launchIntent(this, id))
    }

    override fun close() {
        if (!isFinishing) finish()
    }

    // ------------------------------------------------------------------ RemoteDesktopView.Callbacks

    override fun onViewSizeChanged(width: Int, height: Int) {
        // Le clavier virtuel ne doit pas redimensionner le bureau distant.
        val previous = pendingSize
        if (ui.keyboardVisible && previous != null && previous.first == width) return
        pendingSize = width to height
        handler.removeCallbacks(connectRunnable)
        handler.removeCallbacks(resizeRunnable)
        if (session.state.value == RdpSession.State.IDLE) {
            // Petit délai : laisse le temps à une rotation forcée de s'appliquer avant de se connecter.
            handler.postDelayed(connectRunnable, 350)
        } else {
            handler.postDelayed(resizeRunnable, 600)
        }
    }

    override fun onMouse(x: Int, y: Int, flags: Int) = session.sendMouse(x, y, flags)

    override fun onToggleKeyboard() = toggleKeyboard()

    override fun onCommitText(text: String) {
        val mods = ui.stickyMods
        if (mods != 0) ui.stickyMods = 0
        session.typeText(text, mods)
    }

    override fun onSpecialKey(vk: Int) = sendKey(vk)

    override fun onHardwareKey(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (code in PASS_THROUGH_KEYS) return false

        if (event.action == KeyEvent.ACTION_MULTIPLE) {
            if (code == KeyEvent.KEYCODE_UNKNOWN) event.characters?.let { onCommitText(it) }
            return true
        }
        val down = event.action == KeyEvent.ACTION_DOWN
        val vk = Vk.fromAndroid(code)
        val shortcut = event.isCtrlPressed || event.isAltPressed || event.isMetaPressed

        // Caractère imprimable sans Ctrl/Alt/Win : envoyé en Unicode (respecte AZERTY, accents...).
        if (!shortcut && !Vk.isModifier(vk) && vk !in NON_TEXT_VKS) {
            val uc = event.unicodeChar
            if (uc != 0) {
                if ((uc and KeyCharacterMap.COMBINING_ACCENT) != 0) return true
                if (down) {
                    val mods = ui.stickyMods
                    val letterVk = if (uc < 0x10000) Vk.fromChar(uc.toChar()) else 0
                    if (mods != 0 && letterVk != 0) {
                        ui.stickyMods = 0
                        session.sendCombo(mods, letterVk)
                    } else {
                        onCommitText(String(Character.toChars(uc)))
                    }
                }
                return true
            }
        }

        if (vk == 0) return false
        if (down && ui.stickyMods != 0 && !Vk.isModifier(vk)) {
            sendKey(vk)
            return true
        }
        session.sendVk(vk, down)
        return true
    }

    companion object {
        private const val EXTRA_DEVICE_ID = "device_id"

        private val PASS_THROUGH_KEYS = setOf(
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE, KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_HOME,
            KeyEvent.KEYCODE_APP_SWITCH, KeyEvent.KEYCODE_CAMERA,
        )
        private val NON_TEXT_VKS = setOf(Vk.RETURN, Vk.TAB, Vk.BACK, Vk.ESCAPE, Vk.DELETE)

        fun launchIntent(context: Context, deviceId: String): Intent =
            Intent(context, SessionActivity::class.java)
                .putExtra(EXTRA_DEVICE_ID, deviceId)
                // Réutilise l'écran de session déjà ouvert au lieu d'en créer un second.
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
    }
}
