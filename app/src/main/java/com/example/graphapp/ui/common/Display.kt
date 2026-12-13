package com.example.graphapp.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.example.graphapp.R
import com.example.graphapp.data.FetchError
import com.example.graphapp.data.ValueFormatter
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Composable
private fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

/** Mise en forme des valeurs dans la langue de l'utilisateur. */
@Composable
fun rememberValueFormatter(): ValueFormatter {
    val locale = currentLocale()
    val yes = stringResource(R.string.value_yes)
    val no = stringResource(R.string.value_no)
    return remember(locale, yes, no) { ValueFormatter(locale, yes, no) }
}

/** Heure courte dans la langue et le fuseau du téléphone (« 16:47 », « 4:47 PM »). */
@Composable
fun formatTime(instant: Instant): String {
    val locale = currentLocale()
    return remember(instant, locale) {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
            .withLocale(locale)
            .format(instant.atZone(ZoneId.systemDefault()))
    }
}

/** Message expliquant un échec de requête à l'utilisateur. */
@Composable
fun fetchErrorMessage(error: FetchError): String = when (error) {
    FetchError.InvalidUrl -> stringResource(R.string.error_invalid_url)
    FetchError.LocalNetworkDenied -> stringResource(R.string.error_local_network)
    FetchError.UnknownHost -> stringResource(R.string.error_unknown_host)
    FetchError.Unreachable -> stringResource(R.string.error_unreachable)
    FetchError.Timeout -> stringResource(R.string.error_timeout)
    is FetchError.Http -> stringResource(R.string.error_http, error.code)
    FetchError.Tls -> stringResource(R.string.error_tls)
    FetchError.NotJson -> stringResource(R.string.error_not_json)
    FetchError.TooLarge -> stringResource(R.string.error_too_large)
    is FetchError.Network ->
        error.message?.let { stringResource(R.string.error_network, it) }
            ?: stringResource(R.string.error_network_unknown)
}

/** Adresse d'une source sans le schéma, pour l'affichage (« 192.168.1.170:3000/api/latest »). */
fun displayUrl(url: String): String = url.substringAfter("://")
