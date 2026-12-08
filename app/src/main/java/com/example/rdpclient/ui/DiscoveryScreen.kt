package com.example.rdpclient.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.rdpclient.R
import com.example.rdpclient.data.Device
import com.example.rdpclient.rdp.DiscoveredHost
import com.example.rdpclient.rdp.NetworkScanner

/** Recherche des PC avec le Bureau à distance activé sur le réseau Wi-Fi. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoveryScreen(
    savedDevices: List<Device>,
    onAdd: (DiscoveredHost) -> Unit,
    onConnect: (Device) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var scanKey by remember { mutableIntStateOf(0) }
    var scanning by remember { mutableStateOf(true) }
    var noWifi by remember { mutableStateOf(false) }
    var done by remember { mutableIntStateOf(0) }
    var total by remember { mutableIntStateOf(0) }
    val found = remember { mutableStateListOf<DiscoveredHost>() }

    LaunchedEffect(scanKey) {
        found.clear(); done = 0; total = 0; noWifi = false; scanning = true
        try {
            NetworkScanner.scan(
                context,
                onProgress = { d, t -> done = d; total = t },
                onFound = { h ->
                    found += h
                    found.sortBy { ip -> ip.ip.split('.').fold(0L) { acc, p -> acc * 256 + (p.toLongOrNull() ?: 0) } }
                },
            )
        } catch (_: NetworkScanner.NoLocalNetwork) {
            noWifi = true
        }
        scanning = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Ic(R.drawable.ic_arrow_back, "Retour") } },
                title = { Text("Rechercher sur le réseau") },
                actions = {
                    if (!scanning) TextButton(onClick = { scanKey++ }) { Text("Relancer") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (scanning) {
                LinearProgressIndicator(
                    progress = { if (total > 0) done.toFloat() / total else 0f },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
                Text(
                    if (total > 0) "Analyse du réseau… $done / $total adresses" else "Préparation…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            when {
                noWifi -> Message(
                    title = "Pas de Wi-Fi",
                    text = "Connecte le téléphone au même Wi-Fi que tes PC pour les rechercher.",
                    onRetry = { scanKey++ },
                )

                !scanning && found.isEmpty() -> Message(
                    title = "Aucun PC trouvé",
                    text = "Vérifie que le Bureau à distance est activé sur le PC " +
                        "(Paramètres > Système > Bureau à distance) et qu'il est sur le même réseau.",
                    onRetry = { scanKey++ },
                )

                else -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(found, key = { it.ip }) { host ->
                        val saved = savedDevices.firstOrNull { it.host.trim().equals(host.ip, true) || (host.name != null && it.host.trim().equals(host.name, true)) }
                        HostCard(host, saved, onAdd = { onAdd(host) }, onConnect = { saved?.let(onConnect) })
                    }
                    if (!scanning) {
                        item {
                            Text(
                                "Seuls les PC dont le Bureau à distance est activé (port 3389) apparaissent.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HostCard(host: DiscoveredHost, saved: Device?, onAdd: () -> Unit, onConnect: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) { Ic(R.drawable.ic_computer) }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    host.name ?: "PC sans nom",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(host.ip, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (saved != null) {
                    Text("Déjà enregistré : ${saved.displayName}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (saved != null) {
                FilledTonalButton(onClick = onConnect) { Text("Connexion") }
            } else {
                Button(onClick = onAdd) { Text("Ajouter") }
            }
        }
    }
}

@Composable
private fun Message(title: String, text: String, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Ic(R.drawable.ic_radar, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        Button(onClick = onRetry) { Text("Relancer la recherche") }
    }
}
