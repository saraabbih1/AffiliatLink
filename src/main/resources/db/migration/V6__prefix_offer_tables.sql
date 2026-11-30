-- Rename existing tables without recreating them or losing their data.
ALTER TABLE offer_tags RENAME TO offer_offer_tags;
ALTER TABLE tags RENAME TO offer_tags;
ALTER TABLE offers RENAME TO offer_offers;
ALTER TABLE campaigns RENAME TO offer_campaigns;
