# OBD EV Data — suivi d’implémentation

## Objectif

Intégrer la télémétrie OBD2 en lecture seule sur Renault 5 E-Tech 26b avec
Vgate vLinker MC (Bluetooth Classic SPP), en complément de Kamereon.
L’OBD fournit des mesures temps réel ; Kamereon reste la source cloud et le repli.

## Règle de traçabilité

Chaque fait utilisé dans le code doit avoir une provenance explicite :

- `[UPSTREAM]` : vérifié dans `bchaintreuil/renault-5-e-tech-obd@<SHA>`, avec chemin.
- `[LOCAL]` : constaté dans le code EV Data.
- `[PROJET]` : règle issue de `AGENTS.md`, `CAHIER_DES_CHARGES.md` ou de ce fichier.
- `[A-VALIDER-26B]` : à confirmer sur le véhicule réel.

Statut obligatoire pour chaque DID : `confirmé`, `probable`, `erratique` ou `exclu`.
Aucun DID ne passe en production sans statut et source vérifiés.

## Hiérarchie des sources

1. **Référence OBD** : `bchaintreuil/renault-5-e-tech-obd`
   - commit épinglé : `ea656e83665bd3220822ccefd25b4c9c0f3468b5` ;
   - licence : documentation et données (`docs/`, `data/`) en **CC-BY-SA 4.0**,
     scripts (`tools/`) en **MIT** — attribution « The renault-5-e-tech-obd
     contributors » à conserver ;
   - `docs/fr/04-findings.md`
     (SHA-256 `7154880336b3a33a9423e73f1a62cdefc1ff2fa0d88ac5f888413a460dac44e7`) ;
   - `data/pids-29bit.csv`
     (SHA-256 `23cee075908784d4a72e51fd48051ea76ab0ef9b8de6af8ffe210a118f479e28`),
     source de vérité si divergence avec les findings ;
   - garde-fous : `DA 012C`, `DA 3048`, `DB 91CF`, `DD 3022/3036`, `2D` en charge.
2. **Règles et contraintes projet**
   - Vgate vLinker MC, Bluetooth Classic SPP sans BLE ;
   - Renault 5 E-Tech 26b ;
   - lecture strictement read-only UDS `0x22` ;
   - unités kWh/100 km, aucune capacité/masse codée en dur ;
   - exclusions strictes : VIN `F802`, historique des 10 charges ;
   - contention multi-téléphone : échec propre, pas de boucle d’erreur.
3. **Architecture EV Data existante**
   - `TelemetryProvider`, `ActiveTelemetryProvider`, `TelemetrySnapshot` ;
   - `TelemetryRepositoryImpl`, `WidgetSnapshotStore` ;
   - `TripRecordingService`, `ChargeDetectionWorker` ;
   - `SettingsDataStore`, `UserSettings` ;
   - Room, sauvegarde, Supabase uniquement dans un second temps.
4. **Protocole matériel et validation terrain**
   - RFCOMM SPP UUID `00001101-0000-1000-8000-00805F9B34FB` ;
   - gestion `NO DATA`, `ERROR`, `7F 22 xx`, troncatures et multi-trames ;
   - validation : endormi, réveil, éveillé à l’arrêt, roulage, AC, DC,
     fin de charge, endormissement, contention avec un second téléphone.

## Décisions d’architecture

- OBD est une source temps réel complémentaire, jamais un remplacement silencieux.
- Fusion : `OBD frais et valide` → sinon `Kamereon` → sinon indisponible.
- Aucun repli automatique vers Mock ; Mock uniquement si sélectionné explicitement.
- MAC du dongle OBD (`obdDeviceMacAddress`) distinct du MAC véhicule
  (`bluetoothMacAddress`).
- `ObdTelemetry` est nullable et porte sa fraîcheur (`updatedAt`, état d’éveil).
- Les champs OBD inconnus restent `null` ; aucune extrapolation.
- Les captures OBD et leurs exports restent locaux (mémoire ou stockage de l’application), sans envoi cloud.
- Pas de SoH ni de rendement de recharge tant que la méthode n’est pas validée.

