-- ============================================================================
-- 002_ledgers.sql
-- EZfinance · Contacts, P2P Friend Links, Ledger Entries, Private Meta,
-- Sharing Consents, Correction Proposals, Shared Comments & Atomic RPCs
-- Depends on: 001_accounts.sql (public.money_accounts, public.ez_set_updated_at)
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. Contacts (Owner-private address book + optional UPI / link status)
-- Models: ContactRow, ContactInsert, ContactUpdate, LedgerContactRow
-- ----------------------------------------------------------------------------
create table if not exists public.contacts (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users (id) on delete cascade,
  name text not null,
  type text not null default 'other',
  phone text,
  email text,
  address text,
  linked_user_id uuid references auth.users (id) on delete set null,
  photo_url text,
  notes text,
  upi_id text,
  link_status text not null default 'unlinked',
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

alter table public.contacts add column if not exists upi_id text;
alter table public.contacts add column if not exists link_status text not null default 'unlinked';
alter table public.contacts add column if not exists linked_user_id uuid references auth.users (id) on delete set null;
alter table public.contacts add column if not exists created_at timestamptz not null default now();
alter table public.contacts add column if not exists updated_at timestamptz not null default now();

alter table public.contacts drop constraint if exists contacts_link_status_chk;
alter table public.contacts add constraint contacts_link_status_chk
  check (link_status in ('unlinked', 'pending', 'accepted', 'declined', 'unlinked_settling', 'archived'));

create index if not exists idx_contacts_user_name
  on public.contacts (user_id, name asc);

drop trigger if exists trg_contacts_updated_at on public.contacts;
create trigger trg_contacts_updated_at
  before update on public.contacts
  for each row
  execute function public.ez_set_updated_at();

alter table public.contacts enable row level security;
grant select, insert, update, delete on public.contacts to authenticated;

drop policy if exists "contacts_select_own" on public.contacts;
create policy "contacts_select_own" on public.contacts
  for select to authenticated
  using ((select auth.uid()) = user_id);

drop policy if exists "contacts_insert_own" on public.contacts;
create policy "contacts_insert_own" on public.contacts
  for insert to authenticated
  with check ((select auth.uid()) = user_id);

drop policy if exists "contacts_update_own" on public.contacts;
create policy "contacts_update_own" on public.contacts
  for update to authenticated
  using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id);

drop policy if exists "contacts_delete_own" on public.contacts;
create policy "contacts_delete_own" on public.contacts
  for delete to authenticated
  using ((select auth.uid()) = user_id);

-- ----------------------------------------------------------------------------
-- 2. Contact Links (Shared P2P link status without exposing local contact/PII)
-- Model: ContactLinkRow
-- ----------------------------------------------------------------------------
create table if not exists public.contact_links (
  id uuid primary key default gen_random_uuid(),
  requester_user_id uuid not null references auth.users (id) on delete cascade,
  target_user_id uuid references auth.users (id) on delete set null,
  status text not null default 'pending',
  created_at timestamptz not null default now(),
  accepted_at timestamptz,
  archived_at timestamptz,
  updated_at timestamptz not null default now()
);

alter table public.contact_links drop constraint if exists contact_links_status_chk;
alter table public.contact_links add constraint contact_links_status_chk
  check (status in ('pending', 'accepted', 'declined', 'unlinked_settling', 'archived'));

create index if not exists idx_contact_links_participants
  on public.contact_links (requester_user_id, target_user_id, status);

drop trigger if exists trg_contact_links_updated_at on public.contact_links;
create trigger trg_contact_links_updated_at
  before update on public.contact_links
  for each row
  execute function public.ez_set_updated_at();

alter table public.contact_links enable row level security;
grant select, insert, update on public.contact_links to authenticated;

drop policy if exists "contact_links_select_participant" on public.contact_links;
create policy "contact_links_select_participant" on public.contact_links
  for select to authenticated
  using ((select auth.uid()) = requester_user_id or (select auth.uid()) = target_user_id);

