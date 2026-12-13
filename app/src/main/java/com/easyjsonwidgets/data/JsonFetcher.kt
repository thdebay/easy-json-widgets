package com.easyjsonwidgets.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.MalformedURLException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URISyntaxException
import java.net.UnknownHostException
import java.time.Instant
import javax.net.ssl.SSLException

/**
 * Causes d'échec d'une requête, chacune avec son message pour l'utilisateur.
 * Enregistrées avec les dernières valeurs des widgets : les noms courts
 * (@SerialName) ne dépendent pas du nom du paquet, qui peut encore changer.
 */
@Serializable
sealed interface FetchError {
    @Serializable @SerialName("invalid_url")
    data object InvalidUrl : FetchError

    /** Adresse du réseau local, sans l'autorisation d'Android 17 pour la joindre. */
    @Serializable @SerialName("local_network_denied")
    data object LocalNetworkDenied : FetchError

    @Serializable @SerialName("unknown_host")
    data object UnknownHost : FetchError

    @Serializable @SerialName("unreachable")
    data object Unreachable : FetchError

    @Serializable @SerialName("timeout")
    data object Timeout : FetchError

    @Serializable @SerialName("http")
    data class Http(val code: Int) : FetchError

    @Serializable @SerialName("tls")
    data object Tls : FetchError

    @Serializable @SerialName("not_json")
    data object NotJson : FetchError

    @Serializable @SerialName("too_large")
    data object TooLarge : FetchError

    @Serializable @SerialName("network")
    data class Network(val message: String?) : FetchError
}

sealed interface FetchResult {
    data class Success(val json: JsonElement, val fetchedAt: Instant) : FetchResult
    data class Failure(val error: FetchError) : FetchResult
}

/** Requête GET d'une source et lecture de sa réponse JSON. */
object JsonFetcher {
    /** Au-delà, la réponse n'est sans doute pas une API de valeurs : on refuse plutôt que d'épuiser la mémoire. */
    const val MAX_BYTES = 2 * 1024 * 1024
    private const val TIMEOUT_MS = 10_000

    /**
     * [localNetworkAllowed] : faux si l'app n'a pas l'accès au réseau local
     * (voir hasLocalNetworkAccess). Une adresse locale échoue alors tout de
     * suite, au lieu d'attendre la fin du délai.
     */
    suspend fun fetch(
        url: String,
        headers: List<Header>,
        localNetworkAllowed: Boolean = true,
    ): FetchResult = withContext(Dispatchers.IO) {
        try {
            val uri = URI(url)
            val host = uri.host ?: return@withContext FetchResult.Failure(FetchError.InvalidUrl)
            if (!localNetworkAllowed && isOnLocalNetwork(host)) {
                return@withContext FetchResult.Failure(FetchError.LocalNetworkDenied)
            }
            val connection = uri.toURL().openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.setRequestProperty("Accept", "application/json")
                headers.forEach { connection.setRequestProperty(it.name, it.value) }
                val code = connection.responseCode
                if (code !in 200..299) return@withContext FetchResult.Failure(FetchError.Http(code))
                val body = connection.inputStream.use { readAtMost(it, MAX_BYTES) }
                    ?: return@withContext FetchResult.Failure(FetchError.TooLarge)
                parseBody(body.decodeToString())
            } finally {
                connection.disconnect()
            }
        } catch (e: UnknownHostException) {
            FetchResult.Failure(FetchError.UnknownHost)
        } catch (e: SocketTimeoutException) {
            FetchResult.Failure(FetchError.Timeout)
        } catch (e: ConnectException) {
            FetchResult.Failure(FetchError.Unreachable)
        } catch (e: NoRouteToHostException) {
            FetchResult.Failure(FetchError.Unreachable)
        } catch (e: SSLException) {
            FetchResult.Failure(FetchError.Tls)
        } catch (e: MalformedURLException) {
            FetchResult.Failure(FetchError.InvalidUrl)
        } catch (e: URISyntaxException) {
            FetchResult.Failure(FetchError.InvalidUrl)
        } catch (e: IOException) {
            FetchResult.Failure(FetchError.Network(e.message))
        } catch (e: IllegalArgumentException) {
            // URL refusée par URI ou URL : ne devrait pas arriver après
            // normalizeUrl, mais une configuration peut venir d'ailleurs.
            FetchResult.Failure(FetchError.InvalidUrl)
        }
    }

    /** Lit le corps de la réponse ; une marque d'ordre des octets (BOM) en tête est tolérée. */
    internal fun parseBody(body: String): FetchResult {
        val json = try {
            Json.parseToJsonElement(body.removePrefix("\uFEFF"))
        } catch (e: IllegalArgumentException) {
            // SerializationException, levée sur un JSON invalide, en hérite.
            return FetchResult.Failure(FetchError.NotJson)
        }
        if (!hasOnlyValidLiterals(json)) return FetchResult.Failure(FetchError.NotJson)
        return FetchResult.Success(json, Instant.now())
    }

    /**
     * kotlinx.serialization accepte un mot sans guillemets comme valeur : une
     * page d'erreur HTML (`<html>…`) serait lue comme un texte valide. On
     * n'admet sans guillemets que ce que JSON autorise : nombres, true, false,
     * null.
     */
    private fun hasOnlyValidLiterals(element: JsonElement): Boolean = when (element) {
        is JsonObject -> element.values.all(::hasOnlyValidLiterals)
        is JsonArray -> element.all(::hasOnlyValidLiterals)
        is JsonPrimitive -> element.isString || element.content in jsonKeywords || jsonNumber.matches(element.content)
    }

    private val jsonKeywords = setOf("true", "false", "null")
    private val jsonNumber = Regex("""-?(0|[1-9]\d*)(\.\d+)?([eE][+-]?\d+)?""")

    /** Contenu de [input], ou null s'il dépasse [limit] octets. */
    private fun readAtMost(input: InputStream, limit: Int): ByteArray? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return output.toByteArray()
            if (output.size() + read > limit) return null
            output.write(buffer, 0, read)
        }
    }
}
