# Publication sur le Play Store

Ce qui est prêt dans le dépôt, ce qui reste à faire dans la Play Console, et
les réponses à donner aux questionnaires.

## Ce qui est prêt

| Élément | Emplacement |
|---|---|
| Icône de l'app (adaptative, avec version monochrome pour les icônes à thème) | `app/src/main/res/drawable/ic_launcher_*.xml` |
| Fiche en français et en anglais : nom, descriptions, notes de version | `fastlane/metadata/android/<langue>/*.txt` |
| Icône 512 × 512, bannière 1024 × 500, 4 captures 1080 × 1920 par langue | `fastlane/metadata/android/<langue>/images/` |
| Politique de confidentialité, en français et en anglais | `docs/privacy.md` |
| Signature de la version release par une clé d'envoi | `app/build.gradle.kts`, fichier `keystore.properties` |
| Script qui régénère les images | `tools/store/make_graphics.py` |

Le dossier `fastlane/metadata/android/` suit le format lu par l'outil Fastlane
(envoi automatique au Play Store) et par F-Droid, qui le reprend tel quel.

## Ce qu'il reste à faire, dans l'ordre

1. **Compte développeur** : sur la Play Console, compte personnel, 25 $ une
   fois pour toutes, vérification d'identité. L'adresse e-mail de contact
   sera publique sur la fiche.
2. **Clé d'envoi** (une fois) : voir « Clé d'envoi » plus bas.
3. **Bundle signé** : `./gradlew bundleRelease` produit
   `app/build/outputs/bundle/release/app-release.aab`. Vérifier qu'il est
   signé par la clé d'envoi et non par la clé de debug :
   `keytool -printcert -jarfile app/build/outputs/bundle/release/app-release.aab`
   ne doit pas afficher « Android Debug ».
4. **Politique de confidentialité en ligne** : remplacer l'adresse de contact
   dans `docs/privacy.md`, puis la publier à une adresse publique (dépôt
   public, GitHub Pages…). Le Play Store exige cette URL.
5. **Code source** : choisir la licence, publier le dépôt. La fiche dit que le
   code est ouvert ; on pourra y ajouter le lien.
6. **Créer l'app** dans la Play Console : nom « Easy JSON Widgets », langue
   par défaut anglais (en-US), application, gratuite. Une app gratuite ne
   peut plus devenir payante ensuite.
7. **Fiche principale** : reprendre les fichiers (tableau plus bas), puis
   ajouter la traduction française (fr-FR). Catégorie : Outils.
8. **Contenu de l'app** : répondre aux questionnaires (plus bas).
9. **Test fermé obligatoire** : un compte personnel créé après le
   13 novembre 2023 doit faire tester l'app par au moins 12 testeurs, inscrits
   sans interruption pendant les 14 derniers jours, avant de pouvoir demander
   l'accès à la production. Envoyer le bundle sur une piste de test fermé,
   inviter les testeurs (par adresse e-mail ou groupe Google), attendre
   14 jours, puis demander l'accès à la production.

## Clé d'envoi

Le Play Store signe lui-même l'app distribuée (signature d'application par
Google Play). La clé d'envoi sert seulement à prouver que le bundle vient de
vous ; si elle est perdue, le support de la Play Console peut la remplacer.
Elle reste hors du dépôt, sauvegardée avec ses mots de passe dans un
gestionnaire de mots de passe.

Créer la clé (keytool est fourni avec Android Studio) :

```sh
mkdir -p ~/.android-keys
"/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/keytool" -genkeypair -v \
  -keystore ~/.android-keys/easy-json-widgets-upload.jks \
  -alias upload -keyalg RSA -keysize 4096 -validity 10000
```

Puis créer `keystore.properties` à la racine du projet (ignoré par git), avec
le chemin complet, sans `~` :

```properties
storeFile=/Users/<vous>/.android-keys/easy-json-widgets-upload.jks
storePassword=<mot de passe choisi>
keyAlias=upload
keyPassword=<le même mot de passe>
```

Sans ce fichier, la version release est signée avec la clé de debug :
pratique pour l'essayer, mais le Play Store refuse un tel bundle.

## Fiche : correspondance avec les fichiers

