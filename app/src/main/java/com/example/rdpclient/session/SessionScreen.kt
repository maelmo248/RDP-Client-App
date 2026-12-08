package com.example.rdpclient.session

import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.rdpclient.R
import com.example.rdpclient.data.InputMode
import com.example.rdpclient.data.OrientationMode
import com.example.rdpclient.rdp.RdpSession
import com.example.rdpclient.rdp.StickyMod
import com.example.rdpclient.rdp.UserPrompt
import com.example.rdpclient.rdp.Vk
import com.example.rdpclient.ui.AppLogo
import com.example.rdpclient.ui.Ic
import com.freerdp.freerdpcore.services.LibFreeRDP

/** État de l'interface de session (observé par Compose). */
class SessionUiState {
    var orientationMode by mutableStateOf(OrientationMode.AUTO)
    var autoRotate by mutableStateOf(true)
    var isPortrait by mutableStateOf(true)
    var inputMode by mutableStateOf(InputMode.TOUCH)
    var stickyMods by mutableIntStateOf(0)
    var keyboardVisible by mutableStateOf(false)
    var showExitDialog by mutableStateOf(false)
    var toolbarOpen by mutableStateOf(false)
}

interface SessionActions {
    fun toggleKeyboard()
    fun quickRotate()
    fun cycleOrientation()
    fun toggleInputMode()
    fun resetZoom()
    fun sendCtrlAltDel()
    /** Combinaison de touches ; vk = 0 envoie la touche Windows seule. */
    fun sendShortcut(mods: Int, vk: Int)
    fun sendKey(vk: Int)
    fun toggleSticky(mod: Int)
    fun onImeChanged(visible: Boolean, hiddenBottomPx: Int)
    fun answerCertificate(prompt: UserPrompt.Certificate, result: Int)
    fun answerCredentials(prompt: UserPrompt.Credentials, creds: UserPrompt.Creds?, remember: Boolean)
    fun disconnect()
    fun retry()
    fun close()
}

private val BarColor = Color(0xE61A2030)
private val KeyColor = Color(0xFF2A3245)
private val KeyActiveColor = Color(0xFF2563EB)

@Composable
fun SessionScreen(session: RdpSession, desktop: View, ui: SessionUiState, actions: SessionActions) {
    val state by session.state.collectAsStateWithLifecycle()
    val error by session.error.collectAsStateWithLifecycle()
    val prompt by session.prompt.collectAsStateWithLifecycle()

    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)
    val imeVisible = imeBottom > 0
    var keysBarHeight by remember { mutableIntStateOf(0) }
    val showKeysBar = imeVisible && state == RdpSession.State.CONNECTED

    LaunchedEffect(imeBottom, keysBarHeight, showKeysBar) {
        actions.onImeChanged(imeVisible, if (imeVisible) imeBottom + (if (showKeysBar) keysBarHeight else 0) else 0)
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = { desktop }, modifier = Modifier.fillMaxSize())

        if (state == RdpSession.State.CONNECTED || state == RdpSession.State.RECONNECTING) {
            SessionToolbar(
                ui = ui,
                actions = actions,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.displayCutout)
                    .padding(top = 6.dp),
            )
        }

        if (showKeysBar) {
            ExtraKeysBar(
                ui = ui,
                actions = actions,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = with(density) { imeBottom.toDp() })
                    .onSizeChanged { keysBarHeight = it.height },
            )
        }

        when (state) {
            RdpSession.State.IDLE, RdpSession.State.CONNECTING ->
                ConnectingOverlay(session.device.displayName, session.device.address, actions::disconnect)

            RdpSession.State.RECONNECTING -> Surface(
                color = BarColor,
                contentColor = Color.White,
                shape = RoundedCornerShape(50),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Row(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Reconnexion…")
                }
            }

            RdpSession.State.FAILED -> AlertDialog(
                onDismissRequest = {},
                icon = { Ic(R.drawable.ic_warning) },
                title = { Text("Connexion impossible") },
                text = { Text(error ?: "Erreur inconnue.") },
                confirmButton = { TextButton(onClick = actions::retry) { Text("Réessayer") } },
                dismissButton = { TextButton(onClick = actions::close) { Text("Fermer") } },
            )

            else -> Unit
        }

        when (val p = prompt) {
            is UserPrompt.Certificate -> CertificateDialog(p, actions)
            is UserPrompt.Credentials -> CredentialsDialog(p, session.device.username, actions)
            null -> Unit
        }

        if (ui.showExitDialog) {
            AlertDialog(
                onDismissRequest = { ui.showExitDialog = false },
                icon = { Ic(R.drawable.ic_power) },
                title = { Text("Se déconnecter ?") },
                text = { Text("La session sur « ${session.device.displayName} » sera fermée sur ce téléphone. Tes applications restent ouvertes sur l'ordinateur.") },
                confirmButton = { TextButton(onClick = actions::disconnect) { Text("Déconnecter") } },
                dismissButton = { TextButton(onClick = { ui.showExitDialog = false }) { Text("Annuler") } },
            )
        }
    }
}

