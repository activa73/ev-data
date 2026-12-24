# Mises à jour d’EV Data

> ⚠️ **Projet en phase de développement / debug — non mature.**
> Ne pas installer l’application pour le moment ; usage réservé aux tests.

## 1. Construire une release

`version.properties` contient `VERSION_CODE` et `VERSION_NAME`. Le script de release
incrémente le `versionCode` (et la version patch, ou la version fournie), lance les
tests, construit l’APK release signé et copie les fichiers dans `dist/` :

```bash
./scripts/release.sh 0.2.0
```

Résultat :

```text
dist/
  ev-data-0.2.0-2.apk
  ev-data-0.2.0-2.apk.sha256
  ev-data-latest.apk
  ev-data-latest.apk.sha256
  latest.json
```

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

## 3. Mettre à jour un téléphone en USB

```bash
./scripts/update-phone.sh pixel
./scripts/update-phone.sh samsung
```

- Utilise `dist/ev-data-latest.apk` (ou `--apk chemin`).
- `--debug` installe l’APK debug après `./gradlew assembleDebug`.
- `auto` sélectionne l’unique téléphone connecté, ou passer un numéro de série.

## 4. Sans fil (Wi-Fi / ADB)

Sur le téléphone : `Options développeur → Débogage sans fil`.

```bash
./scripts/adb-wifi.sh pair 192.168.1.50:37421 123456
./scripts/adb-wifi.sh connect 192.168.1.50:5555
./scripts/update-phone.sh 192.168.1.50:5555
```

Le port de connexion est celui affiché dans « Débogage sans fil » après l’appairage.

## 5. Dépôt de releases et Obtainium

### Installer Obtainium

Sur le Pixel, Obtainium 1.7.6 est déjà installé. Pour un autre téléphone
(ou après réinitialisation) :

```bash
./scripts/install-obtainium.sh samsung
```

Le script télécharge l’APK officiel arm64, vérifie son SHA-256 et l’installe via ADB.

### GitHub Releases

Avec GitHub CLI connecté (`gh auth login`, déjà installé dans `~/.local/bin/gh`) :

```bash
./scripts/publish-github.sh <compte>/ev-data --public
```

Le script crée le dépôt si besoin, pousse le code, puis publie la release
`v<versionName>` avec l’APK et son SHA-256. Il est aussi possible de le faire
manuellement :

```bash
gh release create v0.2.0 \
  dist/ev-data-0.2.0-2.apk \
  dist/ev-data-0.2.0-2.apk.sha256 \
  --prerelease \
  --title "EV Data 0.2.0 (pré-release — NON MATURE)" \
  --notes "⚠️ PROJET EN PHASE DE DÉVELOPPEMENT / DEBUG — NON MATURE. Ne pas installer pour le moment."
```

Dans Obtainium, ajouter l’URL du dépôt GitHub (`https://github.com/<compte>/<repo>`).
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
