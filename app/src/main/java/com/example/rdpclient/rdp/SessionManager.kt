package com.example.rdpclient.rdp

import android.content.Context
import com.example.rdpclient.data.Device
import com.freerdp.freerdpcore.services.LibFreeRDP
import java.util.concurrent.ConcurrentHashMap

/**
 * Aiguille les événements natifs vers la bonne session, et garde la session active
 * en vie si l'écran de session est recréé.
 */
object SessionManager : LibFreeRDP.Callbacks {

    private val sessions = ConcurrentHashMap<Long, RdpSession>()

    /** Session actuellement affichée (une seule à la fois dans cette version). */
    @Volatile var current: RdpSession? = null
        private set

    init {
        if (LibFreeRdpInfo.available) LibFreeRDP.setCallbacks(this)
    }

    /** Réutilise la session en cours pour cet appareil, sinon en crée une nouvelle. */
    fun obtain(context: Context, device: Device): RdpSession {
        current?.let { existing ->
            if (existing.device.id == device.id && existing.isActive) return existing
            if (existing.isActive) existing.disconnect()
        }
        return RdpSession(context.applicationContext, device).also { current = it }
    }

    fun clearCurrent(session: RdpSession) {
        if (current === session) current = null
    }

    internal fun register(inst: Long, session: RdpSession) {
        sessions[inst] = session
    }

    internal fun unregister(inst: Long) {
        sessions.remove(inst)
    }

    private fun s(inst: Long): RdpSession? = sessions[inst]

    override fun onPreConnect(inst: Long) = Unit
    override fun onConnectionSuccess(inst: Long) { s(inst)?.onConnectionSuccess() }
    override fun onConnectionFailure(inst: Long) { s(inst)?.onConnectionFailure() }
    override fun onDisconnecting(inst: Long) = Unit
    override fun onDisconnected(inst: Long) { s(inst)?.onDisconnected() }
    override fun onReconnecting(inst: Long) { s(inst)?.onReconnecting() }

    override fun onSettingsChanged(inst: Long, width: Int, height: Int, bpp: Int) {
        s(inst)?.onFramebufferSize(width, height, bpp)
    }

    override fun onGraphicsResize(inst: Long, width: Int, height: Int, bpp: Int) {
        s(inst)?.onFramebufferSize(width, height, bpp)
    }

    override fun onGraphicsUpdate(inst: Long, x: Int, y: Int, width: Int, height: Int) {
        s(inst)?.onGraphicsUpdate(x, y, width, height)
    }

    override fun onAuthenticate(
        inst: Long, gateway: Boolean, username: StringBuilder, domain: StringBuilder, password: StringBuilder,
    ): Boolean = s(inst)?.onAuthenticate(gateway, username, domain, password) ?: false

    override fun onVerifyCertificate(
        inst: Long, host: String?, port: Long, commonName: String?, subject: String?, issuer: String?,
        fingerprint: String?, changed: Boolean, oldFingerprint: String?, flags: Long,
    ): Int = s(inst)?.onVerifyCertificate(
        host, port, commonName, subject, issuer, fingerprint, changed, oldFingerprint,
    ) ?: LibFreeRDP.CERT_REJECT

    override fun onRemoteClipboardChanged(inst: Long, data: String?) { s(inst)?.onRemoteClipboard(data) }

    override fun onPointerSet(inst: Long, pixels: IntArray, width: Int, height: Int, hotX: Int, hotY: Int) {
        s(inst)?.onPointerSet(pixels, width, height, hotX, hotY)
    }

    override fun onPointerSetNull(inst: Long) { s(inst)?.onPointerVisibility(visible = false, resetToDefault = false) }
    override fun onPointerSetDefault(inst: Long) { s(inst)?.onPointerVisibility(visible = true, resetToDefault = true) }
}
