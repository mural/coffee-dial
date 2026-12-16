create table if not exists spots (
  id text primary key,
  stage text not null check (stage in ('production', 'preview')),
  seller_sub text not null,
  seller_name text not null,
  neighborhood text not null,
  street text not null,
  number_hint text not null default '',
  size text not null check (size in ('compact', 'sedan', 'suv')),
  leave_in_minutes integer not null,
  price_ars integer not null,
  notes text not null default '',
  status text not null check (status in ('open', 'reserved', 'paid', 'arrived', 'completed', 'cancelled')),
  buyer_sub text,
  buyer_name text,
  handover_code text,
  sample boolean not null default false,
  created_at timestamptz not null default now(),
  reserved_at timestamptz,
  paid_at timestamptz,
  arrived_at timestamptz,
  completed_at timestamptz
);

create index if not exists spots_stage_status_idx on spots (stage, status, created_at desc);
create index if not exists spots_seller_idx on spots (stage, seller_sub, created_at desc);
create index if not exists spots_buyer_idx on spots (stage, buyer_sub, created_at desc);

create table if not exists payments (
  id text primary key,
  stage text not null check (stage in ('production', 'preview')),
  spot_id text not null references spots (id),
  buyer_sub text not null,
  amount_ars integer not null,
  status text not null check (status in ('held', 'released', 'refunded')),
  method text not null default 'demo',
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists payments_spot_idx on payments (spot_id);

insert into spots (
  id, stage, seller_sub, seller_name, neighborhood, street, number_hint, size,
  leave_in_minutes, price_ars, notes, status, sample
) values
  ('sample-palermo-prod', 'production', 'sample:lucia', 'Lucía', 'Palermo', 'Honduras', 'al 4800', 'compact', 12, 3500, 'Me voy en un rato. El auto es chico y deja el cordón libre.', 'open', true),
  ('sample-recoleta-prod', 'production', 'sample:martin', 'Martín', 'Recoleta', 'Junín', 'al 1200', 'sedan', 20, 4200, 'Estoy frente a la plaza. Espero hasta que llegues.', 'open', true),
  ('sample-crespo-prod', 'production', 'sample:sofia', 'Sofía', 'Villa Crespo', 'Thames', 'al 700', 'suv', 8, 5000, 'Lugar amplio, apto camioneta. Aviso cuando salgo.', 'open', true),
  ('sample-palermo-preview', 'preview', 'sample:lucia', 'Lucía', 'Palermo', 'Honduras', 'al 4800', 'compact', 12, 3500, 'Me voy en un rato. El auto es chico y deja el cordón libre.', 'open', true),
  ('sample-recoleta-preview', 'preview', 'sample:martin', 'Martín', 'Recoleta', 'Junín', 'al 1200', 'sedan', 20, 4200, 'Estoy frente a la plaza. Espero hasta que llegues.', 'open', true),
  ('sample-crespo-preview', 'preview', 'sample:sofia', 'Sofía', 'Villa Crespo', 'Thames', 'al 700', 'suv', 8, 5000, 'Lugar amplio, apto camioneta. Aviso cuando salgo.', 'open', true)
on conflict (id) do nothing;
