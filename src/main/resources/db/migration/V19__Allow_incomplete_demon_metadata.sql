ALTER TABLE demons DROP CONSTRAINT demons_description_check;
ALTER TABLE demons ALTER COLUMN music_url DROP NOT NULL;
ALTER TABLE demons ALTER COLUMN music_id DROP NOT NULL;
ALTER TABLE demons DROP CONSTRAINT demons_music_id_check;
ALTER TABLE demons ADD CONSTRAINT demons_music_id_check CHECK (music_id >= 0);
