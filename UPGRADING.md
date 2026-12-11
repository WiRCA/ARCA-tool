# Upgrading from the Play version

ARCA-tool was rewritten from Play Framework 1.x and MySQL to Spring Boot and PostgreSQL in 2026. The last Play version is commit `d1e143d`.

There is no migration tool, and these steps have not been tried with real data. Try them on a copy first.

## Copying the data

The table and column names are unchanged, so the data can be copied from MySQL to PostgreSQL table by table, for example with pgloader:

1. Bring the MySQL databases to the last version in `db/migrate/production` of the Play version.
2. Create the empty PostgreSQL databases `arca_db` and `user_db`. Start the application once, so that it creates the tables, and stop it. Empty the `dimension` table.
3. Copy `arcatool` to `arca_db` and `arcatooluser` to `user_db` as data only, keeping the ids. Leave the `flyway_schema_history` tables as they are.
    - `rcacase` and `cause` refer to each other, so drop `rcacase_problem_fk` before copying and add it again afterwards.
    - Some columns that could be null in MySQL are required, for example `rcacase.ownerId`.
    - Email addresses that differ only by case are not allowed. Remove or rename the duplicates.
4. Set every sequence past the largest id of its table. The sequences in `arca_db` are named `<table>_seq`.

## What changes for users

- Passwords keep working, and their hashes are replaced with stronger ones at the next login.
- The addresses of the pages have changed: a case is at `/cases/<hash>` instead of `/<hash>`, the list of your cases at `/cases`, and the old `/XController/action` addresses are gone. Bookmarks and links from the Play version, including invitations that have already been mailed, no longer work. Invite the people again.
- Signing in with Google is gone, because Google has shut down the service it used. The accounts remain. Someone who only used Google can get a password with "Forgot password?" on the login bar.
- Monitoring shows only cases that the user may view. The Play version returned any case by its id.
- Only the owner of a case sees who it is shared with.
- The details of a case can be edited after creating it.
- The owner of a case can rename and delete causes that others have added.
- Anonymous visitors can no longer change public cases, unless the owner of the case allows it in its details. In the Play version they could always add causes, relations and corrective actions, at first also in the page and later only through direct requests.
