# Plugin Hub submission

**On the Plugin Hub since 27 October 2026**, merged in
[runelite/plugin-hub#19494](https://github.com/runelite/plugin-hub/pull/19494), and updated to 1.3.0
(`fbf96fa`) in [runelite/plugin-hub#19712](https://github.com/runelite/plugin-hub/pull/19712) on
30 October, to 1.4.0 (`6df00cf`) in
[runelite/plugin-hub#19965](https://github.com/runelite/plugin-hub/pull/19965) on 2 November,
to 1.5.0 (`eaa882b`) in [runelite/plugin-hub#20137](https://github.com/runelite/plugin-hub/pull/20137)
on 4 November, to 1.6.0 (`f2d681f`) in
[runelite/plugin-hub#20209](https://github.com/runelite/plugin-hub/pull/20209) on 6 November,
to 1.7.0 (`21e336e`) in [runelite/plugin-hub#20370](https://github.com/runelite/plugin-hub/pull/20370)
on 9 November, to 1.8.0 (`e70b06a`) in
[runelite/plugin-hub#20477](https://github.com/runelite/plugin-hub/pull/20477) on 11 November, to
1.9.0 (`cdc324a`) in [runelite/plugin-hub#20581](https://github.com/runelite/plugin-hub/pull/20581)
on 12 November, to 1.10.0 (`bc1338d`) in
[runelite/plugin-hub#20645](https://github.com/runelite/plugin-hub/pull/20645) on 15 November, to
1.11.0 (`6ce97a5`) in [runelite/plugin-hub#21610](https://github.com/runelite/plugin-hub/pull/21610)
on 30 November, and to 1.12.0 (`3ed0a39`) in
[runelite/plugin-hub#21638](https://github.com/runelite/plugin-hub/pull/21638) on 1 December. RuneLite's review bot approved and merged each update to 1.9.0 itself. 1.10.0 was
first measured at 202k tokens and sent to a person; `bc1338d` is the commit under the 200k limit
that the Hub serves, and `SourceSizeTest` keeps the room that release lacked. The steps below are
how it was submitted; a release after that is a merged plugin
commit, then `commit=` updated in the Hub's `plugins/osrs-map-companion`. Completed and outstanding game checks
are recorded in [Live checks](live-checks.md). A successful build does not establish live-event
coverage or guarantee RuneLite approval.

## Submit

1. Identify the reviewed release commit on the plugin's public `master` branch. After a squash
   merge, use the resulting commit on `master`. The PR branch tip has a different SHA. Check out
   the release commit in a clean worktree and read its full SHA with `git rev-parse HEAD`.
2. Fork [runelite/plugin-hub](https://github.com/runelite/plugin-hub) and create a branch.
3. Add `plugins/osrs-map-companion` (no extension):

   ```properties
   repository=https://github.com/plbolduc/osrs-map-companion.git
   commit=<reviewed 40-character SHA>
   warning=This plugin sends your IP address and selected character data, including your name, world, position and progress, to a third-party map server not controlled or verified by RuneLite developers.
   ```

4. Open a PR titled **osrs-map-companion: update to *version***. Its description is public, so keep
   it short: one line, a short list of what changed, and only what a reviewer needs besides, such
   as a new request or a changed warning, as in
   [runelite/plugin-hub#20137](https://github.com/runelite/plugin-hub/pull/20137). Validation
   results and live checks stay in this repository.
5. Address reviewer feedback in the plugin repository, then update `commit=` in the same Hub PR.

The warning belongs in the Hub manifest. The root `runelite-plugin.properties` declares
`build=standard`; the root icon is 48×48. See the Hub's
[submission instructions](https://github.com/runelite/plugin-hub#submitting-a-plugin) and
[third-party disclosure rule](https://github.com/runelite/runelite/wiki/Information-about-the-Plugin-Hub).

## Reviewer notes

This update expands the existing **Farming patches** field, an account field, to all 99 crop patches in
RuneLite 1.13.4's Time Tracking catalogue, excluding compost bins. The decoder is bundled data
with source attribution and a full parity check; it does not call another plugin's internals.
The existing cadence, consent, byte cap and local empty-to-newly-planted receipt rule remain.
Extra region/floor/boundary tests check slot reuse; the new readers still need a members-client
visit as listed in [Live checks](live-checks.md#farming-procedure).

OSRS Map Companion shares character state with a private group on osrs-map.com, supports
map destinations and shooting stars, and keeps local drop-luck counts. It reads the local
character's game state; of other players it reads only how much their hits did to a monster the
player is fighting too, for Drop luck's share of a kill, after the player presses a clan button,
whether one named player is in their clan, and the names and worlds on the friends list, which stay on
the computer (see below for both). Other members' positions come from their consenting installations
via the map.

Four things reviewers ask about first:

- **Other players' locations.** The plugin reads no other player's position from the game. A
  friend's dot on the world map is that friend's own installation sharing their own position, after
  their own press of Connect or Join, to a group both are in; the same consent shape as RuneLite's Party.
  Nothing is crowdsourced and no position is published outside the group. The same answers the
  rule against exposing player information over HTTP: only the logged-in character's own state is
  sent, only after the player pressed Connect or Join, and only to the group the player joined.
- **The clan list.** A leader can open a group to their clan from a rank they pick, and a clan member joins
  with one press that sends their own name, world and clan name. The map then asks a member of that group,
  who pressed a clan button themself, about that one name, and the plugin answers yes, or why not, from
  `ClanSettings` and `ClanChannel`. The names come from players who pressed to join. No list, rank
  or other name is sent, nothing is read for the map before a press, and nothing is collected about anybody
  who did not press.
- **The friends list.** A player can join a friend's group by pressing the friend's name, which sends that
  name, their own and their world, and the friend presses **Let in** or **No**. The list is read only to show
  who is online, and to check on both sides that whoever asks or answers is a friend, on the world they
  say. It is never sent, and a question from a name that is not a friend on that world is dropped without being shown. That
  checks a name and does not prove it, so the friend still decides, and **Let in** says to check with somebody they
  did not expect.
- **Star data.** The Stars tab shows a list osrs-map.com relays from Star Miners, fetched once a
  minute through the map's own coalesced cache. The plugin never contacts Star Miners, who have
  their own plugin and do not endorse this one.

**The warning and the one press at Connect.** Nothing about the character leaves the client before a press of Connect,
Join or a friend's name.
The third-party warning is the manifest's `warning=` above, which RuneLite shows on Install; RuneLite's
rule asks for it "either on the plugin, or on the configuration option", so no setting repeats it as
an "Are you sure?". The first Connect to osrs-map.com is the opt-in and asks nothing more; a
changed map address is asked about once, naming the server, before any request goes there.
That warning says what the map is sent, before anything is. The line over **Connect** reads
*Your group sees where you are*, and its tooltip lists each part, that Settings can hide them in the Wilderness, the two weeks a group keeps news for, and
the receive stream (one held connection to the named map, carrying the group code, member id and member
key). [Network and storage](network.md#what-your-group-sees) lists every field. The press changes no
setting: not meetup notifications either.

**One sharing setting.** *Hide me in the Wilderness* leaves the position, the world and a death there out
of the snapshot in the Wilderness and on PvP and Deadman worlds, and for the fifteen seconds after a login
or a hop in which the game's flag cannot be trusted. It starts off: a group is people the player invited.
There is no choice per field, since the group and its routes are made of them; **Leave group**, or turning
the plugin off, stops all of it.

**An update shares nothing more without a press.** Versions before 1.13.0 kept a setting for each thing
shared. An approval one of them stored does not count, whatever was chosen in it, so nothing is sent or
received until the player presses Connect, which says what it shares. `SharingTest` holds that, and
`Pairing.DISCLOSURE_VERSION` is the version of what Connect says.

Server approval and credentials are scoped to the chosen address; changing it pauses requests
until Connect. With no group, only a press of Connect, Join or a friend's name makes a request; with no approved server, nothing does.

### Network requests

All paths use the map address, `https://osrs-map.com`; neither a page of settings nor clipboard contents can change it.
Only `RelayClient`, `DirectiveStream`, `StarsClient`, `RoutePress`, `SearchClient`,
`MeetupClient`, `FarmRunClient` and `ConnectClient` construct HTTP requests:

- **POST /api/companion/connect** — one **Connect** press with no group, or one **Start a new group**
  press under a group the map says closed, removed this member or is gone, or one **Join** press with a
  pasted invite or a typed code (or **Connect** with one in the field). Header: `X-Companion-Installation`. JSON is
  the name the group starts with, which is the character's, *Bob's group*, and nothing on the login screen; or the group code and the
  invite's token from the pasted link; or the short code that was typed. No other character data, member id
  or secret. The answer is a
  connection code, kept exactly as a pasted one; a refusal is printed. One at a time, no retry.
- **POST /api/companion/link** — one **Open the map** press while connected. Headers:
  `X-Companion-Code`, `X-Companion-Member`, `X-Companion-Member-Secret`. The answer is a one-time
  link, opened with RuneLite's `LinkBrowser` only if it is the approved map's own page with the
  token in the URL fragment; otherwise the plain map opens. Never retried.
- **PATCH /api/companion/group** — one **Rename group** press, in Settings, offered only when the map's reply said
  this member may (`groupOwner`). The same three headers; JSON is the new name. No retry.
- **DELETE /api/companion/member** — one **Remove from group…** press, from a friend's right-click,
  confirmed first and offered only where Rename is. The same three headers; JSON is the friend's
  member id from the roster. No retry.
- **POST /api/companion/clan/join** — one press of **Join** beside the clan's name. Header:
  `X-Companion-Installation`. JSON is the clan's name, the character's name and world, and the codes of
  groups the plugin turned down because the clan does not show who opened them as one of its leaders. At most
  five in a row for one press; the map holds each up to eight seconds.
- **PUT /api/companion/clan** and **DELETE /api/companion/clan** — one **Open**, **Save** or **Close to the
  clan** press, offered to the clan's owner, deputy owners and administrators where Rename is. The same
  three headers; PUT's JSON is the clan's name, the lowest rank, its name and the character's name.
- **POST /api/companion/clan/answer** — the answer to questions the stream carried, at most one request a
  game tick, and only from a player who pressed one of the two buttons above for that group. The same three
  headers; JSON is each question's id and one word.
- **POST /api/companion/friend** — one press of a friend's name in the list **Ask ▾** opens. Header: `X-Companion-Installation`. JSON is the friend's name, the character's
  name and world. The map holds it up to eight seconds, and it is repeated until the friend answers, for five
  minutes at most; **Cancel**, a change of group and a logout stop it.
- **POST /api/companion/friend/answer** — one press of **Let in** or **No** on a question the stream carried. The
  same three headers; JSON is the question's id, the answer and the player's world. No retry.
- **POST /api/companion/leave** — one **Leave group** press, confirmed first: one request for each
  of the player's characters in that group, to the approved map that holds it, under that member secret's three
  headers. JSON is empty; no character data. Sent after the local leave, never waited for and never
  retried. The map drops this installation's characters from that group and keeps its feed entries.

- **POST /api/companion/snapshot** — logged-in state changes, at least two seconds apart, plus
  twenty-second idle heartbeats (six seconds while no stream is connected to deliver
  destinations and Slayer places). JSON comes from `SnapshotBuilder`. For the fifteen seconds after a world hop that the
  readers wait out, the account's fields (account type, quests, diaries, unlocks, STASH, sea charts
  and boats) go as last read before the hop; a login, another character
  or turning the plugin off forgets them. It also sends the Slayer
  list's ranking order, Wilderness filter and delivery receipt (`slayerPreferences`).
  A unique drop watched for longer than its monster's newest unique
  also carries its count when that one began to be watched (`obtainedAtWindow`), for *Any unique*.
  `milestones` can carry a
  quest's name or a diary's region and tier, only for a completion the plugin watched change
  while logged in; never one already done at login, after a hop or at Connect.
  Its ranked places arrive on the existing member directive, only until acknowledged;
  this adds no poll or stream. It carries the five Sailing task
  slots (`portTasks`): each slot's state, the task id and the game's own counters, read from
  varbits and the client's `PortTask` table by value, and the crates the hold of the boat last
  stood on carries, from its spawned hold and hull objects, kept through a world hop as the hunter
  rumour and Mahogany Homes job are, and forgotten at logout or another character. Cargo is never read. It carries `dailies`: for eight dailies, by the map's id, whether each was
  collected today, from the claim varbits RuneLite's Daily Task Indicators reads. It carries
  `seaCharts`, the charted tasks' ids, from the twelve charting varps.
  With no Slayer task held it carries `mortimerOffer`, the tasks Mortimer's choice
  interface offers, read from its varbits and the client's `SlayerTask` table by value. Headers: `X-Companion-Code`, optional
  `X-Companion-Member-Secret`, `X-Companion-Installation`, and `X-Companion-Suffix`
  until the browser-link suffix is claimed.
- **POST /api/companion/invite** — one **Invite friends** press; another within the ten minutes its short code works sends nothing and copies the same invite. Group code and optional member-secret
  headers; random member id in JSON. A failure copies nothing and says so; only a group that still
  admits by its code (a 404, or no member secret held) gets a plain-text invite message instead.
- **GET /api/companion/stream** — SSE while connected and logged in.
  Group code and member id are the `code` and `for` query parameters; the member secret is a
  header. `members=1` asks for the group's positions, which are drawn on the world map, and `clan=1` is added only for a group the player joined or opened with a clan
  button. Receives destinations, meetups, the group's roster and the requested
  members; never initiates gameplay. A stream that drops or is refused is opened again after ten
  seconds, doubling to five minutes while it keeps failing, or to one minute while the map answers
  5xx, and never before the `Retry-After` a refusal names.
- **GET /api/companion/stars** — while Stars is open, logged in and connected; normally once a
  minute, respecting a longer feed interval. No character/group credentials. The tab's filters,
  favourite sites, Mining level and total stay on this machine.
- **POST /api/companion/route** — one **Reroute** press, under the steps of a destination the
  map sent. **Get steps** for an extra route adds its identifier in `way` to this same
  request. Comparison and the carried preference are local. One in flight, and none before the wait the map last asked for (Retry-After, at least
  five seconds). Headers: `X-Companion-Code`, `X-Companion-Member`, `X-Companion-Member-Secret`.
  JSON is the destination's tile and the player's own tile, sent on the press in the
  Wilderness too; the buttons' tooltips say the way is planned from where the player stands. On a clue's way, until its STASH unit is passed, the target is
  the clue as its Route sent it. The answer replaces the sidebar's steps. Nothing is walked.
  `RoutePress` sends the same request for a pick from **Search**, with the row's id as the target,
  and for **Route** beside the carried clue, the last death, Quest Helper's step, a star and a
  meetup, and on a
  destination shown with no way yet, with that tile as the target; a clue step that is words goes
  as the clue itself, its tier, words and scroll item id, and a map above beginner as the same clue
  with its tier and scroll item id alone. The last death's tile is marked `kind: "death"`, so the
  map can send a death in a boss's arena to its way in.
  Same
  one-at-a-time rule and wait; the answer becomes the destination. Nothing is walked. **Route here**
  on a right-click of the world map sends it too, with the clicked tile as the target. On Stars, a
  press on a star pins it in the client and, once it has stayed pinned for 0.7 seconds, sends this
  request once with the star's tile as the target and no further press: one request for the star
  stopped on and none for stars pressed past, never repeated on its own, under the same
  one-at-a-time rule and waits; its tooltip says the way is planned from where the player stands.
- **PUT /api/companion/event/answer** — one press of a meetup's answer (**Going**, **Maybe**,
  **Can't**, **On my way**). JSON is the meetup's id and the answer. Headers:
  `X-Companion-Code`, `X-Companion-Member`, `X-Companion-Member-Secret`.
- **PUT /api/companion/event** — one **Meet here** press. JSON is a title, a start time, the player's
  world and a tile, the player's own or one right-clicked on the game's world map; the same headers. The path the map answers with is checked and copied to the
  clipboard. One meetup write at a time, and none before `Retry-After` has passed.
- **GET /api/companion/search** — the sidebar's search box, while connected: about 350ms after the
  last key or on Enter, two to sixty-four characters, one in flight, and nothing before a
  `Retry-After` has passed. Same three headers; the query is the `q` parameter and is never logged.
  The rows' icons are the client's own sprites (`SpriteManager`, `ItemManager`); no image is downloaded.
- **POST /api/companion/run** — one **Start run** or **Reroute** press, from the farm run or Port
  tasks card, with the same three credential headers as Route. Start carries a run kind (a farm
  run's, `port-tasks`, or `sea-charts` for the sea charting run); Reroute carries its id, done ordinals and
  visited reference ordinals. Both carry the local tile, in the Wilderness too. Route and
  farm planning share one flight and the server's Retry-After wait. No automatic retry.
  **DELETE /api/companion/run?run=<id>** ends only that run; a pending initial plan has no id yet.
  It also ends locally immediately. The map keeps a run privately in memory for up to three hours.
  The 204 reply carries `X-Companion-Run-Revision`, preventing a delayed initial-plan stream frame
  from reviving it even if the removal frame was missed.
  A public `relayEpoch` in replies/stream frames (and `X-Companion-Relay-Epoch` on End)
  scopes those counters to the server's memory lifetime, so a server restart cannot strand
  a client behind its former counter. No new request or outgoing character data.
  Reply/stream frames carry the itinerary and revision; no extra polling. The snapshot advertises
  `runReceiverVersion: 1`. A checklist's local
  carried-item check sends nothing. Reroute explicitly shares only the progress ordinals.
  A port-task run's stops are ticked from the task slots read locally; that ticking sends nothing.

Requests carry the versioned User-Agent and `Cache-Control: no-store`, so no reply is written to RuneLite's HTTP cache. The address must be https (plain http only on loopback),
redirects are not followed, and reply bodies are capped at 1 MB. Snapshot and stream failures back
off; the snapshot, stream, Stars, Reroute, route-press, farm-run, search and meetup clients also honour Retry-After. Nothing requests the upstream star feed directly.
The tooltips of the line over Connect and in Settings name every transmitted category, and
[Network and storage](network.md) covers credentials and storage.

### Credentials, client APIs and packaging

Member ids, installation keys and member secrets are random, never account-derived. Secrets are
scoped by server, group and character, stored in the plugin's RuneLite config, and never displayed
or logged. Leave group tells the map once that the group's member left, then deletes that group's, and with no other group left resets the installation identity. The member id and the
installation key are per installation, not per server or group, and [Network and storage](network.md) says so. Clipboard
reads (Join, with nothing in the box) and writes (Invite friends, Copy connection code) happen only on a button press; an
invite link is copied only if it is on the approved map. Meetup notifications use RuneLite's
`Notifier`, with the title stripped of control characters, cut to 60 characters, and at most one a
minute. *Meetup reminder* is a RuneLite `Notification` setting, so its cog in RuneLite's panel
says how it arrives; the sidebar's box turns it on with RuneLite's own notification settings copied
and *Send notifications when focused* on, and leaves one the player customised as they set it.

`BoatReader` reads the five `SAILING_BOAT_n_*` varbits and looks a stored port up in the game's
`SailingDock` table by value, as the game's own dock lookup does; it is read-only.

`DeathWatcher` reads `GRAVESTONE_VISIBLE` and `GRAVESTONE_DURATION` on the game tick, once the
session has settled, to show the gravestone's own time left under the death card. It is read-only
and local: nothing about it joins a snapshot or any request.

The plugin takes no gameplay action. `StashReader` uses
the read-only `WATSON_STASH_UNIT_CHECK` script used by RuneLite's clue plugin, at most
once a minute. `DestinationArrow` sets the hint arrow on a loaded
destination, or on the end of the current step of its route, without replacing another arrow.
A route's steps are numbered `MapPin`s on the world map; like every pin here, a click pans the
map. A voyage's sail is the one route drawn as a line, by `VoyageMapOverlay`: the map plans the
sail from where the boat is moored, and Shortest Path is given only the walks. Group pins clear on connection loss, logout, group change and shutdown;
queued old frames are invalidated.

`ShortestPath` posts RuneLite `PluginMessage`s to the Shortest Path plugin in namespace
`shortestpath`, inside the client: `getTarget` to learn whether it is installed and what it draws,
`path` with `start` and `target` for the current walking step of a route the player pressed Follow
or Reroute on, and `clear` for a path this plugin set and Shortest Path still shows. Nothing goes
during a teleport or ride step, for a destination that merely arrived, or with the setting off, and
Shortest Path's `config` override is never sent. Drawing a path is information; nothing walks.
It also reads Quest Helper's own `path` and `clear` to Shortest Path, offering them only while
`PluginManager` and `ConfigManager` say Quest Helper is running with its Shortest Path setting on,
so Home can offer **Route** to the quest step; it posts nothing to Quest Helper.

Reconnects use RuneLite's injected scheduler; focus checks stay within the plugin's search field.
`shutDown` removes its panel and overlays on the EDT and queues everything a game tick touches on
the client thread, so a tick already running cannot reopen the stream after the plugin stops.
It uses none of the restricted APIs in RuneLite's
[current rules](https://github.com/runelite/runelite/wiki/Rejected-or-Rolled-Back-Features).

The standard Hub template compiles/packages `src/main` with Java 11. There are no additional
runtime dependencies: it uses RuneLite's OkHttp, Gson and Guice. The relay, stream and Stars
clients are derived from the injected OkHttp client with `newBuilder()`, which keeps its dispatcher
and connection pool; the only change is that redirects are refused, plus a read deadline on the
stream. `java.lang.reflect.Type` appears only as Gson's `TypeToken`. The map's own source, where its
contract tests and browser story live, is not public. Tests, the integration harness and
screenshot tools are outside `src/main`. Bundled third-party notices accompany their resources.

## Companion 1.14.0 changes since the approved submission

The Hub carries 1.13.0 (`c348f97`). 1.13.1 was sent and withdrawn before its review, so what it
changed, the first point here, goes out with this one.

- **Home.** Clue scroll, Port tasks and Drop luck show before there is anything in them, each with a
  line on how to begin. No request or shared field is added. The clue card's fold is kept on this
  computer, as the other cards' folds are.
- **One list for groups.** **Join or switch ▾** opens the other groups and the ways into a new one in the
  sidebar, where a menu, a Paste button and a second field were. **Copy invite** is now **Invite friends**. It also shows a short code the map
  made for the same invite, which the player may type to a friend; the plugin puts nothing in the chat box. **Done** hides it. **Rename group**
  is in Settings, beside **Leave group**. Connect
  sends the character's name as the new group's, *Bob's group*.
- **Joining a friend.** **Ask ▾** lists the friends who are online, and a press of one makes the two requests described above. Who is asking
  shows over the sidebar with **Let in** and **No**, and as one line in the chat box.
- **Clans.** **Open to my clan…** and **Join** beside the clan's name, with the four requests and the one-word
  answers described above. A group holds fifty players where it held twenty-five (1.13.0 and
  older show the first twenty-five), and past ten friends the Group tab lists those on other worlds a line each.
- **Fewer settings.** **Leave group** leaves that group and keeps the others, where it left them all. *Group in RuneLite*
  is gone: a connected player always has their group in the game. *Map address* is no longer listed.
- **Less sent.** The snapshot no longer carries `xpGained5m` or the `npc_drop` event, which the map had stopped using. An
  approval from before 1.13.0 is no longer carried over: those players press **Connect** once, and nothing is sent until then.
- **Pictures.** Port tasks, Slayer tasks and drop luck show the game's own item pictures. Nothing is sent for them.

## Before submission

- [ ] Review and commit the final source; match `build.gradle` and `CompanionVersion.VERSION`.
- [ ] Write `update.line` in `src/main/resources/words.txt` (`UpdateNotice.LINE`), the one chat line
      a player hears on the first login after updating, for what this release changed, and move
      `CompanionVersion.LINE_VERSION` with `VERSION`; `UpdateNoticeTest` fails until they match.
- [ ] Read the plugin's description and tags as a player searching the Hub would: `description=` and
      `tags=` in `runelite-plugin.properties`, and the same two on `MapCompanionPlugin`'s
      `@PluginDescriptor`, which RuneLite's plugin list shows. They must agree, which
      `PluginDescriptionTest` checks, and still say what the plugin does, which only a reader can.
- [ ] Run `./gradlew clean build -PruneLiteVersion=1.13.10` from a clean checkout.
      Recheck the Hub's [current client version](https://github.com/runelite/plugin-hub/blob/master/runelite.version).
- [ ] `SourceSizeTest` passes: `src/main/java` without comments stays under 740,000 characters.
      This is a local estimate. Check the Hub’s response on the latest submission for its 200k-token limit.
- [ ] Verify production sources against the Hub's
      [standard template](https://github.com/runelite/plugin-hub-tooling/blob/v4/package/src/main/resources/net/runelite/pluginhub/packager/standard-build.gradle).
- [ ] Run the map's required plugin-contract tests and integration story against the submitted SHA.
- [ ] Complete the outstanding [live checks](live-checks.md); deploy map support before the plugin.
      In particular, the map must accept `/map?p=x,y,plane` death links.
- [ ] Make the source public, include the installer warning, and pin the pushed SHA.

The live checks currently remain incomplete. Publishing source for review and claiming a fully
verified release are separate milestones. RuneLite's review and merge control Hub availability.