## Points à trancher avant codage

- [x] Épingler le commit SHA et la licence de la référence OBD.
- [x] Vérifier l’existence et le contenu de `data/pids-29bit.csv`.
- [x] Modèle d’activation retenu : `obdEnabled` prioritaire + source réellement
      active affichée (`OBD` ou `Kamereon`).
- [x] Repli retenu : OBD frais valide → Kamereon si configuré → télémétrie
      indisponible ; jamais de repli Mock automatique.
- [x] MAC du dongle (`obdDeviceMacAddress`) distinct du MAC véhicule
      (`bluetoothMacAddress`).
- [x] Persistance trajets/recharges reportée en phase 2.

## Étape 0 — Référence et décisions

- [x] Récupérer la référence upstream et noter le SHA dans ce fichier.
- [x] Conserver l’attribution et la licence.
- [x] Relever les DIDs et statuts dans le registre traçable
      (`ObdPidRegistry.kt`) avec référence upstream par entrée.
- [x] Vérifier les garde-fous et exclusions dans la source upstream.

### Constats upstream épinglés

- `DA 012C` = état d’éveil (`0` endormi, `1` éveillé, `3` prêt à rouler) ;
  quand il vaut `0`, certains états du superviseur sont périmés ou faux
  (frein, etc.). Les états de charge `3050`, `305A`, `F4B3` restent valides
  superviseur endormi (charge contact coupé) ; le repli vitesse `2D 4B04`
  n’est pas utilisé pendant une charge (calculateur de frein répond mal).
- `DA 3048` = puissance de charge **prévue ou permise**, pas la puissance reçue.
- `DB 91CF` = kilométrage mémorisé par la batterie (`probable`), pas l’odomètre.
- `DB 9003` = SoH (`source seule, non mesuré`) : jamais exposé en production.
- Loi expérimentale de charge affichée (remplace l’ancienne `(u-2,9)/0,95`) :
  `round((utilisateur - 3,45) / 0,94)`, plafonnée à 100 %, `[A-VALIDER-26B]`.
- Exclusions strictes : VIN `F802` / `F190`, identifiants batteries
  (`DB 901B`, `901C`, `901D`, etc.), historique des 10 charges (`DA` `01C5`,
  `01C7`, `01CE`, `01D0`, `01D3`, `01D5`, `01D7`, `01DB`, `3063`–`306E`,
  `3070`, `308D`, `30C4`, `5003`, `5005`–`5009`) et identifiants listés dans
  `tools/check_privacy.py` du dépôt upstream.

### Statuts retenus dans le registre

- `CONFIRME` : upstream `identified` + preuve `measured`.
- `PROBABLE` : upstream `probable` ou `identified` + preuve `source` seule.
- `EXCLU` : DID bloqué par la politique de confidentialité ou non retenu en
  production.

Les DIDs `PROBABLE` restent hors des profils de production.

## Étape 1 — Socle pur (sans Bluetooth)

- [x] Modèles de lectures brutes/décodées et erreurs de décodage.
- [x] `ObdUdsDecoder.kt` : `62<DID>`, simple/multi-trame, `NO DATA`/`ERROR`/`7F 22 XX`,
      helpers big-endian.
- [x] `ObdPidRegistry.kt` : DIDs, ECU, unité, décodage, groupe, statut, garde-fous.
- [x] `ObdPollingProfile.kt` : `DRIVE_FAST`, `DRIVE_SLOW`, `CHARGE`,
      groupés par ECU.
- [x] `ObdTelemetryMapper.kt` : mapping vers `TelemetrySnapshot`, SoC affiché
      `round(((userSoc - 3.45) / 0.94)).coerceIn(0, 100)` (loi expérimentale
      upstream `[A-VALIDER-26B]`, remplace l’ancienne `/0,95`).
