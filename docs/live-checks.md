# Live checks

Status on 25 October 2026: **partial; testing stopped at the owner's request**.
The real-client observations below used plugin commit
`13e9e489735527ff467f384430c7c37b45457526`, RuneLite 1.13.4, a separate local
RuneLite settings profile, a disposable local map/group and a free-to-play test character.
The human performed every login and game action.

## Passed in the client

- Character-sharing groups, name and death sharing start off.
- Remote destinations, group markers and meetup notifications start off; no stream opens.
- The map's Copy connection code and the plugin's Join, with the box empty, transfer the full code.
- Connecting with character sharing off joins using only the alias and connection metadata.
- Enabling only Position and world shows the correct world/tile on the map; other progress stays absent.
- No snapshot posts were made during an observed logged-out interval of more than two minutes.

The local test client and map server were stopped. These checks have not been repeated since:
both source reviews below changed code they touch. The plugin joined the Hub on 27 October,
and its eight updates since, 1.3.0 to 1.10.0, all shipped without a client session: every check
below is still to be seen.

Three checks passed that day are of flows the plugin no longer has, so they are not listed above:
the first Connect's disclosure dialog, its Cancel, and RuneLite's "Are you sure?" on a sharing
setting. Their replacements are unchecked. Connect to osrs-map.com now asks nothing, and only
another map's address asks one question, whose Cancel sends nothing (*The one press at Connect*,
in the routes session below). RuneLite's warning is the Hub manifest's `warning=` line,
shown on Install, and no setting carries one; that entry also checks that ticking a setting in
RuneLite's config panel asks nothing.

## Source review and automated checks

The 25 October review fixed queued group pins surviving a clear, pending snapshot callbacks after
shutdown, and missing farming/diary session resets. It also replaced the forbidden global focus
API and thread sleep/interrupt calls with component-local focus checks and scheduled retries.
The source, network disclosure, credential boundaries, game-action entry points and bundled
resource/build layout were reviewed against RuneLite's current submission rules.

Validation uses RuneLite 1.13.4 and Java 11:

- Clean-checkout build after the first review: 416 tests, no failures or skips.
- Hub standard-template compilation/package rehearsal: passed; the full Hub packager/API review
  has not run.
- Required map/plugin contract checks: 36 passed.
- Gitleaks history scan: four deliberate test-fixture matches, no real credential identified.
- The map's browser story (`npm run story` in the map repository), which pairs harness clients
  with a local map in headless Chrome: 88 checks passed after the second review.

A second review the same day stopped redirects carrying credentials to another host, required
https, capped reply sizes, refused hops to dangerous worlds, moved shutdown and setting resets onto
the client thread, filtered the per-script hook, batched kill-log writes, and corrected clue
pairing, travel quests at login, diary completion order, stream back-off, Stars resends and the
minimap dot.

A third pass reviewed those changes and the rest of the source again. It fixed two regressions
the second had introduced, a new member's suffix lost on the first join and kills not saved when
RuneLite closes, and then: a beginner picture beside another clue tier, redirects reported as the
address to use, a hop to a world the button did not show, server text in the sidebar, the game
scene and the clipboard, a stream that died silently, two threads rewriting pairing state, spent
jewellery offered as teleports, and the travel quests and account badge read too early or too
often. A clean run is now 443 tests with no failures or skips.

## Still to verify

- [ ] **One character on two RuneLite profiles (`MemberIdentity`, checked against RuneLite 1.13.4's
      `ConfigManager` and in `MemberIdentityTest`, not yet seen live).** With the plugin connected on
      profile A, log in and note the group's roster on the map. Switch to a profile B that also has
      the plugin and is in the same group, with the same character: the roster gains one member for
      B, once. Switch A, B, A, B, logging in each time: the roster stays at those two, each keeps
      its dot and name, *Open the map* works on both, and neither is ever answered
      *That group is full* or *needs an invite*. A profile that was connected before this update
      keeps the member it had; the other gains one. **Leave group** on A, in its only group, gives A a new
      member on its next Connect and leaves B's alone.

- [ ] **A profile switch asks for Connect (`Sharing.settle`, driven in `SharingTest`, not yet seen
      live).** Needs two RuneLite profiles last used by 1.12.0: one that shared everything and one with a
      choice off. With the plugin on in both, switch between them: the first stays connected, the second
      says *Press Connect* and sends nothing until it is pressed. Switch back and forth twice more:
      neither changes.

- [ ] **Mortimer's offer (`MortimerOfferReader`, from the game's task choice script, not yet seen
      live).** With no task, talk to Mortimer and open the choice: the map's
      Mortimer picker fills with the same two or three tasks, mortifiers and amounts, and says it was
      read from the game. A quantity mortifier shown as *-20 Assigned* reads as -20. Close the
      interface without choosing: the offer stays. Choose one: it goes. With 50 tasks done, a third
      offer appears; before that the third slot is empty. Note whether the offer varbits keep an old
      roll after a task is taken, which is why only an offer seen on the interface counts.

- [ ] **Sea charts charted (`SeaChartReader`, from the game cache's varbit layout, not yet seen
      live).** With *Sea charts charted* on, chart one task, say the Port Sarim task board (id 0):
      the map's Sea charting layer marks it charted within a snapshot. Note whether the twelve
      `SAILING_CHARTING_COMPLETION_*` varps are sent to the client at login at all: a character with
      tasks charted must not read as none charted after the fifteen-second settle.

