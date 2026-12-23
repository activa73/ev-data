# TODO

## Trajets — calcul du coût
- [ ] Ajuster la méthode de calcul du coût des trajets (`TripRecordingService.finalizeAndStop`).
  - Méthode actuelle : `consommation / 100 × distance × tariffHpEurPerKwh`.
  - Coût `null` si la distance est nulle ou le profil véhicule absent ; figé à l’enregistrement du trajet.
  - Points à revoir dans la méthode : distinction HP/HC éventuelle, recalcul lors des changements de tarif.
