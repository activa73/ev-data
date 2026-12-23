# TODO

## Trajets — calcul du coût
- [ ] Ajuster la méthode de calcul du coût des trajets (`TripRecordingService.finalizeAndStop`).
  - Méthode actuelle : `consommation / 100 × distance × tariffHpEurPerKwh`.
  - Coût `null` si la distance est nulle ou le profil véhicule absent ; figé à l’enregistrement du trajet.
  - Points à revoir dans la méthode : distinction HP/HC éventuelle, recalcul lors des changements de tarif.

## 4. Détail trajet plus analytique
- [ ] Afficher l’énergie nette consommée − récupérée, la part récupérée en %, et éventuellement un petit profil d’altitude ou de puissance.
  - Cohérent avec la nouvelle donnée de régénération.

## 5. Statistiques : comparaison et coût réel
- [ ] Comparer la période à la précédente.
- [ ] Ajouter un coût moyen par recharge et un coût par 100 km.
- [ ] Pour Énergie consommée / récupérée, afficher aussi le total net de la période.

## 6. Indicateur de synchronisation
- [ ] Ajouter un badge discret « synchronisé / en attente » avec le nombre d’éléments non synchronisés, pour rassurer sur le fonctionnement offline-first.

## Nom et icône de l'application
- [x] Choisir le nom : **EV Data** (libre sur l’App Store et Google Play ; domaines `evdata.com/.fr/.app/.io/.eu` déjà pris, `ev-data.fr` semble libre ; vérifier INPI/EUIPO avant dépôt).
  - Cœur de l’app mis en avant : **récapitulatif des trajets, des recharges et des coûts** (journal + bilan).
  - Éviter « Renault », « R5 » et le logo losange dans le nom et l’icône ; si compatibilité mentionnée : disclaimer « application non officielle, non affiliée à Renault ».
- [ ] Icône / logo : à faire réaliser ailleurs (pas de génération interne).