drop policy if exists "contact_links_insert_requester" on public.contact_links;
create policy "contact_links_insert_requester" on public.contact_links
  for insert to authenticated
  with check ((select auth.uid()) = requester_user_id);

drop policy if exists "contact_links_update_participant" on public.contact_links;
create policy "contact_links_update_participant" on public.contact_links
  for update to authenticated
  using ((select auth.uid()) = requester_user_id or (select auth.uid()) = target_user_id)
  with check ((select auth.uid()) = requester_user_id or (select auth.uid()) = target_user_id);

-- ----------------------------------------------------------------------------
-- 3. Contact Link Local Map (Owner-private mapping to local Contacts row)
-- Model: ContactLinkLocalMapRow
-- ----------------------------------------------------------------------------
create table if not exists public.contact_link_local_map (
  contact_link_id uuid not null references public.contact_links (id) on delete cascade,
  owner_user_id uuid not null references auth.users (id) on delete cascade,
  local_contact_id uuid not null references public.contacts (id) on delete cascade,
  updated_at timestamptz not null default now(),
  primary key (contact_link_id, owner_user_id)
);

drop trigger if exists trg_contact_link_local_map_updated_at on public.contact_link_local_map;
create trigger trg_contact_link_local_map_updated_at
  before update on public.contact_link_local_map
  for each row
  execute function public.ez_set_updated_at();

alter table public.contact_link_local_map enable row level security;
grant select, insert, update, delete on public.contact_link_local_map to authenticated;

drop policy if exists "contact_link_local_map_own" on public.contact_link_local_map;
create policy "contact_link_local_map_own" on public.contact_link_local_map
  for all to authenticated
  using ((select auth.uid()) = owner_user_id)
  with check ((select auth.uid()) = owner_user_id);

-- ----------------------------------------------------------------------------
-- 4. Contact Invitations (Invite codes / optional email, hidden from strangers)
-- Model: ContactInvitationRow
-- ----------------------------------------------------------------------------
create table if not exists public.contact_invitations (
  id uuid primary key default gen_random_uuid(),
  contact_link_id uuid not null references public.contact_links (id) on delete cascade,
  requester_user_id uuid not null references auth.users (id) on delete cascade,
  invited_email text,
  invite_code text not null,
  status text not null default 'pending',
  expires_at timestamptz,
  created_at timestamptz not null default now()
);

alter table public.contact_invitations drop constraint if exists contact_invitations_status_chk;
alter table public.contact_invitations add constraint contact_invitations_status_chk
  check (status in ('pending', 'accepted', 'declined', 'cancelled', 'expired'));

create unique index if not exists idx_contact_invitations_pending_code
  on public.contact_invitations (upper(invite_code))
  where status = 'pending';

alter table public.contact_invitations enable row level security;
grant select, insert, update on public.contact_invitations to authenticated;

drop policy if exists "contact_invitations_select_participant" on public.contact_invitations;
create policy "contact_invitations_select_participant" on public.contact_invitations
  for select to authenticated
  using (
    (select auth.uid()) = requester_user_id
    or exists (
      select 1 from public.contact_links cl
      where cl.id = contact_link_id
        and cl.target_user_id = (select auth.uid())
    )
  );

drop policy if exists "contact_invitations_insert_requester" on public.contact_invitations;
create policy "contact_invitations_insert_requester" on public.contact_invitations
  for insert to authenticated
  with check ((select auth.uid()) = requester_user_id);

drop policy if exists "contact_invitations_update_requester" on public.contact_invitations;
create policy "contact_invitations_update_requester" on public.contact_invitations
  for update to authenticated
  using ((select auth.uid()) = requester_user_id)
  with check ((select auth.uid()) = requester_user_id);

-- ----------------------------------------------------------------------------
-- 5. Ledger Sharing Consents (Append-only historical sharing audit log)
-- Model: LedgerSharingConsentRow
-- ----------------------------------------------------------------------------
create table if not exists public.ledger_sharing_consents (
  id uuid primary key default gen_random_uuid(),
  contact_link_id uuid not null references public.contact_links (id) on delete cascade,
  consented_by_user_id uuid not null references auth.users (id) on delete cascade,
  scope text not null default 'future_only',
  selected_entry_ids jsonb not null default '[]'::jsonb,
  policy_version integer not null default 1,
  both_consented boolean not null default false,
  consented_at timestamptz not null default now()
);

