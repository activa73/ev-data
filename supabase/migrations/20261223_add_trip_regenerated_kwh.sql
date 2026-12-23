-- Énergie récupérée par régénération pendant les trajets (kWh)
alter table trips
  add column if not exists regenerated_kwh double precision;
