package dev.gymtracker.app.core.network

import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import dev.gymtracker.app.BuildConfig
import java.net.URI

/** Permissão de runtime do Android 17+ para acessar endereços da rede local. */
const val ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"

private const val ANDROID_17 = 37

/** Indica se o host é local (loopback, emulador ou faixa privada IPv4), exigindo [ACCESS_LOCAL_NETWORK]. */
fun isLocalNetworkHost(url: String): Boolean {
    val host = runCatching { URI(url).host }.getOrNull()?.lowercase() ?: return false
    if (host == "localhost") return true
    val octets = host.split('.').map { it.toIntOrNull() ?: return false }
    if (octets.size != 4 || octets.any { it !in 0..255 }) return false
    val (a, b) = octets
    return a == 10 || a == 127 || (a == 172 && b in 16..31) || (a == 192 && b == 168) || (a == 169 && b == 254)
}

/**
 * Pede [ACCESS_LOCAL_NETWORK] ao abrir o app quando a API configurada está na rede local
 * (caso do debug contra a API rodando na máquina). Sem efeito em Android < 17 ou API remota.
 */
@Composable
fun RequestLocalNetworkAccess(onResult: (granted: Boolean) -> Unit = {}) {
    if (Build.VERSION.SDK_INT < ANDROID_17 || !isLocalNetworkHost(BuildConfig.API_BASE_URL)) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), onResult)
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, ACCESS_LOCAL_NETWORK) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) launcher.launch(ACCESS_LOCAL_NETWORK)
    }
}
