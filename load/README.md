# Load tests

[k6](https://k6.io) tests of the cause graph page of a case, for finding what becomes slow and for comparing the application before and after a change.

k6, the application and the database all run on the same computer, and compete for it. The times are therefore **not** the capacity of a production server. Compare only runs made on the same computer, one at a time, with nothing else heavy running.

## Start the environment

You need k6 (`brew install k6`) and, for `browser.js`, Google Chrome. The tests have a database of their own, separate from the acceptance data. From the repository root, with `docker` or `podman`:

```bash
ARCA_ACCEPTANCE_DB_PORT=55433 docker compose -p arca-load -f docker-compose.acceptance.yml up -d --wait postgres-acceptance
./gradlew bootJar
SERVER_PORT=8081 SPRING_PROFILES_ACTIVE=acceptance \
  ARCA_MAINDB_URL=jdbc:postgresql://localhost:55433/arca_db \
  ARCA_USERDB_URL=jdbc:postgresql://localhost:55433/user_db \
  java -jar build/libs/ARCA-tool-0.0.1-SNAPSHOT.jar
```

The tests use `http://localhost:8081`; another address can be given with `-e ARCA_URL=…`. They create users and cases, so never run them against an installation in real use.

## Run the tests

| Command | What it answers |
|---|---|
| `k6 run load/workshop.js` | Does a workshop work well: 50 people with the same case of 200 causes open, 8 of them editing? Fails if a limit is exceeded. 1 minute |
| `k6 run -e PROFILE=stress load/workshop.js` | How do the times grow from 50 to 400 viewers, and from 8 to 40 editors? No limits on the times. 3 minutes |
| `k6 run -e PROFILE=smoke load/workshop.js` | Does the test itself work? 10 seconds |
| `k6 run load/graph-size.js` | How long does the server take for a case of 50, 200 and 1,000 causes? |
| `k6 run load/browser.js` | How do opening a case, seeing a change and dragging a cause feel in Chrome with 50, 200 and 1,000 causes? 1 to 2 minutes |

A database in use also has other cases. This adds 2,000 cases with 100,000 causes; run `graph-size.js` before and after it:

```bash
docker compose -p arca-load -f docker-compose.acceptance.yml exec -T postgres-acceptance \
  psql -v ON_ERROR_STOP=1 -U arca_acceptance arca_db < load/background.sql
```

## Read the results

- `http_req_duration` with `name:page`, `name:move` and `name:rename`: opening the page, and saving a change. Look at `p(95)`, which 95 % of the requests stay under. The images, scripts and style sheets of the page are not included.
- `live_update_delay`: from the moment somebody renames a cause until another viewer has received the change.
- `history_lost`: viewers who were so far behind that they had to reload the page. Shown only if it happened.
- `graph_ready`: from opening the page until the causes are shown and have stopped moving.
- `change_visible`: from sending a new cause until it is on the screen.
- `longest_freeze`: the longest time without a new frame after such a change. The page does not react meanwhile.
- `drag_frame`: the time between two frames while a cause is dragged. At 17 ms the movement is smooth.
- The total `http_req_duration` means nothing here, because open pages wait for live updates on purpose.

Limits are in `thresholds` in `workshop.js`. They describe what is comfortable to use, and are much higher than the times measured on a developer's computer, so that they do not fail by chance. A change can thus make the application clearly slower without exceeding them: compare the numbers too.

## Remove the environment

Stop the application and remove the database with its data:

```bash
docker compose -p arca-load -f docker-compose.acceptance.yml down -v
```

Keep `-p arca-load`: without it the command removes the acceptance data instead.
