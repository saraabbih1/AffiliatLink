ALTER TABLE affiliate_commissions ADD CONSTRAINT chk_affiliate_commissions_decision CHECK (
    (status = 'EN_ATTENTE' AND decided_at IS NULL AND rejection_reason IS NULL)
    OR (status = 'VALIDEE' AND decided_at IS NOT NULL AND rejection_reason IS NULL)
    OR (status = 'REFUSEE' AND decided_at IS NOT NULL AND rejection_reason IS NOT NULL
        AND length(btrim(rejection_reason)) > 0)
);
