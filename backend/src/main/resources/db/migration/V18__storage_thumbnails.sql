ALTER TABLE documents ADD COLUMN thumbnail_key text UNIQUE;
ALTER TABLE documents ADD COLUMN thumbnail_size bigint CHECK(thumbnail_size>=0);
