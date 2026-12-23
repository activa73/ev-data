# TODO

## Trajets — calcul du coût
- [ ] Revoir et fiabiliser le calcul du coût des trajets (`TripRecordingService.finalizeAndStop`).
  - Calcul actuel : `consommation / 100 × distance × tariffHpEurPerKwh`.
  - Coût `null` si la distance est nulle ou le profil véhicule absent ; figé à l’enregistrement du trajet.
  - À définir : méthode de calcul, distinction HP/HC éventuelle, recalcul lors des changements de tarif.
