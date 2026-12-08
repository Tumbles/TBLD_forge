# Handoff: online play, game server side

The site's contract is `docs/game-server-api.md` in the site repo (Tumbles/tumbledmtg); its side is described in that repo's `docs/handoff-step-3.md`. This note covers the TBLD_forge side. Written 2026-11-29.

## Built and checked

Items 1 to 6 of the contract's "Order of the game server work":

1. **Many matches in one process**: `TbldWebServer` keeps a registry of `TbldOnlineMatch` by match id; the card database is loaded once. At most `-Dtbld.maxMatches` (default 50) matches in progress; more get 503.
2. **Decks from the site**: `TbldOnlineMatch.parse` reads `POST /internal/matches`. Cards are looked up by name in the card database (`Mountain` with `art: 69` is `Mountain|TBLD|69`; an unknown art number falls back to the default version). Unknown cards give `400 {error, unknownCards}`. Two players, seats 1 and 2. Equal names get " (2)" added, because Forge tells players apart by name.
3. **Internal API** with `Authorization: Bearer <GAME_SERVER_SECRET>` (constant-time compare): `POST /internal/matches` (201, 200 when it exists), `DELETE /internal/matches/<id>` (204/404; closes the connections with `{t:"cancelled"}`, posts nothing), `GET /internal/health` (`{matches}`: those not over).
4. **Seat tokens** (`TbldSeatToken`, HS256): `/ws?match=<id>&token=<jwt>` is accepted only when the signature, `exp`, match and seat's user id all check out; otherwise `{t:"refused", reason: "token"|"unknown", returnUrl}` and close (code 4001). A second connection for a seat replaces the first (`{t:"replaced"}` to the old one). The client is served at `/match/<id>`.
5. **Events to the site**: `match_started`, `game_ended` (with the game log), `match_ended`, posted in order per match from one thread each, retried with backoff (1 s doubling to 30 s) for 15 minutes; 404 stops all events for that match; 400/401 drop the event (logged).
6. **Clock and disconnect rule** (`TbldOnlineMatch.tick`, every 250 ms on the `tbld-clock` thread): a player's time runs while the engine waits for them (`BrowserSeat.isDeciding`: a question sent to the browser, or an input on their input queue such as priority, mulligan or targets). Since 2026-11-29 the clock covers the whole match (not reset between games, not running while sideboarding), and out of time loses the match (`timeout`). Disconnected for `disconnectSeconds` in a row loses the match (`disconnect`); a seat that never connects counts from the match's creation; nobody connecting ends it `abandoned`.

Also:
- **Best of 3** works without sideboarding (Forge's sideboard question is answered on the server with no change). After a game, the players see the result for 5 s (`-Dtbld.betweenGamesMillis`), then `HostedMatch.continueMatch()` starts the next; the loser of the last game chooses play or draw (Forge's rule).
- **Concessions are held until the game is set up** (`concessionPending`, `underWay`): conceding while the engine is still preparing a game removes the player from the game and crashes `Match.prepareAllZones`. Timeout and disconnect forfeits go the same way. If the engine still hasn't ended the game 15 s after a forfeit, the result is recorded anyway.
- Once a game is over, any question still open is answered with nothing (`releasePending`), so the engine can finish the game.
- `forge tbld <port>` installs an uncaught-exception handler that only logs, so Forge's bug-report window never blocks a game thread on the server.
- **Browser client** (`index.html`), online mode when the path is `/match/<id>`: the token is taken from the fragment into `sessionStorage` and removed with `history.replaceState`; the seat comes from the token; clocks beside the life totals (`.pbar .clock`); a "Concede game" button in the settings (with a confirm); the playtest panel is hidden; results and "Match over" as a notice at the top with "Back to the site" (`returnUrl`); a refused token sends the player to `<returnUrl>/play` for a fresh one (at most once a minute), an unknown match says so.
- **Playtest table unchanged**: `/` and `/ws?seat=N` with the test decks, on when no secret is set or with `-Dtbld.playtest=true`. Brett's 8091 server still runs the old build (his browser was connected, so it wasn't restarted).
- **Logging**: one line per match event to standard output (`TBLD match <id>: ...`).

Tests: `TbldOnlineMatchTest` (internal API, secret, unknown cards, idempotent create, health, tokens refused for a wrong user, wrong key, expired, unknown match; a second connection replacing the first; DELETE; two matches at once with bots, best of 3 ended by concessions and best of 1, the site failing the first event; clock timeout, disconnect before the start, abandoned). `TbldWebServerTest`, `TbldDeckChoiceTest` and `TbldPicturesTest` still pass.

