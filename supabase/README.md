# Configuration Supabase (développeur uniquement)

L'utilisateur final de l'application n'a rien à configurer : la session Supabase est créée automatiquement en anonyme.

## Mise en place une seule fois

1. Créer un projet sur https://supabase.com/dashboard.
2. Activer **Authentication → Sign In / Providers → Anonymous sign-ins**.
3. Ouvrir **SQL Editor**, coller le contenu de `supabase/schema.sql`, puis exécuter.
4. Renseigner uniquement ces deux clés dans `local.properties` (fichier non versionné) :
   ```properties
   supabase.url=https://TON-PROJET.supabase.co
   supabase.anonKey=TA_CLE_ANON_PUBLIC
   ```
5. Reconstruire l'APK (`./gradlew assembleDebug` ou release). Les clés sont intégrées via `BuildConfig`.

La clé `anon` est publique par conception ; les policies RLS du schéma protègent les données par utilisateur anonyme (`auth.uid()`).
