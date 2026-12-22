CREATE TABLE appointment_documents (
    appointment_id bigint NOT NULL REFERENCES appointments(id) ON DELETE CASCADE,
    document_id bigint NOT NULL REFERENCES documents(id) ON DELETE CASCADE,
    hospital_id varchar(255) REFERENCES hospitals(id),
    PRIMARY KEY (appointment_id, document_id)
);
CREATE INDEX appointment_documents_document_idx ON appointment_documents(document_id);
CREATE INDEX appointment_documents_hospital_idx ON appointment_documents(hospital_id);
