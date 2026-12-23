### **TODO**  
   
 **1. Trajets — calcul du coût**  
- **Point d'entrée :** TripRecordingService.finalizeAndStop  
- **Méthode actuelle :** (consommation / 100) × distance × tariffHpEurPerKwh  
- **Règles de gestion actuelles :**  
  - Coût défini à null si la distance est nulle ou si le profil véhicule est absent.  
  - Valeur figée à l'enregistrement du trajet.  
- **Points à revoir :**  
  - Prise en charge éventuelle de la distinction **HP / HC** (selon l'horaire du trajet ou le profil tarifaire).  
  - Gestion du **recalcul** (ou non) en cas de changement ultérieur de tarif.  
### **2. Détail trajet plus analytique**  
- Afficher l'**énergie nette** (consommée − récupérée).  
- Afficher la **part récupérée en %** (cohérent avec la nouvelle donnée de régénération).  
- En option : ajouter un mini-graphique de **profil d'altitude** ou de **puissance**.  
### **3. Statistiques — comparaison et coût réel**  
- Ajouter la **comparaison de la période en cours** avec la période précédente.  
- Afficher le **coût moyen par recharge** et le **coût aux 100 km**.  
- Pour la section *Énergie consommée / récupérée*, ajouter le **total net de la période**.  
### **4. Indicateur de synchronisation**  
- Ajouter un badge discret **« Synchronisé / En attente »** affichant le nombre d'éléments non synchronisés, pour rendre visible l'état du fonctionnement *offline-first*.  

### **5. Intégration OBD-II / vLinker MC (plus tard)**
- Ajouter un `ObdTelemetryProvider` en lecture seule via **Vgate vLinker MC** (ELM327 v2.3, CAN 29 bits, ISO-TP).
- S’appuyer sur le dépôt `bchaintreuil/renault-5-e-tech-obd` et `data/pids-29bit.csv` (BMS `DB`, superviseur `DA`).
- Lire en live : SOC, tension/courant pack, puissance calculée (V × I), températures, vitesse, odomètre, énergie régénérée.
- Recalibrer les trajets en direct avec les données BMS réelles.
- Prévoir un fallback Kamereon/GPS si l’adaptateur OBD n’est pas branché.
   