// ---------------------------------------------------------------------- barre d'outils

@Composable
private fun SessionToolbar(ui: SessionUiState, actions: SessionActions, modifier: Modifier) {
    val showQuickRotate = !ui.autoRotate || ui.orientationMode != OrientationMode.AUTO
    Surface(
        modifier = modifier,
        color = BarColor,
        contentColor = Color.White,
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 4.dp,
    ) {
        AnimatedContent(
            targetState = ui.toolbarOpen,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "toolbar",
        ) { open ->
            if (!open) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SmallIconButton(R.drawable.ic_expand_more, "Afficher la barre d'outils") { ui.toolbarOpen = true }
                    if (showQuickRotate) {
                        SmallIconButton(
                            if (ui.isPortrait) R.drawable.ic_landscape else R.drawable.ic_portrait,
                            if (ui.isPortrait) "Passer en paysage" else "Passer en portrait",
                        ) { actions.quickRotate() }
                    }
                    SmallIconButton(R.drawable.ic_keyboard, "Clavier") { actions.toggleKeyboard() }
                }
            } else {
                Row(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ToolButton(R.drawable.ic_keyboard, "Clavier") { actions.toggleKeyboard() }
                    ToolButton(
                        when (ui.orientationMode) {
                            OrientationMode.AUTO, OrientationMode.DEFAULT -> R.drawable.ic_screen_rotation
                            OrientationMode.PORTRAIT -> R.drawable.ic_portrait
                            OrientationMode.LANDSCAPE -> R.drawable.ic_landscape
                        },
                        ui.orientationMode.label,
                    ) { actions.cycleOrientation() }
                    ToolButton(
                        if (ui.inputMode == InputMode.TOUCH) R.drawable.ic_touch else R.drawable.ic_mouse,
                        if (ui.inputMode == InputMode.TOUCH) "Tactile" else "Pavé",
                    ) { actions.toggleInputMode() }
                    ToolButton(R.drawable.ic_fit, "Ajuster") { actions.resetZoom() }
                    ShortcutsButton(actions)
                    ToolButton(R.drawable.ic_power, "Quitter") { ui.showExitDialog = true }
                    ToolButton(R.drawable.ic_expand_less, "Réduire") { ui.toolbarOpen = false }
                }
            }
        }
    }
}

@Composable
private fun SmallIconButton(icon: Int, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(width = 44.dp, height = 36.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Ic(icon, description, Modifier.size(20.dp))
    }
}

@Composable
private fun ToolButton(icon: Int, label: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .width(62.dp)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Ic(icon, label, Modifier.size(22.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = 11.sp, maxLines = 1)
    }
}

