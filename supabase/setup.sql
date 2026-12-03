-- Ejecuta este script una sola vez en Supabase > SQL Editor > New query.
create table if not exists public.reports (
    client_id uuid primary key,
    report_type text not null check (report_type in ('Bache', 'Alumbrado')),
    description text not null check (char_length(description) <= 1000),
    latitude double precision not null check (latitude between -90 and 90),
    longitude double precision not null check (longitude between -180 and 180),
    created_at timestamptz not null
);

alter table public.reports enable row level security;
grant usage on schema public to anon;
grant select, insert on public.reports to anon;

drop policy if exists "Public can read reports" on public.reports;
create policy "Public can read reports"
    on public.reports for select to anon
    using (true);

drop policy if exists "Public can create reports" on public.reports;
create policy "Public can create reports"
    on public.reports for insert to anon
    with check (
        char_length(description) <= 1000
        and report_type in ('Bache', 'Alumbrado')
        and latitude between -90 and 90
        and longitude between -180 and 180
    );
