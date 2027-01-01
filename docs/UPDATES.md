# Mises à jour d’EV Data

> ⚠️ **Projet en phase de développement / debug — non mature.**
> Ne pas installer l’application pour le moment ; usage réservé aux tests.

Version actuelle publiée en pré-release : **0.3.17** (versionCode 108). Seule la
dernière version est conservée dans les releases GitHub (les anciennes releases et
tags sont supprimés à la publication).

## Changements des versions 0.3.11 à 0.3.17

- **0.3.11** : notice d’utilisation complétée (GPX trajet, source de télémétrie,
  OBD capture, export groupé, veille) ; pendant une capture OBD, les trajets et
  l’accueil n’interrogent plus l’OBD et basculent sur Kamereon (ou indisponible),
  avec retour automatique à l’OBD en fin de capture ; badge de source
  (`OBD2`/`Kamereon`) sous la date du détail d’un trajet.
- **0.3.12** : la liste des paramètres réellement acquis (sélection ou cible
  ECU/DID manuelle) est jointe à l’export série au format CSV 29bit réimportable
  (`*_Input_liste.csv`, marqueur `evdata_selection`).
- **0.3.13** : cette liste est aussi enregistrée automatiquement dans le stockage
  de l’application (`obd_capture`) à l’arrêt de la lecture continue, avec message
  de confirmation ; les exports ne portent plus les suffixes `_Continue`/`_Simple`
  (`AAAAMMJJ-HHmmss.csv`, audio `.m4a`, GPS `.gpx`, liste `*_Input_liste.csv`).
- **0.3.14** : à l’import d’un `.csv` ou `.csp` dans OBD capture, tous les
  paramètres sont cochés par défaut (décochage manuel et « Tout sélectionner »
  toujours disponibles).
- **0.3.15** : en cas de coupure du socket SPP pendant la lecture continue
  (`bt socket closed`), message clair « Liaison Bluetooth perdue », tentative
  unique de reconnexion automatique et reprise de la lecture si elle réussit ;
  sinon arrêt avec « Lecture interrompue : liaison Bluetooth perdue ».
- **0.3.16** : correction du test instrumenté de navigation vers la notice
  (ouverture via l’icône `?` de l’accueil, libellé d’accessibilité « Notice ») ;
  la CI GitHub Actions passe de nouveau au vert.
- **0.3.17** : parsing OBD corrigé pour les réponses multi-trames ELM327 avec
  en-tête CAN et numéros de ligne hexadécimaux `A:`–`F:` (fini les messages
  « jeton hexadécimal invalide : A: ») ; la colonne `data` est désormais remplie
  pour les réponses longues (validé sur les jeux de tests terrain Test15–Test20).

## Changements de la release 0.3.10

- OBD2 simplifié dans les Réglages (libellés « OBD2 », bloc Configuration Renault
  placé avant OBD2), MAC du dongle unifiée avec `OBD capture`, DID par défaut
  `02D2`, cadence de lecture continue à 80 ms par défaut/minimum, avec durée
  dynamique entre deux lectures d’un même paramètre selon le nombre sélectionné.
- `OBD capture` : cible de lecture ECU/DID, historique des lectures simples
  défilant sur 2 lignes avec ascenseur et boutons « Enregistrer » / « Vider »,
  lecture continue possible sur la cible ECU/DID saisie ou sur les paramètres
  importés cochés, bouton « Enregistrer la liste » exportant les DID cochés au
  format CSV d’import (`*_Input_liste.csv`) et présélection automatique au réimport,
  ligne d’état, stabilisation fixe de 500 ms avant la lecture simple et au
  démarrage de la lecture continue, clavier PIN avec Annuler dans la rangée et
  Valider pleine largeur, exports CSV unifiés (`nom_parametre` après `did`,
  colonne `data` = payload brut après `62 <DID>`).
- Accueil : vitesse OBD retirée, flèche circulaire de relance de synchronisation,
  accès Notice par l’icône `?` (version et date de compilation dans la notice).
- Trajets : démarrage automatique subordonné à la connexion active du Bluetooth
  du véhicule configuré, arrêt automatique après 2 min d’immobilité (10 min si
  Bluetooth véhicule connecté), confirmation de déconnexion Bluetooth à 20 s,
  drapeaux de carte réduits, légende Conso / Regen (rouge/vert/bleu).
- Notifications batterie faible : rejet des valeurs 0 %/hors plage (OBD et
  Kamereon), confirmation sur 2 relevés consécutifs et annulation automatique de
  l’alerte quand la batterie remonte ou passe en charge.
- Suppressions : diagnostic OBD complet local, bloc « À propos » des Réglages,
  bouton Notice des Réglages, ancien bouton MAC auto d’OBD capture.

## 1. Construire une release

`version.properties` contient `VERSION_CODE` et `VERSION_NAME`. Le script de release
incrémente le `versionCode` et la version (`patch`, `minor`, `major` ou version
explicite), lance les tests, construit l’APK release signé, copie les fichiers dans
`dist/` et supprime les anciens APK versionnés du dossier :

