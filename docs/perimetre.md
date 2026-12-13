# Périmètre et décisions

Document de travail. Il consigne ce que l'app fait, ce qu'elle ne fait pas, et
pourquoi. Le mettre à jour à chaque décision.

## La promesse

> Je colle une URL, je touche la valeur qui m'intéresse, elle s'affiche sur mon
> écran d'accueil.

Une app Android qui affiche sur l'écran d'accueil des valeurs extraites de
n'importe quelle API JSON, sans formule ni syntaxe à apprendre.

**Critère de réussite de la V1 :** partir de l'URL
`http://192.168.1.170:3000/api/latest` (serveur domotique perso) et obtenir en
moins de 2 minutes un affichage des 4 températures (bureau, RDC, cave,
extérieur) sur l'écran d'accueil, sans taper de chemin JSON.

## Positionnement

| App | Limite |
|---|---|
| KWGT | Tout est possible, mais il faut apprendre un langage de formules (`$wg(url, json, ".a.b")$`) et une interface d'édition dense. Testé : trop compliqué. |
| Data Widget (Android) | D'après sa description, le JSON doit décrire aussi la mise en page : il faut adapter le serveur à l'app. À vérifier. |
| API Widget | iOS uniquement. |

**Ce qui nous distingue :** fonctionner avec n'importe quel JSON existant, sans
rien modifier côté serveur, et désigner la valeur au doigt plutôt que de
l'écrire.

## Parcours principal

1. **Ajouter une source** : coller l'URL, appuyer sur « Tester ».
2. L'app affiche la réponse en **arbre dépliable**, valeurs mises en évidence.
3. **Toucher** la valeur voulue (ex. `devices › bureau › temperature`), puis
   saisir libellé, unité et nombre de décimales. L'app enregistre le chemin ;
   l'utilisateur ne le voit qu'en mode avancé.
4. Recommencer pour les autres valeurs.
5. **Poser un widget** sur l'écran d'accueil, cocher la ou les valeurs à
   afficher. Terminé.

## Modèle

- **Source** : URL, en-têtes optionnels, intervalle de rafraîchissement.
- **Valeur** : une source + un chemin dans le JSON + libellé, unité, décimales.
- **Widget** : une liste ordonnée de 1 à 6 valeurs, pouvant venir de sources
  différentes.

Un widget à une seule valeur n'est que le cas particulier d'une liste de
longueur 1. Les deux usages sont donc couverts par le même modèle (voir
décision n° 2).

## Contenu de la V1

| Domaine | Contenu |
|---|---|
| Sources | Requête GET en HTTP ou HTTPS, réponse JSON. En-têtes optionnels (ex. `Authorization`), repliés dans « Options avancées ». |
| Choix des valeurs | Au toucher dans l'arbre. Chemin modifiable à la main en mode avancé. |
| Mise en forme | Libellé, unité, nombre de décimales. Booléens affichés « Oui » / « Non ». |
| Widgets | Une valeur : grand chiffre + libellé. Plusieurs valeurs : liste libellé / valeur (6 lignes au plus). Redimensionnables. |
| Rafraîchissement | Automatique toutes les 15, 30 ou 60 min. Toucher le widget force la mise à jour. |
| Fraîcheur | Heure de la dernière mise à jour affichée sur le widget. Valeurs grisées si la dernière requête a échoué (ex. hors du Wi-Fi de la maison). |

## Exclu de la V1

Volontairement, pour rester simple :

- éditeur de mise en page libre, formules, scripts (c'est ce qui rend KWGT
  compliqué) ;
- temps réel (MQTT, WebSocket, push) ;
- requêtes POST, XML, HTML, GraphQL ;
- comptes, synchronisation cloud, iOS, montre, écran de verrouillage.

## Pistes pour la V2

- **Mini-graphe** (décision n° 3) : l'app conserve elle-même les valeurs
  qu'elle récupère et trace leur évolution dans le widget. Fonctionne avec
  n'importe quelle API, même sans historique côté serveur. Prévoir dès la V1
  un stockage local qui ne l'empêche pas.
