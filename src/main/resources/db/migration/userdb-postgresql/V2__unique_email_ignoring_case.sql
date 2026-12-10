-- The same address in different case is the same person. In its own directory, because H2 in the tests does not support
-- indexes on expressions. The indexes may already have been created by hand before Flyway was taken into use.
CREATE UNIQUE INDEX IF NOT EXISTS user_email_lower ON "user" (lower(email));
CREATE UNIQUE INDEX IF NOT EXISTS invitation_email_lower ON invitation (lower(email));