/** Raccourcis Windows utiles, sans passer par le clavier. */
private val SHORTCUTS = listOf(
    Triple("Copier", "Ctrl+C", StickyMod.CTRL to Vk.KEY_A + ('C' - 'A')),
    Triple("Coller", "Ctrl+V", StickyMod.CTRL to Vk.KEY_A + ('V' - 'A')),
    Triple("Couper", "Ctrl+X", StickyMod.CTRL to Vk.KEY_A + ('X' - 'A')),
    Triple("Tout sélectionner", "Ctrl+A", StickyMod.CTRL to Vk.KEY_A),
    Triple("Annuler", "Ctrl+Z", StickyMod.CTRL to Vk.KEY_A + ('Z' - 'A')),
    Triple("Menu Démarrer", "Win", StickyMod.WIN to 0),
    Triple("Changer de fenêtre", "Alt+Tab", StickyMod.ALT to Vk.TAB),
    Triple("Afficher le bureau", "Win+D", StickyMod.WIN to Vk.KEY_A + ('D' - 'A')),
    Triple("Explorateur de fichiers", "Win+E", StickyMod.WIN to Vk.KEY_A + ('E' - 'A')),
    Triple("Capture d'écran", "Win+Maj+S", (StickyMod.WIN or StickyMod.SHIFT) to Vk.KEY_A + ('S' - 'A')),
    Triple("Gestionnaire des tâches", "Ctrl+Maj+Échap", (StickyMod.CTRL or StickyMod.SHIFT) to Vk.ESCAPE),
    Triple("Écran de sécurité", "Ctrl+Alt+Suppr", (StickyMod.CTRL or StickyMod.ALT) to Vk.DELETE),
)

@Composable
private fun ShortcutsButton(actions: SessionActions) {
    var open by remember { mutableStateOf(false) }
    Box {
        ToolButton(R.drawable.ic_bolt, "Raccourcis") { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            SHORTCUTS.forEach { (label, keys, combo) ->
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(label, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(16.dp))
                            Text(keys, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    onClick = {
                        open = false
                        actions.sendShortcut(combo.first, combo.second)
                    },
                )
            }
        }
    }
}

@Composable
private fun ToolTextButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .width(62.dp)
            .height(50.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 11.sp, lineHeight = 13.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
    }
}

// ---------------------------------------------------------------------- touches supplémentaires

@Composable
private fun ExtraKeysBar(ui: SessionUiState, actions: SessionActions, modifier: Modifier) {
    Surface(modifier = modifier.fillMaxWidth(), color = Color(0xFF151A26), contentColor = Color.White) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Key("Copier") { actions.sendShortcut(StickyMod.CTRL, Vk.KEY_A + ('C' - 'A')) }
            Key("Coller") { actions.sendShortcut(StickyMod.CTRL, Vk.KEY_A + ('V' - 'A')) }
            Key("Échap") { actions.sendKey(Vk.ESCAPE) }
            Key("Tab") { actions.sendKey(Vk.TAB) }
            Sticky("Ctrl", StickyMod.CTRL, ui, actions)
            Sticky("Alt", StickyMod.ALT, ui, actions)
            Sticky("Maj", StickyMod.SHIFT, ui, actions)
            Sticky("Win", StickyMod.WIN, ui, actions)
            Key("←") { actions.sendKey(Vk.LEFT) }
            Key("↑") { actions.sendKey(Vk.UP) }
            Key("↓") { actions.sendKey(Vk.DOWN) }
            Key("→") { actions.sendKey(Vk.RIGHT) }
            Key("Suppr") { actions.sendKey(Vk.DELETE) }
            Key("Début") { actions.sendKey(Vk.HOME) }
            Key("Fin") { actions.sendKey(Vk.END) }
            Key("Pg↑") { actions.sendKey(Vk.PRIOR) }
            Key("Pg↓") { actions.sendKey(Vk.NEXT) }
            for (i in 1..12) Key("F$i") { actions.sendKey(Vk.F1 + i - 1) }
            Key("Impr") { actions.sendKey(Vk.SNAPSHOT) }
        }
    }
}

