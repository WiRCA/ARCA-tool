-- Fills the load test database with other people's cases: 2,000 cases of 50 causes each.
-- Nobody can open them, because their owner does not exist. Never run this in a database that is in real use.
BEGIN;

CREATE TEMPORARY TABLE new_case ON COMMIT DROP AS
SELECT nextval('rcacase_seq') AS id, gen_random_uuid()::text AS urlHash
FROM generate_series(1, 2000);

INSERT INTO rcacase (id, URLHash, ownerId, name, caseTypeValue, companySizeValue)
SELECT id, urlHash, 0, 'Background', 1, 1 FROM new_case;

CREATE TEMPORARY TABLE new_cause ON COMMIT DROP AS
SELECT nextval('cause_seq') AS id, c.id AS caseId, n
FROM new_case c CROSS JOIN generate_series(1, 50) AS n;

INSERT INTO cause (id, name, creatorId, rcaCaseId)
SELECT id, 'Background cause ' || n, 0, caseId FROM new_cause;

UPDATE rcacase SET problemId = new_cause.id
FROM new_cause WHERE new_cause.caseId = rcacase.id AND new_cause.n = 1;

INSERT INTO relation (causeFrom, causeTo)
SELECT child.id, parent.id
FROM new_cause child JOIN new_cause parent ON parent.caseId = child.caseId AND parent.n = (child.n + 4) / 6
WHERE child.n > 1;

INSERT INTO causelikes (causeId, userId) SELECT id, 0 FROM new_cause WHERE n % 2 = 0;

INSERT INTO correction (causeId, name) SELECT id, 'Background correction' FROM new_cause WHERE n % 5 = 0;

COMMIT;
ANALYZE;