alter table public.ledger_sharing_consents drop constraint if exists ledger_sharing_consents_scope_chk;
alter table public.ledger_sharing_consents add constraint ledger_sharing_consents_scope_chk
  check (scope in ('future_only', 'selected_historical', 'all_historical'));

create index if not exists idx_ledger_sharing_consents_link
  on public.ledger_sharing_consents (contact_link_id, consented_at desc);

alter table public.ledger_sharing_consents enable row level security;
grant select, insert on public.ledger_sharing_consents to authenticated;

drop policy if exists "ledger_sharing_consents_select_participant" on public.ledger_sharing_consents;
create policy "ledger_sharing_consents_select_participant" on public.ledger_sharing_consents
  for select to authenticated
  using (
    exists (
      select 1 from public.contact_links cl
      where cl.id = contact_link_id
        and (cl.requester_user_id = (select auth.uid()) or cl.target_user_id = (select auth.uid()))
    )
  );

drop policy if exists "ledger_sharing_consents_insert_participant" on public.ledger_sharing_consents;
create policy "ledger_sharing_consents_insert_participant" on public.ledger_sharing_consents
  for insert to authenticated
  with check (
    (select auth.uid()) = consented_by_user_id
    and exists (
      select 1 from public.contact_links cl
      where cl.id = contact_link_id
        and (cl.requester_user_id = (select auth.uid()) or cl.target_user_id = (select auth.uid()))
    )
  );

-- ----------------------------------------------------------------------------
-- 6. Ledger Entries (Personal wallet transactions + Local & Shared IOUs)
-- Models: TransactionRow, TransactionInsert, TransactionUpdate, LedgerEntryRow,
--         LedgerEntryInsert, LedgerEntryUpdate, LedgerSoftDeleteUpdate
-- ----------------------------------------------------------------------------
create table if not exists public.ledger_entries (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users (id) on delete cascade,
  amount numeric(18,4) not null,
  amount_minor bigint,
  direction text not null,
  source text not null default 'personal',
  account_id uuid references public.money_accounts (id) on delete set null,
  category_id uuid,
  contact_id uuid references public.contacts (id) on delete set null,
  transfer_pair_id uuid,
  currency text not null default 'USD',
  fx_rate_to_usd numeric(18,6) not null default 1.0,
  date text not null,
  description text not null default '',
  notes text,
  frequency text not null default 'one_time',
  deleted_at timestamptz,
  metadata jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  creditor_user_id uuid references auth.users (id) on delete set null,
  debtor_user_id uuid references auth.users (id) on delete set null,
  contact_link_id uuid references public.contact_links (id) on delete set null,
  sharing_scope text not null default 'local',
  dispute_status text not null default 'none',
  dispute_reason text,
  version integer not null default 1,
  due_date text,
  interest_config_json text,
  settlement_batch_id uuid
);

-- Idempotent column upgrades
alter table public.ledger_entries add column if not exists amount_minor bigint;
alter table public.ledger_entries add column if not exists creditor_user_id uuid references auth.users (id) on delete set null;
alter table public.ledger_entries add column if not exists debtor_user_id uuid references auth.users (id) on delete set null;
alter table public.ledger_entries add column if not exists contact_link_id uuid references public.contact_links (id) on delete set null;
alter table public.ledger_entries add column if not exists sharing_scope text not null default 'local';
alter table public.ledger_entries add column if not exists dispute_status text not null default 'none';
alter table public.ledger_entries add column if not exists dispute_reason text;
alter table public.ledger_entries add column if not exists version integer not null default 1;
alter table public.ledger_entries add column if not exists due_date text;
alter table public.ledger_entries add column if not exists interest_config_json text;
alter table public.ledger_entries add column if not exists settlement_batch_id uuid;
alter table public.ledger_entries add column if not exists updated_at timestamptz not null default now();

