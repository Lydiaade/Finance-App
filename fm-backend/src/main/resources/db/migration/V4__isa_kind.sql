-- An ISA is a kind of Savings or Investments account rather than an account type of its own.
-- Existing ISA accounts become Savings with the kind not set, for you to choose; nothing is guessed
-- from their names. They still count as ISAs, so saved and the allowance used don't change.
ALTER TABLE bank_account ADD COLUMN isa_kind character varying(255);
UPDATE bank_account SET account_type = 'SAVINGS', isa_kind = 'NOT_SET' WHERE account_type = 'ISA';

-- The Lifetime ISA limit for the tax year, part of the overall allowance. Null until entered.
ALTER TABLE isa_allowances ADD COLUMN lifetime_limit numeric(38,2);