@Composable
private fun Key(label: String, active: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) KeyActiveColor else KeyColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun Sticky(label: String, mod: Int, ui: SessionUiState, actions: SessionActions) {
    Key(label, active = (ui.stickyMods and mod) != 0) { actions.toggleSticky(mod) }
}

// ---------------------------------------------------------------------- connexion

@Composable
private fun ConnectingOverlay(name: String, address: String, onCancel: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF0E1320))
            .clickable(enabled = false) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            AppLogo(72.dp)
            Spacer(Modifier.height(28.dp))
            Text("Connexion à $name", style = MaterialTheme.typography.titleLarge, color = Color.White, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Text(address, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFA9B2C3))
            Spacer(Modifier.height(28.dp))
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(28.dp))
            OutlinedButton(onClick = onCancel) { Text("Annuler") }
        }
    }
}

@Composable
private fun CertificateDialog(p: UserPrompt.Certificate, actions: SessionActions) {
    AlertDialog(
        onDismissRequest = {},
        icon = { Ic(R.drawable.ic_warning) },
        title = { Text(if (p.changed) "Le certificat a changé !" else "Vérifier l'ordinateur") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (p.changed)
                        "Le certificat de cet ordinateur n'est plus le même que lors de la dernière connexion. " +
                            "Si tu n'as rien changé sur le PC, quelqu'un pourrait intercepter la connexion."
                    else
                        "L'identité de cet ordinateur ne peut pas être vérifiée automatiquement (normal pour un PC personnel)."
                )
                CertLine("Ordinateur", "${p.host}:${p.port}")
                if (p.commonName.isNotBlank()) CertLine("Délivré à", p.commonName)
                if (p.issuer.isNotBlank()) CertLine("Émetteur", p.issuer)
                CertLine("Empreinte", p.fingerprint, mono = true)
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = { actions.answerCertificate(p, LibFreeRDP.CERT_ACCEPT_PERMANENTLY) }) {
                    Text("Toujours faire confiance")
                }
                TextButton(onClick = { actions.answerCertificate(p, LibFreeRDP.CERT_ACCEPT_TEMPORARILY) }) {
                    Text("Accepter cette fois")
                }
                TextButton(onClick = { actions.answerCertificate(p, LibFreeRDP.CERT_REJECT) }) {
                    Text("Refuser", color = MaterialTheme.colorScheme.error)
                }
            }
        },
    )
}

@Composable
private fun CertLine(label: String, value: String, mono: Boolean = false) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
        )
    }
}

@Composable
private fun CredentialsDialog(p: UserPrompt.Credentials, defaultUser: String, actions: SessionActions) {
    var user by remember(p) { mutableStateOf(p.username.ifBlank { defaultUser }) }
    var domain by remember(p) { mutableStateOf(p.domain) }
    var password by remember(p) { mutableStateOf("") }
    var save by remember(p) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = {},
        title = { Text(if (p.gateway) "Identifiants de la passerelle" else "Identifiants Windows") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(user, { user = it }, label = { Text("Utilisateur") }, singleLine = true)
                OutlinedTextField(
                    password, { password = it },
                    label = { Text("Mot de passe") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                OutlinedTextField(domain, { domain = it }, label = { Text("Domaine (facultatif)") }, singleLine = true)
                if (!p.gateway) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { save = !save }) {
                        Checkbox(checked = save, onCheckedChange = { save = it })
                        Text("Mémoriser sur ce téléphone")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { actions.answerCredentials(p, UserPrompt.Creds(user.trim(), domain.trim(), password), save) },
                enabled = user.isNotBlank(),
            ) { Text("Se connecter") }
        },
        dismissButton = {
            TextButton(onClick = { actions.answerCredentials(p, null, false) }) { Text("Annuler") }
        },
    )
}