alter table public.ledger_entries drop constraint if exists ledger_entries_direction_chk;
alter table public.ledger_entries add constraint ledger_entries_direction_chk
  check (direction in ('in', 'out'));

alter table public.ledger_entries drop constraint if exists ledger_entries_sharing_scope_chk;
alter table public.ledger_entries add constraint ledger_entries_sharing_scope_chk
  check (sharing_scope in ('local', 'shared'));

alter table public.ledger_entries drop constraint if exists ledger_entries_dispute_status_chk;
alter table public.ledger_entries add constraint ledger_entries_dispute_status_chk
  check (dispute_status in ('none', 'disputed', 'resolved'));

create index if not exists idx_ledger_entries_user_source_date
  on public.ledger_entries (user_id, source, date desc);

create index if not exists idx_ledger_entries_p2p_creditor
  on public.ledger_entries (creditor_user_id)
  where sharing_scope = 'shared';

create index if not exists idx_ledger_entries_p2p_debtor
  on public.ledger_entries (debtor_user_id)
  where sharing_scope = 'shared';

drop trigger if exists trg_ledger_entries_updated_at on public.ledger_entries;
create trigger trg_ledger_entries_updated_at
  before update on public.ledger_entries
  for each row
  execute function public.ez_set_updated_at();

alter table public.ledger_entries enable row level security;
grant select, insert, update, delete on public.ledger_entries to authenticated;

drop policy if exists "ledger_entries_select_own_or_shared" on public.ledger_entries;
create policy "ledger_entries_select_own_or_shared" on public.ledger_entries
  for select to authenticated
  using (
    (select auth.uid()) = user_id
    or (
      sharing_scope = 'shared'
      and (creditor_user_id = (select auth.uid()) or debtor_user_id = (select auth.uid()))
    )
  );

drop policy if exists "ledger_entries_insert_own" on public.ledger_entries;
create policy "ledger_entries_insert_own" on public.ledger_entries
  for insert to authenticated
  with check ((select auth.uid()) = user_id);

-- Creator retains exclusive canonical row edit rights; counterparties propose/dispute via RPCs
drop policy if exists "ledger_entries_update_own" on public.ledger_entries;
create policy "ledger_entries_update_own" on public.ledger_entries
  for update to authenticated
  using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id);

drop policy if exists "ledger_entries_delete_own" on public.ledger_entries;
create policy "ledger_entries_delete_own" on public.ledger_entries
  for delete to authenticated
  using ((select auth.uid()) = user_id);

-- ----------------------------------------------------------------------------
-- 7. Ledger Private Meta (Strictly owner-only wallet, category & memo isolation)
-- Model: LedgerPrivateMetaRow
-- Composite PK allows both creditor and debtor to keep separate private metadata
-- for the same shared ledger_entry_id.
-- ----------------------------------------------------------------------------
create table if not exists public.ledger_private_meta (
  ledger_entry_id uuid not null references public.ledger_entries (id) on delete cascade,
  user_id uuid not null references auth.users (id) on delete cascade,
  local_contact_id uuid references public.contacts (id) on delete set null,
  account_id uuid references public.money_accounts (id) on delete set null,
  transfer_pair_id uuid,
  category_id uuid,
  private_notes text,
  reminder_at timestamptz,
  updated_at timestamptz not null default now(),
  primary key (ledger_entry_id, user_id)
);

create index if not exists idx_ledger_private_meta_user
  on public.ledger_private_meta (user_id);

drop trigger if exists trg_ledger_private_meta_updated_at on public.ledger_private_meta;
create trigger trg_ledger_private_meta_updated_at
  before update on public.ledger_private_meta
  for each row
  execute function public.ez_set_updated_at();

alter table public.ledger_private_meta enable row level security;
grant select, insert, update, delete on public.ledger_private_meta to authenticated;

