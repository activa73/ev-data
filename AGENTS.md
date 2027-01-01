**AGENTS.md - Règles et Contexte du Projet**  
**Format des réponses**  
- Commencer chaque réponse par une ligne `🧠 <niveau> — <raison concise>`, où `<niveau>` est l'effort de raisonnement courant (`none`, `low`, `high` ou `max`) et `<raison>` une justification en quelques mots.  
- Exemple : `🧠 low — modification simple de documentation.`  
**Flux de fin de tâche et boutons de validation**  
- À la fin d'une réponse où du code a été modifié, proposer un choix via l'outil `question` **uniquement si une action de fin est pertinente** (installer, committer, pousser, publier). Ne pas poser de question pour une discussion, une lecture ou une modification sans suite utile.  
- Adapter les boutons au contexte : correction/UI/doc → `Fin patch`, `Installer seulement`, `Rien` ; nouvelle fonctionnalité → `Fin minor` ou `Publier minor` ; rupture → `Fin major` ; itérations non validées sur téléphone → `Installer seulement`, `Rien`. Toujours inclure `Rien pour le moment`. Pré-remplir le message de commit dans la description de l'option.  
- Ne lancer aucune action de fin sans validation explicite par clic ou texte.  
- Script dédié : `scripts/finish.sh <none|patch|minor|major|X.Y.Z> "<message>" [--phone TARGET] [--publish] [--no-install] [--no-push] [--strict]`. Enchaîne tests + assembleRelease, `dist/`, installation, commit, push et publication GitHub optionnelle.  
- Installation seule : `scripts/update-phone.sh <all|auto|pixel|samsung|IP:PORT> --apk <apk>` (par défaut `all` : tente Pixel puis Samsung). Publication seule : `scripts/publish-github.sh`.  
- Bump : `patch` = correction/UI/doc ; `minor` = nouvelle fonctionnalité rétrocompatible ; `major` = rupture ou refonte ; `none` = pas de changement de version.  
- Rythme de publication : utiliser `none` pour les commits intermédiaires, `patch`/`minor` pour un ensemble cohérent validé sur téléphone, et `--publish` uniquement aux jalons destinés à Obtainium ou à une diffusion explicite. Ne pas publier de release GitHub à chaque correctif.  
- Réponses de fin de tâche : résumé court (fichiers modifiés, tests/vérifications, actions effectuées), sans réexpliquer le code déjà connu.  
**Contexte du projet**  
Application Android native (**R5 Companion**) de suivi de télémétrie, trajets et recharges pour la gamme **Renault 5 E-Tech Electric** (et tout véhicule électrique compatible via profil configurable), avec synchronisation cloud Supabase et architecture extensible.  
   
 Les spécifications fonctionnelles complètes se trouvent dans `CAHIER_DES_CHARGES.md`.  
**Stack Technique Imposée**  
- **Langage** : Kotlin (100% Kotlin, pas de Java)  
- **UI** : Jetpack Compose + Material 3 (support thème clair/sombre)  
- **Architecture** : MVVM + Clean Architecture légère (`UI -> ViewModel -> Repository -> DataSources`)  
- **Injection de dépendances** : Hilt  
- **Base locale (Offline-First)** : Room (SQLite)  
- **Préférences** : Jetpack DataStore  
- **Synchro Cloud** : SDK officiel `supabase-kt` (Postgrest + Auth)  
- **Réseau** : Ktor Client + Kotlinx Serialization  
- **Cartographie** : MapLibre GL Native (sans clé API Google Maps payante)  
- **Graphiques** : Vico (Compose)  
- **Tâches de fond** : WorkManager + ForegroundService (GPS)  
**Commandes de vérification**  
- Compiler le projet : `./gradlew assembleDebug`  
- Lancer les tests unitaires : `./gradlew testDebugUnitTest`  
**Règles de développement**  
1. **Avancer étape par étape** : Ne jamais générer toute l'application d'un coup. Valider chaque module (Contrôleurs/Mock -> Base locale/GPS -> Synchro Supabase -> UI MapLibre/Stats -> API Renault réelle) en compilant avec `./gradlew assembleDebug`.  
2. **Abstraction `TelemetryProvider` & Mode Mock obligatoire** : Toujours découpler la source de données véhicule derrière une interface `TelemetryProvider`. Implémenter d'abord un `MockTelemetryProvider` activable par défaut (`USE_MOCK_TELEMETRY=true`) afin que l'application soit testable et compilable sans identifiants Renault réels.  
3. **Tolérance aux données manquantes** : L'API Renault (Kamereon) pouvant être lente, indisponible ou incomplète, toutes les propriétés de télémétrie doivent être nullables/gérées proprement sans jamais faire planter l'UI ni l'enregistrement GPS.  
4. **Sécurité** : Ne jamais coder en dur d'identifiants My Renault ou clés Supabase. Utiliser `local.properties` / `BuildConfig` pour les clés API et un stockage chiffré approprié (Android Keystore + `EncryptedSharedPreferences` ou équivalent sécurisé compatible avec la version de Jetpack Security retenue) pour les tokens utilisateur.  
5. **Offline-First** : Toute donnée GPS ou trajet doit d'abord être écrite dans Room avant d'être marquée `isSynced = false` pour envoi ultérieur vers Supabase.  
6. **Profil véhicule générique & paramétrable** : Ne **jamais** coder en dur une capacité de batterie (ex. `52.0`), une masse ou des bornes de puissance dans la logique métier. Toujours injecter un objet `VehicleSpecs` issu de `DataStore`, avec support de profils prédéfinis (ex. R5 40 kWh, R5 52 kWh, profil personnalisé).  
7. **Périmètre de sécurité** : L'application est dédiée à la lecture, la journalisation et l'analyse. Elle ne gère pas la régulation de charge critique du domicile (déléguée à la wallbox / TIC local).  
8. Adaptateur cible : **Vgate vLinker MC** (Bluetooth Classic SPP, sans BLE) sur **Renault 5 E-Tech 26b**.  
9. Lecture strictement en **read-only UDS 0x22** (référence bchaintreuil/renault-5-e-tech-obd).  
10. Unités de consommation : **kWh/100 km**.  
