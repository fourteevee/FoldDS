package me.magnum.melonds.foldds.online

import android.content.Intent
import android.graphics.Color.TRANSPARENT
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.RadioButton
import androidx.compose.material.Scaffold
import androidx.compose.material.Text
import androidx.compose.material.TextFieldDefaults
import androidx.compose.material.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dagger.hilt.android.AndroidEntryPoint
import me.magnum.melonds.R
import me.magnum.melonds.ui.theme.MelonTheme
import javax.inject.Inject

/** Chooses the server that games use to go online, and explains how to bring a real DS to the same one */
@AndroidEntryPoint
class OnlinePlayActivity : AppCompatActivity() {

    @Inject
    lateinit var settings: OnlineSettingsRepository
    @Inject
    lateinit var localNetwork: LocalNetwork

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.light(TRANSPARENT, TRANSPARENT))
        super.onCreate(savedInstanceState)
        setContent {
            var server by remember { mutableStateOf(settings.server) }
            var customAddress by remember { mutableStateOf(settings.customAddress) }
            var isAccessAllowed by remember { mutableStateOf(localNetwork.isAccessAllowed()) }
            // It may have been allowed in the phone's settings
            LifecycleResumeEffect(Unit) {
                isAccessAllowed = localNetwork.isAccessAllowed()
                onPauseOrDispose { }
            }
            val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isAllowed ->
                isAccessAllowed = isAllowed
                // Android doesn't ask again after it was denied twice
                if (!isAllowed && !shouldShowRequestPermissionRationale(LocalNetwork.PERMISSION)) {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
                }
            }

            MelonTheme {
                OnlinePlayScreen(
                    server = server,
                    customAddress = customAddress,
                    isAccessAllowed = isAccessAllowed,
                    onServerChange = {
                        server = it
                        settings.server = it
                    },
                    onCustomAddressChange = {
                        customAddress = it
                        settings.customAddress = it
                    },
                    onAllowAccess = { permissionLauncher.launch(LocalNetwork.PERMISSION) },
                    onBack = ::finish,
                )
            }
        }
    }
}

@Composable
private fun OnlinePlayScreen(
    server: OnlineServer,
    customAddress: String,
    isAccessAllowed: Boolean,
    onServerChange: (OnlineServer) -> Unit,
    onCustomAddressChange: (String) -> Unit,
    onAllowAccess: () -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.online_play)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
                backgroundColor = MaterialTheme.colors.primary,
                contentColor = MaterialTheme.colors.onPrimary,
                windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
            )
        },
        backgroundColor = MaterialTheme.colors.surface,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).imePadding(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.online_introduction))

                if (!isAccessAllowed) {
                    Column(Modifier.fillMaxWidth().background(MaterialTheme.colors.secondary.copy(alpha = 0.15f), RoundedCornerShape(12.dp)).padding(16.dp)) {
                        Text(stringResource(R.string.online_permission))
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = onAllowAccess, colors = ButtonDefaults.buttonColors(backgroundColor = MaterialTheme.colors.secondary)) {
                            Text(stringResource(R.string.online_permission_allow))
                        }
                    }
                }

                SectionTitle(stringResource(R.string.online_server))
                Column(Modifier.selectableGroup()) {
                    OnlineServer.entries.forEach { option ->
                        ServerRow(option, isSelected = option == server, onSelect = { onServerChange(option) })
                        if (option == OnlineServer.CUSTOM && server == option) {
                            OutlinedTextField(
                                modifier = Modifier.fillMaxWidth().padding(start = 40.dp, bottom = 10.dp),
                                value = customAddress,
                                onValueChange = onCustomAddressChange,
                                label = { Text(stringResource(R.string.online_custom_address)) },
                                singleLine = true,
                                isError = customAddress.isNotEmpty() && Ipv4.parse(customAddress) == null,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                colors = TextFieldDefaults.outlinedTextFieldColors(
                                    cursorColor = MaterialTheme.colors.secondary,
                                    focusedBorderColor = MaterialTheme.colors.secondary,
                                    focusedLabelColor = MaterialTheme.colors.secondary,
                                ),
                            )
                        }
                    }
                }

                if (server != OnlineServer.NONE) {
                    SectionTitle(stringResource(R.string.online_real_ds))
                    Text(stringResource(R.string.online_real_ds_server))
                    when (server) {
                        OnlineServer.AUTOMATIC -> {
                            AddressRow(stringResource(R.string.online_explorers_games), OnlineServer.SKYTEMPLE.address.orEmpty())
                            AddressRow(stringResource(R.string.online_other_games), OnlineServer.KAERU.address.orEmpty())
                        }
                        OnlineServer.CUSTOM -> AddressRow(stringResource(R.string.online_all_games), customAddress.ifBlank { "–" })
                        else -> AddressRow(stringResource(R.string.online_all_games), server.address.orEmpty())
                    }
                    Text(stringResource(R.string.online_real_ds_network))
                    Text(stringResource(R.string.online_real_ds_play))
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text = text, style = MaterialTheme.typography.subtitle1, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun ServerRow(server: OnlineServer, isSelected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().selectable(selected = isSelected, role = Role.RadioButton, onClick = onSelect).padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = isSelected, onClick = null)
        Column(Modifier.weight(1f)) {
            Text(stringResource(server.title))
            Text(stringResource(server.description), style = MaterialTheme.typography.body2, color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun AddressRow(games: String, address: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(games, modifier = Modifier.weight(1f))
        Text(address, style = MaterialTheme.typography.h6)
    }
}
