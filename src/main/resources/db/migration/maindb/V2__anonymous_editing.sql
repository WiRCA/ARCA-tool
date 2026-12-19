-- Whether anonymous visitors may change a public case, for example in a workshop. Only the owner can allow it.
ALTER TABLE rcacase ADD COLUMN anonymousEditing BOOLEAN NOT NULL DEFAULT FALSE;
