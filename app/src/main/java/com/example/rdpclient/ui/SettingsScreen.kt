package com.example.rdpclient.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.rdpclient.R
import com.example.rdpclient.data.AppSettings
import com.example.rdpclient.data.OrientationMode
import com.example.rdpclient.data.ThemeMode
import com.example.rdpclient.rdp.LibFreeRdpInfo
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Ic(R.drawable.ic_arrow_back, "Retour") } },
                title = { Text("Paramètres") },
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
            Section("Souris (pavé tactile)") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Sensibilité", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(
                        "${settings.pointerSensitivity} %",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Slider(
                    value = settings.pointerSensitivity.toFloat(),
                    onValueChange = { v -> onChange { it.copy(pointerSensitivity = (v / 5f).roundToInt() * 5) } },
                    valueRange = 20f..200f,
                )
                Hint("Plus bas = le pointeur bouge moins pour un même mouvement du doigt. Réglage propre à l'appli : rien n'est modifié sur le PC.")
                SwitchRow(
                    "Accélération",
                    "Un geste rapide envoie le pointeur plus loin qu'un geste lent",
                    settings.pointerAcceleration,
                ) { v -> onChange { it.copy(pointerAcceleration = v) } }
                SwitchRow(
                    "Inverser le défilement",
                    "Sens de la molette lors du défilement à deux doigts",
                    settings.invertScroll,
                ) { v -> onChange { it.copy(invertScroll = v) } }
                SwitchRow(
                    "Vibrations",
                    "Vibration quand un appui long « attrape » pour glisser-déposer",
                    settings.haptics,
                ) { v -> onChange { it.copy(haptics = v) } }
            }

            Section("Affichage") {
                Label("Orientation par défaut")
                val choices = listOf(OrientationMode.AUTO, OrientationMode.PORTRAIT, OrientationMode.LANDSCAPE)
                Segmented(
                    options = choices.map { it.label },
                    selected = choices.indexOf(settings.defaultOrientation).coerceAtLeast(0),
                    onSelect = { i -> onChange { it.copy(defaultOrientation = choices[i]) } },
                )
                Hint("Utilisée par les ordinateurs dont l'orientation est sur « Défaut ». Le bouton de rotation reste disponible pendant la session.")
                SwitchRow(
                    "Garder l'écran allumé",
                    "Le téléphone ne se met pas en veille pendant une session",
                    settings.keepScreenOn,
                ) { v -> onChange { it.copy(keepScreenOn = v) } }
                Label("Thème de l'appli")
                Segmented(
                    options = ThemeMode.entries.map { it.label },
                    selected = settings.theme.ordinal,
                    onSelect = { i -> onChange { it.copy(theme = ThemeMode.entries[i]) } },
                )
            }

            Section("Connexion") {
                SwitchRow(
                    "Reconnexion automatique",
                    "Se reconnecte tout seul si le réseau coupe brièvement",
                    settings.autoReconnect,
                ) { v -> onChange { it.copy(autoReconnect = v) } }
                Field(
                    settings.clientName,
                    { v -> onChange { it.copy(clientName = v.take(15)) } },
                    "Nom de ce téléphone sur le PC",
                    supporting = "Laisse vide pour utiliser le nom du modèle (15 caractères max)",
                )
            }

            Section("À propos") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppLogo(48.dp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("RDP Client 0.2.0", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (LibFreeRdpInfo.available) "Moteur RDP : FreeRDP ${LibFreeRdpInfo.version}"
                            else "Moteur RDP : non installé (voir native/README.md)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Label("Gestes pendant une session")
                Hint(
                    "• 1 doigt : déplacer le pointeur, toucher = clic\n" +
                        "• Appui long puis glisser : glisser-déposer\n" +
                        "• 2 doigts : défiler, appui bref = clic droit\n" +
                        "• Pincer : zoomer, 3 doigts qui glissent : déplacer la vue\n" +
                        "• 3 ou 4 doigts (appui bref) : afficher / masquer le clavier"
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
