ALTER TABLE record_submissions ALTER COLUMN description DROP NOT NULL;
ALTER TABLE record_submissions DROP CONSTRAINT record_submissions_description_check;
