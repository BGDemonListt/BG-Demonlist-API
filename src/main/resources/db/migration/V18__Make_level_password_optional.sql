ALTER TABLE demons ALTER COLUMN level_password DROP NOT NULL;
-- Preserve the existing non-blank check for passwords that are provided.
