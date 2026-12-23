# Cahier des Charges : R5 E-Tech Companion (Générique & Multi-profils)

## 1. Objectif du projet

Développer une application Android personnelle dédiée au suivi statistique et analytique de la gamme **Renault 5 E-Tech électrique** (et de tout autre véhicule électrique via profil configurable), inspirée de *TeslaMate*, *Tessie* et *MyToyota*.
L'application collecte la télémétrie véhicule (via une couche `TelemetryProvider` interchangeable) et les capteurs GPS du smartphone, reconstitue l'historique complet des trajets et des recharges en s'appuyant sur le profil véhicule actif, sauvegarde les données sur Supabase (consultation PC) et génère des bilans hebdomadaires, mensuels et annuels.

## 2. Profil véhicule & Paramètres d'entrée (DataStore)

Aucune caractéristique physique ou énergétique n'est figée en dur dans les calculs. À l'onboarding (ou dans l'écran Réglages), l'utilisateur sélectionne un **profil prédéfini** ou saisit manuellement un **profil personnalisé** (`VehicleSpecs`) :

### Profils prédéfinis fournis à titre indicatif

| Paramètre | R5 E-Tech 40 kWh (Urban Range) | R5 E-Tech 52 kWh (Comfort Range) | Personnalisé |
| :--- | :--- | :--- | :--- |
| **Capacité utile batterie ($C_{bat}$)** | `40.0 kWh` | `52.0 kWh` | Saisie libre (`kWh`) |
| **Masse de référence ($m$, véhicule + conducteur)** | `1425 kg` (1350 + 75) | `1525 kg` (1450 + 75) | Saisie libre (`kg`) |
| **Surface frontale × Cx ($S C_x$)** | `0.68 m²` | `0.68 m²` | Saisie libre (`m²`) |
| **Coefficient de roulement ($C_{rr}$)** | `0.011` | `0.011` | Saisie libre |
| **Puissance max traction ($P_{max}$)** | `90 kW` (ou `70 kW` selon version) | `110 kW` | Saisie libre (`kW`) |
| **Puissance max régénération ($P_{regen}$)** | `-55 kW` | `-65 kW` | Saisie libre (`kW`) |

### Paramètres globaux utilisateur (modifiables dans Réglages)

* **Rendement moteur (traction)** : `0.90` (par défaut)
* **Rendement régénération (freinage)** : `0.70` (par défaut)
* **Tarif électricité** : `0.20 €/kWh` (Heures Creuses) / `0.27 €/kWh` (Heures Pleines)
* **Véhicule thermique de comparaison** : `6.0 L/100 km` à `1.80 €/L`

*Chaque trajet et chaque recharge mémorise l'identifiant du profil (`vehicle_profile_id`) ou un snapshot de `battery_capacity_kwh` utilisé au moment du calcul afin que changer de véhicule n'altère pas l'historique.*

## 3. Architecture de collecte des données

### A. Couche `TelemetryProvider` (API découplée)

Interface unique exposant l'état véhicule (`batteryPct`, `rangeKm`, `odometerKm`, `chargingStatus`, `chargingPowerKw`, `latitude`, `longitude`, `hvacStatus`, `timestamp`) :

1. **`MockTelemetryProvider` (défaut MVP)** : simule un VE paramétré par le `VehicleSpecs` actif (roulage, stationnement, recharge).
2. **`KamereonTelemetryProvider` (API Cloud Renault)** : reproduction du flux Gigya -> JWT -> Kamereon (basé sur la doc open-source `renault-api`). Endpoints : `battery-status`, `cockpit`, `location`, `hvac-status`.
   * **Planification** : `WorkManager` avec intervalle indicatif de 15 min (soumis à Android Doze / réseau), plus appel au début d'un trajet (connexion Bluetooth) et appel différé 60 s après la fin (déconnexion Bluetooth).
3. **`MqttHomeAssistantProvider` (optionnel)** : permet à terme de lire un flux local/MQTT (ex. `r5_connect/#`) sans dépendre du cloud Renault.

### B. Détection automatique des trajets (Bluetooth + GPS)

* **Déclencheur** : `BroadcastReceiver` écoutant `BluetoothDevice.ACTION_ACL_CONNECTED` / `ACTION_ACL_DISCONNECTED` filtré sur l'adresse MAC du système multimédia du véhicule (sélectionnable dans les réglages).
* **Permissions & robustesse** : gestion explicite des permissions runtime (`BLUETOOTH_CONNECT`, `ACCESS_FINE_LOCATION`, `FOREGROUND_SERVICE_LOCATION`, notifications), arrêt propre du `ForegroundService` en cas d'arrêt prolongé (timeout configurable, ex. 10 min à vitesse nulle) et tolérance aux coupures GPS (tunnels, ponts).
* **Enregistrement** : toutes les **3 secondes** en mouvement : `latitude`, `longitude`, `speedKmh`, `altitudeMeters`, `timestamp`.
* **Décimation** : ne pas enregistrer les points redondants lorsque le véhicule est à l'arrêt (`speed < 1 km/h`) afin de réduire le volume stocké.

### C. Modèle physique & estimation énergétique (+ ou - kW)

* **Lissage d'altitude** : filtre passe-bas / moyenne glissante sur 5 points avec bornage de pente max (ex. ±15 %) pour éviter les pics de puissance fictifs liés au bruit GPS.
* **Calcul entre deux points** $t_1$ **et** $t_2$ ($\Delta t$ en s, $v$ en m/s, $h$ en m, $g = 9.81$) en utilisant les valeurs de `VehicleSpecs` :
  * $\Delta E_c = \frac{1}{2} \cdot m \cdot (v_2^2 - v_1^2)$
  * $\Delta E_p = m \cdot g \cdot (h_2 - h_1)$
  * $E_{forces} = \left(C_{rr} \cdot m \cdot g \cdot v_{moy} + \frac{1}{2} \cdot 1.225 \cdot S C_x \cdot v_{moy}^3\right) \cdot \Delta t$
  * $E_{brute} = \Delta E_c + \Delta E_p + E_{forces}$
  * Si $E_{brute} > 0$ (traction) : $P_{kW} = \frac{E_{brute}}{\eta_{traction} \cdot \Delta t \cdot 1000}$
  * Si $E_{brute} < 0$ (régénération) : $P_{kW} = \frac{E_{brute} \cdot \eta_{regen}}{\Delta t \cdot 1000}$
  * **Bornage** : limiter $P_{kW}$ à la plage `[P_regen ; P_max]` définie dans `VehicleSpecs`.
* **Calibrage de fin de trajet** :
  * À la réception du `%` batterie d'arrivée, calculer $E_{reelle} = \frac{\Delta\%}{100} \times C_{bat}$.
  * **Condition de déclenchement** : n'appliquer le facteur correctif proportionnel que si la distance est $\ge 5\text{ km}$ **et** $\vert{}\Delta\%\vert{} \ge 3\,\%$ (évite d'amplifier l'erreur de quantification sur les trajets courts). Borner le facteur correctif (ex. `[0.5 ; 1.8]`).

### D. Détection automatique des recharges

* Détection du passage de `chargingStatus` à actif.
* Enregistrement : heure de début/fin, `% départ -> % arrivée`, `kWh ajoutés` estimés à partir de $C_{bat}$, puissance moyenne (kW), lieu (Domicile / Travail / Extérieur) et coût calculé (€).
* *Note* : la régulation dynamique de charge (wallbox / Linky TIC) reste hors périmètre.

## 4. Écrans et Fonctionnalités UI

### Onglet 1 : Tableau de bord (Accueil)

* Carte état véhicule : nom du profil actif (ex. *R5 52 kWh*, *R5 40 kWh*, ou nom personnalisé), jauge batterie (%), autonomie restante (km), statut (Stationnée, En conduite, En charge + puissance kW), kilométrage total, source de données active (Mock / Renault / MQTT) et horodatage.
* Carte « Dernier trajet » : aperçu du tracé, distance, durée, conso moyenne (`kWh/100 km`), score d'éco-conduite sur 100.

### Onglet 2 : Journal des trajets & Carte interactive MapLibre

* Liste chronologique avec recherche et filtre **Tous / Perso / Pro**.
* **Écran Détail d'un trajet** :
  * **Carte interactive MapLibre GL Native** avec sélecteur flottant à 3 modes (`LineLayer` GeoJSON) :
    1. **Vitesse** : Vert (< 50 km/h) -> Jaune/Orange (50–90 km/h) -> Rouge (> 110 km/h).
    2. **Dénivelé** : Bleu (bas) -> Vert -> Marron/Rouge (haut).
    3. **Conso / Regen (+ ou -)** : Rouge/Orange (`+` kW) <-> Vert émeraude (`-` kW).
  * **Graphique synchronisé (Vico)** : double courbe (Vitesse + Puissance kW) avec curseur lié à la carte.
  * Résumé chiffré : Départ/Arrivée, distance, durée, vitesse moy/max, dénivelé +/-, `%` batterie début/fin, kWh consommés, `kWh/100 km`, coût (€), bascule Perso/Pro.

### Onglet 3 : Recharges

* Historique des sessions de charge, filtre par lieu, total kWh rechargés et dépenses mensuelles.

### Onglet 4 : Statistiques & Bilans

* Sélecteur de période : **Semaine / Mois / Année / Tout**.
* Indicateurs : distance totale, temps de conduite, conso moyenne (`kWh/100 km`), graphique mensuel.
* **Comparateur Électrique vs Thermique** : coût électricité vs essence équivalent (économie nette €).
* **Export** : fichier `.csv` (compatible Excel) des trajets et recharges.

### Écran Réglages (Onboarding & Configuration)

* Sélection du profil véhicule (prédéfini ou personnalisé) et édition des paramètres `VehicleSpecs` (`C_bat`, masse, `SCx`, `Crr`, `P_max`, `P_regen`, rendements).
* Sélection de la source `TelemetryProvider` (Mock / Kamereon / MQTT) et de l'adresse MAC Bluetooth.
* Tarifs électriques (HP/HC) et paramètres du véhicule thermique de comparaison.

## 5. Schéma Base de Données Cloud (Supabase / PostgreSQL)

À exécuter dans l'éditeur SQL de Supabase. Les points GPS utilisent un format tableau compact `[lat, lng, alt, spd, pwr, ts]` (ou encodage décimé) pour économiser le quota gratuit :

```sql
-- Table des trajets
create table trips (
  id uuid primary key,
  user_id uuid references auth.users not null,
  vehicle_profile_name text,
  battery_capacity_kwh double precision not null,
  start_time timestamptz not null,
  end_time timestamptz,
  start_address text,
  end_address text,
  distance_km double precision,
  duration_sec integer,
  avg_speed_kmh double precision,
  max_speed_kmh double precision,
  elevation_gain_m double precision,
  elevation_loss_m double precision,
  start_battery_pct integer,
  end_battery_pct integer,
  energy_consumed_kwh double precision,
  regenerated_kwh double precision,
  consumption_kwh_100km double precision,
  estimated_cost_eur double precision,
  eco_score integer,
  category text default 'PERSO', -- 'PERSO' ou 'PRO'
  created_at timestamptz default now()
);

-- Table des points GPS (tableau compact par point : [lat, lng, alt, spd, pwr, ts])
create table trip_routes (
  trip_id uuid primary key references trips(id) on delete cascade,
  user_id uuid references auth.users not null,
  points jsonb not null
);

-- Table des recharges
create table charges (
  id uuid primary key,
  user_id uuid references auth.users not null,
  vehicle_profile_name text,
  battery_capacity_kwh double precision not null,
  start_time timestamptz not null,
  end_time timestamptz,
  location_name text,
  latitude double precision,
  longitude double precision,
  start_battery_pct integer,
  end_battery_pct integer,
  energy_added_kwh double precision,
  avg_power_kw double precision,
  cost_eur double precision,
  created_at timestamptz default now()
);

-- Sécurité Row Level Security (RLS)
alter table trips enable row level security;
alter table trip_routes enable row level security;
alter table charges enable row level security;

create policy "Users manage own trips" on trips for all using (auth.uid() = user_id);
create policy "Users manage own routes" on trip_routes for all using (auth.uid() = user_id);
create policy "Users manage own charges" on charges for all using (auth.uid() = user_id);
```