Pour chaque langue, dans `fastlane/metadata/android/<langue>/` :

| Champ de la Play Console | Fichier | Limite |
|---|---|---|
| Nom de l'application | `title.txt` | 30 caractères |
| Brève description | `short_description.txt` | 80 caractères |
| Description complète | `full_description.txt` | 4 000 caractères |
| Icône de l'application | `images/icon.png` | 512 × 512, PNG 32 bits |
| Image de présentation | `images/featureGraphic.png` | 1024 × 500, sans transparence |
| Captures d'écran pour téléphone | `images/phoneScreenshots/1.png` à `4.png` | 1080 × 1920 |
| Notes de version (à l'envoi du bundle) | `changelogs/1.txt` | 500 caractères |

Les légendes des captures peuvent servir de texte alternatif.

## Contenu de l'app : réponses

| Section | Réponse |
|---|---|
| Règles de confidentialité | L'URL publique de `docs/privacy.md` |
| Annonces | L'app ne contient pas d'annonces |
| Accès à l'application | Toutes les fonctionnalités sont disponibles sans accès particulier |
| Classification du contenu | Catégorie « Toutes les autres applications » (utilitaire). Non à toutes les questions : l'app n'affiche que des valeurs lues aux adresses saisies par l'utilisateur ; ce n'est ni un navigateur ni un réseau social. Classement attendu : PEGI 3 |
| Public cible | 18 ans et plus : le plus simple, sans les obligations liées aux mineurs. L'app n'attire pas particulièrement les enfants |
| Sécurité des données | Aucune donnée collectée ni partagée : rien n'est envoyé au développeur ni à un tiers ; les requêtes vont aux serveurs que l'utilisateur a lui-même saisis |
| Application gouvernementale, fonctionnalités financières, santé, actualités | Non, aucune |

Si la Play Console demande de justifier l'autorisation d'accès au réseau
local (`ACCESS_LOCAL_NETWORK`) :

> L'app affiche dans des widgets des valeurs lues à des adresses saisies par
> l'utilisateur, souvent un serveur de son réseau local (domotique, capteurs).
> L'autorisation sert uniquement à interroger ces adresses ; l'app ne
> recherche aucun appareil.

> The app shows in widgets values read from addresses the user enters, often a
> server on their local network (home automation, sensors). The permission is
> only used to query those addresses; the app does not scan for devices.

## Refaire les captures

Sur l'émulateur (Pixel, API 37), avec la version release :

1. Barre d'état propre :
   ```sh
   adb shell settings put global sysui_demo_allowed 1
   adb shell am broadcast -a com.android.systemui.demo -e command enter
   adb shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4 -e fully true
   adb shell am broadcast -a com.android.systemui.demo -e command network -e mobile hide
   adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false
   adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false
   ```
   Pour le français : `adb shell settings put system time_12_24 24` et
   `adb shell cmd locale set-app-locales com.easyjsonwidgets --locales fr-FR`.
2. Sources de démonstration, deux API publiques sans clé :
   - `https://api.open-meteo.com/v1/forecast?latitude=48.8566&longitude=2.3522&current=temperature_2m,apparent_temperature,wind_speed_10m` :
     Paris (°C, 1 décimale), Ressenti / Feels like (°C, 1), Vent / Wind
     (km/h, 0) ;
   - `https://api.frankfurter.dev/v1/latest?base=EUR&symbols=USD` : EUR/USD
     (3 décimales).
3. Captures (`adb exec-out screencap -p > fichier.png`), dans
   `tools/store/captures/<langue>/` :
   1. l'écran d'accueil avec les quatre widgets ;
   2. le dialogue « Ajouter cette valeur » sur `current › temperature_2m` ;
   3. l'accueil de l'app ;
   4. la feuille « Ajouter un widget ».
4. `python3 tools/store/make_graphics.py` régénère toutes les images.

## À chaque nouvelle version

1. Dans `app/build.gradle.kts`, augmenter `versionCode` de 1 et mettre à jour
   `versionName`.
2. Écrire `fastlane/metadata/android/<langue>/changelogs/<versionCode>.txt`
   dans les deux langues.
3. `./gradlew bundleRelease`, puis envoyer le bundle sur la piste voulue.