- [x] Tests JVM : décodage, registre, exclusions, offsets, polling, mapper,
      confidentialité (DIDs interdits absents des logs/diagnostics/exports).

## Étape 2 — Transport SPP

- [x] `ObdTransport.kt` : RFCOMM SPP, permission `BLUETOOTH_CONNECT`,
      init AT, lecture séquentielle jusqu’à `>`, timeouts et nettoyage tampon.
- [x] Superviseur unique : Mutex, backoff exponentiel/circuit breaker,
      états `Disconnected`/`Connecting`/`Connected`/`Occupied`/`Unavailable`.
- [x] Transport factice pour tests JVM : timeouts, `7F 22 31`, contention.
- [x] Vérifier que le socket SPP occupé par un autre téléphone échoue proprement
      (classification RFCOMM et superviseur testés JVM ; essai réel avec deux
      téléphones reporté à la validation véhicule 26b).

## Étape 3 — Intégration application

- Règle d’accès : seul `TelemetryRepositoryImpl` / `ActiveTelemetryProvider`
      utilise `ObdConnectionSupervisor` et le transport ; aucun worker
      (`WidgetUpdateWorker`, `ChargeDetectionWorker`, etc.) ne les appelle
      directement.
- Changement de `obdDeviceMacAddress` ou reset manuel depuis les réglages :
      réinitialiser backoff/circuit (`ObdConnectionSupervisor.resetCircuitBreaker()`
      ou changement de MAC détecté par le superviseur).
- [x] `ObdTelemetryProvider.kt` : implémente `TelemetryProvider`, contrôle
      `DA 012C` avant les états dépendants, timeouts et `7F 22 31` propres.
- [x] `ActiveTelemetryProvider.kt` + `core/di/AppModule.kt` : priorité OBD si
      activé et connecté, repli Kamereon, source réelle affichée.
- [x] `SettingsDataStore.kt`, `SettingsRepositoryImpl.kt`, `UserSettings.kt` :
      `obdEnabled`, `obdDeviceMacAddress`, compatibilité sauvegarde.
- [x] `TripBluetoothLinkMonitor.kt` : contention SPP non bloquante.
- [x] Brancher le snapshot fusionné dans `TelemetryRepositoryImpl`,
      widget et notifications sans créer de chemin parallèle.
- [x] TTL anti-snapshot figé : `OBD_SNAPSHOT_MAX_AGE_MS = 60_000L` (6 cycles
      de polling par défaut, > cycles `DRIVE_FAST`/`CHARGE`) ; à expiration
      sans nouvelle lecture, repli Kamereon/indisponible même si le flux OBD
      cesse d’émettre.
- [x] État superviseur structuré : `ObdConnectionState` expose `status`,
      `issue` (`ObdConnectionIssue` : `DEVICE_NOT_FOUND`, `OCCUPIED`,
      `BACKOFF`, `CIRCUIT_OPEN`, `PERMISSION_DENIED`, `BLUETOOTH_DISABLED`,
      `TIMEOUT`, etc.) et `retryAfterMs`, pour distinguer dongle absent,
      dongle occupé et circuit ouvert dans la carte réglages.

## Étape 4 — UI OBD et OBD capture

- [x] Carte OBD dans `SettingsAdvancedScreen.kt` : activation, MAC dongle,
      état de connexion (`status` + `issue` + `retryAfterMs` formaté via
      `formatObdRetryDelay`, sans ticker ni recomposition par milliseconde),
      bouton de reset manuel du circuit breaker.
- [x] `OBD capture` local : import `.csv`/`.csp`, lecture simple et continue UDS `0x22`,
      exports CSV et audio optionnel, sans envoi cloud.
- [x] Badge de provenance OBD / Kamereon dans l’UI.
- [x] Vérifier l’absence de `F802`, historique de charges et données sensibles
      dans logs, sauvegardes, exports et Supabase.
