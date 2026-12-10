\connect user_db

-- The same address in different case is the same person. Separate from the schema, because H2 in the tests does not
-- support indexes on expressions.
CREATE UNIQUE INDEX user_email_lower ON "user" (lower(email));
CREATE UNIQUE INDEX invitation_email_lower ON invitation (lower(email));
