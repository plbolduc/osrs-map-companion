# Observed rewards and defensible dryness

Companion observes group rewards. Drop Luck owns repeated trials and their probabilities.
Collection membership can make a drop worth announcing without establishing a rate or count.

## What is sent

The existing v1 envelope and `level`/legacy `npc_drop` kinds remain. A settled observation can add
`kind: "reward"`, `rewardType: "item" | "pet" | "collection_log"`, an item name, an optional
item id, observed quantity, optional `{kind: "npc" | "activity", name}` source, and an optional
`collectionNew: true` badge. A normal item receipt needs its item id and positive quantity.
Unresolved pets and collection additions retain a name and omit unknown metadata; Gson's omitted
nulls are accepted by the matching web release. No source is guessed from the last boss seen.

The observer waits six game ticks before assigning an outbox id. Complementary loot, local pet
and collection notices can join; distinct loot receipts remain distinct. If two receipts make
the source of a collection addition ambiguous, both receipts remain and the collection addition
has no claimed source or quantity. Duplicate collection callbacks within the pending window do
not create a second addition. The existing 32-entry queue, eight-entry batch, five-minute retry
window, ids, acknowledgement handling and snapshot cadence are unchanged.

The milestone switch is the master. Pets and collection additions have separate switches, and
all three start off. Nothing is queued while unpaired or logged out. Settings/group
resets share a lock with observation flushing and outbox enqueue; context checks also catch a
setting write becoming visible before its event callback. Character and session boundaries clear
unsettled evidence. The member/profile identifiers used locally for storage are never added to
reward payloads.

## Catalog and item selection

`CollectionItemCatalog` traverses game definitions: enum **2102**, tab struct parameter **683**,
page item enum parameter **690**, and replacements enum **3721**. Parameter **689** identifies
the *All pets* page. The path is independently implemented from the maintained
[WikiSync cache traversal](https://github.com/weirdgloop/WikiSync/blob/1ff4ea0653395b552844d658d3668815d82e0a79/src/main/java/com/andmcadams/wikisync/WikiSyncPlugin.java#L479).
It reads no obtained-item container, opens no interface, and contacts no wiki or game service.

Every referenced definition must resolve. Minimum counts detect a collapsed traversal; failures
retry locally at most 30 times, ten ticks apart. Incomplete definitions never become a complete
catalog. Notes and explicit cache replacements canonicalize; other variants are not guessed.
Names shared by more than one canonical id remain unresolved.

`RewardPolicy` selects collection items except repeated Zulrah's scales, charged/uncharged
bracelets of ethereum, and ancient essence. First collection additions remain eligible. Three
reviewed signature exceptions are Unsired (**13273**), draconic visage (**11286**) and dragon full
helm (**11335**). Ids are transcribed from the pinned RuneLite generated `ItemID` and checked in
tests. There is no price threshold or reuse of every drop-rate row: coins, ordinary runes, herbs
and other unselected supplies stay quiet.

## Finite source coverage

NPC rewards come from `ServerNpcLoot`. The event's item list is copied during synchronous handling:
core clears its backing list immediately after dispatch. The forwarded NPC `LootReceived` event
is ignored, so two core descriptions cannot double an NPC reward.

Activity receipts require **RuneLite Loot Tracker enabled**. Their exact finite vocabulary is
tracked in [reward-source-matrix.json](reward-source-matrix.json), including the item ids behind
dynamic container names. Every admitted source still passes the item policy above. A source that
only gives unselected supplies produces no announcement.

All references below are to the pinned
[RuneLite LootTrackerPlugin](https://github.com/runelite/runelite/blob/ac79ed8bd8926bec7bf172aa291574b4d944b0e7/runelite-client/src/main/java/net/runelite/client/plugins/loottracker/LootTrackerPlugin.java).

| Core adapter | Reviewed source vocabulary | Source lines |
| --- | --- | --- |
| Reward interfaces | Barrows, CoX, ToB, ToA, Fishing Trawler, Lunar Chest, Fortis Colosseum, Kingdom of Miscellania, Drift Net | 829–955 |
| Doom claim | Doom of Mokhaiotl | 342, 1006 |
| Region chests | 19 exact names, including Brimstone, Crystal, Larran's, Elven Crystal and the newer key chests | 204–227; emitted 1037–1049 |
| Shades | 25 Bronze/Steel/Black/Silver/Gold key and trim combinations | 239–264; emitted 1344 |
| H.A.M. storeroom | Four exact key-based chest names | 1097 |
| Birdhouses | Nine exact wood-type labels | 280–288; emitted 1174 |
| Local gathering/processing | Herbiboar, Zombie Pirate's Locker, Golem Crafting, seed packs and bird nests | 1075, 1087, 1350–1354, 1631, 1640 |
| Salvage/tarnished processing | Eight salvage tiers, nine tarnished item names, Vale offerings, Dirty arrowtips, Rubium geode | 1060–1064, 1182–1217, 1254–1286 |
| Clues | Beginner, Easy, Medium, Hard, Elite and Master reward interfaces | 1123–1150 |
| Named minigame rewards | Tempoross, GOTR, Wintertodt, Unsired, Barbarian Assault, Mahogany Homes, Hallowed Sack, Spoils of war | 1223–1248, 1374–1409 |
| Containers | 21 exact item-definition names, plus Casket, the three gem-bag vendors, and Volcanic Mine ore packs | 1361–1412 |
| Hunter sacks | Five exact tier names | 1415–1433 |

**Excluded deliberately:** `Loot Chest` is PvP loot-key contents even though core labels it EVENT
(line 975). PLAYER, PICKPOCKET and UNKNOWN `LootReceived` types remain excluded, as do unknown
EVENT names. The API does not authenticate the producer of an event: another plugin could reuse a
known label, so the allowlist is a vocabulary boundary, not a security provenance guarantee.

Collection additions use the game's enabled chat or popup notification mode. Local pet triggers
can be named only with corroborating catalog pet evidence. A trigger without such evidence is
simply **Pet**. Neither path reads old collection slots or proves complete reward coverage when
the necessary core observer or game notification setting is disabled.

## Drop Luck

[Drop Luck](https://github.com/plbolduc/osrs-map-drop-luck/blob/master/docs/features.md) owns the
counter, odds, task attribution and saved log. Companion can receive two totals on the
[local bridge](https://github.com/plbolduc/osrs-map-drop-luck/blob/master/docs/companion-bridge.md).
It picks the reading allowed by the player’s sharing choices and keeps collection metadata
local when trimming the snapshot. See [network and storage](network.md#storage).

A heartbeat carries no milestone. Only the observer above announces a group reward.
This keeps a single announcement even with both plugins running.

## Validation and limits

- The unit suite drives the observer, the outbox and the relay paths with definition-only fake
  clients; the current counts are in [Live checks](live-checks.md).
- The map's browser story runs harness clients against a local map and checks the same wire
  shape, including retries after a withheld acknowledgement and deduplication; its latest result
  is in Live checks too.

The terminal `settledReward` fixture begins after the observer's settling boundary. It proves the
real outbox/serialization/relay/browser contract, while JUnit separately drives actual observer
callbacks and production subscriptions using definition-only fake clients. No test opens a real
account, profile or game. These fixtures do not prove runtime game-event completeness, cache
availability after a future game update, or accuracy of every source's underlying reward script.
