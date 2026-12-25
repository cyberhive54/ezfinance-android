-- ============================================================================
-- 003_groups.sql
-- EZfinance · Split Groups, Normalized Members, Claim Invitations,
-- Split Expenses, Split Shares, Settlements, Non-Recursive RLS & Atomic RPCs
-- Depends on: 001_accounts.sql, 002_ledgers.sql (contacts, shared_comments)
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. Groups
-- Model: GroupRow
-- ----------------------------------------------------------------------------
create table if not exists public.groups (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users (id) on delete cascade,
  name text not null,
  description text,
  default_currency text not null default 'USD',
  invite_code text,
  member_user_ids jsonb not null default '[]'::jsonb,
  archived boolean not null default false,
  deleted_at timestamptz,
  icon text,
  color text,
  simplify_debts boolean not null default true,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

alter table public.groups add column if not exists description text;
alter table public.groups add column if not exists default_currency text not null default 'USD';
alter table public.groups add column if not exists invite_code text;
alter table public.groups add column if not exists member_user_ids jsonb not null default '[]'::jsonb;
alter table public.groups add column if not exists archived boolean not null default false;
alter table public.groups add column if not exists deleted_at timestamptz;
alter table public.groups add column if not exists icon text;
alter table public.groups add column if not exists color text;
alter table public.groups add column if not exists simplify_debts boolean not null default true;
alter table public.groups add column if not exists created_at timestamptz not null default now();
alter table public.groups add column if not exists updated_at timestamptz not null default now();

create unique index if not exists idx_groups_invite_code_unique
  on public.groups (upper(invite_code))
  where invite_code is not null and deleted_at is null;

drop trigger if exists trg_groups_updated_at on public.groups;
create trigger trg_groups_updated_at
  before update on public.groups
  for each row
  execute function public.ez_set_updated_at();

-- ----------------------------------------------------------------------------
-- 2. Group Members (Normalized identity for cloud users & offline placeholders)
-- Model: GroupMemberRow
-- ----------------------------------------------------------------------------
create table if not exists public.group_members (
  id uuid primary key default gen_random_uuid(),
  group_id uuid not null references public.groups (id) on delete cascade,
  user_id uuid references auth.users (id) on delete set null,
  display_name text not null,
  status text not null default 'active',
  role text not null default 'member',
  updated_at timestamptz not null default now()
);

alter table public.group_members drop constraint if exists group_members_status_chk;
alter table public.group_members add constraint group_members_status_chk
  check (status in ('active', 'placeholder', 'removed'));

alter table public.group_members drop constraint if exists group_members_role_chk;
alter table public.group_members add constraint group_members_role_chk
  check (role in ('admin', 'member'));

create unique index if not exists idx_group_members_unique_active_user
  on public.group_members (group_id, user_id)
  where user_id is not null and status <> 'removed';

create index if not exists idx_group_members_group
  on public.group_members (group_id, status);

drop trigger if exists trg_group_members_updated_at on public.group_members;
create trigger trg_group_members_updated_at
  before update on public.group_members
  for each row
  execute function public.ez_set_updated_at();

-- ----------------------------------------------------------------------------
-- 3. Non-Recursive Membership Helpers (SECURITY DEFINER, safe search_path)
-- Prevents infinite recursion in RLS policies across groups/members/expenses.
-- ----------------------------------------------------------------------------
create or replace function public.is_group_member(
  p_group_id uuid,
  p_user_id uuid default auth.uid()
)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select
    p_user_id is not null
    and (
      exists (
        select 1 from public.groups g
        where g.id = p_group_id
          and (g.user_id = p_user_id or g.member_user_ids ? (p_user_id::text))
      )
      or exists (
        select 1 from public.group_members gm
        where gm.group_id = p_group_id
          and gm.user_id = p_user_id
          and gm.status = 'active'
      )
    );
$$;

create or replace function public.is_group_admin(
  p_group_id uuid,
  p_user_id uuid default auth.uid()
)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select
    p_user_id is not null
    and (
      exists (
        select 1 from public.groups g
        where g.id = p_group_id and g.user_id = p_user_id
      )
      or exists (
        select 1 from public.group_members gm
        where gm.group_id = p_group_id
          and gm.user_id = p_user_id
          and gm.status = 'active'
          and gm.role = 'admin'
      )
    );
$$;

grant execute on function public.is_group_member(uuid, uuid) to authenticated;
grant execute on function public.is_group_admin(uuid, uuid) to authenticated;

-- RLS for groups
alter table public.groups enable row level security;
grant select, insert, update, delete on public.groups to authenticated;

drop policy if exists "groups_select_member" on public.groups;
create policy "groups_select_member" on public.groups
  for select to authenticated
  using (public.is_group_member(id, (select auth.uid())));

drop policy if exists "groups_insert_owner" on public.groups;
create policy "groups_insert_owner" on public.groups
  for insert to authenticated
  with check ((select auth.uid()) = user_id);

drop policy if exists "groups_update_admin" on public.groups;
create policy "groups_update_admin" on public.groups
  for update to authenticated
  using (public.is_group_admin(id, (select auth.uid())))
  with check (public.is_group_admin(id, (select auth.uid())));

drop policy if exists "groups_delete_owner" on public.groups;
create policy "groups_delete_owner" on public.groups
  for delete to authenticated
  using ((select auth.uid()) = user_id);

-- RLS for group_members
alter table public.group_members enable row level security;
grant select, insert, update, delete on public.group_members to authenticated;

drop policy if exists "group_members_select_member" on public.group_members;
create policy "group_members_select_member" on public.group_members
  for select to authenticated
  using (public.is_group_member(group_id, (select auth.uid())));

drop policy if exists "group_members_insert_member" on public.group_members;
create policy "group_members_insert_member" on public.group_members
  for insert to authenticated
  with check (
    public.is_group_member(group_id, (select auth.uid()))
    or (
      user_id = (select auth.uid())
      and exists (select 1 from public.groups g where g.id = group_id and g.user_id = (select auth.uid()))
    )
  );

drop policy if exists "group_members_update_admin_or_self" on public.group_members;
create policy "group_members_update_admin_or_self" on public.group_members
  for update to authenticated
  using (
    public.is_group_admin(group_id, (select auth.uid()))
    or user_id = (select auth.uid())
  )
  with check (
    public.is_group_admin(group_id, (select auth.uid()))
    or user_id = (select auth.uid())
  );

drop policy if exists "group_members_delete_admin" on public.group_members;
create policy "group_members_delete_admin" on public.group_members
  for delete to authenticated
  using (public.is_group_admin(group_id, (select auth.uid())));

-- ----------------------------------------------------------------------------
-- 4. Group Member Invitations (Single-use hashed claim tokens, creator/admin only)
-- Model: GroupMemberInvitationRow
-- ----------------------------------------------------------------------------
create table if not exists public.group_member_invitations (
  id uuid primary key default gen_random_uuid(),
  group_id uuid not null references public.groups (id) on delete cascade,
  group_member_id uuid not null references public.group_members (id) on delete cascade,
  claim_token_hash text not null,
  invited_email text,
  invited_user_id uuid references auth.users (id) on delete set null,
  expires_at timestamptz not null,
  consumed_at timestamptz,
  created_by_user_id uuid not null references auth.users (id) on delete cascade
);

create index if not exists idx_group_member_invitations_group
  on public.group_member_invitations (group_id, group_member_id);

alter table public.group_member_invitations enable row level security;
grant select, insert, update on public.group_member_invitations to authenticated;

drop policy if exists "group_member_invitations_select_restricted" on public.group_member_invitations;
create policy "group_member_invitations_select_restricted" on public.group_member_invitations
  for select to authenticated
  using (
    (select auth.uid()) = created_by_user_id
    or (select auth.uid()) = invited_user_id
    or public.is_group_admin(group_id, (select auth.uid()))
  );

drop policy if exists "group_member_invitations_insert_member" on public.group_member_invitations;
create policy "group_member_invitations_insert_member" on public.group_member_invitations
  for insert to authenticated
  with check (
    (select auth.uid()) = created_by_user_id
    and public.is_group_member(group_id, (select auth.uid()))
  );

drop policy if exists "group_member_invitations_update_creator" on public.group_member_invitations;
create policy "group_member_invitations_update_creator" on public.group_member_invitations
  for update to authenticated
  using (
    (select auth.uid()) = created_by_user_id
    or public.is_group_admin(group_id, (select auth.uid()))
  )
  with check (
    (select auth.uid()) = created_by_user_id
    or public.is_group_admin(group_id, (select auth.uid()))
  );

-- ----------------------------------------------------------------------------
-- 5. Group Member Local Map (Owner-private Contact link for a group member)
-- Model: GroupMemberLocalMapRow
-- ----------------------------------------------------------------------------
create table if not exists public.group_member_local_map (
  group_member_id uuid not null references public.group_members (id) on delete cascade,
  owner_user_id uuid not null references auth.users (id) on delete cascade,
  local_contact_id uuid not null references public.contacts (id) on delete cascade,
  updated_at timestamptz not null default now(),
  primary key (group_member_id, owner_user_id)
);

drop trigger if exists trg_group_member_local_map_updated_at on public.group_member_local_map;
create trigger trg_group_member_local_map_updated_at
  before update on public.group_member_local_map
  for each row
  execute function public.ez_set_updated_at();

alter table public.group_member_local_map enable row level security;
grant select, insert, update, delete on public.group_member_local_map to authenticated;

drop policy if exists "group_member_local_map_own" on public.group_member_local_map;
create policy "group_member_local_map_own" on public.group_member_local_map
  for all to authenticated
  using ((select auth.uid()) = owner_user_id)
  with check ((select auth.uid()) = owner_user_id);

-- ----------------------------------------------------------------------------
-- 6. Split Expenses
-- Model: SplitExpenseRow
-- payer_user_id is nullable uuid without auth.users FK so both cloud user IDs
-- and offline placeholder group_member IDs work identically.
-- ----------------------------------------------------------------------------
create table if not exists public.split_expenses (
  id uuid primary key default gen_random_uuid(),
  group_id uuid not null references public.groups (id) on delete cascade,
  payer_user_id uuid,
  title text not null default '',
  amount numeric(18,4) not null,
  amount_minor bigint,
  currency text not null,
  date text not null default '',
  split_rule text not null default 'equal',
  deleted_at timestamptz,
  fx_rate_to_usd numeric(18,6),
  notes text,
  category_id uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists idx_split_expenses_group_date
  on public.split_expenses (group_id, date desc);

drop trigger if exists trg_split_expenses_updated_at on public.split_expenses;
create trigger trg_split_expenses_updated_at
  before update on public.split_expenses
  for each row
  execute function public.ez_set_updated_at();

alter table public.split_expenses enable row level security;
grant select, insert, update, delete on public.split_expenses to authenticated;

drop policy if exists "split_expenses_member_all" on public.split_expenses;
create policy "split_expenses_member_all" on public.split_expenses
  for all to authenticated
  using (public.is_group_member(group_id, (select auth.uid())))
  with check (public.is_group_member(group_id, (select auth.uid())));

-- ----------------------------------------------------------------------------
-- 7. Split Shares
-- Model: SplitShareRow
-- ----------------------------------------------------------------------------
create table if not exists public.split_shares (
  id uuid primary key default gen_random_uuid(),
  split_expense_id uuid not null references public.split_expenses (id) on delete cascade,
  group_id uuid not null references public.groups (id) on delete cascade,
  user_id uuid references auth.users (id) on delete set null,
  contact_id uuid references public.contacts (id) on delete set null,
  group_member_id uuid references public.group_members (id) on delete set null,
  share_amount numeric(18,4) not null,
  share_amount_minor bigint,
  paid_amount numeric(18,4) not null default 0,
  paid_amount_minor bigint,
  currency text not null
);

create index if not exists idx_split_shares_expense
  on public.split_shares (split_expense_id);

create index if not exists idx_split_shares_group
  on public.split_shares (group_id);

alter table public.split_shares enable row level security;
grant select, insert, update, delete on public.split_shares to authenticated;

drop policy if exists "split_shares_member_all" on public.split_shares;
create policy "split_shares_member_all" on public.split_shares
  for all to authenticated
  using (public.is_group_member(group_id, (select auth.uid())))
  with check (public.is_group_member(group_id, (select auth.uid())));

-- ----------------------------------------------------------------------------
-- 8. Group Settlements
-- Model: SettlementRow
-- from_user_id / to_user_id store either cloud user_id or placeholder member id
-- ----------------------------------------------------------------------------
create table if not exists public.settlements (
  id uuid primary key default gen_random_uuid(),
  group_id uuid not null references public.groups (id) on delete cascade,
  from_user_id uuid not null,
  to_user_id uuid not null,
  from_member_id uuid references public.group_members (id) on delete set null,
  to_member_id uuid references public.group_members (id) on delete set null,
  amount numeric(18,4) not null,
  amount_minor bigint,
  currency text not null,
  date text not null default '',
  method text not null default 'other',
  notes text,
  settlement_batch_id uuid,
  deleted_at timestamptz,
  user_id uuid not null references auth.users (id) on delete cascade
);

alter table public.settlements drop constraint if exists settlements_method_chk;
alter table public.settlements add constraint settlements_method_chk
  check (method in ('cash', 'upi', 'bank_transfer', 'other'));

create index if not exists idx_settlements_group_date
  on public.settlements (group_id, date desc);

alter table public.settlements enable row level security;
grant select, insert, update, delete on public.settlements to authenticated;

drop policy if exists "settlements_member_all" on public.settlements;
create policy "settlements_member_all" on public.settlements
  for all to authenticated
  using (public.is_group_member(group_id, (select auth.uid())))
  with check (
    public.is_group_member(group_id, (select auth.uid()))
    and (select auth.uid()) = user_id
  );

-- ----------------------------------------------------------------------------
-- 9. Extend Shared Comments RLS to Group Expenses
-- ----------------------------------------------------------------------------
drop policy if exists "shared_comments_select_accessible" on public.shared_comments;
create policy "shared_comments_select_accessible" on public.shared_comments
  for select to authenticated
  using (
    (select auth.uid()) = author_user_id
    or (
      entity_type = 'ledger_entry'
      and exists (
        select 1 from public.ledger_entries le
        where le.id = entity_id
          and (
            le.user_id = (select auth.uid())
            or (le.sharing_scope = 'shared' and (le.creditor_user_id = (select auth.uid()) or le.debtor_user_id = (select auth.uid())))
          )
      )
    )
    or (
      entity_type = 'split_expense'
      and (
        (group_id is not null and public.is_group_member(group_id, (select auth.uid())))
        or exists (
          select 1 from public.split_expenses se
          where se.id = entity_id and public.is_group_member(se.group_id, (select auth.uid()))
        )
      )
    )
  );

drop policy if exists "shared_comments_insert_accessible" on public.shared_comments;
create policy "shared_comments_insert_accessible" on public.shared_comments
  for insert to authenticated
  with check (
    (select auth.uid()) = author_user_id
    and (
      (
        entity_type = 'ledger_entry'
        and exists (
          select 1 from public.ledger_entries le
          where le.id = entity_id
            and (
              le.user_id = (select auth.uid())
              or (le.sharing_scope = 'shared' and (le.creditor_user_id = (select auth.uid()) or le.debtor_user_id = (select auth.uid())))
            )
        )
      )
      or (
        entity_type = 'split_expense'
        and exists (
          select 1 from public.split_expenses se
          where se.id = entity_id and public.is_group_member(se.group_id, (select auth.uid()))
        )
      )
    )
  );

-- ----------------------------------------------------------------------------
-- 10. Atomic RPCs for Split Expenses, Placeholder Claims, Invite Join & Delete
-- ----------------------------------------------------------------------------

-- Atomic insert/update of split_expenses + split_shares matching CloudSyncManager payload:
-- { "expense": { ... }, "shares": [ ... ] }
create or replace function public.rpc_save_split_expense(
  expense jsonb,
  shares jsonb
)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_expense_id uuid := (expense->>'id')::uuid;
  v_group_id uuid := (expense->>'group_id')::uuid;
  v_share jsonb;
begin
  if v_uid is null then
    raise exception 'Authentication required';
  end if;
  if v_expense_id is null or v_group_id is null then
    raise exception 'expense.id and expense.group_id are required';
  end if;
  if not public.is_group_member(v_group_id, v_uid) then
    raise exception 'Only active group members can save group expenses';
  end if;
  if jsonb_typeof(coalesce(shares, '[]'::jsonb)) <> 'array' then
    raise exception 'shares must be a JSON array';
  end if;

  insert into public.split_expenses (
    id,
    group_id,
    payer_user_id,
    title,
    amount,
    amount_minor,
    currency,
    date,
    split_rule,
    deleted_at,
    fx_rate_to_usd,
    notes,
    category_id,
    updated_at
  ) values (
    v_expense_id,
    v_group_id,
    nullif(expense->>'payer_user_id', '')::uuid,
    coalesce(expense->>'title', ''),
    (expense->>'amount')::numeric(18,4),
    nullif(expense->>'amount_minor', '')::bigint,
    upper(coalesce(expense->>'currency', 'USD')),
    coalesce(expense->>'date', ''),
    coalesce(nullif(expense->>'split_rule', ''), 'equal'),
    nullif(expense->>'deleted_at', '')::timestamptz,
    nullif(expense->>'fx_rate_to_usd', '')::numeric(18,6),
    nullif(expense->>'notes', ''),
    nullif(expense->>'category_id', '')::uuid,
    coalesce(nullif(expense->>'updated_at', '')::timestamptz, now())
  )
  on conflict (id) do update set
    payer_user_id = excluded.payer_user_id,
    title = excluded.title,
    amount = excluded.amount,
    amount_minor = excluded.amount_minor,
    currency = excluded.currency,
    date = excluded.date,
    split_rule = excluded.split_rule,
    deleted_at = excluded.deleted_at,
    fx_rate_to_usd = excluded.fx_rate_to_usd,
    notes = excluded.notes,
    category_id = excluded.category_id,
    updated_at = excluded.updated_at;

  delete from public.split_shares
  where split_expense_id = v_expense_id
    and group_id = v_group_id;

  for v_share in select * from jsonb_array_elements(coalesce(shares, '[]'::jsonb))
  loop
    insert into public.split_shares (
      id,
      split_expense_id,
      group_id,
      user_id,
      contact_id,
      group_member_id,
      share_amount,
      share_amount_minor,
      paid_amount,
      paid_amount_minor,
      currency
    ) values (
      coalesce(nullif(v_share->>'id', '')::uuid, gen_random_uuid()),
      v_expense_id,
      v_group_id,
      nullif(v_share->>'user_id', '')::uuid,
      nullif(v_share->>'contact_id', '')::uuid,
      nullif(v_share->>'group_member_id', '')::uuid,
      (v_share->>'share_amount')::numeric(18,4),
      nullif(v_share->>'share_amount_minor', '')::bigint,
      coalesce(nullif(v_share->>'paid_amount', '')::numeric(18,4), 0),
      nullif(v_share->>'paid_amount_minor', '')::bigint,
      upper(coalesce(v_share->>'currency', expense->>'currency', 'USD'))
    );
  end loop;

  return v_expense_id;
end;
$$;

-- Atomic single-use claim of an offline placeholder member slot
create or replace function public.rpc_claim_group_member(
  p_group_id uuid,
  p_group_member_id uuid,
  p_display_name text default null,
  p_claim_token_hash text default null
)
returns public.group_members
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_member public.group_members%rowtype;
  v_inv public.group_member_invitations%rowtype;
  v_has_pending_inv boolean := false;
begin
  if v_uid is null then
    raise exception 'Authentication required';
  end if;

  select * into v_member
  from public.group_members
  where id = p_group_member_id and group_id = p_group_id
  for update;

  if v_member.id is null then
    raise exception 'Group placeholder member not found';
  end if;

  if v_member.status <> 'placeholder' or v_member.user_id is not null then
    raise exception 'This member slot has already been claimed';
  end if;

  if exists (
    select 1 from public.group_members gm
    where gm.group_id = p_group_id
      and gm.user_id = v_uid
      and gm.status = 'active'
  ) then
    raise exception 'You are already an active member of this group';
  end if;

  select exists (
    select 1 from public.group_member_invitations i
    where i.group_id = p_group_id
      and i.group_member_id = p_group_member_id
      and i.consumed_at is null
  ) into v_has_pending_inv;

  if p_claim_token_hash is not null and trim(p_claim_token_hash) <> '' then
    select * into v_inv
    from public.group_member_invitations
    where group_id = p_group_id
      and group_member_id = p_group_member_id
      and claim_token_hash = trim(p_claim_token_hash)
      and consumed_at is null
    order by expires_at desc
    limit 1
    for update;

    if v_inv.id is null then
      raise exception 'Invalid or already used claim token';
    end if;
    if v_inv.expires_at < now() then
      raise exception 'Claim invitation has expired';
    end if;

    update public.group_member_invitations
    set consumed_at = now()
    where id = v_inv.id;
  elsif v_has_pending_inv then
    -- Allow direct claim only if caller matches an active invite's invited_user_id
    select * into v_inv
    from public.group_member_invitations
    where group_id = p_group_id
      and group_member_id = p_group_member_id
      and invited_user_id = v_uid
      and consumed_at is null
      and expires_at >= now()
    limit 1
    for update;

    if v_inv.id is null then
      raise exception 'Claim token required to claim this member slot';
    end if;

    update public.group_member_invitations
    set consumed_at = now()
    where id = v_inv.id;
  end if;

  update public.group_members
  set user_id = v_uid,
      display_name = coalesce(nullif(trim(p_display_name), ''), v_member.display_name),
      status = 'active',
      updated_at = now()
  where id = v_member.id
  returning * into v_member;

  update public.split_shares
  set user_id = v_uid
  where group_id = p_group_id
    and group_member_id = p_group_member_id
    and user_id is null;

  update public.groups
  set member_user_ids = case
        when member_user_ids ? (v_uid::text) then member_user_ids
        else member_user_ids || to_jsonb(v_uid::text)
      end,
      updated_at = now()
  where id = p_group_id;

  return v_member;
end;
$$;

-- Safe invite code lookup + join-as-member (or inspect unclaimed placeholders)
create or replace function public.rpc_join_group_by_code(
  p_invite_code text,
  p_display_name text default null
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_group public.groups%rowtype;
  v_member public.group_members%rowtype;
  v_placeholders jsonb;
begin
  if v_uid is null then
    raise exception 'Authentication required';
  end if;

  select * into v_group
  from public.groups
  where upper(invite_code) = upper(trim(p_invite_code))
    and deleted_at is null
  limit 1;

  if v_group.id is null then
    raise exception 'Invalid group invite code';
  end if;

  select coalesce(
    jsonb_agg(
      jsonb_build_object(
        'id', gm.id,
        'group_id', gm.group_id,
        'display_name', gm.display_name,
        'status', gm.status
      )
      order by gm.display_name asc
    ),
    '[]'::jsonb
  )
  into v_placeholders
  from public.group_members gm
  where gm.group_id = v_group.id
    and gm.status = 'placeholder'
    and gm.user_id is null;

  if not exists (
    select 1 from public.group_members gm
    where gm.group_id = v_group.id
      and gm.user_id = v_uid
      and gm.status = 'active'
  ) and jsonb_array_length(v_placeholders) = 0 then
    insert into public.group_members (
      id, group_id, user_id, display_name, status, role, updated_at
    ) values (
      gen_random_uuid(),
      v_group.id,
      v_uid,
      coalesce(nullif(trim(p_display_name), ''), 'Member'),
      'active',
      'member',
      now()
    )
    returning * into v_member;

    update public.groups
    set member_user_ids = case
          when member_user_ids ? (v_uid::text) then member_user_ids
          else member_user_ids || to_jsonb(v_uid::text)
        end,
        updated_at = now()
    where id = v_group.id;
  end if;

  return jsonb_build_object(
    'group_id', v_group.id,
    'name', v_group.name,
    'default_currency', v_group.default_currency,
    'placeholders', v_placeholders
  );
end;
$$;

-- Zero-balance guardrail soft-delete for groups
create or replace function public.rpc_soft_delete_group(
  p_group_id uuid
)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_has_open_balance boolean;
begin
  if v_uid is null then
    raise exception 'Authentication required';
  end if;
  if not public.is_group_admin(p_group_id, v_uid) then
    raise exception 'Only group admins can delete this group';
  end if;

  with member_flows as (
    select
      coalesce(ss.user_id::text, ss.group_member_id::text) as member_key,
      upper(ss.currency) as cur,
      coalesce(ss.paid_amount_minor, round(ss.paid_amount * power(10, case when upper(ss.currency) in ('JPY','KRW','VND','CLP','IDR') then 0 when upper(ss.currency) in ('KWD','BHD','OMR','JOD','TND') then 3 else 2 end))::bigint)
        - coalesce(ss.share_amount_minor, round(ss.share_amount * power(10, case when upper(ss.currency) in ('JPY','KRW','VND','CLP','IDR') then 0 when upper(ss.currency) in ('KWD','BHD','OMR','JOD','TND') then 3 else 2 end))::bigint)
        as delta_minor
    from public.split_shares ss
    join public.split_expenses se on se.id = ss.split_expense_id
    where ss.group_id = p_group_id
      and se.deleted_at is null
    union all
    select
      coalesce(st.from_member_id::text, st.from_user_id::text) as member_key,
      upper(st.currency) as cur,
      coalesce(st.amount_minor, round(st.amount * power(10, case when upper(st.currency) in ('JPY','KRW','VND','CLP','IDR') then 0 when upper(st.currency) in ('KWD','BHD','OMR','JOD','TND') then 3 else 2 end))::bigint) as delta_minor
    from public.settlements st
    where st.group_id = p_group_id
      and st.deleted_at is null
    union all
    select
      coalesce(st.to_member_id::text, st.to_user_id::text) as member_key,
      upper(st.currency) as cur,
      -coalesce(st.amount_minor, round(st.amount * power(10, case when upper(st.currency) in ('JPY','KRW','VND','CLP','IDR') then 0 when upper(st.currency) in ('KWD','BHD','OMR','JOD','TND') then 3 else 2 end))::bigint) as delta_minor
    from public.settlements st
    where st.group_id = p_group_id
      and st.deleted_at is null
  ),
  member_nets as (
    select member_key, cur, sum(delta_minor) as net_minor
    from member_flows
    where member_key is not null
    group by member_key, cur
  )
  select exists (
    select 1 from member_nets where net_minor <> 0
  ) into v_has_open_balance;

  if v_has_open_balance then
    raise exception 'Settle all open balances before deleting this group';
  end if;

  update public.groups
  set deleted_at = now(),
      updated_at = now()
  where id = p_group_id;
end;
$$;

grant execute on function public.rpc_save_split_expense(jsonb, jsonb) to authenticated;
grant execute on function public.rpc_claim_group_member(uuid, uuid, text, text) to authenticated;
grant execute on function public.rpc_join_group_by_code(text, text) to authenticated;
grant execute on function public.rpc_soft_delete_group(uuid) to authenticated;
