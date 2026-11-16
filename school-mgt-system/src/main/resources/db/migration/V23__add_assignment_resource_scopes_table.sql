CREATE TABLE assignment_resource_scopes (
                                            id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),

                                            assignment_id UUID NOT NULL,

                                            resource_type VARCHAR(50) NOT NULL,

                                            resource_id UUID NOT NULL,

                                            created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                            CONSTRAINT fk_ars_assignment
                                                FOREIGN KEY (assignment_id)
                                                    REFERENCES user_role_assignments(id)
                                                    ON DELETE CASCADE,

                                            CONSTRAINT uq_assignment_resource_scope
                                                UNIQUE (assignment_id, resource_type, resource_id)
);

CREATE INDEX idx_ars_assignment
    ON assignment_resource_scopes (assignment_id);

CREATE INDEX idx_ars_resource
    ON assignment_resource_scopes (resource_type, resource_id);