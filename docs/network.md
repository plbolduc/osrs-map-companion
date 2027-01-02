<!-- Copyright (c) 2026, pbolduc. All rights reserved. SPDX-License-Identifier: BSD-2-Clause -->
# Network and storage

The line over **Connect** says that your group sees you, and its tooltip each part. This page is the detail: every
field that is sent, which requests carry it, what identifies a member, and what is kept. The
[submission guide](plugin-hub-submission.md#network-requests) lists every endpoint.

## What your group sees

While you are logged in and connected, a snapshot carries all of this. There is no choice per field; the
one thing that can be kept back is the place, in the Wilderness and on PvP worlds.

| Part | What goes | What never does |
| --- | --- | --- |
| Name | The name of the character you play. | |
| Place | Your tile, world, the kind of world and of instance. | |
| Activity | The skill last trained, how long ago, and the time since you moved. | |
| Death | The tile and age of your last death, for an hour. | |
| Account | Account type, levels, and the state of each quest and miniquest. Diary tiers done and rewards claimed. | Single quest steps and diary tasks. |
| Travel | Permanent travel unlocks, the town your house is in, the fairy ring and spirit tree you ticked, STASH units built, where each boat is moored and its teleport focus, and yes or no for the travel items you carry. | Your inventory, stored equipment and boat names. |
| Tasks | Slayer task and what is left, or what Mortimer offers. Clue step, hunter rumour, Mahogany Homes customer, Farming Guild contract, port tasks and their counters. | The cargo in your hold. |
| Timers | Crop patches and birdhouses as last seen, sea charts charted, and which dailies are done today. | |
| Kills | Kills and rated drops this plugin saw, with your share of the ones others hit too. | Your lifetime kill counts. |
| News | Notable drops, pets, collection log additions, levels, quests and diary tiers as you get them. Your group keeps two weeks of it. | Collection log slots you already had. |

## House travel

The snapshot carries the manual
**Fairy ring** and **Spirit tree** choices and the time of each change. The private reply
returns the latest choices from the map. The server keeps them in the same temporary personal
mailbox as route preferences and excludes them from the group snapshot. RuneLite saves them
per character, including while disconnected.
The plugin reads the house town from the game and never scans rooms.

## Requests

Requests go to the map address, `https://osrs-map.com`. No page shows a setting for it. Somebody working on the map
sets `mapcompanion.relayUrl` in their RuneLite profile's file, and RuneLite's **Reset** for the plugin puts the
real one back. It must be https unless the map runs on this machine, and redirects are not followed. With no group, only a press makes a
request: **Connect**, **Join**, a friend's name, or **Join** beside your clan's name. None goes to a server you have not approved, and the
press that asks is what approves osrs-map.com. The warning RuneLite requires is the
Hub manifest's, shown when the plugin is installed; no setting repeats it. The first **Connect** to
osrs-map.com approves it with that press. A changed map address asks once, naming the server, before
anything is sent there, and changing the address pauses requests until you connect there. An address
typed without its scheme is taken as https, or as http on this machine. Every request carries the
plugin's versioned User-Agent and `Cache-Control: no-store`, so no reply, and no address with a
search's words or a group code in it, is kept in RuneLite's HTTP cache on disk.

**Connect and Join.** With no group, **Connect** makes one `POST /api/companion/connect` per press,
carrying this RuneLite's random installation key and the name the group starts with, which is your
character's: *Bob's group*. On the login screen there is no character and no name is sent: the group is
*Our group*, and is renamed once, as **Rename group** does, when you log in, unless RuneLite was restarted in between. The map makes a group
whose maker is this installation, and answers with a connection code, which the plugin
keeps exactly as a pasted one. **Join** with a pasted invite makes the same request with the group
code and the invite's token, or with a friend's short code alone, and so does **Connect** while the field holds an invite: it joins what
was pasted rather than making a group beside it. Under a group the map says was closed, removed this
member or is gone, the button reads **Start a new group**: a press forgets that group's code, name and
secret, keeps every other group, and makes the same request as Connect with no group. Neither request carries anything else about your
character, a member id or a secret, and neither is retried: a refusal to make a group is printed on the status card until
the next press, and a refusal to join under the field.

**Joining a friend.** **Ask ▾** lists your friends who are online, and sends nothing. A press of a name
asks that friend: `POST /api/companion/friend` with the installation key and, as JSON, the
friend's name, your character's name and the world you are on. The map holds each request up to eight seconds and the plugin repeats it until the friend answers, for
five minutes, or until **Cancel**, another group or a logout. Every unanswered request reads the same, whether
the friend said no, is in no group or has never used the map. The answer is a connection code, kept as a pasted
one, with the name and world of who let you in; your RuneLite joins only if your own friends list has them there.

**Who is asking you.** While the receive stream is open, a frame may carry the name and world of players who pressed
your name. Your RuneLite shows one only if your friends list has that friend on that world, and says so once in
your chat box. **Let in** and **No** each make one `POST /api/companion/friend/answer` with the group code,
member id and member secret and, as JSON, the question's id, the answer and the world you are on. A no lasts a
day, in the map's memory. The friends list itself never leaves your computer: it is read to list
who is online and to check who is who, and the one name sent from it is the one you press. The map cannot tell
whose character a name is, and the list only shows that such a friend is on that world, so check with a friend you did not expect.

A press of a friend's name, **Let in** or the clan's **Join** sends the world you are on, in the Wilderness too, whatever
**Hide me in the Wilderness** says: the other side looks for you there.

**Invite friends.** A press makes one `POST /api/companion/invite` and copies the link the map answers with.
The answer also has a short code for the same invite, drawn in the sidebar for you to type to a friend in the
game. Nothing types it for you. The map keeps the code for ten minutes, and anybody who reads it in that time can
join with it. Pressed again in that time, it copies the same invite and asks the map nothing.

**Rename group.** Settings offers **Rename group** only when the map's last reply said this
member may (`groupOwner`): its RuneLite made the group, or it is bound to an owner's browser. A press
makes one `PATCH /api/companion/group` with the group code, member id and member secret and the new
name, and keeps the name the map answers with.

**Remove from group.** A friend's card in the Group tab offers **Remove from group…** on a
right-click, to the same member Rename is offered to. After a confirmation, a press makes one
`DELETE /api/companion/member` with the group code, member id and member secret and, as JSON, the
member id of the friend the roster row names. It never names a browser. The map ends every invite made for the group so far and answers 204, or
refuses somebody who runs the group with a sentence the sidebar prints. Nothing is retried, and the
friend leaves the roster when the stream next says who is in the group.

**Joining your clan's group.** A press of **Join** beside your clan's name makes one `POST /api/companion/clan/join` with the installation key and,
as JSON, your clan's name, your character's name and the world you are on. The map looks for a group
opened to that clan and asks the RuneLite of somebody in it whether the clan has you, which takes up to
eight seconds. The answer is a connection code, kept as a pasted one, and who in the clan opened the
group and who let you in; your RuneLite joins only if the game shows the first leading your clan and the
second in its chat, and otherwise asks again for another group, four times at most, naming the codes it
turned down. Anybody can open a group under your clan's name, so when the first one's players do not let
you in, the map asks the next, five groups at most. A refusal is printed.

**Open to my clan…** is offered to the clan's owner, deputy owners and administrators, in a group they
run. **Open** and **Save** make one `PUT /api/companion/clan` with the group code, member id and member
secret and, as JSON, the clan's name, the lowest rank let in with its number, and your character's name.
**Close to the clan** makes one `DELETE /api/companion/clan` with the same headers. Everybody in the group sees
that it is open, to which clan and from which rank, and who joined that way.

**Who is in your clan.** The map cannot see a clan, so it asks. Only after you press one of those two
buttons for a group, the receive stream for it carries `clan=1`, and a frame may ask about one player by
name: somebody joining, or somebody who joined that way and is playing. Your RuneLite looks in the game's
own clan list and clan chat and answers with one `POST /api/companion/clan/answer`, under the same three headers: the
question's id and `yes`, `rank` (too low), `world` (not in the clan chat, or not on the world they said),
`absent` or `unknown`. The list itself, and any name the map did not ask about, never leaves your
computer. A player the clan keeps saying no about for some four minutes is taken out of the group, and one press
of the button asks again. Which groups you pressed a button for is kept as `clanGroups` and goes with the group.

**Leave group.** After its confirmation, Leave group makes one `POST /api/companion/leave` for each
of your characters in that group, as the credentials below describe, so it stops listing them. Your other
groups are neither told nor left.

**Open the map.** While connected, **Open the map** makes one `POST /api/companion/link` with
the group code, member id and member secret, and opens the link the map answers with: the map's own
page, with a one-time token in the URL fragment, which the browser does not send to the map. The
token is good for ten minutes and once. The map adds that browser to the group as this member, and
as the group's owner when this RuneLite made the group. A link on another site or in another shape
is not opened, and with no answer the plain map opens instead, which needs no request; before
the first login after Connect there is no secret to ask with, and the sidebar says to log in once. On the login
screen, where no character names a member, it, **Rename group** and **Remove from group…** use a character of this RuneLite
that the group has already issued a secret to.

Beside the character, a snapshot carries a random member id, the time it was sent and the pairing
credentials. Snapshots are spaced at least two seconds apart;
an unchanged character sends a heartbeat every twenty seconds. It is every six while no receive
stream is connected, when the reply is the one way something can reach the game. Automatic character
sharing stops while logged out.

For fifteen seconds after a login or a world hop every varbit reads zero, and a reader that cannot
know yet sends nothing. A hop is the same character on another world, and what the account fields
say of it cannot change while it loads, so until the readers settle a snapshot after a hop carries
the account type, quests, diaries, unlocks and house, STASH, sea charts and boats as they were last
read before it. A login, a change of character and turning
the plugin off forget them; the task slots and the Slayer task wait after a hop as after a login.

**Where you died** is the tile and age of the character's most recent death, held in memory for
an hour. It is kept through a logout and a hop, since a relog is when the way back is wanted, and
forgotten at a change of character and when the plugin is turned off: the next login may be
another character's, and the death would be posted as theirs.

**Farming contracts.** The crop and patch kind remain on the snapshot when the
contract is complete, with state `return` instead of `active`. This means ready to hand in to
Guildmaster Jane; an absent or unreadable contract remains unknown.

**Port tasks** sends all five Sailing task slots, slot 0 first, each as `courier`, `bounty`,
`empty`, `locked` or `unknown`. A held task carries the game's task id and its own counters:
crates collected and delivered for a courier, parts still owed for a bounty. `unknown` is a slot
whose value names no row this client can read, and stays distinct from `empty`. Nothing is sent for
fifteen seconds after a login or a hop, while every varbit still reads zero. Task names, ports and
crate counts are read from the client's tables for the sidebar and are not sent; the map has the
same table. Cargo itself, and anything else in the hold, is never read. With the slots goes `hold`,
how many crates the cargo hold of the boat you last stood on carries, from the hold and hull objects
that boat spawns and RuneLite's account type for an Ultimate Ironman's limit. It is absent until you
stand on a boat with a hold, so the map plans as if only one task's crates fit until it has been
seen, and forgotten at logout or a character change; a hop keeps it, since the boat is the same.

**Slayer task** also carries `mortimerOffer` while Mortimer's choice is open and the player holds
no task: each offered task's id in the client's `SlayerTask` table, its name from that table, its
mortifier (`points`, `quantity`, `clue`, `superior` or `xp`) and the mortifier's amount, negative for
a smaller task. It is read as the game's own task choice script reads it, from the three offers'
varbits, and only while each task it names appears on the choice interface; once seen it is held while
the varbits stay the same and no task is taken, and dropped on a new roll, a task taken or a new session.

**Sea charts charted** sends the ids of the Sailing sea charting tasks this character has charted,
lowest first, the same ids the map's charting tasks carry. The game keeps one bit a task in twelve
varps, `SAILING_CHARTING_COMPLETION_0` to `_11`, and task *n* is bit *n* mod 32 of varp *n* / 32: each
of the 358 `SAILING_CHARTING_..._COMPLETE` varbits in the game cache is that bit, and its task has that
id in the cache's `SailingChartingCore` table. An empty list is a character who has charted none.
Nothing is sent for fifteen seconds after a login; after a hop, the charts last read before it are.

**Dailies collected** sends, for eight of the dailies the map plans a run through, whether each has
been collected today, keyed by the map's own daily id: Zaff's battlestaves, Wizard Cromperty's
essence, Bert's sand, the flax keeper's bow strings, Rantz's arrows, Thirus's dynamite, Nightmare
Zone's herb boxes and Robin's bonemeal. Each is a claim varbit read as RuneLite's Daily Task
Indicators reads it; the herb boxes and the bonemeal count as collected only once the day's allowance
is taken, and Robin is left out until the Morytania medium diary is done. The Miscellania kingdom has
no claim varbit and is never sent. Nothing is sent for fifteen seconds after a login or hop, nor after
the session has crossed midnight UTC, when the game resets them, until the next login.

**Farming patches** covers the 99 crop patches in RuneLite 1.13.4's Time Tracking catalogue,
excluding compost bins. This includes the additional hops, bushes, hardwood, spirit trees,
cactus, special Guild crops, calquat, belladonna, mushrooms, grapes, crystal trees, Hespori and
coral. The same snapshot cadence and local replant evidence apply to every kind.
Off-surface patches can be observed even where the website's surface run planner cannot visit.
A reading more than a week old is not sent, since the map reads none older. The snapshot byte cap
is unchanged: it drops older observations first and flags omitted details.

**Boats and moorings** sends, for each boat slot that shows a boat, its slot number, the game's
dock id for where it is moored and that dock's name, and its teleport focus as none, teleport or
greater. Lost, capsized and bottled boats are sent without a dock. Nothing is sent for 15 seconds
after a login, while the player stands on a deck, when a slot cannot be read, or when no slot
shows a boat; the map treats that absence as unknown, not as owning no boat. For 15 seconds after
a hop the boats last read before it are sent. Boat names, health, type and cargo are never sent. The same values are read locally, connected or not, to follow a
voyage's steps; that sends nothing.

**A first Connect.** Nothing is sent and nothing is received before it, or before the first press of **Join** or a friend's name. RuneLite's
own warning at the install says that the map is sent the player's name, world, position and progress. The line over
**Connect** says that their group sees where they are; its tooltip names each part, that Settings can hide them in the Wilderness, the two weeks news is kept
and the connection held open. The press approves sending all of the above to that map, and
receiving what the group sends. It changes no setting: reminders about meetups stay off.

**Hide me in the Wilderness** starts off and is kept as `hideInWilderness`. While it is on, a snapshot
built in the Wilderness, or on a PvP or Deadman world, carries no tile, world, world kind or instance
flag. The game's own flag says which, and it reads zero for a moment after a login or a hop, so for
those fifteen seconds the place waits too. A death there is not sent, then or once the player has left.
Everything else still goes, activity, kills and drops among it. This is the one sharing setting.

**After an update** nobody shares more than they did without pressing **Connect**. Versions before 1.13.0
had a choice for each thing shared. The approval such a version kept no longer counts, whatever was
chosen in it: the group stays, the sidebar and one line in the chat box say to press
Connect, and until then nothing is sent and nothing is received. A version that adds a kind of
information raises `Pairing.DISCLOSURE_VERSION`, which asks everybody again.

**The receive stream** is open while you are connected and logged in, and asks for your group's positions
(`members=1`), which are drawn on the game's world map, with the places and meetups your group sends.
A stream that drops or is refused is opened again after ten seconds, doubling to five
minutes while it keeps failing, to one minute while the map answers that it is down, and never
before a wait the map names. **Invite friends**
makes one request for an expiring invite. While **Stars** is open, logged in and connected,
the star list is fetched about once a minute without character or group credentials. Its filters,
favourite sites, Mining level and skill total filter stars locally and are kept in this RuneLite's
settings for the character; none of them is sent. The world you are on is read to mark a star
that needs no hop, and is neither kept nor sent.

A place that arrives from the map is said once in the chat box, by this client alone: a game
message nobody else sees, which sends nothing. The map keeps destinations only in memory, so after
it restarts, a new `relayEpoch` with none, a place it had sent stays in this client as a pin of its
own, as a pressed star is held: the sender can no longer clear it and it does not expire, and
**Dismiss** takes it, as does any place sent after. A late answer from the retired process is ignored.
A destination can carry the map's way there, step by step; reading it sends nothing, and the
sidebar moves its steps on from your position in the game without telling the map. A voyage's
steps also carry its moorings, a simplified line of the sail and the docking mooring's gates; its
rows tick from whether you stand on a deck and where your boats read moored, read locally. **Reroute**
under those steps makes one `POST /api/companion/route` per press, with the group code, member id
and member secret. It carries the destination's tile and the tile you stand on, in the
Wilderness too, because a route from where you stand is what the press asks for. One is in
flight at a time, and none before the wait the map last asked for: its `Retry-After`, and at least
five seconds between presses that reached it. A Reroute key or the step box's Reroute pressed
inside that wait sends nothing; with the sidebar not showing it says the wait in the chat box,
by this client alone. The map plans with both tiles and keeps neither.
**Get steps** uses this same paired request and wait. A press includes one extra field,
`way`, the transport identifier from the comparison. A route with that field is never
cached. Comparing ways and checking an unlock are local. **Prefer carried** changes
the short list using the travel flags already read. Changing the
preference and opening the list send nothing.

On the way a clue's Route made, Reroute sends the clue as that Route did, in place of the
destination's tile, until the way's STASH unit is behind: the tile is the emote spot or the dig,
and a way to it alone would leave out the unit and the clue's notes.
The Reroute key and Reroute on the step box's Shift-right-click menu press that same button, under
the same rules, and send nothing of their own.
A teleport step's picture is the game's own, from the client's sprite cache: the step names an
item's `itemId` or a spell icon's `spriteId`, and no picture is fetched from the map or elsewhere.
**Step's teleport outlined** (on) uses the same two ids to outline that item in your inventory or
worn items and that spell in your spellbook while you follow the route; it reads what this client
draws and sends nothing.

**Quest and diary announcements.** A quest or achievement diary tier
finished while logged in rides the next snapshot as an announcement: the quest's name, or the
diary's region and tier, with a random id, retried until the map names it, like a drop.
Announcements are built from the snapshot's own
readings, so watching adds no client reads beyond them and no requests. Only a change
the plugin saw happen is announced: the first reading after a login, a world hop, a lost game
connection, or a change of character or group is a new
baseline, and nothing done before it is announced. Quest starts, single diary tasks and the
Recipe for Disaster subquests are never announced. The map keeps a quest only under a name its
own quest list carries.

**Farm runs.** Snapshots include the plumbing
field `runReceiverVersion: 1`. It contains no character data.
The website offers Send run only for a fresh, compatible receiver belonging to its own reader.
An itinerary arrives as `run` and a monotonic `runRevision` in the existing reply/stream; its
removal carries the revision without a run. There is no additional poll or automatic planning.

**Start run** and a run's **Reroute** each make one `POST /api/companion/run` with the same
three member credentials as Route. Start sends a bounded preset/run-kind string, `port-tasks`
from the Port tasks card and `sea-charts` for the sea charting run, which the map plans from the
**Sea charts charted** ids the snapshot already carries; Reroute sends the run id and the `done` and `visited` ordinals. Both include the tile the player stands on,
in the Wilderness too. They share Route's one-flight gate and Retry-After wait.
**End run** makes one `DELETE /api/companion/run?run=<id>`; the id guard prevents an old End
from erasing a replacement run. An initial plan can be cancelled before it has an id, and so can
one asked for over a finished run: that Cancel names no run either.
The 204 reply's `X-Companion-Run-Revision` supplies the removal counter even if the stream
coalesces that frame. Until removal is confirmed, a cancelled initial plan cannot return over
the stream; End remains available to retry if that request failed. A new explicit Start can
replace it by its own successful reply.
There is no automatic retry. A run is private to that member and kept in relay memory for up
to three hours; it is not saved in the database. The request's starting tile is used then dropped.

An active run follows witnessed replants locally, and checks derived carried-item flags locally for
its bank checklist. The explicit Reroute press shares only
its stop ordinals, not the underlying receipts or inventory. Birdhouse progress comes from the
existing read-only Time Tracking settings and requires a fresh seeded sighting after the run
was received. Custom stops are visited, never marked as a confirmed replant.

A port-task run is planned on the map from what the snapshot already carries under **Port tasks**
and **Boats and moorings**; Start adds nothing to it but the run kind and the tile. Its stops are
ticked locally from the task slots `PortTaskReader` reads each tick,
and nothing of that ticking is sent: Reroute shares only the ordinals, as for a farm run.
The receiver rejects old revisions, old character channels and callbacks from ended connections.
`relayEpoch` on replies/stream frames, and `X-Companion-Relay-Epoch` on End's 204 response,
identify the lifetime of that relay's memory. It is a random public process marker, not a
credential or a character identifier. A server restart clears the lost itinerary and resets
its counters locally; delayed frames from the retired process remain rejected. The marker is
received on existing requests, with no additional polling or outgoing character field.

**Slayer places.** Snapshots also carry `slayerPreferences`:
version 1, the kept `best`/`single` order, the Wilderness filter and `seenRevision`. The server
uses the website's ranking and the same fused account profile. Its own-member directive carries
`slayerOptions` and `slayerRevision` until acknowledged; a task, profile or choice change can
produce a new list. Remaining kills are displayed from the local reader and do not resend the
list. The existing heartbeat and optional receive stream deliver it. No list is written to disk.
The relay epoch also scopes this counter across server restarts.

**Route** on a Slayer place sends its public spot id and the player's current tile through
the existing route endpoint, in the Wilderness too. The server chooses a recorded
spawn nearest the player already at that spot, otherwise the spot's recorded anchor. Boss
versions with a recorded entrance route to that entrance. **World map** sets a local destination
and hint arrow, with no request. The list credits the OSRS Wiki and its CC BY-NC-SA 3.0 licence.

**Search**, at the top of Home while connected, asks `GET /api/companion/search?q=` with the
same three credentials, about 350ms after the last key or at once on Enter, and never for fewer than
two characters. One is in flight at a time: a query typed meanwhile waits for it, and the older
answer is dropped if the box has moved on. Clearing the box cancels the call, and turning the
plugin off cancels it with any search still waiting to be sent. A `Retry-After` is
honoured by asking nothing until it has passed, a failure without one waits ten seconds, and a
map address that redirects waits five minutes, or until the address is changed. The
query is in the request's address, which the map leaves out of its logs; the plugin logs nothing it
types. A pick is one `POST /api/companion/route` with the row's id and the tile you stand on, under
Reroute's rules, and its answer becomes the destination, as a destination the map sent would.
**Route here**, on a right-click of the game's world map with a group set, is the same request with
the clicked tile as the target, once per press; it is a RuneLite menu entry that the client handles
itself and sends the game nothing. A refusal is said once in the chat box, locally.
Each row's picture is the game's own, from the client's sprite cache: the map's kind for a row picks
a world-map icon, and an item's `itemId`, where the map names one, picks its sprite. No picture is
ever fetched from the map or anywhere else.

**Route** beside the clue being carried, the last death, Quest Helper's step, a star pinned on Stars
with no way yet or a meetup, or on the destination's card while it has no way yet, is the same request with a tile as
its target: the clue's dig spot or beginner map, the death's tile, the step's, the star's tile, the
meetup's, the destination's
own: a star pinned on Stars, a Slayer spot set on the world map, a place the map sent bare. It goes once
per press; the map plans with it and keeps nothing. A clue whose step is words names no tile, so
its Route sends the clue as the snapshot carries it, `{ clue: { tier, text, itemId } }`, and the
map places it with its own clue table. A map above beginner has no words and no tile either, but each is a scroll of
its own, which RuneLite's clue plugin and the map's table both know by item id: its Route sends the
same shape with nothing but `{ clue: { tier, itemId } }`, and the map places the picture by the
scroll. A death's tile goes as `{ x, y, plane, kind: "death" }`: a death inside a boss's instance
is recorded as the tile its arena is copied from, and the map decides whether that route goes to
the boss's way in. A star whose tile is
approximate offers **Open website** instead, which opens the map's search for the site's name in
your browser and sends this client nothing.

**A press on a star** in the Stars tab pins it in this client at once, which sends nothing, and then
sends that same request with no press of Route: one `POST /api/companion/route` with the star's
tile as the target and the tile you stand on, in the Wilderness too. It goes once the star
has stayed the pinned destination for 0.7 seconds, so stars pressed past on the way down the list
are pinned and send nothing. If by then the destination is another star, a place the map sent, or
nothing, it is not sent. It goes through Route's one-flight gate and keeps Route's waits, the map's
Retry-After, five seconds after any answer and thirty after a failure: a star pressed inside a
wait, or while another route is being planned, is asked about once the gate opens, by a timer in
this client that sends nothing while it waits. It is one request for a press. A refusal or a
failure is said under the pinned star and is never repeated on its own; **Route** beside Unpin is
the player's own press to ask again. The press was the asking, so the request goes whichever tab is
showing by then, and with the sidebar closed. With nobody logged in, or no member credentials, it is
not sent and nothing is said. Its answer becomes the destination's way as a Route press's does,
unless the pin has been replaced since it was asked, and then it is dropped. A star whose tile is
approximate is never pinned, and a star with no time left cannot be. The star list is fetched as
it was: none of this asks for it, or asks for it sooner.

**The Group section** is read from what the map already sends: `roster`, one row per other member
with their name, colour, presence, world, *near*, *Near you* and newest news, arrives on every snapshot
reply and stream frame; so does `events`, the week's meetups with their answers, and the soonest of them is
the meetup pinned on the world map. A map that sends neither leaves the sidebar as it was. A
roster row carries no tile; a meetup carries its own, which its pin and its **Route** use. A row also
carries *luck*, words such as *Nex · very dry right now* or *Nex · spooned* and never a count,
while a friend is killing a monster with a drop of known rate.
A **Route** to a friend goes once to the tile in their dot, under Reroute's rules, and never into an
instance. Where no dot of theirs has come yet it waits for the stream's next one.

The meetup answers are `PUT /api/companion/event/answer` with the meetup's id and one of `going`,
`maybe`, `no` and `on_my_way`; **Meet here** is `PUT /api/companion/event` with a title, the start
time, your world and a tile, the one you stand on or the one right-clicked on the world map, and copies the link the map answers with after checking
it is a path on the map address. Both carry the group code, member id and member secret, one at a
time, and none before a `Retry-After` has passed, or for five minutes after a map address that
redirects. Neither is ever sent without a press.
**Meetup reminder** (off) raises one RuneLite notification per meetup, five minutes before it starts;
it reads only what the map already sent.

**Draw paths with Shortest Path** (on) talks to the Shortest Path plugin, if it is installed,
with RuneLite's plugin messages, which stay inside this client. While a route is shown it asks
`getTarget` every few seconds, which only reads what Shortest Path is drawing. On a route you chose
to follow, by pressing **Follow** or **Reroute**, it sends `path` with the current walking step's
start, your tile, and its end; it sends nothing for a teleport or a ride. It sends `clear` only for
a path it set, and only once Shortest Path's answer still names that path. It never sends
Shortest Path's `config`. A destination that merely arrives, a friend's included, sends nothing.

**Quest Helper's step** is heard on the same messages. Quest Helper, with its own *Use 'Shortest
Path' plugin* setting on, sends Shortest Path `path` with each quest step's tile as `target`, and
`clear` when the step ends. This plugin reads that tile, whatever this setting says, and sends Quest
Helper nothing. A message names no sender, so a `path` counts as Quest Helper's only when this plugin
did not post it, and is offered only while RuneLite's plugin manager and config say Quest Helper is
running with that setting on. While it is, another plugin's `path` reads the same, and its `clear`
ends Quest Helper's step: nothing in a message tells the two apart. A tile held when the setting is
found off is forgotten rather than kept for when it comes back, and nothing is heard while this plugin
is stopped. The tile stays in this client, shown as *Quest Helper step* on Home, and leaves only in a
**Route** press, as the target above.

## Identity and credentials

Each character has a random id; account hashes and identifiers derived from your account are
never transmitted. The full code's suffix travels as `X-Companion-Suffix` until the
browser link is claimed, then is deleted. `X-Companion-Installation` is a random installation
key, sent on snapshots so another character can join the same browser's group without another
paste, and on **Connect**, **Join** and a press of a friend's name, where it names the RuneLite that made or joined a group; with
a group code it admits your characters to your groups, so connect only to a map you trust. The
member id and installation key are the same for every map and group this RuneLite connects to until
**Leave group** is pressed in the last of them, and the receive stream carries the group code and member id in its URL. Each
RuneLite profile keeps an installation key of its own, and with it its own member id for a
character: a character played from two RuneLite profiles is two members of a group, each with the
secret the group issued it, and switching profile mints nothing.
`X-Companion-Member-Secret` is a random credential for one server, group and character, used on
snapshots, invites, the receive stream and **Open the map**. It is never displayed
or logged. **Leave group** deletes the member secrets of the group it is pressed in, one per character, and
with no other group left replaces the installation
identity; your local kill log remains. It tells the group first: for every one of those secrets,
if you approved the map, one `POST /api/companion/leave` to that map with its group code, member
id and secret and an empty JSON body, and nothing about the character. The map drops this
installation's characters from that group, with the meetup answers they gave from the game, and
keeps the group's feed entries. The requests go after the local leave and are never waited for or
retried, so a map that is slow, down or older than that door changes nothing here; it only keeps
listing the member who left. Your other groups keep their secrets and stay under
**Join or switch ▾**, one press away.

Local game messages provide bounded reward and assignment facts only.

## Storage

The plugin keeps pairing settings, credentials, preferences, patch observations and a bounded kill
log in its own RuneLite config group. Kill logs, pins and observations are character-scoped. A
character with no kill log starts from a copy of the one the separate Drop Luck plugin keeps on this
computer, read once from that plugin's group, `mapdropluck`; `dropLuckLooked` marks the character.
`farmRunFinished` is the id of the run the character last finished: the map holds a run for up to three
hours, and a finished one is not taken up again when RuneLite next starts. Keeping it sends nothing.
**Forget kill log** clears the current character's counts and pin. The servers you approved are kept there,
each with the version of what Connect said, and so is `hideInWilderness`. The choices older versions kept
are not read any more.

On the default map server, live positions and progress stay in temporary memory; there is no stored
movement history. Group membership, last shared names, invites, meetups and group pins persist.
A new group keeps an activity feed of its members' notable drops, levels, quests and diaries:
up to 200 entries for 14 days. Its owner can turn this off, and a group made before 29 October 2026
keeps the setting it had. The tooltip of the line over Connect says *Your group keeps two
weeks of notable drops and levels.* The counts under Drop luck are not part of that feed.
Leaving stops new sharing; retained announcements expire under the server's
[privacy policy](https://osrs-map.com/privacy).

Each monster's rated drops go as counts and the kills they were
watched from. A unique watched for longer than its monster's newest unique also carries how many it
had when that newest one began to be watched (`obtainedAtWindow`), so the map can count *Any unique*
over the kills every unique was watched for after the bundled table gains a row. Each monster also
carries a fingerprint of the rated drops this plugin watches (`ratedKey`), so a map with another
table reads a row it has and this one lacks as unknown. Older versions could leave a pet
out of the rows and of the fingerprint alike, which the map still reads as that pet not shared.

The log covers activity counts too. Tempoross and Wintertodt use searches.
Chambers of Xeric and Tombs of Amascut use raids, with per-drop aggregate weights in the
existing shared fields. Team Tombs can read the Tombs of Amascut plugin’s points message
inside RuneLite. No individual raid scores, team point totals or plugin messages are
forwarded. The on-screen box and chat controls are local.

Drop luck pauses on F2P and special worlds. Collection notices require the game's chat or popup notification. See
[reward coverage](rewards-and-dryness.md). Task observations such as rumours and Mahogany Homes
expire after two hours, at a logout or a change of character; a world hop keeps them, since both
were read from chat and are the same character's on the other world.