```bash
./scripts/release.sh patch     # 0.3.15 -> 0.3.16
./scripts/release.sh minor     # 0.3.15 -> 0.4.0
./scripts/release.sh major     # 0.3.15 -> 1.0.0
./scripts/release.sh 0.4.0
```

Résultat (exemple pour la version courante) :

```text
dist/
  ev-data-0.3.15-106.apk
  ev-data-0.3.15-106.apk.sha256
  ev-data-latest.apk
  ev-data-latest.apk.sha256
  latest.json
```

`dist/` est ignoré par Git ; seuls `version.properties` et le code sont commités.

### Fin de tâche groupée

```bash
./scripts/finish.sh <none|patch|minor|major|X.Y.Z> "<message>" \
  [--phone all|pixel|samsung|auto] [--publish] [--no-install] [--no-push] [--strict]
```

Enchaîne : bump éventuel, tests + build release en une passe, `dist/`,
installation sur les téléphones (par défaut `all` : Pixel puis Samsung), commit et
push. `--publish` crée en plus la pré-release GitHub (à réserver aux jalons). Le
message et la sortie Gradle sont silencieux au succès et détaillés en cas d’échec.
Le daemon Gradle, le cache de build et la configuration cache sont activés.

## 2. Signature

- **Sans `keystore.properties`** : la release est signée avec la clé debug locale.
  C’est volontaire pour le moment : les téléphones Pixel et Samsung ont été installés
  avec cette clé, donc les mises à jour `adb install -r` conservent leurs données.
- **Avec `keystore.properties`** (copié depuis `keystore.properties.example`) : la
  release utilise une clé dédiée. `keystore.properties`, `*.jks` et `*.keystore` sont
  ignorés par Git.

Créer une clé dédiée (à faire une seule fois, puis sauvegarder le `.jks` et les mots
de passe hors du dépôt) :

```bash
keytool -genkeypair -v -keystore release-keystore.jks -alias evdata \
  -keyalg RSA -keysize 4096 -validity 10000
cp keystore.properties.example keystore.properties
# renseigner storePassword, keyAlias et keyPassword
```

⚠️ Changer de clé de signature empêche Android de mettre à jour une installation
existante : il faudrait désinstaller l’app (perte des données locales) ou prévoir une
migration. En pratique, garder la clé actuelle tant que les deux téléphones sont
utilisés avec leurs données.

## 3. Mettre à jour un téléphone

```bash
./scripts/update-phone.sh              # all : tente Pixel puis Samsung
./scripts/update-phone.sh pixel
./scripts/update-phone.sh samsung
```

- Utilise `dist/ev-data-latest.apk` (ou `--apk chemin`).
- `--debug` installe l’APK debug après `./gradlew assembleDebug`.
- `all`/`both` (défaut) tente Pixel puis Samsung, continue si l’un est absent et
  échoue seulement si aucun n’aboutit.
- `auto` sélectionne l’unique téléphone connecté ; on peut aussi passer un numéro
  de série ou une adresse `IP:PORT`.
- Les appareils sans fil sont résolus via mDNS (5 tentatives espacées de 1 s) ;
  si un Pixel annonce un service mDNS mais refuse `adb connect`, refaire
  l’appairage (`adb pair IP:PORT code`).

## 4. Sans fil (Wi-Fi / ADB)

Sur le téléphone : `Options développeur → Débogage sans fil`.

```bash
./scripts/adb-wifi.sh pair 192.168.1.50:37421 123456
./scripts/adb-wifi.sh connect 192.168.1.50:5555
./scripts/update-phone.sh 192.168.1.50:5555
```

Le port de connexion est celui affiché dans « Débogage sans fil » après l’appairage.

## 5. Dépôt de releases et Obtainium

La publication GitHub se fait à un jalon, après validation sur téléphone, avec
`./scripts/publish-github.sh` ou `./scripts/finish.sh ... --publish` ; ne pas
publier une release à chaque correctif intermédiaire.

### Installer Obtainium

Sur le Pixel, Obtainium 1.7.6 est déjà installé. Pour un autre téléphone
(ou après réinitialisation) :

```bash
./scripts/install-obtainium.sh samsung
```

Le script télécharge l’APK officiel arm64, vérifie son SHA-256 et l’installe via ADB.

### Publication GitHub automatisée

Avec GitHub CLI connecté (`gh auth login`, déjà installé dans `~/.local/bin/gh`),
après avoir construit la release et commité le code (dont `version.properties`) :

```bash
./scripts/publish-github.sh --dry-run   # vérifie tout sans publier
./scripts/publish-github.sh             # publie
```

Le script :

1. vérifie la cohérence entre `version.properties`, `dist/latest.json`, l’APK
   versionné et son SHA-256 (et `ev-data-latest.apk` si présent) ;
2. refuse de publier si `version.properties` n’est pas commité ou si le tag existe
   déjà sur un autre commit ;
3. pousse la branche courante et crée/pousse le tag `v<versionName>` ;
4. crée ou met à jour la pré-release GitHub avec l’APK et son `.sha256` ;
5. supprime les anciennes releases et tags versionnés (sauf avec `--keep-old`).

