package com.example.graphapp.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

/*
 * Accès au réseau local.
 *
 * Depuis Android 17, une app qui cible l'API 37 doit obtenir l'autorisation
 * ACCESS_LOCAL_NETWORK (groupe « Appareils à proximité ») pour joindre une
 * adresse du réseau local. Sans elle, la connexion n'échoue pas : elle expire
 * au bout du délai, sans dire pourquoi. On regarde donc l'adresse avant la
 * requête, pour donner la vraie cause tout de suite.
 *
 * L'émulateur ne reproduit pas ce blocage : il atteint le réseau de
 * l'ordinateur par une traduction d'adresses (NAT). Tester sur un téléphone.
 */

/**
 * Manifest.permission.ACCESS_LOCAL_NETWORK, apparue avec l'API 37. Le texte
 * de la constante est recopié à la compilation : aucun risque sur les
 * Android plus anciens, qui ne la demandent jamais.
 */
@SuppressLint("InlinedApi")
const val LOCAL_NETWORK_PERMISSION = Manifest.permission.ACCESS_LOCAL_NETWORK

/** Vrai si l'app peut joindre le réseau local : autorisation accordée, ou Android antérieur à 17. */
fun Context.hasLocalNetworkAccess(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN ||
        checkSelfPermission(LOCAL_NETWORK_PERMISSION) == PackageManager.PERMISSION_GRANTED

/**
 * Vrai si [host] désigne une machine du réseau local. Résout le nom au
 * besoin (la résolution DNS reste permise sans autorisation) : à appeler
 * hors du fil principal. Lève UnknownHostException si le nom est inconnu.
 */
internal fun isOnLocalNetwork(host: String): Boolean {
    // Les noms .local sont résolus par mDNS, lui-même soumis à l'autorisation :
    // inutile d'essayer.
    if (host.lowercase().trimEnd('.').endsWith(".local")) return true
    return InetAddress.getAllByName(host).any { it.isOnLocalNetwork() }
}

/**
 * Adresse privée ou de lien local. La documentation d'Android ne donne pas la
 * liste des plages ; on retient celles des réseaux domestiques. La boucle
 * locale (127.0.0.1) désigne le téléphone lui-même, pas le réseau.
 */
internal fun InetAddress.isOnLocalNetwork(): Boolean = when (this) {
    is Inet4Address -> isSiteLocalAddress || isLinkLocalAddress
    // fe80::/10 (lien local), fec0::/10 (ancien site local), fc00::/7 (adresses locales uniques).
    is Inet6Address -> isLinkLocalAddress || isSiteLocalAddress || (address[0].toInt() and 0xFE) == 0xFC
    else -> false
}