- [ ] **Dailies collected (`DailyReader`, from Daily Task Indicators' varbits, not yet seen live).**
      With *Dailies collected* on, buy Zaff's battlestaves, take Bert's sand and the flax keeper's
      bow strings: each reads collected on the map's Dailies within a snapshot, the others waiting.
      Buy fewer battlestaves than offered: does `ZAFF_LAST_CLAIMED` stay 0 until the last, or does
      the map say collected while some are left? Take 14 herb boxes, then the 15th. Stay logged in
      across 00:00 UTC: the map stops saying collected until the next login; note whether the
      varbits reset at midnight while logged in, which would let the reader keep reading.

- [ ] Log back in: the same character keeps its member identity. Withdraw Position while logged in
      and confirm the next accepted snapshot clears the map pin.
- [ ] Walk a short distance manually and verify live movement and reconnection.
- [ ] Open Stars and press a star, then press one whose spot is approximate so its card opens.
      Hop with the world switcher and cross a loading line: the list, the pinned star at its head
      and the open card stay through both, and no line says to log in. Log out: the list clears.
- [ ] On Stars, each world is its number behind the world switcher's own star: gold on a members
      world, silver on a free one, and with Safe off, the PvP star on a PvP or high-risk world and
      the Deadman star on a Deadman world, each the star the game's world switcher shows for that
      world. This is the first use of `WorldswitcherStars.PVP` and `DEADMAN`, so it settles that
      they are those two stars and that a high-risk world shows the PvP one. The number does not
      move when the star appears, and no row says *W* unless the map has no world list.
- [ ] On Stars, a site with stars on several worlds says how many besides the one on its card,
      *+2 ▸*, and the fold opens exactly that many rows and reads *+2 ▾* while open, the way every
      other fold in the sidebar points: the card's own world is not listed again
      under it.
- [ ] On Stars, a star on the world you are logged into has its world in green, in its card, in
      its site's list of worlds and at the head of the tab once pinned; hop, and the green moves to
      the stars of the new world. Every site name fits one line beside its favourite star, and a
      press anywhere on a card but its star or its fold pins that star.
- [ ] Log in on a Hardcore World: Stars says *Hardcore Worlds* in gold over the list and lists only
      stars on Hardcore Worlds, or says none has been called there yet. Hop to an ordinary world:
      the line goes and the main game's stars are back. This is the first client read of
      `WorldType.HARDCORE_MAIN`, so it settles whether that is the type Jagex's Hardcore Worlds carry.
- [ ] With friends whose news carries a picture, keep Group open past a minute: no card stretches or
      loses a line. On Stars, with More filters closed,
      *Data from Star Miners* shows under the list.
- [ ] A friend's news of a finished quest leads with the world map's quest-start star, and of a
      diary with the diary tab's icon, no larger than a skill icon; its words start in the same
      column as a level's or a drop's.
- [ ] On a meetup's world, Group draws its *W302* green, on its card or a later meetup's line. Hop
      away: it is grey again within a second of landing, and green once you hop back. Logged out,
      no meetup's world is green.
- [ ] A friend's disc under Group carries the initials their world-map pin does, and its presence dot
      leaves both letters readable. In a meetup's roll-up, hovering a disc names that member and
      hovering an answer's word names everyone under it.
- [ ] Receive a destination, preserve an existing quest hint arrow, and test clearing it.
- [ ] Follow a route and hold Shift while right-clicking the step box: Pause, Reroute and Dismiss
      sit under the game's first entry, End run in Dismiss's place on a farm run's leg, and each
      does what the sidebar's button does. A plain left-click on the box still walks.
- [ ] Send a place from the website: one chat line names it, with its world while you are on
      another, once. A hop or a relog does not say it again, and a pin from Stars or a search pick
      says nothing.
- [ ] Press **Send to RuneLite** on a place card in the browser *Open the map* opened: Home's card
      arrives already followed, its first button reading **Pause**, with the step box over the game,
      the chat line saying *from the map. Following it.* and, with Shortest Path, the first walk
      drawn. A star's button does the same, its route arriving a few seconds after the place. A
      friend's **Send to everyone** arrives with **Follow**, says *from your group*, and draws
      nothing until it is pressed.
- [ ] Use two characters in one group: see only the other member on the game world map, including
      an edge pin when panned away. Log out; pins must disappear.
- [ ] Recover after an unavailable map; switch groups with a snapshot outstanding and confirm the
      old reply cannot affect the new connection.
- [ ] With the map unreachable from the start, log in: once a post has failed the status card says
      *Can't reach the map · retrying* rather than *Connecting…*, and the dot stays amber. With a
      group saved, turn the plugin off and on at the login screen: the card says *Logged out*.
- [ ] Log out with a route under Now and a friend's Route reading *Finding…*: within a second the
      search box goes, and Reroute, every Route, the meetup answers, Meet here, Start run and Copy
      invite grey, a Route's tooltip saying *Log in to plan a route.*; the friend's row says the same,
      and half a minute later still does not say they share no position. Follow, Dismiss, End run,
      Join or switch ▾ and Open the map still work, and Stars says *Log in to see stars.* Log in
      again: all of it comes back.
- [ ] Replace a clue scroll and compare charged versus uncharged jewellery capabilities.
- [ ] Carry a construction cape, then wear a trimmed one: the snapshot the map receives lists
      `constructionCape` both times.
- [ ] Verify an upstairs death's Open website opens the correct tile and floor.
- [ ] In Settings → Player-owned house, tick Fairy ring. Connected, check
      the paired map's Garden and a fairy ring route. Untick it on the map and tick Spirit tree.
      Check both boxes in the sidebar after a heartbeat. Check a different character's
      local settings while disconnected.
- [ ] Exercise farming, birdhouses, rumours and contracts on a members character.
- [ ] On a members character, check the map names the task as the
      game's slayer helper does: an ordinary task, a Konar task with its area, and a boss task.
      The names come from the client's database by value; until this is seen, no build has read
      one for real.
- [ ] With a destination in the loaded scene, see its dot on the minimap as well as the tile.
- [ ] Follow a route whose step uses a teleport item: it is outlined in the inventory, and in the
      worn-equipment tab when worn. A glory(4) is outlined for a glory(6) step; an uncharged glory,
      a noted one and a lower diary tier are not. On a step that casts a spell, with the spellbook
      open, the spell is edged in amber while it can be cast, and not while it is greyed or filtered
      out of the book. Pause, and the outlines go.
- [ ] Carry two clue tiers, read the one in the later slot, and check the map shows that step.
- [ ] Kill a few monsters and log out within thirty seconds; the kill log keeps them.
- [ ] Kill a monster and close RuneLite within thirty seconds; after a restart the kill is there.
- [ ] Drop luck's pets: on a boss kill that gives a pet (or "would have been followed"), the pet's
      row counts one, against that kill. The game's line and the loot come within a tick of each
      other in the harness; until a real one is seen, which comes first is a guess.
- [ ] Drop luck's team bosses: kill Callisto with another player hitting it, then alone. The
      shared kill counts as your share of the damage and the solo one as a whole kill. Your hits
      are read as `isMine()` and other players' as `isOthers()`, amounts and all; no build has seen
      a shared boss yet, nor whether any of the other players' hits go unseen.
- [ ] Drop luck's shares with venom, poison and a thrall: at a shared boss, fight with a blowpipe or
      a serpentine helm and a thrall out. RuneLite's `isMine()` and `isOthers()` name only the
      damage hitsplat types, so venom and poison count for nobody. Whether a thrall's hits land as
      the player's, as another player's or as neither is not known; note which, and how far the
      share falls under the game's own contribution.
- [ ] Drop luck at the Hueycoatl: hit its tail and its body as well as its head. Its rows pool no
      other NPC (`fight`), so only hits on an NPC named *The Hueycoatl* make the share; note the
      names the segments' hitsplats land on, and whether the game counts their damage.
- [ ] Drop luck at Nex in a team: the kill counts your share, damage to Fumus, Umbra, Cruor, Glacies
      and the Blood Reavers included, and "You were the MVP for this fight" restores the 10% bonus
      whether it comes before the loot or just after.
- [ ] Drop luck at Scurrius with another player: the shared kill is not counted at all.
- [ ] Drop luck at Yama with a contract: the contract leaves the inventory when the fight starts,
      and that kill is not counted; the next one, without a contract, is.
- [ ] Drop luck at the Royal Titans: looting one counts it under that titan's name; "Take pages"
      and sacrificing do not. In a duo the crown counts your share of the damage to both titans.
      Every fight alone, looted at either titan or for its pages, is one kill of *Royal Titans* for
      Bran; a sacrifice hands over nothing or only a clue and is not counted. Unseen: whether a
      sacrifice posts a loot event at all, and whether the pet's line comes before or after it.
      After a few fights looted at one titan, with nothing being killed, the card opens on that
      titan and her crown, not on *Royal Titans* and its Bran row. Verify the total increases
      once for a solo loot, a solo pages-only fight and a shared loot, even when both rows appear.
- [ ] With Loot Tracker enabled, search each of the Tempoross pool and the Wintertodt cart
      once, then use Big-search. Check that each source gains one and then five searches
      even when the counter update arrives after the receipt in the tick. Try a supply crate
      and confirm that it leaves the cart count alone. Check that receipts arriving more than
      three ticks after a decrease do not spend it, even alongside a newer decrease.
- [ ] Complete both Gauntlets and check the two Hunllef entries. Check a Grotesque Guardians
      kill, including the Dusk event, counts once. Check pet timing against each source.
      On a character with older Dusk kills, check that the Guardians row includes those
      kills, the per-drop waits keep their original start and the row stays merged on reload.
- [ ] Finish normal and Challenge Mode Chambers, including a run as a party member. Check
      that the completion, mode and points survive until the chest, and a second open
      adds no second raid. Miss the completion and confirm the raid stays unpriced.
      Turn on the game's *Filter out boss kill-count with spam-filter*, set the Game chat to
      filtered and finish one more: it counts too. RuneLite 1.13.4's kill count and screenshot
      readers take that line as `GAMEMESSAGE` or `SPAM`; which one the game sends has not been seen.
- [ ] Check Tombs solo and with a team. Compare the displayed rate with the actual raid
      level and point shares. Without a team points message, a team chest gives the
      explanatory chat line once per session and adds no raid.
- [ ] Compare a boss icon on Home and All monsters. Pin an item, check the box and tooltip,
      turn the box off independently of chat and check it disappears after ten minutes,
      on logout and on profile change. Repeat with a boss that has no icon.
- [ ] Compare a monster's picture on the Slayer card, and on Drop luck after a kill of it, with the one
      in the Slayer skill guide. Cave krakens and smoke devils are worth a task each: RuneLite names
      their two items after something else, so only the picture can show they are the right ones.
- [ ] Drop luck at Barrows: a chest after all six brothers counts; one after five does not. The
      six killed varbits must still be set when the chest's reward appears; no build has seen it.
      With *Drop luck in chat* on, a piece from the chest is announced after so many chests, not kills.
- [ ] Drop luck at the Doom of Mokhaiotl: claiming a run counts it once, at the delve the loot
      tracker reports (its event's metadata); a run lost to death counts nothing. The kill log's
      own `ServerNpcLoot` reader passes over the Doom, so NPC loot the game may post for it at a
      delve counts nothing: check the count after a run of several delves is one run's worth, and
      whether the game posts such loot at all.
      With *Drop luck in chat* on, a unique is announced after so many runs, not kills.
- [ ] Drop luck at Araxxor: destroy a corpse, then harvest one. The destroyed kill is not counted;
      the harvested one is, and a noxious piece counts under *Noxious halberd piece*.
- [ ] Drop luck at the Alchemical Hydra: a ring piece counts under *Brimstone ring piece*, drawn
      with the eye until one falls.
- [ ] Drop luck at a lizardman shaman: one in the canyon counts, with the warhammer row; one in the
      Chambers of Xeric does not.
- [ ] Drop luck at a Desert Treasure II boss: an ordinary kill counts under its name and an awakened
      one under *(awakened)*. Both are told apart by `getCombatLevel()` on the loot's NPC (784 and
      1136 for Vardorvis, from the wiki's infobox); no build has read an awakened one yet.
- [ ] Drop luck's vestige progress: a gold ring from a Desert Treasure II boss counts one step of
      its vestige's progress, as two gold rings and the vestige itself do.
- [ ] Drop luck beside the separate Drop Luck plugin: with a few kills and a pin there, install
      Companion for a character it has no log for. Its card shows those kills and that pin, one chat
      line says they came over, and the other plugin's card is unchanged. Press **Forget kill log**
      here, log out and in: it stays empty. With both on, a rated drop is announced once and one box shows.
- [ ] Drop luck at Zalcano: a kill alone counts, and its loot arrives as the NPC's loot (no build
      has seen Zalcano's yet); a kill where another player hit it does not.
- [ ] Paste a full RuneLite code (with its suffix) into a fresh install; the first post is
      accepted and the map links the dot to the browser without a second paste.

## The members session for the where-to-go plan

One session on a members character, run with `./gradlew runClient`, which starts RuneLite with
this plugin and the developer tools. Several of these read game variables the plugin does not
read yet. The Var Inspector (developer tools) shows them changing, so the readers are written
from what the game did rather than from a guess. Record each value seen. The website plan's
steps wait on these readings (`osrs-stars-map/docs/plan-where-to-go-for-a-task.md`,
*Order of work*).

- [ ] **Slayer task name.** The map names an ordinary task, a
      boss task if one is assigned, and a Konar task's area. Hop: the sidebar's Slayer card keeps
      the task, and its places greyed, until the new world settles, and never says there is no
      task meanwhile; log out and in, and it waits for the new session's reading instead. With no
      assignment, `SLAYER_TARGET` (395) should read 0 once settled, and the card then says *No
      Slayer task* and to get one from a master; note what it reads after a task is finished. If
      the task stays with 0 left, the card folds to *Gargoyles · Complete* (or whichever task) and
      *Get your next task from a Slayer master.* until the next task is read.
- [ ] **The Tasks cards.** Fold *Farm run* by its heading, close RuneLite and open it again: the
      card is still folded, and the *Slayer* card folded keeps *Gargoyles · 143 left* (or whichever
      task). With a task of four places or more, open the list and press a closed place's name: it
      opens in place of the one that was open, with the one **Route** and **Pin**. The renderer's
      arrows are a Linux fallback font's; note whether ▸ and ▾ draw in the client's own. On a
      multi-combat place where a cannon is allowed, the first chip should be the crossed swords
      the game draws in a multi-combat zone and the second a cannon's barrels, each with no word
      once drawn and its label as the tip on hover; the renderer drew stand-ins for both. A chip
      still showing its word a few seconds after the list opens is a picture the client did not
      give: note which. The level chip at the row's right should read *92 ✓* in green, or
      *75 ✗* in pink on a place above your level; note whether ✓ and ✗ draw in the client's font.
- [ ] **Port task slots.** `PortTaskReader` is written from the Hub's Sailing and Port Tasks
      plugins and the game's script, not from a session; these settle it. Connected:
  - [ ] Take a courier task and note `PORT_TASK_SLOT_0_ID` (19574): the map's Port tasks page
        should name the same task. Collect some crates, then the rest, and watch
        `..._CARGO_TAKEN`; deliver and watch `..._DELIVERED`. The page's run should drop the
        pickup once every crate is collected, and the drop-off once every crate is delivered.
  - [ ] After the last delivery: does the slot clear at once, or hold the task until something
        else happens? The page says *all delivered* and assumes nothing beyond it.
  - [ ] Take a bounty task in slot 0 and watch `BOUNTY_TASK_ITEM_COUNTER_1` (14662): at the
        moment the task is taken it should read the parts asked for, and count down as they
        drop. Repeat in another slot for the other four counters if convenient.
  - [ ] An empty slot reads 0 or the *No Task* row and shows as free; a slot not yet bought is
        *locked*. Log out and in, and hop: for fifteen seconds nothing is sent, then the same
        tasks come back, never five empty slots. Through the hop the sidebar's Port tasks card
        keeps showing the tasks; after the logout it is gone until they are read again.
  - [ ] Cancel a task, and take a new one into the slot it left: the page replaces it.
  - [ ] Each task on the sidebar's card, and each task line of a run, shows the crate or the part the
        game does: compare a crate's colours with the one in the hold.
- [ ] **A port-task run in the sidebar (built from the same sourced encodings, not yet seen live).**
      Connected, press **Start run** on the Port tasks card:
  - [ ] The stops are the website's *Port tasks* order, one per port visit, then each bounty's hunt
        and its board. The first leg starts from where you stand and boards the boat the snapshot
        named; every later leg boards at the port the stop before docked at.
  - [ ] A collect stop ticks when `..._CARGO_TAKEN` reaches the task's crates, a drop-off when
        `..._DELIVERED` does, a hunt when the bounty counter reaches 0, and the board when the slot
        lets go of the bounty. Standing on a ledger table ticks nothing.
  - [ ] After the last crate is delivered, if the slot clears at once (the check above), the drop-off
        still ticks: the plugin last saw every crate loaded. If it holds the task instead, the
        counter ticks it.
  - [ ] Abandon a task mid-run, or take another into a free slot: the card says the tasks changed and
        Reroute plans again from the slots held now, keeping done stops at their numbers.
  - [ ] Each leg's voyage line draws on the world map, the Board, Sail and Dock rows tick as a
        destination's voyage does, and *Your boat is no longer at …* appears if the boat is moved
        away from the port the leg boards at. The hand-in after a hunt starts at sea, with no Board
        row: its Sail row ticks within 15 tiles of the mooring, aboard.
  - [ ] Board a boat with a cargo hold: the page should name its crates as the Sailing plugin's
        cargo overlay does, and keep it ashore. Board a second boat with a different hold; the
        page follows it. A boat without a hold leaves the last one. On an Ultimate Ironman, the
        hold should read the source table's limit (4 to 10); `CargoHoldTier` carries that column
        but its own capacity method never reads it, so this is the reading least supported.
- [ ] **Where the boat is (`BoatReader`, built from the game's scripts, not yet seen live).** The
      encodings are sourced (the map's `docs/review-evidence/sailing-reader-sources-2026-10-30.md`):
      a stored port is a `SailingDock` `dock_id` value joined by value, 253–255 are lost, capsized
      and bottled, and the focus is 0, 1 or 2. What only a client can show:
      - connected, the map names the port each boat is moored at, after a login
        and after a hop, and never before the 15-second settle;
      - a boat moored at Port Sarim (dock id 0) is read as a boat: its owned flag, or a name part,
        is set. If neither is, the reader takes that slot for empty, and Port Sarim voyages start
        nowhere for that player;
      - a slot with no boat reads all zeros, so it is left out rather than sent;
      - while standing on a deck no boats are sent. Watch `SAILING_BOAT_n_PORT` while at sea: if
        it keeps the port the boat left until it docks, the reader could keep sending while aboard;
      - `SAILING_BOAT_1_TELEPORT_FOCUS` (19270) reads 0, 1 and 2 for no focus, a teleportation
        focus and a greater one.
- [ ] **Your boats on the world map (`BoatPins`, built and tested, not yet seen live).** With
      *Your boats on the world map* on, its default, and before Connect, open the world map:
      - a gold-ringed boat pin stands at each port one of your boats is moored at, on the pier
        rather than in the sea or the town, at the mooring the website marks. Hover names the port;
      - every port a boat is at has a pin. One missing means the game's `SailingDock` name for it
        differs from the map's `lib/mooring-requirements.ts`, whose join would miss it too;
      - The Graveyard, the newest row, opened by The Graveyard quest: moor a boat there and check
        that the game's `SailingDock` name is exactly `The Graveyard` and that the pin at
        2760,3973 stands on its pier;
      - the pins stay through a hop, go while you stand on a deck, and come back at the new
        mooring once you step ashore after docking somewhere else;
      - logging out, switching character or turning the setting off takes them all away.
- [ ] **Following a voyage (`DestinationRoute`, built and tested, not yet seen live).** Send a
      place across the water connected, press **Follow**, and sail it:
      - *Board your boat* ticks on stepping onto the deck, not at the gangplank. The deck test is
        the one `WorldTiles` already uses to place a sailing friend;
      - *Sail to …* ticks with the boat alongside the far mooring, within 15 tiles of its pin while
        still aboard. Note how far from the pin the boat actually lies when docked;
      - *Dock at …* ticks on stepping ashore at the pier. Note the order the game sends things in:
        whether the boat's stored port (`SAILING_BOAT_n_PORT`) changes on docking or only on
        disembarking, and whether the player's tile leaves the deck before or after it changes.
        The port evidence settles a landing on another floor, so its timing matters;
      - `SAILING_BOARDED_BOAT_LAST_DOCK` (19145): note it before boarding, at sea and after
        docking. The follower deliberately does not read it; if it changes exactly when the boat
        docks, it could tick *Sail to …* more reliably than distance;
      - the voyage's line on the world map follows the sail, Shortest Path draws nothing during
        it, and the hint arrow points at the far mooring once it is in the loaded scene;
      - move the boat elsewhere after the route arrives: the sidebar says the boat is no longer at
        the boarding port, and **Reroute** boards it where it is.
- [ ] **The Colosseum unlock.** The plugin reads varbit 11410 for the Colosseum's travel unlock.
      The client calls it `COLOSSEUM_HIGHEST_WAVE`, where the code says glory rank. Note its
      value beside what the game shows.
- [ ] **Mor Ul Rek's inner city.** The plugin reads varbit 5646 for it, which upstream's
      shortest-path reads as 0 no access, 1 a fire cape shown and 2 one sacrificed to the Inferno; the
      client names it `INFERNO_SACRIFICED_FIRECAPE`. Note its value on an account that has shown a cape
      and on one that has not: the map's profile should tick *Mor Ul Rek inner city* for the first only.
- [ ] **Places visited once.** The plugin reads four visited flags: Port Roberts (18152), Deepfin
      Point (19566), Grimstone (19564) and Laguna Aurorae (19573). Note each on an account that has
      been there and one that has not: the map's profile should tick only the places visited.
- [ ] **Ring of shadows tablets.** The plugin reads four flags, one a boss landing: Lassar Undercity
      (15139), the Stranglewood (15140), the Scar (15141) and Ghorrock Dungeon (15142). Note each on
      an account that has used that tablet on the ring and one that has not: the map's profile
      should tick only the tablets used, and the Ancient Vault needs none.
- [ ] **Farming.** The farming items above, and a herb patch replanted while the map's farm run
      is open: the stop should tick.
- [ ] **A quest and a diary tier announced.** Log in: nothing already done is announced. Finish a short quest:
      the group's feed shows it within about thirty seconds, once. Finish a diary tier's last task:
      the feed shows that tier, once, and nothing when its reward is claimed. Hop worlds and log
      out and in: nothing is announced. Note whether the tier's completion varbit moves on the
      last task or on claiming, and, if a Karamja easy, medium or hard tier is to hand, what its
      flag reads between the last task and the reward: only a change from 0 to 2 is announced.
- [ ] **If convenient: a death in an instance.** Note whether a gravestone appears. The map
      offers *Route back* only where one is left.
- [ ] **If convenient: a ladder.** Count the game ticks a ladder climb takes. The map's routes
      charge 2.

## The routes session

The website plan's second session, once the routes in the game are built: a members character,
`./gradlew runClient`, and a local map whose card can *Send to RuneLite* with its steps.

- [ ] **Compare on Home and Stars.** At Chambers of Xeric bank, compare the same account and
      starting point on the two screens. With the Kourend easy reward claimed, put on Rada's
      blessing and bank the talisman. Compare their times, check *Prefer carried*, bring the
      talisman back. Before following or picking a route,
      the cart should lead with only the blessing, then yield to the faster talisman. Check
      the blessing picture and cart number fit beside the time. The cart step should still
      show a cart. At Kourend Woodland, reroute beside the cart and check that the row
      also shows a cart. Check the ring of shadows before and after *Get steps* for the boat. No row should claim to know the contents of the bank.
- [ ] **The ways fold on the way.** On Home and on Stars, take the first step of a route with several
      ways: the rows and *Prefer carried* go, and *All N routes ▾* is left over the steps. Press it: every way and the tick box are there, and stay while
      the steps move on. Pick another way there, then take its first step: it folds again. Reroute on
      the way: the short list is back until the next first step. Note a route whose first step is a
      walk of four tiles or fewer: its list folds at once.
- [ ] **Keep the route.** While following a walk, open *All N routes ▾*,
      inspect a lock and press *Show fewer*. Confirm the selected way, numbered step, edge pin, next target and Shortest
      Path stay put. With every way locked, verify there is no Follow action or step marker.
      Pick *Get steps* once. The new directions should be for that way. Try during a wait,
      then change destinations during a request and check that a late answer leaves it alone.
- [ ] **House and rides.** With a garden ring or tree set, ask for Feldip Hills or Gnome
      Stronghold. Check the house entry and dial or tree destination share one step, with a
      single pin at the landing. On Ynysdail check the charter and last boat have different
      pictures. In each case confirm only actionable items or spells receive outlines.
- [ ] **Column width.** Check the journey on Home and a pinned star on Stars. Hover long
      labels to read the full name. Check times and every button stay inside the card
      as the pictures load. A voyage is a boat and a walk on its own keeps the boot.
- [ ] **A pick outlasts Reroute until you set off.** On a route with two ways you can take,
      choose an alternative and press Reroute before moving. The same row is still
      selected, its steps are the ones shown, and the box over the game names its first step. Take that
      way's first step, then Reroute: the best way from where you now stand is chosen. Pick a
      way, then send the same place from the website again: the pick stays while its first step
      is the current one. Pin another place: it starts on its best way.
- [ ] **Step pictures.** A route whose steps use an item (a games necklace, a tablet) and a spell
      (Lumbridge Home Teleport) shows each one's picture before its number, at 16px, as the
      card's sprite for that row: the item's sprite from the item cache and the spell's icon from
      the sprite cache. A walk's row has none. The renderer used the website's copies of the art.
      A desert amulet 2's teleport, the newest the map sends, draws that amulet (item 13134).
- [ ] **A teleport moves the mark on.** Take the first step's teleport. The landing is within four
      tiles of the step's tile and the next step is marked; note any landing that scatters further.
- [ ] **A floor is its own.** On a route with a staircase, the climb is marked done only upstairs,
      not standing at its foot or under its top.
- [ ] **Instances.** In a boss lair copied whole (Vorkath, Zulrah) the steps move on; inside a
      raid's rooms they do not.
- [ ] **Reroute.** Walk away from the route and press Reroute: the steps are planned from where
      you stand and the first is marked. Press it again at once: the sidebar says to wait.
- [ ] **Reaching the place takes it down.** Follow a route to its end, or pin a star and walk to
      it: within four tiles, on its floor and its world, the card, the pins, the arrow and the box
      over the game all go, as with Dismiss, and the same place sent again by a friend stays hidden.
      Pin a star while standing beside it: the pin stays, and goes after you walk off and come back.
      Stand at a star's tile on another world: the pin stays and names the world; hop there and it
      goes. A farm run's stop is not taken down this way; the run moves on by its own rules.
- [ ] **Walks between steps.** A route with a teleport, a walk and a ride lists the walk as one line
      with a boot and no number, between *1* and *2*, and the pin where the walk ends wears *2*.
      Following it, the step box counts *1/2* on the teleport, *2/2* on the walk and the ride, and
      Shortest Path's line names step 2 while it draws the walk.
- [ ] **Step pins.** The world map shows a numbered pin at each step's end, with the sidebar's
      numbers; of the steps only the current one holds the map's edge when panned away, the ones
      behind it fade, and the last step leaves the destination's own pin uncovered. All go with
      Dismiss. Panned away from a followed route, the edge shows two amber heads, the current
      step's and the destination's, each named; drag so the step and the place lie the same way and
      the destination's goes, leaving the step's alone, and comes back as they part. On the last
      step there is the destination's alone.
- [ ] **A pin held at the map's edge points the way (`MapEdge`, built and tested, not yet seen
      live).** Follow a route and drag the world map until the current step is off the left of it:
      its head sits on the left edge with its point out through the edge and the step's words
      beside it, *Use Catherby tablet*. Drag so the step is off the top: the point turns up and
      the words go under the head. Off a corner, the point lies between. Zoom the map in and out
      with the step off one side: the head stays on that side. Drag the step back into view: the
      words go as its tile comes under the head, and the pin stands on the tile again within a
      head's width or two of the edge, as it did before. A
      friend's head points too and says nothing beside it. Hovering the words shows the pin's
      tooltip, and clicking them pans the map to the place as clicking the head does.
- [ ] **The arrow follows the step.** With the current step's end in the loaded scene, the game's
      arrow points there rather than at the destination; it moves on as each step is reached, and a
      quest's arrow set first is left alone.
- [ ] **The step on screen.** Follow a route with the sidebar closed: a small box in the top left
      names the destination and the step the sidebar marks, moves on with it, and goes on arrival.
      It can be dragged like any RuneLite box, and it is not drawn inside an instance. Search for
      *Civitas illa Fortis east bank deposit box* and follow it: the whole name wraps inside the box.
      Route to a star on another world: the box and the tile's label both end in its world, *(W302)*;
      hop to that world and both drop it.
      The step is its words with no number before them, and at the right of its line is how far
      through the way it is, *2/3*, in amber: the number the step's pin has on the world map, of
      the steps in the way followed. It is at the box's right edge with a picture and without
      one, the box is no wider than it was, and a step too long to sit beside it wraps on its
      left; look at it in RuneLite's other overlay fonts too.
      Follow a farm run: the box is headed by the stop's number, *2. Catherby*, as its pin on the
      world map is, and the step under it, *Use Catherby tablet*, counts the leg's own steps, *1/2*.
      A teleport step shows its picture before its words, bare, as the sidebar's row does: the
      Catherby tablet, Explorer's ring 2, the Lumbridge Home Teleport icon. The words stand a
      picture's width in from the first frame, and the picture fills that place without the words
      moving; a walk has no picture, and its box is narrower by one.
- [ ] **Route keys.** Set *Reroute key* to Ctrl+R and *Follow and pause key* to Ctrl+F. On a farm run,
      Ctrl+F pauses and follows it and Ctrl+R reroutes it; twice within five seconds asks once. With
      no run, they act on the destination's own buttons, and do nothing with neither shown. Mid-run,
      press Route on a search result: while that route is followed, both keys act on its buttons and
      leave the paused run as it is.
- [ ] **Shortest Path, installed.** With it running, Follow appears beside Reroute. A received
      destination draws nothing in it until Follow is pressed. On a teleport step it shows nothing
      new; on reaching the landing it draws the walk from your tile to the step's end, and the
      sidebar says Shortest Path is drawing it. Note whether the path still follows you as you
      walk, since this sends a `start`, and whether it ever adds a teleport of its own to a
      walking step (the owner's reason for not sending `config` yet).
- [ ] **Shortest Path keeps its own target.** Set a target of your own in Shortest Path while
      following: the sidebar stops following and says why, and finishing the walk does not clear
      your target. Press Pause while it draws one of ours: that path is cleared.
- [ ] **Shortest Path, not installed.** Without it, Follow still shows the step you're on in the
      box over the game, its tooltip says that Shortest Path draws the walks, and nothing else about
      that plugin is in the sidebar; the steps and pins still work. With *Step on screen* off as well, there is no Follow.
- [ ] **Quest Helper's step.** With Quest Helper installed and its *Use 'Shortest Path' plugin* on,
      start a quest: *Quest Helper step* appears under Now with the quest-start star and **Route**,
      and nothing is drawn or pinned for it. Press Route: the card above fills with the way to
      Quest Helper's tile and is followed, titled *Quest Helper step* with its own **Reroute**, and
      the step's small card goes, so the step is named once. Advance the quest: the small card is
      back with **Route**, for the new step's tile; dismissing the destination brings it back too.
      Close the quest, turn that setting off, or turn Quest Helper off: the card goes. Turn the
      setting back on: the card returns on the step Quest Helper is on now, never the tile from
      before it went off. With Shortest
      Path installed and *Draw paths with Shortest Path* on, follow the route: Shortest Path draws
      this plugin's walk, Quest Helper's next step brings the card back on its own tile rather than
      that walk, and takes Shortest Path over as any other target does. This is the first live read of Quest Helper's messages,
      which `QuestHelperStepTest` builds from its source (`DetailedQuestStep.setShortestPath`).
- [ ] **Three buttons fit.** Follow, Reroute and Dismiss sit on one row in the 225px sidebar
      without cutting a word.
- [ ] **Search.** Connected, type *bank* in the box at the top of Home: the rows match the
      website's dropdown for the same word, in its order, and nothing is asked until the typing
      stops. Each place the map measured has its distance, *~210t*, at the right of its name's
      line, the distances ending on one edge down the rows; the grey line under the name holds no
      distance, a long name wraps beside its distance rather than under it, and an item's row has
      none. Pick one: the destination's card fills with its steps, Shortest Path draws the first
      walk, and the list folds. Type *abysal whip* and see *Did you mean*. Clear the box while a
      search is out: nothing comes back. Check RuneLite's log holds nothing that was typed.
- [ ] **Route on a clue.** Read a coordinate clue and a beginner map: the
      clue card appears under *Now* with Route, and Route fills the destination's card. The
      coordinate's card reads *Coordinate · Route finds the dig spot*, with the tile in the line's
      tooltip and nowhere on the card; read another kind of clue and the tooltip is gone. A step that
      is words, an anagram or an emote, shows its words and Route: the card is named after the place
      the map reads from them, and an emote's way goes by its STASH unit first. Carry a medium or
      hard map: before and after opening it, the card says *Map · Route finds where it shows* with
      Route, and Route names the place the picture shows. A step the map cannot place says why under
      Route, in the map's own sentence.
- [ ] **The next beginner or master step.** Solve a beginner step at Hans, or dig a master step,
      and take the next one into the same slot: as the item box shows it, the card stops showing the
      step just done and its Route, and says to read the scroll; reading it shows the new step.
- [ ] **Route back.** Die somewhere ordinary, respawn and press Route back.
      Then, if convenient, die at a boss fought in an instance (Vorkath, Zulrah): Route back goes
      to the boss's way in, not into the arena. On an emote clue whose STASH unit is not beside
      the spot, press Route, then Reroute before the unit: the new way still goes by the unit.
- [ ] **The gravestone's time left.** Die somewhere ordinary. Once you respawn, the death card says
      *Gravestone · 15m left* under *You died …*, over a full orange bar. For a few minutes, compare
      it with the game's own gravestone timer: the card's minutes are the game's, rounded up, which
      is the unit the game's HUD script gives the varbit (game ticks of 0.6s). If no line appears
      while the game's timer runs, `GRAVESTONE_VISIBLE` does not mean that a stone stands, and the
      card must stop asking it. Log out for two minutes and back in: note whether the game's timer
      paused, and check the line comes back about fifteen seconds after login, agreeing with it. If
      convenient, have the stone blessed and note what the game's timer shows; past fifteen minutes
      the card shows no time, as the game prints none. Pick the stone up: the line and the bar go,
      and *You died …* stays.
- [ ] **Route here.** Right-click empty ground on the world map: *Route here* sits below Cancel,
      and a left-click still drags the map and plans nothing. Choose it on a spot a few tiles from a
      landmark: the route under Now ends on that tile, not the one beside it. Logged out of the
      group, the entry is not offered; pressed twice within five seconds, the chat box says why once,
      with the seconds the wait has left.
      Where the map's answer names the landmark near the spot, the card, the box over the game and
      the pin's tooltip say it, *Near Lumbridge Castle*; where it names none, *Picked on the world map*.
      Between the press and the answer the spot has a faded amber pin, *Planning the way here…*,
      which stays put when the map is panned away and goes with the answer or the chat box's refusal.
- [ ] **A press on a star, and Route on a meetup.** In Stars, press a precise site: at once the
      star heads the tab as *Pinned destination*, the tab scrolls up to it, the world map has its
      pin and the arrow points at it, and beside Unpin a greyed button reads *Planning…*. Within a
      second or two its way is drawn under it, chips and steps, with two buttons under them,
      Reroute and Unpin, and the step box over the game names the first step: the way is followed
      without a press. Stars stays the tab. The star's own card has no buttons, and its border is
      gold. Press the pinned star again: nothing changes. Press a site whose spot is approximate:
      nothing is pinned, its card opens on Open website and its note, and a second press folds it
      away; far down the list, the card scrolls so the button is in view. A depleted star, with
      *Depleted stars* shown, does nothing when pressed. Reroute acts as Home's does while you
      walk and hop; Unpin clears the star and Home's card together and the star is a plain row
      again. Pause the route from Home, from the box over the game or with its key: Follow appears
      beside Reroute on Stars, and goes again once pressed. With one star pinned, press another:
      it takes the head of the tab and the first is a plain row again. A meetup's Route
      prints its world and its day and clock in the destination's line, with no countdown, and
      nobody in the group is told. Pressed on Group, a meetup's or a friend's Route turns the
      sidebar to Home once its way lands, with the card in view; a refusal stays under the button.
- [ ] **Friends.** With two characters in one group and the group layer off, the other appears
      under Group with their disc, presence dot, their world, *near* and news. The world leads the
      line, *W302 · near Lumbridge Castle · Near you*, which settles that the map's roster carries
      a world for a friend who is online. It is green while you are on that world and grey after
      either of you hops, within a second or two. Each friend's row has Route alone, and everybody is on the game's world map. Route
      fills the destination's card once and does not follow them.
      Pressed again it reads Reroute. Route to a friend in a raid: nothing is planned, and their row
      says they are inside an instance and that Route works once they are out.
- [ ] **A friend's drop luck.** Against a map that sends it, with the other character
      killing a monster that has a drop of known rate: their row says how it is going
      under where they are, *Nex · very dry right now*, with no count. It goes about ten minutes after
      their last kill, and at the login screen at once.
- [ ] **Meetups.** Answer a meetup from the sidebar and see the same answer on that member's browser
      on the website; On my way is one of the four. Meet here on W302 makes a
      meetup at your tile whose copied link opens on the map; inside an instance it refuses and says
      to step outside first.
- [ ] **Meet here on the world map.** Connected, right-click the game's world map:
      *Meet here…* is under *Route here*. Choose it: the sidebar comes forward on Group with the form
      open and *A meetup at the spot you picked* over it. Make it: the meetup is at that spot, not
      where you stand, and works from inside an instance. Cancel, then press the sidebar's own
      *Meet here…*: the form says *A meetup where you stand*. In no group, the
      right-click offers *Route here* alone.
- [ ] **The first page.** On a fresh RuneLite profile one card has *Not connected*,
      *Your group sees where you are.* on one line, *Your own group* with a small orange **Connect**, the clan, the box and
      *A friend's group*, and cuts no word; hovering **Connect** says
      nothing. All of it goes with the first group and is back after Leave group. On the login screen the clan
      and the friends say to log in first, and have no button.
- [ ] **What a first Connect shares.** On a fresh RuneLite profile the line under *Not connected* says that
      the group sees where you are, and its tooltip lists the three parts. In Settings, *What
      you share* says *Nothing yet. Connect starts sharing with your group*. Connect to osrs-map.com: it
      asks nothing, the receive stream opens, and *Meetup reminder* stays off.
      The status card says nothing more about sharing until *Hide me in the Wilderness* is ticked, and then
      *Hidden in the Wilderness*. On another fresh profile change the map address to a local map: one
      question names that server, and Cancel sends and turns on nothing.
- [ ] **Hidden in the Wilderness (no client has shown this one yet).** With *Hide me in the Wilderness* ticked and
      a friend watching the map, cross the Wilderness ditch: the dot goes within a few seconds, the
      friend's page says the location is not shared, and kills still arrive. Cross back: it returns. Die
      there: no death appears, then or after leaving. Hop to a PvP world, and log out and in inside
      the Wilderness: no dot at any moment. Unticked, the dot shows in all three.
- [ ] **RuneLite's own page.** The plugin's settings there are 12, under one heading, *In your game*, open. There is no
      *What you share*, no map address and no empty heading. Press **Reset** there and look in the sidebar: the plugin is no longer connected and
      *Hide me in the Wilderness* is empty.
- [ ] **Sharing after an update.** On a RuneLite profile connected on 1.12.0, one that shared everything and
      one with a single choice off, start this version: on both the group's name is there, the status card says *Press Connect* over what
      the group sees, the chat box says once that the group can't see you until you press it, and the map's
      log shows no request at all. Press the orange **Connect**: the same group is back, as the same member.
- [ ] **Join reads what was copied.** On a RuneLite with no group, copy a friend's whole invite
      message and press Join with the box empty: the status card says *Connecting…* at once. Under Join or
      switch ▾ in a group, the same. Ctrl+V in the box and Enter join too. With a word copied, and with
      nothing, Join says to paste or type an invite, and the box stays empty.
- [ ] **A code typed in the game.** Press Invite friends, with Join or switch closed and then open: the code under it shows both times, an open list folds, and the code is easy to read beside the game.
      Done hides it, and Join or switch does; Invite friends shows the same code again.
      Type it in a private message, in clan chat and in public chat to a second account: each shows it
      whole, and the game's chat filter stars out none of it. The second account types it, in lower case and with no
      space, and presses Join: it is in the same group. Type it again after the sidebar's ten minutes: it is refused
      in pink under the box, with what was typed still there. Try whether the game's own chat takes Ctrl+V.
- [ ] **Connect, Join and Open the map without the website.** With no group, Connect makes *Bob's
      group*, after the character; the sidebar's Group tab says *Nobody else is on right now* at once, with Invite friends over the tabs.
      Invite friends, paste the whole message into the box of a second RuneLite's first card and press
      Join: both see each other. Paste it into a
      third and press the orange Connect rather than Join: it joins the same group, and no second
      group is made. The maker's Settings has *Rename group* beside *Leave group*, and the friend's has Leave group alone;
      rename the group: it says so under the button, and both status cards show the new name. Open the map from each: the browser opens in
      the group as that player, the maker's as owner, with no `#link` left in the address. Log out
      and press Open the map on the login screen: the same. Press Connect on the login screen of a
      fresh profile: the group is *Our group*. Log in: within a few seconds it is called after
      the character. On another fresh profile, restart RuneLite before logging in: the group is still there as *Our
      group*, with *Rename group…* under its name.
- [ ] **Invite friends.** In a group Connect made, Invite friends reads *Copied* for two seconds and the
      card under it says *Invite copied. Send it to a friend.* over the code, with the Group tab scrolled
      to its foot. With the map stopped
      it says nothing was copied, and that stays, and pasting gives what the clipboard held before.
- [ ] **Answered where pressed.** Join or switch ▾ opens the list under itself, and an expired invite is
      refused under its box; the same button folds it. With two other groups remembered, each is a line with
      Switch, and one press of it moves there and folds the list. With RuneLite closed, set `mapcompanion.relayUrl` in the profile's file to an address that is not https, or not this
      machine: it leaves the status card saying the address is invalid and no request goes anywhere.
- [ ] **Remove from group.** In a group Connect made, the maker right-clicks a friend's card, on the
      name, on where they are and on Route: each offers *Remove from group…*, and the friend's own
      right-click offers nothing. The dialog names the friend and the group, and Cancel is the
      default. Remove: the line under Invite friends · Join or switch ▾ says *Removed Cara.*, Cara's card goes
      from the maker's Group tab, and Cara's status card says *Removed from this group*. Cara's old
      invite is refused, after *Leave group* too; a new one lets her back, and so does *Let in*, without *Leave group* first. Right-click the maker's own second character, if
      it is listed: the map's refusal says to use the website.
- [ ] **The group's dialogs.** Rename group opens with the cursor in its field, stops at the 24th
      character and renames on Enter. Leave group's window is titled with the group's name, its
      buttons are Leave group and Cancel, and Enter cancels; leave a group while
      two others are remembered, and *Your groups* lists both by name, each one press of Switch away with no
      new invite. Pointed at a local map, Connect's question wraps with no word alone on a line.
- [ ] **A refused group.** Remove a member on the website. Their status card says *Removed from this
      group* in pink beside a red dot, the clan, the box with the way out under it and the friends show in
      the same card, over **Start a new group**, and all of it stays through the next five minutes and
      the retry after them rather than flashing the group's name. Join with an invite to another
      group: the card is that group's at once. Paste a bare code of a group Connect made into a
      fresh RuneLite: *Needs an invite*, and an invite to the same group pasted and joined puts it
      back without waiting for the retry.
- [ ] **Joining a friend.** Two accounts on each other's friends list, private chat on for both, the first with a
      group. On the second, press *Ask ▾*: the first's name is in the list within three
      seconds of them logging in, with their world in green on the same world and in yellow on another, as in the game's
      own list. With more than six friends online the list scrolls with the wheel, and the sidebar stays where it is.
      Press the name: the line says *Asking …* and the button *Cancel*. On the first, the card
      *… wants to join* is at the top of the sidebar on every tab within a second or two, and the chat box says it once. Let in: the second is in
      the group, by its name, and both see each other. Leave group on the second and ask again, then No: the
      second's line stays, and the first is not asked again. Ask, and hop worlds on either side before the answer: the
      card stays and Let in works once both have arrived. Cancel, and log out while asking: the card goes within five seconds.
- [ ] **Not a friend.** Take the second off the first's friends list and ask: nothing shows on the first. Turn
      private chat off on the first: its name leaves the second's list. With nobody else online the line says *No friends
      online. You both need private chat on.* and has no button.
- [ ] **A clan's group.** With two accounts in one clan, both in its chat on the same world, the first its owner or an
      administrator with a group Connect made. Its Group tab has *Open to my clan…*, and the drop-down lists the
      clan's ranks as the game's clan settings name them, lowest first. Open from the second account's rank. On the second, in
      a fresh RuneLite, the clan's name is in the first card, over the box; its *Join* says *Asking …* and is in within eight seconds, and the first
      sees *Joined from …* on its card. Lower the second's rank in the game: about five minutes later its
      status card says *Your clan can't see you*, and *Join* then names the rank it needs and the one it has. Give the rank
      back and press: in again. Leave the clan chat on the second for five minutes: out; join it and press: in.
      Hop worlds with the second every minute for five: it stays in.
- [ ] **Not the clan's.** An account in no clan reads *Join a clan in the game, then join its group here.* and has no *Join* there; one in a clan and
      not in its chat presses *Join* and reads *Join your clan's chat in the game first*. An account that runs a group and is no
      administrator of its clan has no *Open to my clan…*. A guest in the clan's chat who is not a member is refused.
- [ ] **The reminder.** Leave RuneLite's own *Send notifications when focused* off, as it ships. Tick
      *Meetup reminder* in the sidebar. With RuneLite
      focused and the game being played, a meetup five minutes off raises one notification, with the
      tray and sound RuneLite's settings give, and no second one; with the box unticked, none. In
      RuneLite's configuration, the cog beside *Meetup reminder* shows *Customize notification*
      and *Send notifications when focused* ticked. Untick the latter there: the next reminder waits
      while RuneLite is focused, and unticking and ticking the sidebar's box keeps that choice.

## Route review follow-up

- [ ] From Lumbridge Castle's bank, route to the ground floor, then to another tile on the
      bank's own floor. The first lists both climbs down; the second stays upstairs.
- [ ] Reroute during a walking step. Shortest Path must draw the new waypoint even when it is
      still the first step. Disable the companion immediately after selecting a different
      Shortest Path target: that newer path must remain. With the companion's path still selected,
      disabling it clears that path after checking who owns it.
- [ ] Leave two group members standing still for two minutes with group dots enabled, then Route
      to the other member. It must start immediately from the held position. Disconnect the stream
      and confirm its old positions are not used on a replacement connection before a new frame.

## The review after 1.9.0

Built and tested, and none of it seen in a client yet. The
route strip, the step box's count, the search rows' distances, a friend's world, the star fold's
arrow and the coordinate clue's line are in *The routes session* and *Still to verify* above,
under the entries they changed.

- [ ] **An ordinary session (`CompanionLoop`, which now holds the tick, the logout and the
      resume the plugin class held).** Turn the plugin on: RuneLite's log shows no injection
      error for it. Log in, connected, and play for a few minutes: the status
      card's dot is green beside the group's name, your dot follows you on the website, and
      a level, a kill and a clue step reach the map as they did. Hop: nothing is sent for fifteen
      seconds, then the same character is back under the same member, once on the roster. Log out:
      the card says *Logged out*, the dot on the website goes quiet and the world map's pins go.
      Log in again: all of it resumes without a press. Turn the plugin off: its sidebar, overlays
      and pins go and no request follows. Turn it on: it connects as the same member, and the
      destination, the run and the Tasks cards come back as the map and the game give them.
- [ ] **What each way a session ends forgets.** With a Slayer task, port tasks, a clue, a death
      under an hour old and a boat's pin all showing, hop: the Slayer card keeps its task and the
      Port tasks card its tasks until the new world settles, the boat's pin and the group's dots
      stay, and the death card stays. Log out and in: the Slayer, clue and Port tasks cards go
      until they are read again, the pins go and come back, and the death card is still there.
      Log out and in as another character: nothing of the first one's task, clue, port tasks,
      pins or death shows for the second, and nothing of it is sent. Turn the plugin off and on
      while logged in: no death card, and note whether the boats' pins come back before a hop or
      a step onto a deck.
- [ ] **A death is not handed to the next character.** Die, turn the plugin off in RuneLite's
      plugin list, log out, log in as another character and turn the plugin on, all inside the
      hour: no death card under *Now*, and the map draws
      none for that character. Off and on as the same character loses the marker too.
- [ ] **No search after the plugin is off.** Against a local map, with its request log open: stop
      the map, type three letters in the search and see *The map could not be reached.* Type one
      letter more, which waits out the ten seconds a failure asks for, turn the plugin off inside
      them and start the map: no `/api/companion/search` request arrives when the ten seconds
      end, or after. The pause after the last key is a third of a second, too short to catch by
      hand; this wait is the same timer.
- [ ] **Route keys with the sidebar closed.** With *Reroute key* and *Follow and pause key* set,
      close the sidebar and have a friend send a place to everyone: the Follow key puts the step
      box over the game, though the card arrived while the sidebar was closed. Do the same with
      another plugin's panel in front. Press Reroute in the sidebar, close the sidebar while the
      button is still greyed by the wait, and press the Reroute key ten seconds later: the route
      is planned again from where you stand. The step box's Shift-right-click entries act the
      same way with the sidebar closed.
- [ ] **The sidebar lays out only what changed.** With the sidebar open, let a destination
      arrive and dismiss it, start and end a farm run, log out and in so the search box goes and
      comes back, open a monster under Drop luck, and turn to Group, Stars, Settings and back:
      after each, every card below the change sits where it should, with no gap left where a
      card was and nothing overlapping or cut at its old height.
- [ ] **A press on a star asks for one route.** With the map's log in view, press three stars one
      after another, less than half a second apart: each heads the tab in turn and the world map's
      pin moves with it, and the map logs one `POST /api/companion/route`, for the last, about
      0.7 seconds after its press. Press a star and Unpin at once: no request. Press a star and,
      inside the dwell, send a place from the website: the place stays and no request is made for
      the star. Press a star, wait for its way, then press another within five seconds: it is
      pinned at once, reads *Planning…*, and its request arrives when the five seconds are over,
      not before. Press a star and, while it reads *Planning…* and before its way lands, press
      another: the first star's way never replaces the second, and the second's way arrives after
      the wait. Press a star, turn to Home inside the dwell: the way still arrives, on Home's
      card. Press a star and close the sidebar inside the dwell: the step box appears over the
      game all the same. Press a star in a site folded over several worlds, by its row: that
      world is the one pinned, and its row is the darker one.
- [ ] **A star's refusal is said once.** Make the map refuse a route (press stars until it answers
      429, or stop the map): the star stays pinned, a pink line under it says why with the wait
      counting down, **Route** beside Unpin is greyed for the wait, and the map's log shows no
      second request for that star however long the tab is left open. When the wait ends, Route
      can be pressed and asks once more. Press another star while the line shows: it is pinned
      with no line under it. Press a star during a hop, before the new world loads: it is pinned,
      nothing is said, no request is made, and Route beside Unpin is there once the hop ends.
- [ ] **Stars holds still.** On Stars with a full list, watch a minute turn over: a star's time
      left and a world's age change in place, and no row jumps
      or loses the pointer's hover. Stay on Home for two minutes and turn to Stars: the list is
      current at once. Pin a star on Stars, dismiss it from Home and turn back: it is a plain row.
- [ ] **Port tasks follow the game.** With tasks held and no run, the Port tasks card changes
      when a crate is collected, when one is delivered and when a task is handed in or abandoned,
      within a second, and stays as it is between those.
- [ ] **An idle port task's count.** Take a courier task: its name's row ends *0/3* and the line
      under it reads *Collect at Brimhaven for Port Khazard* (its own ports). Collect one crate:
      *1/3*. Collect the rest: the count starts again as crates delivered, *0/3*, over *Deliver to
      Port Khazard*, and rises to *3/3* over *Delivered*, greyed, if the slot holds the task that
      long. Take a bounty: *0/15* over *Osprey feather · hand in at Brimhaven*, rising as parts
      drop. Note any task whose count reads *N left* or is missing: the game gave no total for it.
      A long task name wraps beside its count, and the counts end on one edge down the card.
- [ ] **A farm stop's length and the tiles left.** Start *Ready now* or a herb run: each stop
      still ahead has its length, *29t*, at the right of its name, with its way on the line
      below, and the line under the bar ends *· N tiles left*, the sum of those lengths. Note
      whether a birdhouse stop and the bank at the end have a length: one stop ahead without one
      and the line gives no total. Finish a stop: its length goes with its struck line and the
      total drops by it. A long stop name wraps beside its length.
- [ ] **A long stop name in the sidebar itself.** On a Sea charting run and a port-task run, in
      the sidebar at its real width: a task longer than one line, *Find the wreck of the
      Pandemonium III west of the Kharidian Bandit Camp*, wraps beside its length with every
      letter drawn, and no name runs under the *71t* at its right.
- [ ] **The destination's world.** Pin a star on another world: the card's second line, *W302 ·
      T7 · 16m left*, is all grey. Hop to that world: *W302* turns green within a second or two
      and the rest of the line stays grey. Hop away, and log out: grey again.
- [ ] **Group at the login screen.** Start RuneLite with a group saved and stay at the login
      screen: the Group tab's first line is *Log in to see your group.*, over the Meetups
      heading. Log in: the line goes and the friends arrive. Log out: the friends stay listed
      with their presses greyed, and the line does not come back.
- [ ] **Two tooltips.** Hover **Route** on a Slayer place: *Plan the way to this spot from where
      you stand*. Hover the farm card's **Start run**: *Ask the map for the run chosen above,
      starting from where you stand*. Logged out, Route says *Log in to plan a route.*, and within
      the map's wait either says how long is left.
- [ ] **A spell's outline, found once a tick.** Follow a route whose step casts a spell: the
      outline appears the frame the spellbook opens, goes the frame another tab is opened, and
      sits on the icon after the client is resized. Turn a spellbook filter off so the spell
      comes into the open book: it is outlined within a tick. Open the book while the spell is
      greyed for want of runes, then pick the runes up: the outline appears on the next tick. The
      frame the book opens needs the closed book to read as hidden or absent, not as an open one
      with no spells in it yet; note which the client gives while another tab is shown.
- [ ] **What a run's player carries.** On a farm run whose *Before you leave* names a teleport
      you do not carry, withdraw it at the bank, then wear it: the count and the bank's outline
      follow within a tick each time. Hop and log back in mid-run: the list is right again once
      the inventory has loaded.
- [ ] **Small things done once a tick.** Carry a clue scroll, drop it and pick up one of another
      tier: the clue card follows within a tick. Dismiss a destination and pin another: its pin
      on the world map follows at once. With more than forty monsters in the kill log, the
      map receives forty, the pinned one and then the most recently killed first.
- [ ] **A map address that redirects.** Connected to a local map, put a proxy in front of it
      that answers every request with a 302 and set `mapcompanion.relayUrl` to the proxy. Answer a meetup,
      press Meet here and type in the search: each says *This map address doesn't work. Press Reset in
      RuneLite's settings for this plugin, then Connect.*, and the map's log shows no second request
      from any of them for five minutes. Route, a run's Start and Stars say the same. Put the
      address right: Route, a meetup's answer and the search can be asked again at once. Then
      stop the map: Route, a run, a meetup, the search and Stars each say they could not reach it
      in the words they used before, and ask again after their own wait.

## The review of 15 November

Built and tested against hand-built replies and the harness's game. None of it has been seen in a
client or against the production map.

- [ ] **A change the map refuses as busy.** With several characters posting from one address so
      the map answers some posts 429, rename the character in the plugin's settings: the new
      name reaches the map when the wait the reply asked for ends, about five or ten seconds, not
      at the next heartbeat. The map's log shows no post from that member before the wait is over,
      and a refused post that carried nothing new is not sent again until the heartbeat.
- [ ] **A star list asked for and turned away from.** Open Stars for the first time in a session
      and turn to Home before the list draws, then back within the minute: the list is there, not
      *Loading stars…*, and the map's log shows one request for it. Turn the plugin off while a
      list is on its way: nothing follows, and turning it on starts from an empty tab.
- [ ] **The idle heartbeat.** Connect and stand still: the map's log shows this member's snapshot about every twenty seconds, and
      the website's roster never calls the member stale. Restart with the
      stream blocked (a proxy that refuses `/api/companion/stream`): posts come every six seconds,
      and a place sent from the map arrives within that. Let the stream connect: twenty again.
- [ ] **The receive stream after an outage.** With group dots on, stop the local map for three
      minutes and start it: the dots are back on the world map within about a minute of the map
      answering, not five. Put a proxy in front that answers the stream 429 with `Retry-After: 30`:
      the map's log shows the stream asked for no sooner than every thirty seconds, and posting
      carries on meanwhile. Whether a Fly deploy shows the plugin a 5xx or a refused connection was
      not observed; a refused connection keeps the five-minute ceiling.
- [ ] **Friends at the login screen.** With a friend online and near you in the Group tab, log
      out: their row stays with its world and place, its dot goes grey, hovering the name says
      nothing and *Near you* is gone. Log in: the dot, *Online* and *Near you* come back as the
      roster says. A roster that stops being refreshed while logged in (an outage, or after being
      removed) still draws as it last was; that half of the review's item was not built.
- [ ] **Greyed presses at the login screen.** Connected and logged out, hover Invite friends, a
      meetup's answers, Meet here, the farm card's and Port tasks' Start run and a held run's
      Reroute: each shows its log-in line. RuneLite's FlatLaf shows a tooltip on a disabled
      button in the harness's renders; confirm it does in the client. Logged in, the answers
      have no tooltip and the others say what they did before.
- [ ] **Plugin out of date.** Against a local map that answers snapshots 422, the status card
      reads *Plugin out of date*, the group's name, then *Restart RuneLite to get the update from
      the Plugin Hub.* in grey, and no invite field opens. Confirm the advice against a real Hub
      update: that restarting RuneLite is what fetches a newer version of an installed plugin.
- [ ] **A Reroute key inside the map's wait.** With a destination followed, the sidebar closed and
      a Reroute key set, press it twice within five seconds: the first reroutes, and the second
      prints *Reroute: The map asked to wait. Try again in Ns.* in the chat box and sends nothing.
      The step box's right-click Reroute does the same. With the sidebar open nothing is printed
      and the greyed button counts down. A Reroute that is sent and then refused by the map is
      still drawn only in the sidebar: saying that in chat, as Route here does, was not built.
- [ ] **A charting run's heading.** Start a Sea charting run from the farm run card: its heading
      reads *Charting run* while the run is walked and *Farm run* again once it is finished or ended, and the card
      stays folded or open as it was. With a charting run going, the Port tasks card says *Start
      run after the current run ends.* Note that the heading's icon is still the watering can.
- [ ] **A character switch.** Log out and in as another character: nothing of the first one's
      task, clue, port tasks, pins or death shows for the second, as before, and RuneLite's log
      shows no exception from the plugin. The switch is now ended on the client thread; whether
      RuneLite ever raises `RuneScapeProfileChanged` off it in practice was not observed.
- [ ] **The bank after a finished run.** Finish a farm run that listed a teleport you did not
      carry and open the bank with the card reading *Run finished*: no item is outlined. Start
      another run that needs one: its outline is back.
- [ ] **The Group tab across a minute.** Hold the pointer on a friend's Route until its tooltip
      shows and wait past the minute: the tooltip stays, the news line's age moves on, and a
      meetup's countdown moves with it. A click on Route as the minute turns is taken.
- [ ] **The account through a hop.** Connected, hop worlds and press the next
      star in Stars as the new world loads: the map's answer still uses your quest-gated and diary
      teleports and boat as before the hop, and its log shows the snapshot posted during the hop's
      first fifteen seconds carrying the same quests, diaries, unlocks and boats as the one before
      it, with no port tasks and no Slayer task. Log out and in: that first stretch carries none of
      them. Note how many seconds after the hop the game's varps read true, which is what decides
      whether fifteen seconds is longer than needed.
- [ ] **A hold, a rumour and a job through a hop.** Stand on your boat, step ashore, check your
      rumour with the quetzal whistle and take a Mahogany Homes job, then hop: once the new world
      settles the map's log shows the snapshot with the same hold, rumour and job, and the Port
      tasks card still shows the hold. Log out and in: all three are gone until seen again.
- [ ] **Start a new group.** Close a group from the map's Companion panel while connected to it
      from RuneLite: the status card says *This group was closed* and the orange button reads
      *Start a new group*. Press it: one connect request, a new group in use, and Join or switch ▾
      still lists every other group with its way back. Removed by an owner, the same; with an invite
      in the field, the press joins it instead.
- [ ] **A place through a deploy.** Send a place to the game from the map and follow it, then
      restart the local map: the card, the pin and the steps stay, and Reroute plans to it again.
      Dismiss takes it. Clear on the map before a restart still takes it from the game.
- [ ] **Open the map before the first login.** On a fresh profile at the login screen, press
      Connect, then Open the map: the browser opens the plain map, and the status card says *Log in
      once while connected, then Open the map opens your group.* in pink. Log in, wait a few
      seconds and press it again: the browser opens the group, already joined as you. A busy or
      unreachable map still opens the plain map without saying why; that half of the review's item
      was not built.
- [ ] **A card of blocked ways.** Send yourself a place whose
      every way needs something you lack (a quest-locked teleport city you have not unlocked):
      the sidebar's steps say *Every way here needs something you don't have yet.* in pink, once,
      and not *You can't take this way yet.* beside it. The map marks no way best on such a card,
      and the map's card says the same line; note which way the sidebar follows then.
- [ ] **A quest finished on its scroll.** Connected, finish a quest that
      gates a teleport as a whole (Lunar Diplomacy is the useful kind; the fairy rings' gate is
      partial and already offered): the map's log shows a snapshot within a tick or two of the completion scroll, and it
      already carries the quest as finished. If it still says in progress, the game set the
      quest's state after the scroll loaded, and the next thirty-second read is what carries it.
- [ ] **A sent place's age.** From the map, send a star to the whole group while a friend's
      RuneLite is logged out. Twenty minutes later log the friend in: their card reads *W302 · T7 ·
      ~16m left · sent 20m ago* and keeps counting each minute without a new frame. Against a map
      that does not send the age yet (the deployed one before its change), the card reads as before
      with no *sent*. The chat box still announces the place on arrival; saying its age there was
      not built.
- [ ] **Leave group tells the group.** With two characters of one RuneLite in a friend's group and
      a second remembered group, press Leave group and confirm: the sidebar has left at once, the
      map's log shows one leave request per character, for that group alone, the second group is under *Your
      groups* and takes one press of Switch, and the friend's Group tab drops
      both characters on its next frame rather than keeping them grey. Rejoin with a new invite:
      listed once. Stop the local map first and leave again: the sidebar leaves just as fast, and
      nothing is retried when the map comes back. The group's feed keeps what it already had.
- [ ] **The Slayer card's count while posts fail.** With a task, stop the local map and keep
      killing: the card's *N left* falls on each kill's tick, as Drop luck's task line does, not
      every half minute. Finish the task, get a new one and kill once, still with the map down:
      the card keeps the finished task's *Complete* and takes the new one's name and count only
      when the next snapshot is built. Note whether the game sets the count and the task id on
      the same tick when a task is assigned; a count that rose under the old id would wait too.
- [ ] **A map address written without https://.** With RuneLite closed, set `mapcompanion.relayUrl` in the
      profile's file to `localhost:3000` with a local map running: Connect reaches it as it does
      `http://localhost:3000`, and asks its one question about another map. Set it to
      `osrs-map.com`: Connect asks nothing, as for the address it ships with. A plain `http://`
      address that is not this machine is still refused as invalid.
- [ ] **A run the planner refuses in words.** Against a local map, press Start run on a run it
      will not plan and says why, a port-task run whose courier task needs more crates than the
      boat's hold carries: the card says the map's reason, and Start run and Route can be pressed
      again five seconds later, not half a minute. With the map stopped, the half minute stands.
- [ ] **A long drop table folds.** Under Drop luck, open Barrows after a few chests: the card shows
      its first eight rows, the selected and pinned ones wherever they sit, then a *Show all … more
      drops* line, with the verdict and *Next 100 chests* under the selected row. Press it: every piece is drawn and the line
      reads *Show fewer*; press that and the rest folds away. Pin a piece past the eighth: it stays
      drawn while folded. With Barrows shown in full, open another monster with more than ten rows:
      it opens folded, and showing all of it folds Barrows again. A card of ten rows or fewer, Nex's,
      has no line. Only `DropLuckPanelTest` has drawn this; no picture or client has.
- [ ] **Drop luck's answer under its drop.** Kill something with several drops: the verdict, *Had*,
      *Since last drop*, the strip and *Next 100 kills* are right under *Any unique*, or the first drop
      where the page lists no uniques, and the other drops follow. Press one lower down: the answer
      opens under it and closes above. Scroll until the open answer is off the top and press the first
      drop in view: that drop and its answer are both in the sidebar afterwards. *N kills counted* is
      under **All monsters** and not under a card.
- [ ] **Dry now on Any unique.** Under **All monsters**, a monster whose card leads with a dry
      *Any unique* (Barrows long after its last piece, or a raid long after its last unique, are the
      likely ones) carries the *Dry now* chip, outlining the picture of its commonest unique, and
      **Driest** sorts it among the dry. Say if the outlined picture is empty or another item.
- [ ] **Any unique for drakes on a task.** Kill drakes on a Slayer task and then off one: the
      card's *Any unique* gives 1 in 204 on task and 1 in 1,019 off, and its wait holds the kills of
      both. This settles only as well as the Slayer task's reading does (*Slayer task name*, in the
      members session above).

## RuneLite's faces, 30 November

Painted by the sidebar renderer with RuneLite 1.13.4's look and feel; not yet seen in a client.

- [ ] **The sidebar's words beside RuneLite's own.** With Windows at 100%, open the plugin beside
      RuneLite's Loot Tracker and its settings: a line of the plugin's and a line of the Loot
      Tracker's are the same face at the same size, letters evenly spaced, and *T7 352* on a star
      reads as two words. Section names (*Now*, *Tasks*) are bold as RuneLite's own
      settings name a section. At 125% both soften alike: that is the display's scaling, and only
      RuneLite's own scale setting changes it.
- [ ] **Slayer choices.** Open a task's full list. Change the order, then toggle Hide Wilderness
      before the answer arrives. The old list dims, the notice is beside the controls and Route
      and Pin stay unavailable until the matching answer. Folding the options keeps the notice
      in view. Check that each action works again after the answer.
- [ ] **The Stars filter row.** *T1+*, *P2P* with its gold star, *F2P* with its silver one, *Safe*
      and *⋯* sit on one line with no word cut short. Switch between P2P, F2P, Safe and the
      tier quickly. Each change shows immediately, with no extra requests. A picked world
      returns when the filters allow it again. The pinned route stays above the list. Close
      and reopen the client and check the final choices are still set on this character.

## Farming procedure

With the map's farm run open:

1. Arrive at a mature selected patch, harvest and leave it empty. Neither action completes the stop.
2. Replant; the next ordinary snapshot should complete it once. Repeat with tree and fruit-tree
   patches. Natural growth and checking health must not create receipts.
3. Cross Catherby's 2840/3440 boundary and visit an upstairs room. Region/floor changes cannot
   create completion.
4. With no active sidebar run, turn the plugin off, replant and turn it on; repeat across a hop or logout. Unobserved actions
   remain unconfirmed; reconnect cannot replay a completion.
5. Switch RuneScape characters. History belongs to its character; returning cannot invent a receipt.
6. Repeat arrival, harvest-only and replant with hops, a bush, hardwood, a spirit tree, cactus
   and each special Guild crop. Check Fossil Island's excluded ladder/stair tiles and Port
   Sarim's 3272 boundary. Grapes, calquat, belladonna, mushrooms, Prifddinas, Hespori and coral
   now have source-checked readers too; coral must be seen on the nursery's own floor.

The bundled decoder is compared against RuneLite by automated tests. Growth windows assume healthy
ordinary cycles and are measured relative to the observation; disease, boosts and later actions
can change them. Two settling ticks and the login delay suppress stale patch slots. Only a
continuously witnessed empty-to-newly-planted transition mints a stable completion id.

### Farm-run follower (source and harness checked; a members-client visit remains pending)

- [ ] Send a two-stop herb run from your own browser. A fresh compatible client offers Send run;
      an older receiver does not. The sidebar and world map use the same stop numbers.
- [ ] Arrive, harvest without planting, then replant. Only the replant finishes that stop and
      moves the arrow/current leg. A mixed allotment stop waits for every selected patch.
- [ ] With a map that sends the beds of one place as one stop, start *Herb + allotment + flower*: *Falador
      farm · herb, allotments, flower* is one numbered row, its name wrapped beside one length. Plant
      its beds in any order: the stop is done with the last of them and not before, and a Reroute
      between two of them forgets neither.
- [ ] On a fresh RuneLite profile the farm card reads *Run: Herb run* and its first **Start run** makes
      one. Pick *Birdhouses*, close RuneLite and open it: the card reads *Run: Birdhouses*.
- [ ] Start Ready now, each preset, Birdhouses and a contract from the sidebar. Hidden in the
      Wilderness, Start still plans from the tile sent on that press; no live position is shared.
- [ ] Start the Dailies run with no website open. Its stops are the dailies your diaries and
      quests allow; one bought today is left out. Stand beside Advisor
      Ghrim upstairs in Miscellania castle: his stop says Visited.
- [ ] Start the Sea charting run with your boat moored, no website
      open. From Port Sarim its first stop is the task board on the pier, walked to; the next
      walks back to your boat, boards it and sails out, and every later leg at sea is a sail with
      its line on the world map. Sail past a stop's task without charting it: the stop stays the
      next stop, with **Skip this stop** under it. Press Skip: the run moves on to the next task at
      once, the map's log shows a Reroute with that stop's number in done, and the stop comes back
      last, unticked and never Charted. Chart one, then chart a later stop's out of order: each says
      Charted within a snapshot, and a Reroute then puts the uncharted stop below it last as well.
      Start another charting run within three hours: a task passed over is left out of it. With
      one stop left Skip is not offered. Note how close the boat had to be for each kind of task,
      above all one on an islet, a wreck or the shore, which the map waits for at the nearest water.
- [ ] On any route, a walk step has the minimap's walking boot beside it, and on a voyage Board
      and Dock have a small boat and Sail a ship at sea. This is the first time a client draws
      those three sprites here, so say if any comes up empty or as something else. A stop's own
      picture in a run, and the box over the game, are still a teleport's and never a boot.
- [ ] On a farm run and a port-task run a bar under the run's name fills as stops are done, and
      a port-task run's stops have their sail at the right with the tiles left in the count.
- [ ] On a herb run with your bank at its end, *0 of N done* counts every numbered stop, the bank too.
      Replant a patch before its turn: the count rises by one and that stop is struck where it is on
      the list. Pass a stop that is only visited: it says Visited and the count rises. The steps to
      the next stop stand between two lines with no heading.
- [ ] Start a birdhouse run: *Ticks when Time Tracking sees it seeded* is under the birdhouse you are
      on alone, and moves on with you.
- [ ] Follow a route and a run with Shortest Path running: nothing is said of it during a teleport or a
      sail, and *Shortest Path is drawing the walk for step N.* is there while its line is on the ground.
- [ ] On a Sea charting run, each task still ahead has its tool's picture beside it: a spyglass,
      a captain's log, a crowbar, a current duck, a fishbowl helmet or a portable weather station.
      This is the first time a client draws those six items by their ids, so say which, if any,
      comes up empty or as another item. The length of each leg is in a column at the right, the
      bar fills a step for each task charted, and a charted task is one cut line.
- [ ] On a Sea charting run with tasks done on foot — the Kharidian Sea from Port Sarim once the
      Bay of Sarim and Mudskipper Sound are charted: Chartin' Charles in the Pandemonium Cave, then
      the spyglass spot at its entrance — the leg's steps move from the sail to Dock at The Pandemonium
      once you are ashore there, then walks into the cave; standing by Charles does not tick the
      stop until it is charted. The next stop walks to the entrance with no sail, and the one after
      starts with Walk back to your boat at The Pandemonium and moves to the sail once you board.
      Note whether a spyglass spot on land and a weather reading on land can in fact be done only
      on foot, and whether Anglers' Retreat's readings (task 105) could have been taken from the
      deck three tiles off.
- [ ] Open Before you leave. Known carried travel items are checked locally; unknown supplies
      make no inventory claim. Closed, the fold counts the teleports not on you, and the count
      follows a teleport taken from the bank. Complete a seeded birdhouse and check its weaker
      sighting label.
- [ ] Open the bank during a herb run that names an Amulet of glory you are not carrying: charged
      glories are outlined and an emptied one is not, nor the placeholder a glory leaves once the
      last of it is withdrawn; withdraw one and the outlines go within a tick. Seeds and a tablet no
      travel flag names are never outlined, and nothing moves or hides.
- [ ] Start a herb run: the kind of run and Start run leave the card while it is planned and walked,
      and come back after End run, with the last stop done, or once the run is gone.
- [ ] Finish a herb run: the stops, *Before you leave* and the buttons go, the kinds of run and Start run
      are back, and under them stand *Herb run*, a full bar and *Run finished · N done*. No numbered
      pin of it is left on the world map, and the box and the arrow are gone. Start another over
      it: the two lines give way to the new run's stops. Start one again, and press Cancel while it
      is planned: *Run ended.*, and neither run comes back.
- [ ] Finish a port-task run: the tasks held and Start run are back above *Run finished · N done*, and
      a task taken from the board since is among them, with no line about tasks that have changed.
- [ ] Finish a run, close RuneLite and open it again within three hours: the card has the kinds of run
      and Start run, and nothing of the finished run is on it, in the box or on the world map. Start
      another, close RuneLite with a stop left and open it again: that run is back, to walk. Finish
      one on each of two characters: neither gets its own back when it logs in again.
- [ ] Reach a personal stop. It says Visited, never Done. Reroute keeps completed and visited
      stops at their original numbers and orders only the rest.
- [ ] Pause, then replant. The list can record it without reclaiming a Shortest Path route
      you chose yourself. Follow resumes at the next unfinished stop. An outside target also
      pauses the whole run, including when the next replant arrives.
- [ ] End while a plan is pending, and while Reroute is pending. No late answer revives it.
      Replace a run from the browser while End is in flight: the newer run must remain.
- [ ] Switch characters, groups and server addresses with a stream and a Start in flight.
      The replacement character never sees the old run. End and shutdown remove its numbered pins.
- [ ] Leave the client connected through a local map-server restart. Its lost run disappears,
      and the card that held it says *The map restarted; start or send the run again.* in pink;
      Start makes another immediately after the ordinary press wait, without reconnecting the
      plugin, and the line goes with it. A delayed old-process heartbeat cannot restore the old run.

Automated reader, protocol and concurrency tests complement these checks. A fake client cannot
establish the events a real game session emits or verify every marker visually.
