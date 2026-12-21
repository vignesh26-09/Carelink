CREATE TABLE stored_objects (
 storage_key text PRIMARY KEY, content bytea NOT NULL, created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX stored_objects_created_idx ON stored_objects(created_at);
