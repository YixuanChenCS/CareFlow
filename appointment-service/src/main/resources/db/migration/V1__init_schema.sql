CREATE TABLE IF NOT EXISTS cached_patient (
    id UUID PRIMARY KEY,
    full_name TEXT,
    email TEXT,
    updated_at TIMESTAMP
);

CREATE TABLE IF NOT EXISTS appointment (
    id UUID PRIMARY KEY,
    patient_id UUID NOT NULL,
    start_time TIMESTAMP NOT NULL,
    end_time TIMESTAMP NOT NULL,
    reason VARCHAR(255) NOT NULL,
    status VARCHAR(32) NOT NULL,
    notes TEXT,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    cancelled_at TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);

ALTER TABLE appointment
    ALTER COLUMN patient_id SET NOT NULL,
    ALTER COLUMN start_time SET NOT NULL,
    ALTER COLUMN end_time SET NOT NULL,
    ALTER COLUMN reason TYPE VARCHAR(255),
    ALTER COLUMN reason SET NOT NULL,
    ALTER COLUMN version SET DEFAULT 0,
    ALTER COLUMN version SET NOT NULL;

ALTER TABLE appointment
    ADD COLUMN IF NOT EXISTS status VARCHAR(32),
    ADD COLUMN IF NOT EXISTS notes TEXT,
    ADD COLUMN IF NOT EXISTS created_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS cancelled_at TIMESTAMP;

UPDATE appointment
SET status = COALESCE(status, 'SCHEDULED'),
    created_at = COALESCE(created_at, start_time, CURRENT_TIMESTAMP),
    updated_at = COALESCE(updated_at, start_time, CURRENT_TIMESTAMP)
WHERE status IS NULL
   OR created_at IS NULL
   OR updated_at IS NULL;

ALTER TABLE appointment
    ALTER COLUMN status SET NOT NULL,
    ALTER COLUMN created_at SET NOT NULL,
    ALTER COLUMN updated_at SET NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS ux_appointment_patient_start
    ON appointment (patient_id, start_time);

CREATE INDEX IF NOT EXISTS idx_appointment_patient_time
    ON appointment (patient_id, start_time, end_time);

CREATE INDEX IF NOT EXISTS idx_appointment_status
    ON appointment (status);
