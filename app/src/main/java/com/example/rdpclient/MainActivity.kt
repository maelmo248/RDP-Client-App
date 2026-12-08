package com.example.rdpclient

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.rdpclient.data.Device
import com.example.rdpclient.data.ThemeMode
import com.example.rdpclient.session.SessionActivity
import com.example.rdpclient.ui.DiscoveryScreen
import com.example.rdpclient.ui.EditDeviceScreen
import com.example.rdpclient.ui.HomeScreen
import com.example.rdpclient.ui.SettingsScreen
import com.example.rdpclient.ui.theme.RdpTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repo = (application as RdpApp).devices

        val settingsRepo = (application as RdpApp).settings

        setContent {
            val settings by settingsRepo.settings.collectAsStateWithLifecycle()
            val dark = when (settings.theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            RdpTheme(darkTheme = dark) {
                val devices by repo.devices.collectAsStateWithLifecycle()
                // "home", "settings", "discover", ou "edit:<id>" ("edit:" = nouvel ordinateur)
                var screen by rememberSaveable { mutableStateOf("home") }
                // Ordinateur pré-rempli depuis la recherche réseau
                var prefill by remember { mutableStateOf<Device?>(null) }

                BackHandler(enabled = screen != "home") { screen = "home" }

                AnimatedContent(
                    targetState = screen,
                    transitionSpec = {
                        val forward = targetState != "home"
                        (slideInHorizontally(tween(260)) { if (forward) it / 4 else -it / 4 } + fadeIn(tween(260)))
                            .togetherWith(slideOutHorizontally(tween(200)) { if (forward) -it / 4 else it / 4 } + fadeOut(tween(200)))
                    },
                    label = "nav",
                ) { target ->
                    when {
                        target == "discover" -> DiscoveryScreen(
                            savedDevices = devices,
                            onAdd = { host ->
                                prefill = Device(name = host.name.orEmpty(), host = host.ip)
                                screen = "edit:"
                            },
                            onConnect = { startActivity(SessionActivity.launchIntent(this@MainActivity, it.id)) },
                            onBack = { screen = "home" },
                        )

                        target == "settings" -> SettingsScreen(
                            settings = settings,
                            onChange = { settingsRepo.update(it) },
                            onBack = { screen = "home" },
                        )

                        target.startsWith("edit:") -> {
                            val id = target.removePrefix("edit:")
                            val initial = remember(target) {
                                if (id.isEmpty()) prefill ?: Device() else repo.get(id) ?: Device()
                            }
                            EditDeviceScreen(
                                initial = initial,
                                isNew = id.isEmpty(),
                                onSave = { d ->
                                    repo.upsert(d)
                                    screen = "home"
                                },
                                onCancel = { screen = "home" },
                            )
                        }

                        else -> HomeScreen(
                            devices = devices,
                            onConnect = { startActivity(SessionActivity.launchIntent(this@MainActivity, it.id)) },
                            onAdd = {
                                prefill = null
                                screen = "edit:"
                            },
                            onEdit = { screen = "edit:" + it.id },
                            onDuplicate = { d ->
                                repo.upsert(d.copy(id = Device().id, name = d.displayName + " (copie)", lastConnected = 0L))
                            },
                            onDelete = { repo.delete(it.id) },
                            onOpenSettings = { screen = "settings" },
                            onDiscover = { screen = "discover" },
                        )
                    }
                }
            }
        }
    }
}
