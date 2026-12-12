package app.aero.ui.screens

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.aero.AppContainer
import app.aero.R
import app.aero.data.Sky
import app.aero.ui.components.AppIconBadge
import app.aero.ui.components.GlassCard
import app.aero.ui.components.IconBadge
import app.aero.ui.components.PrimaryButton
import app.aero.ui.components.SecondaryButton
import app.aero.ui.components.SkyBackground
import app.aero.ui.theme.Aero
import app.aero.ui.theme.AeroType
import kotlinx.coroutines.launch

/**
 * First launch: what Aero does, then either the phone's location (approximate is enough)
 * or a city picked by hand. Also offers restoring a backup from another phone.
 */
@Composable
fun Onboarding(container: AppContainer, onChooseCity: () -> Unit, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun locateAndFinish() {
        busy = true
        error = null
        scope.launch {
            val place = container.locator.locate()
            busy = false
            if (place != null) {
                container.places.setCurrent(place)
                container.settings.update { it.copy(useLocation = true) }
                onDone()
            } else {
                error = "Couldn't find your location. Check that location is on, or choose a city instead."
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) locateAndFinish()
        else error = "No problem — choose a city instead. You can turn location on later in Settings."
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val r = container.backup.restore(uri)
            if (r.isSuccess) container.backup.restart() else error = "Couldn't restore: ${r.exceptionOrNull()?.message}"
        }
    }

    SkyBackground(sky = Sky.PartlyCloudy, isDay = true, dusk = 0.25f, animated = true, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(24.dp))
            AppIconBadge(96.dp)
            Spacer(Modifier.height(20.dp))
            Text("Welcome to Aero", style = AeroType.largeTitle, color = Color.White, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(
                "The sky, beautifully. Free forever — no ads, no account.",
                style = AeroType.body, color = Color.White.copy(alpha = 0.85f), textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(26.dp))
            GlassCard(Modifier.fillMaxWidth(), padding = 20.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Feature(R.drawable.ic_umbrella, "Rain in the next 2 hours", "Know exactly when it starts and stops — and whether to carry an umbrella.")
                    Feature(R.drawable.ic_air, "Air quality up front", "AQI and pollutants, with plain advice like \"wear a mask today\".")
                    Feature(R.drawable.ic_map, "Live rain radar", "Watch rain move across your region.")
                    Feature(R.drawable.ic_diary, "A quiet weather diary", "Aero remembers each day's weather, so you can look back.")
                }
            }
            Spacer(Modifier.height(24.dp))
            PrimaryButton(if (busy) "Finding you…" else "Use my location") {
                if (busy) return@PrimaryButton
                if (container.locator.hasPermission()) locateAndFinish()
                else permission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
            }
            Spacer(Modifier.height(10.dp))
            SecondaryButton("Choose a city", onClick = onChooseCity)
            Spacer(Modifier.height(4.dp))
            SecondaryButton("Restore from a backup") { restore.launch(arrayOf("*/*")) }
            error?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, style = AeroType.caption, color = Color.White, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Approximate location is enough. It never leaves your phone except to ask for the forecast.",
                style = AeroType.caption, color = Color.White.copy(alpha = 0.7f), textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun Feature(icon: Int, title: String, text: String) {
    val c = Aero.colors
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
        IconBadge(icon, c.accent)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = AeroType.bodyStrong, color = c.textPrimary)
            Text(text, style = AeroType.caption, color = c.textSecondary)
        }
    }
}