- [x] Points d’attention pré-validation 26b :
      - sélectionner `OBD2` active `obdEnabled` ; désactiver l’interrupteur
        avec `OBD2` sélectionné repasse la source sur `Kamereon` ; le repli
        reste `Kamereon` puis indisponible, jamais `Mock` ;
      - `OBD capture` reste en mémoire uniquement, sans sauvegarde automatique ;
        les exports ponctuels restent locaux et hors sauvegardes/Supabase ;
      - dump local ignoré `kamereon_diag.txt` supprimé avant archivage.

## Étape 5 — Persistance optionnelle (phase 2)

- [ ] Décider des seuls champs OBD réellement utiles à conserver.
- [ ] Migration Room compatible et colonnes Supabase nullables.
- [ ] Provenance/qualité des valeurs persistées.
- [ ] Enrichissement éventuel des trajets et recharges.
- [ ] Toujours pas de SoH ni de rendement de recharge sans validation terrain.

## Validation véhicule 26b

- [ ] Véhicule endormi (`DA 012C = 0`).
- [ ] Transition réveil → endormissement.
- [ ] Véhicule éveillé à l’arrêt.
- [ ] Roulage.
- [ ] Recharge AC.
- [ ] Recharge DC.
- [ ] Fin de charge.
- [ ] Contention avec un second téléphone.
- [ ] Comparaison OBD / Kamereon / GPS et cadence réelle.

## Journal d’avancement

- Point de départ : 0.2.89 — aucun code OBD encore implémenté.
- 2026-12-28 : Étape 0 terminée (upstream épinglé `ea656e8`, licences
  CC-BY-SA 4.0 / MIT, constats et exclusions consignés).
- 2026-12-28 : Étape 1 terminée — socle pur OBD sous
  `com.activa73.evdata.data.telemetry.obd` (`ObdUdsDecoder`, `ObdBytes`,
  `ObdModels`, `ObdPidRegistry`, `ObdPollingProfile`, `ObdTelemetryMapper`,
  `ObdPrivacyPolicy`, `ObdDiagnosticFormatter`, `ObdTelemetry`,
  `TelemetrySource.OBD`), 30 DIDs tracés, garde-fous `012C`/`3048`/`91CF`/
  `9003`/`3022`/`2D`, tests JVM ajoutés. Vérification complète Gradle verte
  (`testDebugUnitTest`, `assembleDebug`, `compileDebugAndroidTestKotlin`).
  Commit local, aucun push ni publication.
- 2026-12-28 : Étape 2 terminée — `ObdTransport`/`ObdElm327Session`
  (initialisation AT 29 bits type upstream, sélection ECU `ATSH`/`ATCRA`/
  `ATFCSH`, lecture jusqu’à `>`, timeouts, DIDs bloqués jamais envoyés),
  `BluetoothSppObdTransport` (RFCOMM SPP, `BLUETOOTH_CONNECT`, socket occupé
  classé proprement), `ObdConnectionSupervisor` (Mutex non bloquant, session
  persistante par MAC, états explicites, backoff exponentiel et circuit
  breaker), `FakeObdTransport` + tests JVM. Vérification complète Gradle verte
  et détecteur de confidentialité upstream sans alerte. Commit local, aucun
  push ni publication.
- 2026-12-28 : Vigilances avant étape 3 — ajout du reset automatique
  backoff/circuit au changement de MAC et de `resetCircuitBreaker()` pour un
  déclenchement manuel, avec tests JVM ; vérifié qu’aucun worker n’appelle
  directement le superviseur ou le transport. Concurrence réelle 26b et
  classement OCCUPIED/UNAVAILABLE sur erreurs SDP/appairage à affiner lors de
  la validation véhicule.