End to end on Brett's PC, with the site's own contract code (`apps/web/src/lib/game-server.ts`, run with tsx and the site's `.env`) against the server on 8095: the site's `createMatch` got 400 with `unknownCards: ["Test Bear"]` for a fixture deck and 201 (then 200) for real TBLD decks; two Chromium pages opened the site's `matchClientUrl` with its `seatToken`s, the token left the address bar, both boards and 5:00 clocks showed, the Concede game button ended the match and both pages said "Match over" (also after a reload). The site's events endpoint answered the server's events with 404 (it didn't know that match), and the server stopped sending. This found one bug, fixed: Java's HttpClient asks for HTTP/2 with `Upgrade: h2c`, and the Next.js dev server never answered, so events never arrived; the server now uses HTTP/1.1.

## Where online play runs (2026-12-08)

Only on the live site's VPS (`game` service in the site repo's `deploy/docker-compose.yml`). The 8095 server, the PC's Postgres and the PC's copy of the site were removed; the PC keeps the 8091 playtest table (`tbld-e2e/supervisor.ps1`). The sections below on port 8095, `localhost:3000` and the `TestOne`/`TestTwo` accounts are history. Run the drivers against the live site with `SITE_URL`, `PW1` and `PW2` (`online-setup-live.mjs`).

## Local setup on Brett's PC (2026-11-29)

- The real game server runs on **port 8095**, in place of the site's stand-in (`pnpm game:mock`), so the site's `GAME_SERVER_URL=http://localhost:8095` now reaches it. It runs a snapshot jar, `C:\Users\Tumbles\tools\tbld-online\tbld-server.jar` (the 8091 jar-with-dependencies updated with `jar uf` from each module's `target/classes`), from `TBLD_forge\forge-gui`, with `GAME_SERVER_SECRET` from the site's `.env` in its environment and `-Dtbld.playtest=false`. Logs: `server.out.log` and `server.err.log` beside the jar. A copy, so rebuilding the repo isn't blocked by it.
- When 8091 is next restarted with a new build, start it with `GAME_SERVER_SECRET` set and `-Dtbld.playtest=true` to have both the playtest table and online play on one port; then the site can point at 8091 and the 8095 snapshot can be stopped.

## Full matches from the site's play menu (2026-11-29)

Run on Brett's PC with the real pool: the site on :3000, this server on :8095, two accounts (`TestOne`, `TestTwo`) each with a 60-card Standard red deck and green deck of implemented cards. `tbld-e2e/online-setup.mjs` makes the accounts and decks; `tbld-e2e/online.mjs custom|ranked [bots|concede] [bestOf]` drives two Chromium windows through the play menu and the game client with the bot of `online-bot.mjs` (the `play.mjs` bot, plus refused targets such as "Cannot enchant this player" acknowledged or cancelled) and prints what the site recorded.

- **Custom game** (host creates, the other joins from the list) and **ranked queue** (both press "Play Ranked Game"): the match is created on this server, both players get "Go to match", land on `/match/<id>`, the token leaves the address bar, they get seats 1 and 2 with their own decks, and both 25:00 clocks start; a clock runs only while the engine waits for that player (sampled every 15 s over a 49-turn game).
- A bot-played ranked game ended by life total on turn 12: reason `game_loss`, the site's match page showed "TestTwo won 0–1." with the game log, and both profiles listed it as Won/Lost 1–0/0–1. A custom best of 3 ended by concession 2–0 (two `game_ended` events, 5 s between games), shown with both games' logs. Two matches where the browsers were closed mid-game ended by the disconnect rule after 3 minutes ("TestTwo won 0–1 (disconnection)").
- A game of 49 turns (seat 2 only blocks) ran with no error and clocks still correct.
- Nothing needed fixing on the server or the site. The stalls seen were the bot's: a targeted trigger (Crackling Cyclops: "target Giant") or an Aura (Blanchwood Armor) after the bot picked the opponent; a person picks a creature or cancels.
- Not checked: Firefox (Brett's browser; only Chromium is installed for Playwright), sideboarding and a reconnect in the middle of a game on the real pool (reconnect was checked with the earlier fixture decks).

## Deploying the playtest table (2026-12-01)

Use `tbld-e2e/supervisor.ps1` (see CLAUDE.md, "Game servers"): copy the new jar to `C:\Users\Tumbles\tools\tbld-online\drop\tbld-server.new.jar` and nothing else.

## Not done

- Item 8 (Duplex). Items 6 and 7 were finished on 2026-11-29: the ready countdown (`readySeconds`), no drawn matches, sideboarding between games with its timer (`sideboardSeconds`) and the client's sideboarding panel (click a card to move one copy; Confirm; Reset). Tested with bots in `TbldOnlineMatchTest`; not yet tried by a person.
- Draw offers and conceding the match (only games can be conceded).
- A game whose engine thread dies (an exception) leaves its match waiting; the disconnect and forfeit rules don't cover it. Watch the logs.
- The clock isn't shown ticking between the server's once-a-second updates, and the clock of a player who is asked a question by the server alone (none today) wouldn't run.
- Deploy: a Docker image and the `game` service (site repo `deploy/`).