Options utiles : `--repo owner/repo`, `--public`/`--private` (si le dépôt doit être
créé), `--tag TAG`, `--notes-file FICHIER`, `--keep-old`, `--dry-run`.

Dans Obtainium, ajouter l’URL du dépôt GitHub (`https://github.com/activa73/ev-data`).
Obtainium suivra les releases et téléchargera le nouvel APK. Pour un dépôt privé,
il faudra renseigner un jeton GitHub dans Obtainium ; un dépôt public est plus simple.

Tant que les releases sont marquées « pré-release » (projet non mature), activer
**Inclure les pré-versions** dans les options d’ajout de l’application.

### Nextcloud / espace auto-hébergé

Déposer le contenu de `dist/` dans un dossier partagé (par exemple
`https://cloud.example/.../EV-Data/`). Sur les téléphones :

- soit ouvrir le lien et télécharger `ev-data-latest.apk` ;
- soit ajouter l’URL directe / la page de releases dans Obtainium si votre instance
  est prise en charge.

Pour un test local sur le réseau Wi-Fi :

```bash
python3 -m http.server 8080 --directory dist
```

## 6. Mode développement

Le mode Mock reste disponible uniquement dans les builds de développement :

```bash
./gradlew assembleDebug -PuseMockTelemetry=true
```

Les builds normaux (`./gradlew assembleDebug` ou `./scripts/release.sh`) sont en
Kamereon par défaut, sans repli Mock.

## 7. Historique récent (jusqu’à la 0.3.8)

- **0.2.71** : champs véhicule (`connectivityTechnology`, `easyConnectStore`,
  `electrical`) et conditions de contrat/garantie avec kilométrage maximum.
- **0.2.72–0.2.74** : info-bulle interactive sur les graphiques Stats et résumé
  lisible des erreurs du diagnostic Kamereon (statut HTTP, type, message).
- **0.2.76** : boutons des Réglages avancés regroupés par deux sur une ligne.
- **0.2.77** : info-bulles harmonisées sur les graphiques Stats, Trajet et Recharge.
- **0.2.78–0.2.79** : zoom par pincement et panoramique sur le graphique Trajet.
- **0.2.80** : dégradés de vitesse et d’altitude à 12 couleurs sur la carte.
- **0.2.81** : légende des dégradés sur la carte, zoom sur le graphique Recharge,
  indicateur et bouton de réinitialisation du zoom sur le graphique Trajet.
- **0.2.82** : légende de carte compacte (sans titre).
- **0.2.83** : publication GitHub automatisée et notice d’utilisation mise à jour.
- **0.2.84** : nettoyage du code mort et suppression d’un warning compilateur.
- **0.2.85** : nettoyage des fichiers de travail locaux (`.gitignore`).
- **0.2.86** : fiabilisation de la détection automatique de trajet au démarrage (rejet des localisations périmées, délai de grâce, confirmation par deux relevés GPS cohérents).
- **0.2.87** : ajout du logo devant « EV Data » dans le widget.
- **0.2.88** : suppression du retour à la ligne de l’autonomie restante dans les statistiques.
- **0.2.89** : ajustement des libellés statistiques pour éviter les retours à la ligne, renommage en « Autonomie à 100 % ».
- **0.3.1** : socle OBD2 en lecture seule (Bluetooth SPP), superviseur unique avec backoff/circuit breaker, télémétrie OBD prioritaire avec repli Kamereon et TTL, réglages OBD/MAC dongle et badge de provenance.
- **0.3.2** : recherche automatique de la MAC du dongle OBD (détection au démarrage et bouton de recherche MAC).
- **0.3.3** : l’échelle de la carte vitesse démarre à 0 km/h, sans afficher ce libellé dans la légende.
- **0.3.4** : page cachée `OBD capture` (accès PIN local depuis Réglages avancés, session SPP dédiée, requêtes UDS `0x22` en lecture seule, journal mémoire et export CSV filtré), avec verrou d’accès partagé avec l’OBD standard.
- **0.3.5** : `OBD capture` — requêtes manuelles UDS `0x22` avec menu déroulant des ECU connus.
- **0.3.6** : menu ECU simplifié (`ECU (hex)` avec adresses sans préfixe `0x`) et champ `Nom` en lecture seule affichant le nom du calculateur sélectionné.
- **0.3.7** : `OBD capture` enrichi — import `.csv` et `.csp` Car Scanner détecté par extension, liste de paramètres sélectionnables, lecture continue UDS `0x22` (200 ms min., trame brute et valeur brute), export série dédié, enregistrement microphone optionnel lié à l’export série, et affichage compact `ECU DID - nom`.
- **0.3.8** : fiabilisation de la connexion OBD2 — repli socket SPP sécurisé/non sécurisé, enregistrement immédiat de la MAC au toucher d’un appareil détecté, `ATFCSM1` tolérée si refusée (`?`), et affichage du détail des erreurs de connexion/initialisation.
