-- ============================================================================
-- 004_wallet_types.sql
-- EZfinance · Wallets four-group UI types
-- Widens public.money_accounts.type to accept canonical wallet groups
-- (bank / credit / wallet / other) while preserving all legacy stored values.
-- Depends on: 001_accounts.sql
-- ============================================================================

alter table public.money_accounts drop constraint if exists money_accounts_type_chk;

alter table public.money_accounts add constraint money_accounts_type_chk
  check (type in (
    'bank',
    'credit',
    'wallet',
    'other',
    'checking',
    'savings',
    'cash',
    'investment',
    'credit_card'
  ));
