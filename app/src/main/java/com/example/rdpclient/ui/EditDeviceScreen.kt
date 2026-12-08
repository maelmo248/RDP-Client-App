package com.example.rdpclient.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.rdpclient.R
import com.example.rdpclient.data.AudioMode
import com.example.rdpclient.data.Device
import com.example.rdpclient.data.InputMode
import com.example.rdpclient.data.OrientationMode
import com.example.rdpclient.data.ResolutionMode
import com.example.rdpclient.data.SecurityMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditDeviceScreen(
    initial: Device,
    isNew: Boolean,
    onSave: (Device) -> Unit,
    onCancel: () -> Unit,
) {
    var d by remember { mutableStateOf(initial) }
    var portText by remember { mutableStateOf(initial.port.toString()) }
    var widthText by remember { mutableStateOf(initial.customWidth.toString()) }
    var heightText by remember { mutableStateOf(initial.customHeight.toString()) }
    var gwPortText by remember { mutableStateOf(initial.gatewayPort.toString()) }
    var showErrors by remember { mutableStateOf(false) }

    val port = portText.toIntOrNull()
    val hostError = d.host.isBlank()
    val portError = port == null || port !in 1..65535
    val cw = widthText.toIntOrNull()
    val ch = heightText.toIntOrNull()
    val sizeError = d.resolutionMode == ResolutionMode.CUSTOM &&
        (cw == null || ch == null || cw !in 200..8192 || ch !in 200..8192)
    val gwPort = gwPortText.toIntOrNull()
    val gwError = d.gatewayEnabled && (d.gatewayHost.isBlank() || gwPort == null || gwPort !in 1..65535)

    fun trySave() {
        if (hostError || portError || sizeError || gwError) {
            showErrors = true
            return
        }
        onSave(
            d.copy(
                name = d.name.trim(),
                host = d.host.trim(),
                port = port ?: 3389,
                customWidth = cw ?: d.customWidth,
                customHeight = ch ?: d.customHeight,
                gatewayPort = gwPort ?: d.gatewayPort,
            )
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onCancel) { Ic(R.drawable.ic_close, "Annuler") } },
                title = { Text(if (isNew) "Nouvel ordinateur" else "Modifier") },
                actions = {
                    TextButton(onClick = ::trySave) { Text("Enregistrer", fontWeight = FontWeight.SemiBold) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Section("Connexion") {
                Field(d.name, { d = d.copy(name = it) }, "Nom (ex. PC du bureau)")
                Field(
                    d.host, { d = d.copy(host = it) }, "Adresse IP ou nom d'hôte",
                    keyboardType = KeyboardType.Uri,
                    error = if (showErrors && hostError) "Adresse obligatoire" else null,
                )
                Field(
                    portText, { portText = it.filter(Char::isDigit).take(5) }, "Port",
                    keyboardType = KeyboardType.Number,
                    error = if (showErrors && portError) "Port entre 1 et 65535" else null,
                    supporting = "3389 par défaut",
                )
            }

            Section("Identifiants") {
                Field(d.username, { d = d.copy(username = it) }, "Nom d'utilisateur")
                PasswordField(d.password, { d = d.copy(password = it) }, "Mot de passe")
                Field(d.domain, { d = d.copy(domain = it) }, "Domaine (facultatif)")
                Hint("Laisse vide pour qu'on te les demande à chaque connexion. Le mot de passe est chiffré sur le téléphone.")
            }

            Section("Affichage") {
                Label("Résolution")
                Segmented(
                    options = listOf("Adaptée à l'écran", "Personnalisée"),
                    selected = if (d.resolutionMode == ResolutionMode.FIT_SCREEN) 0 else 1,
                    onSelect = { d = d.copy(resolutionMode = if (it == 0) ResolutionMode.FIT_SCREEN else ResolutionMode.CUSTOM) },
                )
                if (d.resolutionMode == ResolutionMode.FIT_SCREEN) {
                    Label("Netteté")
                    Chips(
                        options = listOf(100 to "Maximale", 75 to "Équilibrée", 50 to "Économe"),
                        selected = d.resolutionScale,
                        onSelect = { d = d.copy(resolutionScale = it) },
                    )
                    SwitchRow(
                        "Adapter le bureau à la rotation",
                        "Le bureau Windows passe en portrait ou en paysage avec le téléphone",
                        d.dynamicResolution,
                    ) { d = d.copy(dynamicResolution = it) }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Field(widthText, { widthText = it.filter(Char::isDigit).take(4) }, "Largeur",
                            keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
                        Text("×")
                        Field(heightText, { heightText = it.filter(Char::isDigit).take(4) }, "Hauteur",
                            keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
                    }
                    if (showErrors && sizeError) {
                        Text("Taille entre 200 et 8192 pixels", color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall)
                    }
                    Chips(
                        options = listOf("1280x720", "1600x900", "1920x1080", "2560x1440").map { it to it.replace("x", "×") },
                        selected = "${widthText}x$heightText",
                        onSelect = { val (w, h) = it.split("x"); widthText = w; heightText = h },
                    )
                }
                Label("Mise à l'échelle Windows")
                Chips(
                    options = listOf(0 to "Auto", 100 to "100 %", 125 to "125 %", 150 to "150 %", 175 to "175 %", 200 to "200 %", 250 to "250 %", 300 to "300 %"),
                    selected = d.desktopScale,
                    onSelect = { d = d.copy(desktopScale = it) },
                )
                Label("Couleurs")
                Segmented(
                    options = listOf("16 bits", "24 bits", "32 bits"),
                    selected = when (d.colorDepth) { 16 -> 0; 24 -> 1; else -> 2 },
                    onSelect = { d = d.copy(colorDepth = listOf(16, 24, 32)[it]) },
                )
                Label("Orientation au démarrage")
                Segmented(
                    options = OrientationMode.entries.map { if (it == OrientationMode.DEFAULT) "Défaut" else it.label },
                    selected = d.orientation.ordinal,
                    onSelect = { d = d.copy(orientation = OrientationMode.entries[it]) },
                )
                if (d.orientation == OrientationMode.DEFAULT) {
                    Hint("« Défaut » suit le réglage des Paramètres de l'appli.")
                }
            }

            Section("Contrôle") {
                Segmented(
                    options = InputMode.entries.map { it.label },
                    selected = d.inputMode.ordinal,
                    onSelect = { d = d.copy(inputMode = InputMode.entries[it]) },
                )
                Hint(
                    if (d.inputMode == InputMode.TOUCH)
                        "Touche l'écran pour cliquer à cet endroit, glisse pour sélectionner, appui long = clic droit."
                    else
                        "Comme Moonlight : le pointeur suit le mouvement du doigt, où qu'il soit posé. Touche pour cliquer, " +
                            "appui à 2 doigts = clic droit, appui long puis glisse = glisser-déposer."
                )
                if (d.inputMode == InputMode.TOUCHPAD) {
                    Hint("La sensibilité du pavé se règle dans les Paramètres de l'appli (roue dentée sur l'accueil).")
                }
                Hint("Dans les deux modes : 3 ou 4 doigts = clavier, 2 doigts = défilement, pincer = zoom.")
            }

            Section("Redirections") {
                Label("Son")
                Segmented(
                    options = AudioMode.entries.map { it.label },
                    selected = d.audio.ordinal,
                    onSelect = { d = d.copy(audio = AudioMode.entries[it]) },
                )
                SwitchRow("Presse-papiers partagé", "Copier-coller du texte entre le téléphone et l'ordinateur", d.clipboard) {
                    d = d.copy(clipboard = it)
                }
            }

            Section("Sécurité") {
                Label("Protocole de sécurité")
                Segmented(
                    options = SecurityMode.entries.map { it.label },
                    selected = d.security.ordinal,
                    onSelect = { d = d.copy(security = SecurityMode.entries[it]) },
                )
                SwitchRow(
                    "Accepter tous les certificats",
                    "Ne pas demander de confirmation pour le certificat de l'ordinateur (déconseillé hors réseau local)",
                    d.ignoreCertificate,
                ) { d = d.copy(ignoreCertificate = it) }
                SwitchRow("Session console (admin)", "Se connecter à la session console du serveur", d.adminSession) {
                    d = d.copy(adminSession = it)
                }
            }

            Expandable("Performances") {
                SwitchRow("Pipeline graphique moderne (GFX)", "Plus fluide sur Windows 8 et suivants", d.gfx) { d = d.copy(gfx = it) }
                SwitchRow("Fond d'écran", null, d.wallpaper) { d = d.copy(wallpaper = it) }
                SwitchRow("Thèmes visuels", null, d.themes) { d = d.copy(themes = it) }
                SwitchRow("Lissage des polices", null, d.fontSmoothing) { d = d.copy(fontSmoothing = it) }
                SwitchRow("Effets de transparence", null, d.desktopComposition) { d = d.copy(desktopComposition = it) }
                SwitchRow("Animations des menus", null, d.menuAnimations) { d = d.copy(menuAnimations = it) }
                SwitchRow("Contenu des fenêtres pendant le déplacement", null, d.windowDrag) { d = d.copy(windowDrag = it) }
            }

            Expandable("Passerelle Bureau à distance", initiallyOpen = d.gatewayEnabled) {
                SwitchRow("Utiliser une passerelle (RD Gateway)", "Pour se connecter depuis Internet via un serveur passerelle", d.gatewayEnabled) {
                    d = d.copy(gatewayEnabled = it)
                }
                if (d.gatewayEnabled) {
                    Field(
                        d.gatewayHost, { d = d.copy(gatewayHost = it) }, "Adresse de la passerelle",
                        keyboardType = KeyboardType.Uri,
                        error = if (showErrors && d.gatewayHost.isBlank()) "Adresse obligatoire" else null,
                    )
                    Field(
                        gwPortText, { gwPortText = it.filter(Char::isDigit).take(5) }, "Port",
                        keyboardType = KeyboardType.Number,
                        error = if (showErrors && (gwPort == null || gwPort !in 1..65535)) "Port invalide" else null,
                    )
                    SwitchRow("Mêmes identifiants que l'ordinateur", null, d.gatewaySameCredentials) {
                        d = d.copy(gatewaySameCredentials = it)
                    }
                    if (!d.gatewaySameCredentials) {
                        Field(d.gatewayUsername, { d = d.copy(gatewayUsername = it) }, "Utilisateur de la passerelle")
                        PasswordField(d.gatewayPassword, { d = d.copy(gatewayPassword = it) }, "Mot de passe de la passerelle")
                        Field(d.gatewayDomain, { d = d.copy(gatewayDomain = it) }, "Domaine (facultatif)")
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ---------------------------------------------------------------------- composants

@Composable
internal fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
        }
    }
}

@Composable
internal fun Expandable(title: String, initiallyOpen: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    var open by remember { mutableStateOf(initiallyOpen) }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { open = !open }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Ic(if (open) R.drawable.ic_expand_less else R.drawable.ic_expand_more)
        }
        AnimatedVisibility(open) {
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
            }
        }
    }
}

@Composable
internal fun Label(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
internal fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun Field(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    keyboardType: KeyboardType = KeyboardType.Text,
    error: String? = null,
    supporting: String? = null,
) {
    val message = error ?: supporting
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        isError = error != null,
        supportingText = if (message != null) {
            { Text(message) }
        } else null,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Next),
        modifier = modifier,
    )
}

@Composable
internal fun PasswordField(value: String, onValueChange: (String) -> Unit, label: String) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Ic(
                    if (visible) R.drawable.ic_visibility_off else R.drawable.ic_visibility,
                    if (visible) "Masquer" else "Afficher",
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
internal fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, label ->
            SegmentedButton(
                selected = i == selected,
                onClick = { onSelect(i) },
                shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
                label = { Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> Chips(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(
                selected = value == selected,
                onClick = { onSelect(value) },
                label = { Text(label) },
            )
        }
    }
}
