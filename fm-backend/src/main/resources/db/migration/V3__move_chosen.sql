-- Marks a move whose account was chosen by you rather than guessed by a payee rule, so matching
-- moves never overrides it. Existing moves stay null (not chosen).
ALTER TABLE transaction ADD COLUMN move_chosen boolean;
