-- ============================================================================
-- 001_accounts.sql
-- EZfinance · Wallets / Money Accounts Schema, Triggers, Indexes & RLS
-- Idempotent migration for Built-in and BYO Supabase PostgreSQL projects.
-- ============================================================================

create extension if not exists pgcrypto;

-- Shared updated_at trigger helper (safe search_path)
create or replace function public.ez_set_updated_at()
returns trigger
language plpgsql
security invoker
set search_path = public
as $$
begin
  new.updated_at = now();
  return new;
end;
$$;

-- ----------------------------------------------------------------------------
-- Table: public.money_accounts
-- Android local table: `wallets` | Cloud sync table: `money_accounts`
-- Models: AccountRow, AccountInsert, AccountUpdate, AccountActiveUpdate
-- ----------------------------------------------------------------------------
create table if not exists public.money_accounts (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users (id) on delete cascade,
  name text not null,
  type text not null,
  currency text not null default 'USD',
  opening_balance numeric(18,4) not null default 0,
  institution text,
  is_active boolean not null default true,
  notes text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

-- Idempotent column upgrades for existing projects
alter table public.money_accounts add column if not exists institution text;
alter table public.money_accounts add column if not exists is_active boolean not null default true;
alter table public.money_accounts add column if not exists notes text;
alter table public.money_accounts add column if not exists created_at timestamptz not null default now();
alter table public.money_accounts add column if not exists updated_at timestamptz not null default now();

-- Constraints (idempotent drop + add)
alter table public.money_accounts drop constraint if exists money_accounts_name_len_chk;
alter table public.money_accounts add constraint money_accounts_name_len_chk
  check (char_length(trim(name)) between 1 and 80);

alter table public.money_accounts drop constraint if exists money_accounts_type_chk;
alter table public.money_accounts add constraint money_accounts_type_chk
  check (type in ('checking', 'savings', 'cash', 'credit', 'investment', 'other'));

alter table public.money_accounts drop constraint if exists money_accounts_currency_len_chk;
alter table public.money_accounts add constraint money_accounts_currency_len_chk
  check (char_length(trim(currency)) = 3);

-- Indexes
create index if not exists idx_money_accounts_user_created
  on public.money_accounts (user_id, created_at asc);

create index if not exists idx_money_accounts_user_active
  on public.money_accounts (user_id, is_active);

-- Trigger
drop trigger if exists trg_money_accounts_updated_at on public.money_accounts;
create trigger trg_money_accounts_updated_at
  before update on public.money_accounts
  for each row
  execute function public.ez_set_updated_at();

-- Grants & Row Level Security
alter table public.money_accounts enable row level security;

grant select, insert, update, delete on public.money_accounts to authenticated;

drop policy if exists "money_accounts_select_own" on public.money_accounts;
create policy "money_accounts_select_own" on public.money_accounts
  for select to authenticated
  using ((select auth.uid()) = user_id);

drop policy if exists "money_accounts_insert_own" on public.money_accounts;
create policy "money_accounts_insert_own" on public.money_accounts
  for insert to authenticated
  with check ((select auth.uid()) = user_id);

drop policy if exists "money_accounts_update_own" on public.money_accounts;
create policy "money_accounts_update_own" on public.money_accounts
  for update to authenticated
  using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id);

drop policy if exists "money_accounts_delete_own" on public.money_accounts;
create policy "money_accounts_delete_own" on public.money_accounts
  for delete to authenticated
  using ((select auth.uid()) = user_id);
