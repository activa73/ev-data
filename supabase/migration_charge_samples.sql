-- Migration Supabase pour la synchronisation des points de charge EV Data.
-- À exécuter une fois dans SQL Editor si la base existe déjà.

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