drop policy if exists "ledger_private_meta_own" on public.ledger_private_meta;
create policy "ledger_private_meta_own" on public.ledger_private_meta
  for all to authenticated
  using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id);

-- ----------------------------------------------------------------------------
-- 8. Counterparty Correction Proposals
-- Model: LedgerCorrectionProposalRow
-- ----------------------------------------------------------------------------
create table if not exists public.ledger_correction_proposals (
  id uuid primary key default gen_random_uuid(),
  ledger_entry_id uuid not null references public.ledger_entries (id) on delete cascade,
  proposer_user_id uuid not null references auth.users (id) on delete cascade,
  base_version integer not null default 1,
  proposed_amount_minor bigint,
  proposed_currency text,
  proposed_date text,
  proposed_description text,
  reason text not null default '',
  status text not null default 'pending',
  reviewed_at timestamptz,
  created_at timestamptz not null default now()
);

alter table public.ledger_correction_proposals drop constraint if exists ledger_correction_proposals_status_chk;
alter table public.ledger_correction_proposals add constraint ledger_correction_proposals_status_chk
  check (status in ('pending', 'accepted', 'rejected'));

create index if not exists idx_ledger_correction_proposals_entry
  on public.ledger_correction_proposals (ledger_entry_id, created_at desc);

alter table public.ledger_correction_proposals enable row level security;
grant select, insert, update on public.ledger_correction_proposals to authenticated;

drop policy if exists "ledger_correction_proposals_select_participant" on public.ledger_correction_proposals;
create policy "ledger_correction_proposals_select_participant" on public.ledger_correction_proposals
  for select to authenticated
  using (
    (select auth.uid()) = proposer_user_id
    or exists (
      select 1 from public.ledger_entries le
      where le.id = ledger_entry_id
        and (
          le.user_id = (select auth.uid())
          or (le.sharing_scope = 'shared' and (le.creditor_user_id = (select auth.uid()) or le.debtor_user_id = (select auth.uid())))
        )
    )
  );

drop policy if exists "ledger_correction_proposals_insert_participant" on public.ledger_correction_proposals;
create policy "ledger_correction_proposals_insert_participant" on public.ledger_correction_proposals
  for insert to authenticated
  with check (
    (select auth.uid()) = proposer_user_id
    and exists (
      select 1 from public.ledger_entries le
      where le.id = ledger_entry_id
        and (
          le.user_id = (select auth.uid())
          or (le.sharing_scope = 'shared' and (le.creditor_user_id = (select auth.uid()) or le.debtor_user_id = (select auth.uid())))
        )
    )
  );

drop policy if exists "ledger_correction_proposals_update_owner" on public.ledger_correction_proposals;
create policy "ledger_correction_proposals_update_owner" on public.ledger_correction_proposals
  for update to authenticated
  using (
    exists (
      select 1 from public.ledger_entries le
      where le.id = ledger_entry_id and le.user_id = (select auth.uid())
    )
  )
  with check (
    exists (
      select 1 from public.ledger_entries le
      where le.id = ledger_entry_id and le.user_id = (select auth.uid())
    )
  );

-- ----------------------------------------------------------------------------
-- 9. Shared Comments (Append-only thread for ledger_entry & split_expense)
-- Model: SharedCommentRow
-- (003_groups.sql extends SELECT/INSERT policy for split_expense group members)
-- ----------------------------------------------------------------------------
create table if not exists public.shared_comments (
  id uuid primary key default gen_random_uuid(),
  entity_type text not null,
  entity_id uuid not null,
  group_id uuid,
  author_user_id uuid not null references auth.users (id) on delete cascade,
  author_name text not null default '',
  kind text not null default 'comment',
  body text not null,
  created_at timestamptz not null default now()
);

alter table public.shared_comments drop constraint if exists shared_comments_entity_type_chk;
alter table public.shared_comments add constraint shared_comments_entity_type_chk
  check (entity_type in ('ledger_entry', 'split_expense'));

alter table public.shared_comments drop constraint if exists shared_comments_kind_chk;
alter table public.shared_comments add constraint shared_comments_kind_chk
  check (kind in ('comment', 'dispute', 'resolution', 'proposal'));

