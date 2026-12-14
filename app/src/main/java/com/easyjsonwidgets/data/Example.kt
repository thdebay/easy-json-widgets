package com.easyjsonwidgets.data

/**
 * Source proposée sur l'accueil vide (« Essayer avec un exemple ») : la météo
 * actuelle à Paris, par l'API publique et sans clé d'Open-Meteo. On peut ainsi
 * essayer l'app sans serveur à soi, et la revue du Play Store peut la tester.
 */
const val EXAMPLE_SOURCE_URL =
    "https://api.open-meteo.com/v1/forecast?latitude=48.8566&longitude=2.3522" +
        "&current=temperature_2m,apparent_temperature,relative_humidity_2m,wind_speed_10m"
