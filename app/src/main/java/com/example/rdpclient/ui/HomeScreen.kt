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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.rdpclient.R
import com.example.rdpclient.data.Device
import com.example.rdpclient.rdp.LibFreeRdpInfo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    devices: List<Device>,
    onConnect: (Device) -> Unit,
    onAdd: () -> Unit,
    onEdit: (Device) -> Unit,
    onDuplicate: (Device) -> Unit,
    onDelete: (Device) -> Unit,
    onOpenSettings: () -> Unit,
    onDiscover: () -> Unit,
) {
    var toDelete by remember { mutableStateOf<Device?>(null) }
    val sorted = remember(devices) {
        devices.sortedWith(compareByDescending<Device> { it.lastConnected }.thenBy { it.displayName.lowercase() })
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppLogo(34.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("RDP Client", fontWeight = FontWeight.SemiBold)
                    }
                },
                actions = {
                    IconButton(onClick = onDiscover) { Ic(R.drawable.ic_radar, "Rechercher sur le réseau") }
                    IconButton(onClick = onOpenSettings) { Ic(R.drawable.ic_settings, "Paramètres") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            if (devices.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = onAdd,
                    icon = { Ic(R.drawable.ic_add) },
                    text = { Text("Ajouter") },
                )
            }
        },
    ) { padding ->
        if (devices.isEmpty()) {
            EmptyState(Modifier.padding(padding), onAdd, onDiscover)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!LibFreeRdpInfo.available) {
                    item { EngineWarning() }
                }
                item {
                    Text(
                        text = if (devices.size == 1) "1 ordinateur" else "${devices.size} ordinateurs",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 2.dp),
                    )
                }
                items(sorted, key = { it.id }) { device ->
                    DeviceCard(
                        device = device,
                        onClick = { onConnect(device) },
                        onEdit = { onEdit(device) },
                        onDuplicate = { onDuplicate(device) },
                        onDelete = { toDelete = device },
                    )
                }
            }
        }
    }

    toDelete?.let { device ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            icon = { Ic(R.drawable.ic_delete) },
            title = { Text("Supprimer « ${device.displayName} » ?") },
            text = { Text("L'appareil et son mot de passe enregistré seront effacés de ce téléphone.") },
            confirmButton = {
                TextButton(onClick = { onDelete(device); toDelete = null }) {
                    Text("Supprimer", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Annuler") } },
        )
    }

}

@Composable
private fun DeviceCard(
    device: Device,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(46.dp),
            ) {
                Box(contentAlignment = Alignment.Center) { Ic(R.drawable.ic_computer) }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    device.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    device.address,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (device.username.isNotBlank()) {
                    Text(
                        if (device.domain.isNotBlank()) "${device.domain}\\${device.username}" else device.username,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box {
                IconButton(onClick = { menu = true }) { Ic(R.drawable.ic_more_vert, "Options") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Se connecter") },
                        leadingIcon = { Ic(R.drawable.ic_play) },
                        onClick = { menu = false; onClick() },
                    )
                    DropdownMenuItem(
                        text = { Text("Modifier") },
                        leadingIcon = { Ic(R.drawable.ic_edit) },
                        onClick = { menu = false; onEdit() },
                    )
                    DropdownMenuItem(
                        text = { Text("Dupliquer") },
                        leadingIcon = { Ic(R.drawable.ic_copy) },
                        onClick = { menu = false; onDuplicate() },
                    )
                    DropdownMenuItem(
                        text = { Text("Supprimer", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Ic(R.drawable.ic_delete, tint = MaterialTheme.colorScheme.error) },
                        onClick = { menu = false; onDelete() },
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyState(modifier: Modifier, onAdd: () -> Unit, onDiscover: () -> Unit) {
    Column(
        modifier = modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AppLogo(96.dp)
        Spacer(Modifier.height(24.dp))
        Text("Aucun ordinateur enregistré", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(
            "Ajoute un PC avec le Bureau à distance activé pour t'y connecter depuis ce téléphone.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onAdd) {
            Ic(R.drawable.ic_add)
            Spacer(Modifier.width(8.dp))
            Text("Ajouter un ordinateur")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onDiscover) {
            Ic(R.drawable.ic_radar)
            Spacer(Modifier.width(8.dp))
            Text("Rechercher sur le réseau")
        }
        if (!LibFreeRdpInfo.available) {
            Spacer(Modifier.height(32.dp))
            EngineWarning()
        }
    }
}

@Composable
private fun EngineWarning() {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Ic(R.drawable.ic_warning)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Moteur RDP non installé", fontWeight = FontWeight.SemiBold)
                Text(
                    "Les bibliothèques FreeRDP ne sont pas encore dans l'appli : l'interface fonctionne, " +
                        "mais la connexion est impossible. Voir native/README.md pour les compiler.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
