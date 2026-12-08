package com.example.rdpclient.data

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Liste des ordinateurs enregistrés, stockée dans un petit fichier JSON privé à l'appli. */
class DeviceRepository(context: Context) {

    private val file = AtomicFile(File(context.filesDir, "devices.json"))
    private val _devices = MutableStateFlow(load())
    val devices: StateFlow<List<Device>> = _devices.asStateFlow()

    fun get(id: String): Device? = _devices.value.firstOrNull { it.id == id }

    fun upsert(device: Device) {
        _devices.update { list ->
            val index = list.indexOfFirst { it.id == device.id }
            if (index >= 0) list.toMutableList().apply { set(index, device) } else list + device
        }
        save()
    }

    fun delete(id: String) {
        _devices.update { list -> list.filterNot { it.id == id } }
        save()
    }

    fun markConnected(id: String) {
        val device = get(id) ?: return
        upsert(device.copy(lastConnected = System.currentTimeMillis()))
    }

    // ------------------------------------------------------------------ persistance

    private fun load(): List<Device> {
        return try {
            if (!file.baseFile.exists()) return emptyList()
            val array = JSONArray(String(file.readFully(), Charsets.UTF_8))
            (0 until array.length()).map { fromJson(array.getJSONObject(it)) }
        } catch (e: Exception) {
            Log.e(TAG, "Lecture de devices.json impossible", e)
            emptyList()
        }
    }

    @Synchronized
    private fun save() {
        val array = JSONArray()
        _devices.value.forEach { array.put(toJson(it)) }
        val stream = file.startWrite()
        try {
            stream.write(array.toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(stream)
        } catch (e: Exception) {
            file.failWrite(stream)
            Log.e(TAG, "Écriture de devices.json impossible", e)
        }
    }

    private fun toJson(d: Device) = JSONObject().apply {
        put("v", 2)
        put("id", d.id)
        put("name", d.name)
        put("host", d.host)
        put("port", d.port)
        put("username", d.username)
        put("password", SecretBox.encrypt(d.password))
        put("domain", d.domain)
        put("resolutionMode", d.resolutionMode.name)
        put("resolutionScale", d.resolutionScale)
        put("customWidth", d.customWidth)
        put("customHeight", d.customHeight)
        put("dynamicResolution", d.dynamicResolution)
        put("desktopScale", d.desktopScale)
        put("colorDepth", d.colorDepth)
        put("orientation", d.orientation.name)
        put("inputMode", d.inputMode.name)
        put("audio", d.audio.name)
        put("clipboard", d.clipboard)
        put("security", d.security.name)
        put("ignoreCertificate", d.ignoreCertificate)
        put("adminSession", d.adminSession)
        put("gfx", d.gfx)
        put("wallpaper", d.wallpaper)
        put("themes", d.themes)
        put("fontSmoothing", d.fontSmoothing)
        put("desktopComposition", d.desktopComposition)
        put("menuAnimations", d.menuAnimations)
        put("windowDrag", d.windowDrag)
        put("gatewayEnabled", d.gatewayEnabled)
        put("gatewayHost", d.gatewayHost)
        put("gatewayPort", d.gatewayPort)
        put("gatewaySameCredentials", d.gatewaySameCredentials)
        put("gatewayUsername", d.gatewayUsername)
        put("gatewayPassword", SecretBox.encrypt(d.gatewayPassword))
        put("gatewayDomain", d.gatewayDomain)
        put("lastConnected", d.lastConnected)
    }

    private fun fromJson(o: JSONObject): Device {
        val def = Device()
        return Device(
            id = o.optString("id", def.id),
            name = o.optString("name"),
            host = o.optString("host"),
            port = o.optInt("port", def.port),
            username = o.optString("username"),
            password = SecretBox.decrypt(o.optString("password")),
            domain = o.optString("domain"),
            resolutionMode = enumOf(o.optString("resolutionMode"), def.resolutionMode),
            resolutionScale = o.optInt("resolutionScale", def.resolutionScale),
            customWidth = o.optInt("customWidth", def.customWidth),
            customHeight = o.optInt("customHeight", def.customHeight),
            dynamicResolution = o.optBoolean("dynamicResolution", def.dynamicResolution),
            desktopScale = o.optInt("desktopScale", def.desktopScale),
            colorDepth = o.optInt("colorDepth", def.colorDepth),
            // Fichiers d'avant la v2 : "Auto" était la valeur par défaut, on la remplace par « Par défaut ».
            orientation = enumOf(o.optString("orientation"), def.orientation).let {
                if (!o.has("v") && it == OrientationMode.AUTO) OrientationMode.DEFAULT else it
            },
            inputMode = enumOf(o.optString("inputMode"), def.inputMode),
            audio = enumOf(o.optString("audio"), def.audio),
            clipboard = o.optBoolean("clipboard", def.clipboard),
            security = enumOf(o.optString("security"), def.security),
            ignoreCertificate = o.optBoolean("ignoreCertificate", def.ignoreCertificate),
            adminSession = o.optBoolean("adminSession", def.adminSession),
            gfx = o.optBoolean("gfx", def.gfx),
            wallpaper = o.optBoolean("wallpaper", def.wallpaper),
            themes = o.optBoolean("themes", def.themes),
            fontSmoothing = o.optBoolean("fontSmoothing", def.fontSmoothing),
            desktopComposition = o.optBoolean("desktopComposition", def.desktopComposition),
            menuAnimations = o.optBoolean("menuAnimations", def.menuAnimations),
            windowDrag = o.optBoolean("windowDrag", def.windowDrag),
            gatewayEnabled = o.optBoolean("gatewayEnabled", def.gatewayEnabled),
            gatewayHost = o.optString("gatewayHost"),
            gatewayPort = o.optInt("gatewayPort", def.gatewayPort),
            gatewaySameCredentials = o.optBoolean("gatewaySameCredentials", def.gatewaySameCredentials),
            gatewayUsername = o.optString("gatewayUsername"),
            gatewayPassword = SecretBox.decrypt(o.optString("gatewayPassword")),
            gatewayDomain = o.optString("gatewayDomain"),
            lastConnected = o.optLong("lastConnected", 0L),
        )
    }

    private inline fun <reified T : Enum<T>> enumOf(name: String, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: fallback

    private companion object {
        const val TAG = "DeviceRepository"
    }
}
