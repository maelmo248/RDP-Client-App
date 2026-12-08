package com.example.rdpclient.data

import java.util.UUID

enum class SecurityMode(val label: String, val arg: String?) {
    AUTO("Auto", null),
    NLA("NLA", "nla"),
    TLS("TLS", "tls"),
    RDP("RDP", "rdp"),
}

enum class ResolutionMode { FIT_SCREEN, CUSTOM }

enum class OrientationMode(val label: String) {
    /** Suit le réglage « Orientation par défaut » de l'application. */
    DEFAULT("Par défaut"),
    AUTO("Auto"),
    PORTRAIT("Portrait"),
    LANDSCAPE("Paysage"),
}

enum class InputMode(val label: String) {
    TOUCHPAD("Pavé tactile"),
    TOUCH("Tactile direct"),
}

enum class AudioMode(val label: String) {
    LOCAL("Téléphone"),
    REMOTE("Ordinateur"),
    OFF("Aucun"),
}

/** Un ordinateur enregistré. Le mot de passe est en clair en mémoire, chiffré sur le disque. */
data class Device(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val host: String = "",
    val port: Int = 3389,
    val username: String = "",
    val password: String = "",
    val domain: String = "",

    // Affichage
    val resolutionMode: ResolutionMode = ResolutionMode.FIT_SCREEN,
    /** En mode "adapté à l'écran" : pourcentage des pixels du téléphone (100, 75, 50). */
    val resolutionScale: Int = 100,
    val customWidth: Int = 1920,
    val customHeight: Int = 1080,
    /** Redimensionne le bureau distant quand le téléphone tourne. */
    val dynamicResolution: Boolean = true,
    /** Mise à l'échelle Windows en % ; 0 = automatique selon la densité de l'écran. */
    val desktopScale: Int = 0,
    val colorDepth: Int = 32,
    val orientation: OrientationMode = OrientationMode.DEFAULT,

    // Contrôle
    val inputMode: InputMode = InputMode.TOUCHPAD,

    // Redirections
    val audio: AudioMode = AudioMode.LOCAL,
    val clipboard: Boolean = true,

    // Sécurité
    val security: SecurityMode = SecurityMode.AUTO,
    val ignoreCertificate: Boolean = false,
    val adminSession: Boolean = false,

    // Performances
    val gfx: Boolean = true,
    val wallpaper: Boolean = false,
    val themes: Boolean = true,
    val fontSmoothing: Boolean = true,
    val desktopComposition: Boolean = false,
    val menuAnimations: Boolean = false,
    val windowDrag: Boolean = false,

    // Passerelle Bureau à distance (RD Gateway)
    val gatewayEnabled: Boolean = false,
    val gatewayHost: String = "",
    val gatewayPort: Int = 443,
    val gatewaySameCredentials: Boolean = true,
    val gatewayUsername: String = "",
    val gatewayPassword: String = "",
    val gatewayDomain: String = "",

    val lastConnected: Long = 0L,
) {
    val displayName: String get() = name.ifBlank { host }
    val address: String get() = if (port == 3389) host else "$host:$port"
}
