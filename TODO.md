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
- [ ] Choisir un nom et une icône pour l'application, généralisables aux autres véhicules électriques Renault.
  - Cœur de l’app à mettre en avant : **récapitulatif des trajets, des recharges et des coûts** (journal + bilan).
  - Éviter d’utiliser « Renault », « R5 » ou le logo losange dans le nom et l’icône (risque de marque) ; vérifier la disponibilité INPI/EUIPO et sur les stores.
  - Si la compatibilité Renault est mentionnée : formule descriptive et disclaimer « application non officielle, non affiliée à Renault ».
  - Pistes de noms : VoltBilan, Bilan EV, Triplog, ChargeLog, RécapVolt, WattJournal, Voltlog, WattRoute.
  - Pistes d’icônes : carnet/reçu avec éclair, graphique + éclair, éclair dans une épingle de carte, route et prise réunies, monogramme abstrait neutre.
