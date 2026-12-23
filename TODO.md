### **TODO**  
   
### **4. Indicateur de synchronisation**  
- Ajouter un badge discret **« Synchronisé / En attente »** affichant le nombre d'éléments non synchronisés, pour rendre visible l'état du fonctionnement *offline-first*.  

### **5. Intégration OBD-II / vLinker MC (plus tard)**
- Ajouter un `ObdTelemetryProvider` en lecture seule via **Vgate vLinker MC** (ELM327 v2.3, CAN 29 bits, ISO-TP).
- S’appuyer sur le dépôt `bchaintreuil/renault-5-e-tech-obd` et `data/pids-29bit.csv` (BMS `DB`, superviseur `DA`).
- Lire en live : SOC, tension/courant pack, puissance calculée (V × I), températures, vitesse, odomètre, énergie régénérée.
- Recalibrer les trajets en direct avec les données BMS réelles.
- Prévoir un fallback Kamereon/GPS si l’adaptateur OBD n’est pas branché.
   
