ALTER TABLE list_items ADD COLUMN page INTEGER CHECK (page IS NULL OR (page >= 1 AND page <= 99999));
