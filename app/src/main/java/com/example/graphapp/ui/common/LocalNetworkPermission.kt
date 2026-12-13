package com.example.graphapp.ui.common

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.example.graphapp.data.LOCAL_NETWORK_PERMISSION
import com.example.graphapp.data.hasLocalNetworkAccess

/**
 * Demande de l'accès au réseau local (Android 17 et suivants).
 *
 * Après deux refus, Android ne montre plus la demande : il ne reste que les
 * réglages de l'app, que [request] ouvre alors.
 */
@Stable
class LocalNetworkPermission internal constructor(
    private val blockedState: MutableState<Boolean>,
    private val launch: () -> Unit,
    private val openSettings: () -> Unit,
) {
    /** Vrai quand seuls les réglages de l'app permettent encore d'accorder l'accès. */
    val blocked: Boolean get() = blockedState.value

    /** Montre la demande, ou à défaut les réglages de l'app. */
    fun request() = if (blocked) openSettings() else launch()
}

/** [onResult] reçoit la réponse ; il est aussi appelé, avec vrai, si l'accès est déjà accordé. */
@Composable
fun rememberLocalNetworkPermission(onResult: (granted: Boolean) -> Unit): LocalNetworkPermission {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val blocked = rememberSaveable { mutableStateOf(false) }
    val currentOnResult by rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Refus sans explication à proposer : Android ne posera plus la question.
        blocked.value = !granted && activity?.shouldShowRequestPermissionRationale(LOCAL_NETWORK_PERMISSION) == false
        currentOnResult(granted)
    }
    return remember(context, launcher) {
        LocalNetworkPermission(
            blockedState = blocked,
            launch = {
                if (context.hasLocalNetworkAccess()) currentOnResult(true) else launcher.launch(LOCAL_NETWORK_PERMISSION)
            },
            openSettings = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            },
        )
    }
}
