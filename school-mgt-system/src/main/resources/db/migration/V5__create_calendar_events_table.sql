CREATE TABLE calendar_events (
                                 id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                 organization_id UUID NOT NULL,
                                 branch_id UUID, -- NULL means it applies globally to all campuses; populated means a local branch holiday
                                 name VARCHAR(100) NOT NULL, -- e.g., 'Mid-Term Break', 'Independence Day'
                                 start_date DATE NOT NULL,
                                 end_date DATE NOT NULL,
                                 is_school_closed BOOLEAN DEFAULT true, -- If true, attendance checks are completely exempted for these dates
                                 created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
                                 CONSTRAINT fk_ce_organization FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE CASCADE,
                                 CONSTRAINT fk_ce_branch FOREIGN KEY (branch_id) REFERENCES branches(id) ON DELETE CASCADE
);

CREATE INDEX idx_calendar_events_lookup ON calendar_events(organization_id, start_date, end_date);
