-- One rule per payee, enforced by the database as well as PayeeRuleService.
--
-- If a database already has two rules for one payee, or a rule with no payee, this migration fails
-- and is rolled back (V1 stays applied), and the app won't start until the extra rule is deleted.
-- To find them:
--   SELECT paid_to, COUNT(*) FROM payee_type_rules GROUP BY paid_to HAVING COUNT(*) > 1;
--   SELECT COALESCE(match_type, 'EXACT'), paid_to, COUNT(*) FROM payee_segment_rules
--       GROUP BY 1, 2 HAVING COUNT(*) > 1;
--   SELECT id FROM payee_segment_rules WHERE paid_to IS NULL
--       UNION ALL SELECT id FROM payee_type_rules WHERE paid_to IS NULL;
-- then DELETE FROM <table> WHERE id = <the one to remove>; and start the app again.

-- Rules saved before match types existed are exact matches, as the code already treats them.
UPDATE payee_segment_rules SET match_type = 'EXACT' WHERE match_type IS NULL;
ALTER TABLE payee_segment_rules ALTER COLUMN match_type SET NOT NULL;

-- A rule is always for a payee (unique constraints let any number of NULLs through).
ALTER TABLE payee_segment_rules ALTER COLUMN paid_to SET NOT NULL;
ALTER TABLE payee_type_rules ALTER COLUMN paid_to SET NOT NULL;

-- One exact rule per payee. A "contains" pattern is unique ignoring case, as the service checks it.
ALTER TABLE payee_segment_rules
    ADD CONSTRAINT uk_payee_segment_rules_match_type_paid_to UNIQUE (match_type, paid_to);
CREATE UNIQUE INDEX uk_payee_segment_rules_contains_pattern
    ON payee_segment_rules (lower(paid_to)) WHERE match_type = 'CONTAINS';

ALTER TABLE payee_type_rules
    ADD CONSTRAINT uk_payee_type_rules_paid_to UNIQUE (paid_to);
