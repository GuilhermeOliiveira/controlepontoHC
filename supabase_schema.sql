-- Schema SQL para o projeto ControlePontoHC no Supabase
-- Execute este script completo no SQL Editor do seu painel Supabase (é seguro reexecutar).

-- 1. Perfis de usuários (vinculado a auth.users)
create table if not exists public.profiles (
    id uuid primary key references auth.users(id) on delete cascade,
    full_name text not null default '',
    cpf text not null default '',
    email text not null default '',
    default_entrada text not null default '08:00',
    default_almoco_inicio text not null default '11:00',
    default_almoco_fim text not null default '12:00',
    default_saida text not null default '17:00',
    annual_vacation_days integer not null default 30,
    updated_at timestamptz not null default now()
);

alter table public.profiles enable row level security;

drop policy if exists "Usuários visualizam o próprio perfil" on public.profiles;
create policy "Usuários visualizam o próprio perfil"
    on public.profiles for select
    using (auth.uid() = id);

drop policy if exists "Usuários criam o próprio perfil" on public.profiles;
create policy "Usuários criam o próprio perfil"
    on public.profiles for insert
    with check (auth.uid() = id);

drop policy if exists "Usuários atualizam o próprio perfil" on public.profiles;
create policy "Usuários atualizam o próprio perfil"
    on public.profiles for update
    using (auth.uid() = id);

-- 2. Registros diários de ponto
create table if not exists public.time_records (
    id text primary key,
    user_id uuid not null references auth.users(id) on delete cascade,
    year integer not null,
    month integer not null,
    day integer not null,
    entrada text,
    almoco_inicio text,
    almoco_fim text,
    saida text,
    day_type text not null default 'NORMAL',
    observacao text not null default '',
    updated_at timestamptz not null default now(),
    unique (user_id, year, month, day)
);

alter table public.time_records enable row level security;

drop policy if exists "Usuários gerenciam os próprios registros de ponto" on public.time_records;
create policy "Usuários gerenciam os próprios registros de ponto"
    on public.time_records for all
    using (auth.uid() = user_id)
    with check (auth.uid() = user_id);

-- 3. Controle de férias
create table if not exists public.vacations (
    id text primary key,
    user_id uuid not null references auth.users(id) on delete cascade,
    start_date text not null,
    end_date text not null,
    sell_days integer not null default 0,
    status text not null default 'PLANEJADA',
    notes text not null default '',
    updated_at timestamptz not null default now()
);

alter table public.vacations enable row level security;

drop policy if exists "Usuários gerenciam as próprias férias" on public.vacations;
create policy "Usuários gerenciam as próprias férias"
    on public.vacations for all
    using (auth.uid() = user_id)
    with check (auth.uid() = user_id);

-- 4. Bucket público no Supabase Storage para atualizações OTA do APK Android
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('app-updates', 'app-updates', true, 52428800, null)
on conflict (id) do update
set public = true,
    file_size_limit = 52428800,
    allowed_mime_types = null;

drop policy if exists "Leitura pública dos APKs de atualização" on storage.objects;
create policy "Leitura pública dos APKs de atualização"
    on storage.objects for select
    using (bucket_id = 'app-updates');

-- 5. Recarrega o cache de schema do PostgREST para eliminar erros 404 imediatamente
notify pgrst, 'reload schema';
