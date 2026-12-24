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

- Fonctionnalités en cours de stabilisation et de test.
- Les API utilisées et le format des données peuvent encore évoluer.
- Aucune garantie de stabilité, de conservation des données ou de compatibilité
  entre versions n’est fournie à ce stade.
- **Ne pas installer sur un téléphone utilisé au quotidien pour le moment.**

## Documentation

- `docs/UPDATES.md` : construction des releases, signature, mise à jour ADB/Wi-Fi,
  GitHub Releases et Obtainium.
- `CAHIER_DES_CHARGES.md` : spécifications fonctionnelles.

## Développement

```bash
./gradlew testDebugUnitTest assembleDebug
```

Le mode Mock est réservé aux builds de développement (`-PuseMockTelemetry=true`).