- 2026-12-28 : Étape 3 terminée — `ObdTelemetryProvider` (lecture `DA 012C`
  en premier, charge `DA 3050`, profils adaptés, `7F 22 31`/troncatures
  ignorées, timeout via superviseur), `ActiveTelemetryProvider` + Hilt
  (OBD frais et valide prioritaire, repli Kamereon sans Mock, source réelle),
  réglages `obdEnabled`/`obdDeviceMacAddress` persistés et sauvegardés avec
  compatibilité ancienne sauvegarde, filtrage des événements ACL du dongle
  dans le suivi Bluetooth du trajet. Vérification complète Gradle verte et
  détecteur de confidentialité upstream sans alerte. Commit local, aucun
  push ni publication.
- 2026-12-28 : Vigilances avant étape 4 — TTL OBD explicite de 60 s avec
  repli déclenché à expiration même sur flux figé (test JVM) ; état
  superviseur enrichi de `ObdConnectionIssue` et `retryAfterMs` pour
  distinguer dongle introuvable, occupé et circuit ouvert (tests JVM
  `OCCUPIED`/`BACKOFF`/`CIRCUIT_OPEN`/`DEVICE_NOT_FOUND`). Vérification
  complète Gradle verte et détecteur de confidentialité sans alerte. Commit
  local, aucun push ni publication.
- 2026-12-28 : Micro-vigilances avant étape 4 — base temporelle unique
  factorisée (`obdFreshnessRemainingMs`) entre validité et minuteur TTL,
  annulation du minuteur au changement de source testée JVM ; formateur
  `formatObdRetryDelay` (« 45 s », « 1 min 30 s ») prêt pour l’UI sans ticker
  milliseconde, testé JVM. Vérification complète Gradle verte. Commit local,
  aucun push ni publication.
- 2026-12-28 : Étape 4 terminée — carte OBD dans `SettingsAdvancedScreen`
  (activation `obdEnabled`, MAC dongle, état superviseur `status`/`issue`/
  `retryAfterMs` formaté sans ticker, reset circuit breaker), sélecteur de
  source ouvrant `TelemetrySource.OBD`, état superviseur et reset du circuit
  breaker via une passerelle `ObdConnectionGateway` (ex-`ObdDiagnosticsGateway`)
  implémentée par `ObdTelemetryProvider` (sans exposer superviseur/transport au
  ViewModel),
  badge de provenance dans le tableau de bord. Tests JVM ajoutés (formatage
  états/motifs, état superviseur + reset). Vérification complète Gradle verte
  et `check_privacy.py` sur les fichiers modifiés : 0 alerte. Commit local,
  aucun push ni publication. (Le diagnostic OBD complet local a été retiré
  par la suite.)
- 2026-12-28 : Points d’attention avant validation 26b — synchronisation
  clarifiée entre sélecteur `OBD2` et interrupteur `obdEnabled` (sélection
  OBD2 active l’interrupteur ; désactivation avec source OBD2 repasse sur
  Kamereon), tests d’arbitrage explicite OBD → Kamereon → indisponible sans
  repli Mock ; dump local ignoré `kamereon_diag.txt` supprimé ; aucun
  historique multi-sessions ajouté pour les diagnostics locaux (mémoire seule).
- 2026-12-30 : OBD capture finalisé — cible ECU/DID déplacée dans « Cible de
  lecture », « Requête simple » avec historique scrollable, lecture continue
  possible sur la cible saisie ou les paramètres importés cochés, cadence
  80 ms par défaut/minimum repliable, stabilisation fixe de 500 ms, liste des
  DID cochés exportable en CSV d’import (`*_Liste.csv`) avec présélection au
  réimport, exports `*_Simple.csv` / `*_Continue.csv` et colonne `data` =
  payload brut après `62 <DID>`. Notifications batterie faible fiabilisées
  (valeurs 0 %/hors plage rejetées, confirmation sur 2 relevés, annulation
  automatique). Release 0.3.10 (versionCode 101) préparée et installée sur le
  Pixel ; validation véhicule 26b toujours à poursuivre.
