-- At most one link for each user. The row also counts the mails, so it stays after the link has been used.
CREATE TABLE passwordreset (
    userId BIGINT PRIMARY KEY REFERENCES "user"(id) ON DELETE CASCADE,
    tokenHash VARCHAR(64) UNIQUE,
    expires TIMESTAMP WITH TIME ZONE NOT NULL,
    countedSince TIMESTAMP WITH TIME ZONE NOT NULL,
    mailCount INTEGER NOT NULL
);
