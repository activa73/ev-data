-- Schéma EV Data pour Supabase (à exécuter une seule fois dans SQL Editor).
-- Compte partagé email/mot de passe saisi sur les deux téléphones ; les policies RLS
-- isolent les données par auth.uid().

create table if not exists public.trips (
  id text primary key,
  user_id text not null,
  vehicle_profile_name text,
  battery_capacity_kwh double precision,
  start_time timestamptz,
  end_time timestamptz,
  start_address text,
  end_address text,
  distance_km double precision,
  duration_sec bigint,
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
  category text default 'PERSO',
  created_at timestamptz,
  driver_label text,
  updated_at timestamptz not null default now(),
  duplicate_of text,
  deleted_at timestamptz
);

create table if not exists public.trip_routes (
  trip_id text primary key references public.trips(id) on delete cascade,
  user_id text not null,
  points jsonb not null default '[]'::jsonb
);

create table if not exists public.charges (
  id text primary key,
  user_id text not null,
  vehicle_profile_name text,
  battery_capacity_kwh double precision,
  start_time timestamptz,
  end_time timestamptz,
  location_name text,
  latitude double precision,
  longitude double precision,
  start_battery_pct integer,
  end_battery_pct integer,
  energy_added_kwh double precision,
  avg_power_kw double precision,
  cost_eur double precision,
  created_at timestamptz,
  driver_label text,
  updated_at timestamptz not null default now(),
  duplicate_of text,
  deleted_at timestamptz,
  location_type text
);

create index if not exists trips_user_id_idx on public.trips(user_id);
create index if not exists charges_user_id_idx on public.charges(user_id);

alter table public.trips enable row level security;
alter table public.trip_routes enable row level security;
alter table public.charges enable row level security;

drop policy if exists "evdata own trips" on public.trips;
create policy "evdata own trips" on public.trips
  for all
  using (auth.uid()::text = user_id)
  with check (auth.uid()::text = user_id);

drop policy if exists "evdata own trip routes" on public.trip_routes;
create policy "evdata own trip routes" on public.trip_routes
  for all
  using (auth.uid()::text = user_id)
  with check (auth.uid()::text = user_id);

drop policy if exists "evdata own charges" on public.charges;
create policy "evdata own charges" on public.charges
  for all
  using (auth.uid()::text = user_id)
  with check (auth.uid()::text = user_id);

grant usage on schema public to authenticated;
grant select, insert, update, delete
  on public.trips, public.trip_routes, public.charges
  to authenticated;

create or replace function public.evdata_set_updated_at()
returns trigger
language plpgsql
as $$
begin
  new.updated_at = coalesce(new.updated_at, now());
  return new;
end;
$$;

drop trigger if exists trips_set_updated_at on public.trips;
create trigger trips_set_updated_at
before insert or update on public.trips
for each row execute function public.evdata_set_updated_at();

drop trigger if exists charges_set_updated_at on public.charges;
create trigger charges_set_updated_at
before insert or update on public.charges
for each row execute function public.evdata_set_updated_at();

create table if not exists public.charge_samples (
  charge_id text not null,
  user_id text not null,
  sampled_at timestamptz not null,
  battery_pct integer,
  power_kw double precision,
  primary key (charge_id, sampled_at)
);

create index if not exists charge_samples_user_id_idx on public.charge_samples(user_id);
create index if not exists charge_samples_charge_id_idx on public.charge_samples(charge_id);

alter table public.charge_samples enable row level security;

drop policy if exists "evdata own charge samples" on public.charge_samples;
create policy "evdata own charge samples" on public.charge_samples
  for all
  using (auth.uid()::text = user_id)
  with check (auth.uid()::text = user_id);

grant select, insert, update, delete on public.charge_samples to authenticated;