- Couleurs selon des seuils (ex. CO₂ au-delà de 1000 ppm).
- Alertes par notification sur seuil.
- Export / import d'une configuration, pour partager un widget prêt à l'emploi.
- Sélection dans les tableaux par clé plutôt que par position (`[0]` casse si
  l'ordre des éléments change).
- Libellé proposé plus malin : pour `devices.bureau.temperature`, l'app propose
  « Temperature » ; avec quatre pièces, il faut le retaper quatre fois.
  Proposer la clé parente (« Bureau ») quand la dernière clé se répète d'un
  objet à l'autre. Constaté en test du jalon 1 ; pourrait entrer en V1.

## Contraintes Android

- **15 minutes minimum** entre deux rafraîchissements automatiques (limite de
  WorkManager). Aller plus vite imposerait un service permanent avec
  notification et une consommation de batterie : exclu. La mise à jour au
  toucher compense.
- **Widgets limités** : seul un petit jeu de composants est autorisé dans un
  widget, d'où des dispositions prédéfinies plutôt qu'un éditeur libre.
- **HTTP non chiffré bloqué par défaut** depuis Android 9 : il faut
  l'autoriser explicitement, sinon les API locales (`http://192.168.…`) ne
  fonctionnent pas.

## Technologies

Kotlin natif :

- Jetpack Compose pour les écrans ;
- Jetpack Glance pour les widgets ;
- WorkManager pour le rafraîchissement en arrière-plan ;
- kotlinx.serialization pour lire le JSON sous forme d'arbre ;
- DataStore pour la configuration.

Les widgets imposent de toute façon du code natif : Flutter ou React Native
n'apporteraient pas grand-chose.

## Exigences de publication

L'app est construite d'abord pour un usage personnel, mais avec l'objectif de
la publier : les finitions comptent dès le départ.

- **Gratuite et open source** : pas de publicité, pas de pistage, aucune
  dépendance propriétaire (Firebase, Crashlytics…). Cela garde ouverte une
  publication sur F-Droid en plus du Play Store.
- **Permissions** : Internet, et accès au réseau local (« Appareils à
  proximité ») sur Android 17 et suivants, demandé seulement si l'utilisateur
  saisit une adresse locale. Voir la décision du 2026-12-13 plus bas.
- **Politique de confidentialité** exigée par le Play Store : courte, puisque
  aucune donnée ne quitte le téléphone en dehors des requêtes vers les URL
  saisies par l'utilisateur.
- **Finitions** : thème clair et sombre, couleurs dynamiques Material You,
  aperçus des widgets dans le sélecteur du lanceur, messages d'erreur
  compréhensibles (URL injoignable, JSON invalide, chemin introuvable).
- **Langues** : français et anglais.
- **Accessibilité** : descriptions pour TalkBack, respect de la taille de police
  du système.

## Jalons

1. **Source et sélection** : saisir une URL, afficher l'arbre JSON, choisir une
   valeur et la voir formatée dans l'app. *Terminé le 2026-12-13.*
2. **Widget à une valeur** : rafraîchissement périodique et au toucher,
   indicateur de fraîcheur. Permet déjà le cas d'usage avec 4 widgets.
3. **Widget à plusieurs valeurs** : liste de 1 à 6 valeurs.
4. **Publication** : icône, traductions, licence, captures, fiche Play Store.

## Journal des décisions

### 2026-12-13 — Périmètre de la V1 validé

Le contenu ci-dessus est retenu.

### 2026-12-13 — Décision n° 1 : publication

Gratuite et open source, sur le Play Store. Construite d'abord pour un usage
personnel, mais en soignant détails et finitions en vue de la publication.

### 2026-12-13 — Décision n° 2 : une ou plusieurs valeurs par widget

L'approche la plus simple, poser 4 widgets à une valeur, est couverte en
premier (jalon 2). Le modèle prévoit dès le départ qu'un widget contienne
plusieurs valeurs (jalon 3) : c'est plus compact qu'une grille de widgets
séparés, et une seule configuration suffit pour plusieurs valeurs.

### 2026-12-13 — Décision n° 3 : mini-graphe

Reporté à la V2.

### 2026-12-13 — Choix faits pendant le jalon 1

- **URL sans `http://`** : l'app complète par `http://` pour une adresse
  locale (IP privée, `.local`, nom sans domaine) et par `https://` sinon.
- **Requête** : 10 s au plus, réponse de 2 Mo au plus.
- **JSON strict** : la bibliothèque utilisée accepte un mot sans guillemets
  comme valeur, si bien qu'une page d'erreur HTML passait pour du JSON ; ces
  réponses sont refusées.
- **Arbre** : entièrement déplié jusqu'à 200 nœuds, pour que la valeur soit
  visible sans manipulation ; au-delà, deux niveaux.
- **Unités** : °C, °F, %, ppm, W, kWh, V et A proposées en un toucher, car
  « ° » demande un appui long sur les claviers de téléphone.
- **Arrondi** : au plus proche, sur la valeur décimale exacte (23,65 → 23,7) ;
  jamais de « -0,0 ». Un nombre transmis en texte (`"21.5"`) n'est arrondi
  que si l'on choisit des décimales, car `"007"` peut être un identifiant.
- **Configuration** : enregistrée sur le téléphone en JSON lisible, ce qui
  facilitera l'export prévu en V2.

### 2026-12-13 — Accès au réseau local (Android 17)

Constaté au premier essai sur le Pixel 7a : « Le serveur a mis trop de temps
à répondre », alors que tout marchait sur l'émulateur.

- **Cause** : Android 17 bloque l'accès au réseau local des apps qui ciblent
  l'API 37, sauf autorisation `ACCESS_LOCAL_NETWORK` (groupe « Appareils à
  proximité »). La connexion n'échoue pas, elle expire. L'émulateur ne
  reproduit pas le blocage : il passe par une traduction d'adresses (NAT).
  Les essais réseau se font donc sur un vrai téléphone.
- **Décision** : déclarer l'autorisation et la demander, plutôt que de cibler
  l'API 36 pour y échapper : le Play Store imposera l'API 37 d'ici un an, et
  le réseau local est le cas d'usage principal.
- **Avant la requête**, l'app vérifie si l'adresse est locale (IP privée ou
  de lien local, nom `.local`, ou nom qui se résout ainsi). Sans
  autorisation, elle l'indique aussitôt au lieu d'attendre 10 s.
- **Explication d'abord** : le texte d'Android (« trouver les appareils à
  proximité, s'y connecter et déterminer leur position relative ») ne dit pas
  pourquoi une app de widgets le demande. L'app affiche donc une explication
  avec un bouton « Autoriser l'accès », et ne montre la demande d'Android
  qu'à ce geste. Jamais à l'ouverture de l'app.
- **Après deux refus**, Android ne montre plus la demande : le bouton devient
  « Ouvrir les réglages ». Au retour dans l'app, la requête repart seule si
  l'accès a été accordé.
- **Widgets (jalon 2)** : les mises à jour en arrière-plan auront besoin de
  cette autorisation ; le widget devra afficher l'erreur et ouvrir l'app.

## Questions ouvertes

- Nom de l'app et identifiant de package (nécessaires avant la première
  publication, difficiles à changer ensuite).
- Licence open source (GPL-3.0, Apache-2.0 ou MIT).
- Version minimale d'Android (proposition : Android 8.0, API 26).
