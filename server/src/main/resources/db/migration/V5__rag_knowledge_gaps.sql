CREATE TABLE rag_gap_groups (
    id UUID PRIMARY KEY,
    topic_key TEXT NOT NULL,
    model_key TEXT NOT NULL,
    embedding vector,
    last_seen DATE NOT NULL
);
CREATE INDEX rag_gap_group_topic ON rag_gap_groups (topic_key, model_key, last_seen);

CREATE TABLE rag_gap_aliases (
    question_key TEXT PRIMARY KEY,
    group_id UUID NOT NULL REFERENCES rag_gap_groups(id) ON DELETE CASCADE,
    last_seen DATE NOT NULL
);
CREATE TABLE rag_gap_hits (
    group_id UUID NOT NULL REFERENCES rag_gap_groups(id) ON DELETE CASCADE,
    day DATE NOT NULL,
    student_key TEXT NOT NULL,
    attempts INTEGER NOT NULL CHECK (attempts > 0),
    PRIMARY KEY (group_id, day, student_key)
);
CREATE INDEX rag_gap_hits_day ON rag_gap_hits (day);

CREATE TABLE rag_gap_settings (
    singleton BOOLEAN PRIMARY KEY DEFAULT TRUE CHECK (singleton),
    graduation_from DATE,
    graduation_until DATE,
    alert_students INTEGER NOT NULL DEFAULT 3 CHECK (alert_students BETWEEN 1 AND 100),
    CHECK (
        (graduation_from IS NULL AND graduation_until IS NULL) OR
        (graduation_from IS NOT NULL AND graduation_until IS NOT NULL AND graduation_from <= graduation_until)
    )
);
INSERT INTO rag_gap_settings(singleton) VALUES (TRUE);
