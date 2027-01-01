# EV Data

> ⚠️ **PROJET EN PHASE DE DÉVELOPPEMENT / DEBUG — NON MATURE**
>
> Cette application est en cours de développement et ne doit **pas être installée**
> pour le moment. Elle est destinée uniquement aux tests et au développement.
> Utilisation à vos risques et périls.

Application Android compagnon de suivi de télémétrie, trajets et recharges pour
la Renault 5 E-Tech Electric (et véhicules électriques compatibles via profil
configurable), avec stockage local Room (offline-first) et synchronisation cloud
Supabase dans un espace partagé.

## État du projet

- Version actuelle du code : **EV Data 0.3.15** (versionCode 106).
- Dernière pré-release GitHub publiée : **0.3.10** (versionCode 101) :
  https://github.com/activa73/ev-data/releases/tag/v0.3.10 — les versions
  ultérieures seront publiées à un jalon via `scripts/publish-github.sh` ou
  `scripts/finish.sh ... --publish`.
- Fonctionnalités en cours de stabilisation et de test.
- Les API utilisées et le format des données peuvent encore évoluer.
- Aucune garantie de stabilité, de conservation des données ou de compatibilité
  entre versions n’est fournie à ce stade.
- **Ne pas installer sur un téléphone utilisé au quotidien pour le moment.**

## Fonctionnalités principales

- Télémétrie Renault Kamereon (batterie, charge, climat, localisation, infos
  véhicule et contrats) avec diagnostic détaillé et résumé lisible des erreurs.
- Télémétrie OBD2 en lecture seule (UDS `0x22` via Bluetooth SPP) en complément
  prioritaire de Kamereon avec repli Kamereon et badge de provenance.
- OBD capture local (accès par code depuis Réglages avancés) : import `.csv` /
  `.csp` avec tous les paramètres cochés par défaut, lecture simple ou continue
  UDS `0x22`, liste des paramètres acquis (`*_Input_liste.csv`) enregistrée
  automatiquement dans le stockage de l’application à l’arrêt de la lecture
  continue et jointe à l’export, exports simples/continus horodatés
  `AAAAMMJJ-HHmmss.csv`, capture audio `.m4a` et GPS `.gpx` optionnelles,
  maintien en veille pendant la capture et reconnexion automatique unique en cas
  de coupure Bluetooth (`BT socket closed`).
- Trajets et recharges automatiques, carte du trajet avec drapeaux départ/arrivée,
  badge de source de télémétrie (OBD2/Kamereon) et export GPX du trajet, modes
  Vitesse, Dénivelé et Conso / Regen avec légende compacte, graphiques Trajet et
  Recharge avec zoom par pincement, info-bulles interactives.
- Statistiques par période avec graphiques et info-bulles, export tableur.
- Stockage local Room offline-first et synchronisation Supabase optionnelle.
- Sauvegarde/restauration locale et widget Android.

## Démarrage automatique des trajets

Pour démarrer un trajet sans ouvrir l’application, EV Data doit disposer de :

- la localisation précise et **« à tout moment »** (Autorisations > Localisation >
  Tout autoriser) ;
- l’**optimisation batterie désactivée** (Batterie > Sans restriction / Autoriser
  en arrière-plan) ;
- les **notifications autorisées** ;
- la **MAC Bluetooth du véhicule** renseignée dans Réglages avancés et **connectée** :
  un trajet ne démarre automatiquement que lorsque le Bluetooth de ce véhicule est
  effectivement relié au téléphone.

Un bandeau sur l’accueil et le statut dans Réglages avancés signalent les éléments
manquants. Sur Samsung, vérifier aussi que l’application n’est pas mise en veille
(Batterie > Limites d’utilisation en arrière-plan).

## Documentation

- `docs/UPDATES.md` : construction des releases, signature, mise à jour ADB/Wi-Fi,
  GitHub Releases et Obtainium.
- `CAHIER_DES_CHARGES.md` : spécifications fonctionnelles.

## Développement

```bash
./gradlew testDebugUnitTest assembleDebug
```

Le mode Mock est réservé aux builds de développement (`-PuseMockTelemetry=true`).
