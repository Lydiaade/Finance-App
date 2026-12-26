-- One rule per payee, enforced by the database as well as PayeeRuleService.
-- If a database already has two rules for the same payee, this migration fails and changes
-- nothing (PostgreSQL runs it in one transaction): delete one of them on the Payee rules screen
-- and start the app again.

-- Rules saved before match types existed are exact matches, as the code already treats them.
UPDATE payee_segment_rules SET match_type = 'EXACT' WHERE match_type IS NULL;
ALTER TABLE payee_segment_rules ALTER COLUMN match_type SET NOT NULL;

-- One exact rule per payee. A "contains" pattern is unique ignoring case, as the service checks it.
ALTER TABLE payee_segment_rules
    ADD CONSTRAINT uk_payee_segment_rules_match_type_paid_to UNIQUE (match_type, paid_to);
CREATE UNIQUE INDEX uk_payee_segment_rules_contains_pattern
    ON payee_segment_rules (lower(paid_to)) WHERE match_type = 'CONTAINS';

ALTER TABLE payee_type_rules
    ADD CONSTRAINT uk_payee_type_rules_paid_to UNIQUE (paid_to);
