-- Insert patient into cache if not already present
INSERT INTO cached_patient (id, full_name, email, updated_at)
SELECT
    '123e4567-e89b-12d3-a456-426614174000',
    'John Doe',
    'john.doe@example.com',
    '2025-05-19 09:00:00'
    WHERE NOT EXISTS (
    SELECT 1 FROM cached_patient WHERE id = '123e4567-e89b-12d3-a456-426614174000'
);

-- Insert appointment 1 if not already present
INSERT INTO appointment (
    id,
    patient_id,
    start_time,
    end_time,
    reason,
    status,
    notes,
    created_at,
    updated_at,
    cancelled_at,
    version
)
SELECT
    '11111111-1111-1111-1111-111111111111',
    '123e4567-e89b-12d3-a456-426614174000',
    '2025-05-20 10:00:00',
    '2025-05-20 10:30:00',
    'Initial Consultation',
    'SCHEDULED',
    'Bring previous lab results.',
    '2025-05-19 09:00:00',
    '2025-05-19 09:00:00',
    NULL,
    0
    WHERE NOT EXISTS (
    SELECT 1 FROM appointment WHERE id = '11111111-1111-1111-1111-111111111111'
);

-- Insert appointment 2 if not already present
INSERT INTO appointment (
    id,
    patient_id,
    start_time,
    end_time,
    reason,
    status,
    notes,
    created_at,
    updated_at,
    cancelled_at,
    version
)
SELECT
    '22222222-2222-2222-2222-222222222222',
    '123e4567-e89b-12d3-a456-426614174000',
    '2025-05-21 14:00:00',
    '2025-05-21 14:45:00',
    'Follow-up Appointment',
    'SCHEDULED',
    NULL,
    '2025-05-19 09:15:00',
    '2025-05-19 09:15:00',
    NULL,
    0
    WHERE NOT EXISTS (
    SELECT 1 FROM appointment WHERE id = '22222222-2222-2222-2222-222222222222'
);
