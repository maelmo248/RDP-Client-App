package com.example.rdpclient.rdp

import android.content.Context
import android.os.Build
import com.example.rdpclient.data.AppSettings
import com.example.rdpclient.data.AudioMode
import com.example.rdpclient.data.Device
import com.example.rdpclient.data.ResolutionMode
import kotlin.math.abs
import kotlin.math.roundToInt

/** Traduit un [Device] en arguments de ligne de commande FreeRDP (comme xfreerdp / aFreeRDP). */
object RdpArguments {

    private val SCALES = listOf(100, 125, 150, 175, 200, 250, 300)

    /** Taille du bureau distant à demander pour une zone d'affichage de [viewW] x [viewH] pixels. */
    fun desktopSize(device: Device, viewW: Int, viewH: Int): Pair<Int, Int> {
        if (device.resolutionMode == ResolutionMode.CUSTOM) {
            return normalize(device.customWidth, device.customHeight)
        }
        val factor = device.resolutionScale.coerceIn(25, 100) / 100f
        return normalize((viewW * factor).roundToInt(), (viewH * factor).roundToInt())
    }

    /** Le protocole impose une largeur paire et des tailles entre 200 et 8192 pixels. */
    private fun normalize(w: Int, h: Int): Pair<Int, Int> {
        val width = (w.coerceIn(200, 8192) / 4) * 4
        val height = (h.coerceIn(200, 8192) / 2) * 2
        return width to height
    }

    /** Mise à l'échelle Windows : valeur choisie, ou déduite de la densité de l'écran. */
    fun desktopScale(context: Context, device: Device): Int {
        if (device.desktopScale > 0) return device.desktopScale
        val effectiveDensity = context.resources.displayMetrics.density * device.resolutionScale / 100f
        val wanted = (effectiveDensity * 60f).roundToInt()
        return SCALES.minBy { abs(it - wanted) }
    }

    fun build(context: Context, device: Device, settings: AppSettings, width: Int, height: Int): Array<String> {
        val args = mutableListOf("RDPClient", "/gdi:sw")

        args += "/client-hostname:" + clientName(settings.clientName)
        args += "/v:" + device.host.trim()
        args += "/port:" + device.port

        if (device.username.isNotBlank()) args += "/u:" + device.username.trim()
        if (device.domain.isNotBlank()) args += "/d:" + device.domain.trim()
        if (device.password.isNotEmpty()) args += "/p:" + device.password

        args += "/size:${width}x$height"
        args += "/bpp:" + device.colorDepth
        val scale = desktopScale(context, device)
        if (scale != 100) args += "/scale-desktop:$scale"
        // Canal "Display Control" : permet de redimensionner le bureau à la rotation.
        args += "/disp"

        device.security.arg?.let { args += "/sec:$it" }
        if (device.adminSession) args += "/admin"
        if (device.ignoreCertificate) args += "/cert:ignore"

        args += "/network:auto"
        if (device.gfx) {
            args += if (LibFreeRdpInfo.hasH264) "/gfx:AVC444,AVC420,RFX,progressive" else "/gfx"
        }
        args += flag("wallpaper", device.wallpaper)
        args += flag("window-drag", device.windowDrag)
        args += flag("menu-anims", device.menuAnimations)
        args += flag("themes", device.themes)
        args += flag("fonts", device.fontSmoothing)
        args += flag("aero", device.desktopComposition)

        args += flag("clipboard", device.clipboard)
        when (device.audio) {
            AudioMode.LOCAL -> {
                args += "/audio-mode:0"
                args += "/sound"
            }
            AudioMode.REMOTE -> args += "/audio-mode:1"
            AudioMode.OFF -> args += "/audio-mode:2"
        }

        if (device.gatewayEnabled && device.gatewayHost.isNotBlank()) {
            val user = if (device.gatewaySameCredentials) device.username else device.gatewayUsername
            val domain = if (device.gatewaySameCredentials) device.domain else device.gatewayDomain
            val password = if (device.gatewaySameCredentials) device.password else device.gatewayPassword
            val gw = StringBuilder("/gateway:g:${device.gatewayHost.trim()}:${device.gatewayPort}")
            if (user.isNotBlank()) gw.append(",u:").append(user.trim())
            if (domain.isNotBlank()) gw.append(",d:").append(domain.trim())
            if (password.isNotEmpty()) gw.append(",p:").append(password)
            args += gw.toString()
        }

        if (settings.autoReconnect) args += "/auto-reconnect"
        args += "/kbd:unicode:on"
        args += "/log-level:WARN"
        return args.toTypedArray()
    }

    private fun flag(name: String, enabled: Boolean) = (if (enabled) "+" else "-") + name

    /** Nom du poste client vu par Windows (15 caractères max). */
    private fun clientName(custom: String): String {
        val clean = { s: String -> s.replace(Regex("[^A-Za-z0-9-]"), "") }
        if (clean(custom).isNotEmpty()) return clean(custom).take(15)
        return ("A-" + clean(Build.MODEL.orEmpty())).take(15).ifBlank { "Android" }
    }
}

/** Informations sur la bibliothèque native, sans planter si elle est absente. */
object LibFreeRdpInfo {
    val available: Boolean by lazy {
        runCatching { com.freerdp.freerdpcore.services.LibFreeRDP.isAvailable() }.getOrDefault(false)
    }
    val loadError: String? by lazy {
        runCatching { com.freerdp.freerdpcore.services.LibFreeRDP.getLoadError() }.getOrNull()
    }
    val version: String by lazy {
        if (available) com.freerdp.freerdpcore.services.LibFreeRDP.getNativeVersion() else ""
    }
    val hasH264: Boolean by lazy {
        available && runCatching { com.freerdp.freerdpcore.services.LibFreeRDP.hasH264() }.getOrDefault(false)
    }
}
