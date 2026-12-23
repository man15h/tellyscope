// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.tellyscope.adb.DeviceLink
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun App(model: Model) {
    // Another language redraws everything, and Arabic from right to left.
    val language = S.chosen
    val direction = if (S.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        key(language) { Screens(model) }
    }
}

@Composable
private fun Screens(model: Model) {
    Surface(Modifier.fillMaxSize()) {
        Box {
            LaunchedEffect(Unit) { if (model.link == null) model.connectSaved() }
            val link = model.link
            if (link == null || model.adding || model.connecting) {
                SetupScreen(model)
                SnackbarHost(model.snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
            } else {
                TvScreen(model, link)
                model.page?.let { TvPage(model, link, it) }
                // A remote and a gamepad keep their left on the left in every language.
                if (model.remoteOpen) CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { RemoteScreen(model, link) }
            }
            model.transfer?.let { t ->
                AlertDialog(
                    onDismissRequest = {},
                    title = { Text(t.title, maxLines = 2) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val f = t.fraction
                            if (f == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                            else LinearProgressIndicator({ f.coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
                            if (f != null) Text("${(f.coerceIn(0f, 1f) * 100).toInt()} %")
                        }
                    },
                    confirmButton = { TextButton(model::cancelTransfer) { Text(S("transfers_cancel")) } },
                )
            }
        }
    }
}

/** The screen behind one of ⋮'s items, over the TV's page. */
@Composable
private fun TvPage(model: Model, link: DeviceLink, page: Page) {
    val stats by link.stats.collectAsState()
    val name = model.nickname ?: stats?.model ?: link.host
    Surface(Modifier.fillMaxSize()) {
        when (page) {
            Page.History -> HistoryPage(model, name)
            Page.Access -> AccessPage(model, link, name)
            Page.Advanced -> AdvancedPage(model, link, name)
            Page.Settings -> SettingsPage(model)
            Page.Reset -> ResetPage(model, name)
        }
    }
}