create index if not exists idx_shared_comments_entity
  on public.shared_comments (entity_type, entity_id, created_at asc);

alter table public.shared_comments enable row level security;
grant select, insert on public.shared_comments to authenticated;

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
  );

drop policy if exists "shared_comments_insert_accessible" on public.shared_comments;
create policy "shared_comments_insert_accessible" on public.shared_comments
  for insert to authenticated
  with check (
    (select auth.uid()) = author_user_id
    and (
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
  );

-- ----------------------------------------------------------------------------
-- 10. Atomic RPCs for P2P Contact Links, Proposals & Disputes
-- ----------------------------------------------------------------------------

create or replace function public.rpc_accept_contact_link(
  p_link_id uuid default null,
  p_invite_code text default null,
  p_local_contact_id uuid default null,
  p_consent_id uuid default null,
  p_scope text default 'future_only',
  p_selected_entry_ids jsonb default '[]'::jsonb
)
returns public.contact_links
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_link public.contact_links%rowtype;
  v_inv public.contact_invitations%rowtype;
  v_clean_scope text := coalesce(nullif(trim(p_scope), ''), 'future_only');
begin
  if v_uid is null then
    raise exception 'Authentication required';
  end if;

  if v_clean_scope not in ('future_only', 'selected_historical', 'all_historical') then
    raise exception 'Invalid sharing consent scope: %', v_clean_scope;
  end if;

  if p_invite_code is not null and trim(p_invite_code) <> '' then
    select * into v_inv
    from public.contact_invitations
    where upper(invite_code) = upper(trim(p_invite_code))
      and status = 'pending'
    order by created_at desc
    limit 1
    for update;

    if v_inv.id is null then
      raise exception 'Invite code not found or no longer pending';
    end if;
    if v_inv.expires_at is not null and v_inv.expires_at < now() then
      raise exception 'Invite code has expired';
    end if;

    select * into v_link
    from public.contact_links
    where id = v_inv.contact_link_id
    for update;
  elsif p_link_id is not null then
    select * into v_link
    from public.contact_links
    where id = p_link_id
    for update;
  else
    raise exception 'Either p_link_id or p_invite_code is required';
  end if;

  if v_link.id is null then
    raise exception 'Contact link not found';
  end if;

  if v_link.requester_user_id = v_uid then
    raise exception 'Cannot accept your own contact link invitation';
  end if;

  if v_link.target_user_id is not null and v_link.target_user_id <> v_uid then
    raise exception 'This contact link belongs to another user';
  end if;

  update public.contact_links
  set target_user_id = coalesce(target_user_id, v_uid),
      status = 'accepted',
      accepted_at = coalesce(accepted_at, now()),
      updated_at = now()
  where id = v_link.id
  returning * into v_link;

  update public.contact_invitations
  set status = 'accepted'
  where contact_link_id = v_link.id
    and status = 'pending';

  if p_local_contact_id is not null then
    if not exists (
      select 1 from public.contacts c
      where c.id = p_local_contact_id and c.user_id = v_uid
    ) then
      raise exception 'Local contact not owned by caller';
    end if;

    insert into public.contact_link_local_map (contact_link_id, owner_user_id, local_contact_id, updated_at)
    values (v_link.id, v_uid, p_local_contact_id, now())
    on conflict (contact_link_id, owner_user_id)
    do update set local_contact_id = excluded.local_contact_id, updated_at = now();

    update public.contacts
    set link_status = 'accepted',
        linked_user_id = v_link.requester_user_id,
        updated_at = now()
    where id = p_local_contact_id and user_id = v_uid;
  end if;

  insert into public.ledger_sharing_consents (
    id,
    contact_link_id,
    consented_by_user_id,
    scope,
    selected_entry_ids,
    policy_version,
    both_consented,
    consented_at
  ) values (
    coalesce(p_consent_id, gen_random_uuid()),
    v_link.id,
    v_uid,
    v_clean_scope,
    coalesce(p_selected_entry_ids, '[]'::jsonb),
    1,
    (coalesce(jsonb_array_length(coalesce(p_selected_entry_ids, '[]'::jsonb)), 0) = 0),
    now()
  )
  on conflict (id) do nothing;

  return v_link;
end;
$$;

create or replace function public.rpc_set_ledger_dispute_status(
  p_entry_id uuid,
  p_status text,
  p_reason text default null
)
returns public.ledger_entries
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_entry public.ledger_entries%rowtype;
begin
  if v_uid is null then
    raise exception 'Authentication required';
  end if;
  if p_status not in ('none', 'disputed', 'resolved') then
    raise exception 'Invalid dispute status: %', p_status;
  end if;

  select * into v_entry
  from public.ledger_entries
  where id = p_entry_id
    and (
      user_id = v_uid
      or (sharing_scope = 'shared' and (creditor_user_id = v_uid or debtor_user_id = v_uid))
    )
  for update;

  if v_entry.id is null then
    raise exception 'Ledger entry not found or access denied';
  end if;

  update public.ledger_entries
  set dispute_status = p_status,
      dispute_reason = p_reason,
      updated_at = now()
  where id = p_entry_id
  returning * into v_entry;

  return v_entry;
end;
$$;

create or replace function public.rpc_respond_correction_proposal(
  p_proposal_id uuid,
  p_accept boolean
)
returns public.ledger_correction_proposals
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_prop public.ledger_correction_proposals%rowtype;
  v_entry public.ledger_entries%rowtype;
  v_cur text;
  v_minor bigint;
  v_scale int;
  v_amount numeric(18,4);
begin
  if v_uid is null then
    raise exception 'Authentication required';
  end if;

  select * into v_prop
  from public.ledger_correction_proposals
  where id = p_proposal_id
  for update;

  if v_prop.id is null then
    raise exception 'Proposal not found';
  end if;

  select * into v_entry
  from public.ledger_entries
  where id = v_prop.ledger_entry_id and user_id = v_uid
  for update;

  if v_entry.id is null then
    raise exception 'Only the entry creator can accept or reject correction proposals';
  end if;

  if p_accept then
    if v_entry.version <> v_prop.base_version then
      raise exception 'Entry version mismatch: expected %, got %', v_prop.base_version, v_entry.version;
    end if;

    v_cur := upper(coalesce(nullif(trim(v_prop.proposed_currency), ''), v_entry.currency));
    v_scale := case
      when v_cur in ('JPY', 'KRW', 'VND', 'CLP', 'IDR') then 0
      when v_cur in ('KWD', 'BHD', 'OMR', 'JOD', 'TND') then 3
      else 2
    end;
    v_minor := coalesce(v_prop.proposed_amount_minor, v_entry.amount_minor);
    if v_minor is not null then
      v_amount := (v_minor::numeric / power(10::numeric, v_scale));
    else
      v_amount := v_entry.amount;
    end if;

    update public.ledger_entries
    set amount = v_amount,
        amount_minor = v_minor,
        currency = v_cur,
        date = coalesce(v_prop.proposed_date, v_entry.date),
        description = coalesce(v_prop.proposed_description, v_entry.description),
        dispute_status = 'resolved',
        dispute_reason = null,
        version = v_entry.version + 1,
        updated_at = now()
    where id = v_entry.id;
  else
    update public.ledger_entries
    set dispute_status = 'none',
        updated_at = now()
    where id = v_entry.id;
  end if;

  update public.ledger_correction_proposals
  set status = case when p_accept then 'accepted' else 'rejected' end,
      reviewed_at = now()
  where id = v_prop.id
  returning * into v_prop;

  return v_prop;
end;
$$;

grant execute on function public.rpc_accept_contact_link(uuid, text, uuid, uuid, text, jsonb) to authenticated;
grant execute on function public.rpc_set_ledger_dispute_status(uuid, text, text) to authenticated;
grant execute on function public.rpc_respond_correction_proposal(uuid, boolean) to authenticated;
