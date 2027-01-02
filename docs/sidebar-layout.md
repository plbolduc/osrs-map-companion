# The sidebar says its status first and puts one action in front

Status: **built**, on the branch of the same name. This is item 11 of a review of every surface
the map and this plugin draw; the whole review, its method and its other ten items are
`docs/plan-compact-pass.md` in `osrs-stars-map`, on the branch of the same name. The proposal is
kept below as it was written, under *The proposal*; what changed on the way comes first.

## As built

The real `MapCompanionPanel`, both sides of the change, wired through the harness's own
collaborators and painted with RuneLite 1.12.39's `RuneLiteLAF` into the 225px column — not a
transcription this time. The paired state is the proposal's: a destination with the hop setting
on, a meetup, a death seven minutes ago, 1,300 kills dry on a 1/512 drop, name and death spot
switched off, two remembered groups.

| | Before | After |
| --- | --- | --- |
| Paired, busy | ![](mockups/built-sidebar-before-busy.jpg) | ![](mockups/built-sidebar-after-busy.jpg) |
| Paired, nothing from the map | ![](mockups/built-sidebar-before-quiet.jpg) | ![](mockups/built-sidebar-after-quiet.jpg) |
| No group yet, with a kill log | ![](mockups/built-sidebar-before-fresh-log.jpg) | ![](mockups/built-sidebar-after-fresh-log.jpg) |
| A fresh install, nothing at all | ![](mockups/built-sidebar-before-fresh.jpg) | ![](mockups/built-sidebar-after-fresh.jpg) |

| State | Before | After |
| --- | --- | --- |
| Paired, busy, hop on | 545px | 457px |
| Paired, busy, hop off (the default) | 519px | 457px |
| Paired, nothing from the map | 453px | 301px |
| No group yet, with a kill log | 342px | 296px |
| A fresh install, nothing at all | 277px | 204px |

The transcription the proposal was drawn from held up: its "before" measured 544px for the busy
state, and the real panel measures 545. Its fresh install had a kill log in it, which is the
second-to-last row here; the last is what somebody who has only just installed it sees. Hop and
Dismiss sharing a row inside the destination's card is why the after costs the same with the hop
setting on or off; before, Hop was one more full-width button at the foot.

The renderer is `docs/review-evidence/compact-pass-2026-09-25/plugin/RealPanelShot.java` in
`osrs-stars-map`, beside the transcription it replaces, with how to run it against either side of
the change.

## Where the plan was wrong

- **How dry is three lines, not two.** The mock's *Draconic visage · 2.5× the rate* fitted; the
  first real item tried, *Mystic robe bottom (dark) · 2.5× the rate*, broke before "rate" at the
  195px the card leaves for text. So the item has a line to itself, then *2.5× the rate · 8% still
  waiting* — the multiple still never without the share — then *1,300 observed kills at 1/512*.
  `LootLog.driest()` returns the numbers as a value for this, and the one-line `driestLine()` it
  replaces is gone rather than kept with no caller. The busy state is 457px rather than the mock's
  441 and the unpaired one 296 rather than 283, and about 12px of each is that third line. Both
  sides of the table carry the same item, so it compares like with like.
- **Two words each, everywhere they are named.** *Leave group* and *Forget kill log* are short so
  they sit side by side, and the confirm dialog's button, the README, the Hub submission notes and
  `MemberSecretTest`'s assertion on the README now name them as they are printed. A button a
  document calls something else is a button a reader cannot find.
- **The remembered groups are a menu even before a group.** With groups remembered and none
  joined, the button reads *Your groups ▾* rather than *Switch ▾*, because there is nothing to
  switch from yet. The README said switching back was one press; it is one pick from a menu now,
  and says so.
- **The sharing line says "the line", not "the sentence".** The README and the Hub notes both
  described a sentence listing every kind; they now describe the count, what is switched off, and
  the full list on hover.

## The proposal

### The complaint

`MapCompanionPanel`'s own docblock calls **Open the map** "the one button that matters", and
the panel draws it after everything else: below the status lines, the join field, the list of
remembered groups, and then as the first of up to seven identical full-width buttons
(`syncButtons`, `MapCompanionPanel.java:608`). The status is a sentence beside a dot; what is
being sent is a sixteen-item sentence in 11px grey; a destination, a meetup, a dry streak and a
death are four loose lines, while the two buttons that act on the destination — **Hop to world
302** and **Dismiss** — are five rows further down among the ones that erase things.

### What it said

| | Before | After |
| --- | --- | --- |
| Paired, with a destination, a meetup, a death and a dry streak | ![](mockups/compact-plugin-before-paired.jpg) | ![](mockups/compact-plugin-after-paired.jpg) |
| A fresh install, no group | ![](mockups/compact-plugin-before-fresh.jpg) | ![](mockups/compact-plugin-after-fresh.jpg) |

- **A status card first.** The dot, *Connected · KQX 482*, and *Sharing all 16 kinds of data*
  with **Show what's sent** beside it. The sixteen names move to that line's tooltip and to the
  window the button opens, which prints the snapshot itself; when something is switched off the
  line names what — *Sharing 14 of 16 · not name, death spot* — which says more than the full
  list did, because the full list is the default.
- **Open the map** as the one filled button, in `ColorScheme.BRAND_ORANGE`.
- **What the map asked for**, as cards, each holding its own action: the destination with **Hop
  to W302** and **Dismiss**, the meetup, the death.
- **How dry** in two lines with separators — *Draconic visage · 2.5× the rate* over *12,400
  kills at 1/5,000 · 8% still waiting* — rather than one line with `12400` and `1/5000`.
- **Group**: **Copy invite** and **Switch ▾**, the remembered codes as a menu instead of a
  column of buttons. Once paired, the join field folds behind *Join another group*, since
  `buildJoinBlock`'s docblock already says it is used twice.
- **Leave group** and **Forget kill log** side by side at the foot, quiet, because both erase
  something and neither is a thing a player does every session.

The panel title is dropped in the mock, because RuneLite's sidebar tab already names the
plugin; keeping it costs one row. Measured in the 225px column: 544px becomes 441 paired, and
321 becomes 283 on a fresh install.

### How the pictures were made

A Swing sidebar has no DOM to rewrite, so the "before" is `MapCompanionPanel`'s constructor
transcribed component for component — the same BoxLayout, the 8px gaps, the font sizes, the
colours, the 195px wrapped-label width, the button grid — beside the proposal, both painted with
RuneLite 1.12.39's own `RuneLiteLAF` and RuneScape fonts under `xvfb-run`. The renderer is
`docs/review-evidence/compact-pass-2026-09-25/plugin/PanelShot.java` in `osrs-stars-map`. The
state it fills in is written by hand, so the "before" is a transcription rather than a
photograph of a running client: worth one look in a real client before anything is built.

### Not in this proposal

- **Group names.** The remembered list shows codes (`● KQX 482`, `PLM 931`) because codes are
  all this installation stores; the map knows each group's name. Sending the name down with the
  snapshot reply would let the menu say *Sunday raids*. That is a relay field, not layout.
  *Built after, and described in* **Group names, built after** *below.*
- **The network behaviour.** Nothing here changes what is sent, when, or to whom; the README's
  *Network disclosure* stays exactly as written.

## Group names, built after

The menu under **Switch** says each group's name beside its code now:

![](mockups/built-sidebar-menu.jpg)

- **The map sends it.** `groupName` rides on the reply to every accepted post, beside
  `memberSecret`, and only on an accepted one — a stranger and a removed member are refused before
  it is read, and a legacy group has no name to send. It is repeated rather than sent once so a
  rename reaches somebody who was offline when it happened.
- **The plugin keeps the last one.** Filed on the game tick under the code the post was made under,
  as the secret is, and written only when it differs: it arrives every couple of seconds, and every
  config write raises a `ConfigChanged`. Absent means *keep what you have*. The names are bounded by
  the remembered list, and forgetting or leaving a group forgets its name.
- **It is shown as words.** A Swing menu item renders any text starting with `<html>` as markup,
  and a name is whatever the group's owner typed on the map, so each row is built with Swing's
  `html.disable` switch set before its text. `GroupNameTest` checks a plain item *would* have
  built markup from the same words, so the test fails if the switch stops being what prevents it.
- **The menu opens into the sidebar.** Names made it wider than the button, and hung from the
  button's left edge it ran off the sidebar's right side; it hangs from the right edge now.
- **An adopted legacy group** is named after its own code until its owner renames it, and says its
  code once rather than twice.

The picture is the real panel with its own Switch menu pressed open, painted by
`RealPanelShot.java` in `osrs-stars-map`'s evidence folder; `lib/plugin-contract.test.ts` there
checks that the route sends the key under the name `RelayResponse` declares.

## One loud button, the group's name, and times people use

Status: **built**, on `claude/ui-polish-suggestions-o0hn85` here and in `osrs-stars-map`. It is the
one item for this plugin in a polish pass over both; the pass and its other fifteen items are
`docs/plan-ui-polish-pass.md` in `osrs-stars-map`.

| | Before | After |
| --- | --- | --- |
| Paired, busy: a destination, a meetup tomorrow on W444, a death seven minutes ago | ![](mockups/polish-sidebar-before-busy.jpg) | ![](mockups/polish-sidebar-after-busy.jpg) |
| No group yet | ![](mockups/polish-sidebar-before-fresh.jpg) | ![](mockups/polish-sidebar-after-fresh.jpg) |

| State | Before | As mocked | As built |
| --- | --- | --- | --- |
| Paired, busy | 457px | 473px | 473px |
| No group yet | 204px | 191px | 191px |

- **One loud button.** *Copy invite* and *Switch ▾* were at the default font, as large as **Open
  the map**, so its colour was all that marked it as the one to press. They are small buttons now,
  like every other button that is not it.
- **The group's name on the status line.** *Connected · Sunday raids* once the map has sent a name,
  the code as the line's tooltip, and the code on the line for a group the map has not named. The
  Switch menu still prints both.
- **Meetup times people use.** *Meetup in 1560m* is *Meetup tomorrow 6:42 AM · W444*: minutes under
  an hour and hours and minutes under twelve, as the map's own meetup card counts down, then a day
  and a clock in the player's zone — *today*, *tomorrow*, a weekday within the week and a date past
  it. The world is the one the directive already carried.
- **A death in plain words.** *Died 7m ago at 3222, 3218* in red is *You died 7m ago* in the card's
  ordinary ink, the tile in the tooltip, and **Show on map**, which opens `/map?p=x,y,plane` — the map's
  own grammar for a pinned tile and floor — so its card offers the way back. It is offered whether or not the
  death spot is shared: the tile goes only in the address of the page the press opens, and the
  button's tooltip says so when sharing is off. The heading over the three cards is *Now*, because
  the death is this client's own observation and *From the map* named only two of them.
- **Unpaired, said once.** *Not paired — paste an invite into Join in the sidebar* sat directly
  above the field it pointed at. The status says *Not paired*, and the field says *Invite link or
  code* until something is typed in it.

### Where the plan was wrong

- **The floor.** The mock's tooltip read *3222, 3218, floor 0* for every death. The line now says
  *on floor 1* only when the tile is upstairs, and the tooltip *3222, 3218 (floor 1)*, which is
  what the map's own panel says about the same death.
- **The clock.** The mock wrote *h:mm a* for everybody. The clock follows the player's locale
  between twelve and twenty-four hours, but from a plain pattern rather than the locale's own:
  Java's English short time puts a narrow no-break space before *AM* on a current JDK, and the
  sidebar's font would draw it as a box. `SidebarWordsTest` checks the characters.
- **Later today, and more than a week out.** The mock knew *tomorrow* and weekdays. A meetup twelve
  hours off can be later the same day, which says *today*, and a weekday past six days could be
  either of two weeks, so that is a date.

The pictures are the real panel painted with RuneLite 1.12.39's look and feel, by
`docs/review-evidence/ui-polish-2026-09-30/plugin/PolishShot.java` in `osrs-stars-map`; the
*before* column is the same renderer run on the parent commit.

## Overview and grouped sharing, 11 October 2026

Status: **built**. Overview holds Now, Drop luck — which replaced How dry while this was being
built — and group actions; Sharing holds the existing individual opt-ins behind four group
shortcuts. The connection field sits above both
views when needed. Advanced holds the map address, the snapshot preview and the reset actions.

| Overview | Sharing | Customise | In the client | Advanced |
| --- | --- | --- | --- | --- |
| ![](mockups/sharing-sidebar-overview.png) | ![](mockups/sharing-sidebar-sharing.png) | ![](mockups/sharing-sidebar-presence.png) | ![](mockups/sharing-sidebar-client.png) | ![](mockups/sharing-sidebar-advanced.png) |

The pictures were painted again on 12 October 2026, after Drop luck and the world-map settings
landed; the first set still showed How dry, which made it look as though the plugin had not
changed when the website did.

**A group is a shortcut, not a saved permission.** Selecting it enables only the fields it lists
today, by writing their existing setting keys. A new field in a future version still starts off.
An empty group shows Off, a full group shows All N selected, and a partial group shows a native
dash with N of M selected. Pressing a partial group's checkbox selects its remaining fields;
pressing a full group's checkbox clears them. Customise only opens the individual choices.
The one press at Connect, below, is these shortcuts run once with every group ticked.
Switching tabs preserves both choices and open sections. Hidden Sharing does not reserve its
expanded height in Overview.

Map presence has position/world, activity and account type. Progress and travel has seven
choices, Tasks and timers seven, and Loot and milestones four. Character name and death location
remain separate opt-ins, with the alias in their own fold. Client actions remain separate too;
no sharing group enables destinations, notifications or hopping. Pet and collection additions
still depend on the existing notable-reward switch, explained inside Customise rather than
enabled implicitly. All defaults and native per-setting warning metadata are unchanged.

**Show what's sent stays available under Advanced.** It still uses the actual snapshot builder;
removing its daily button does not remove the way to check what is shared. The first Connect
disclosure still precedes every request to a new server. Choosing data never approves a server
and never repeats the sidebar's IP dialog. The default address remains `https://osrs-map.com`,
with no explanatory line beneath its field.

The photographs paint the real Java panel with RuneLite 1.13.1's own FlatLaf and font at 225px
wide, with PNGs at 2x. Native controls fit in all twelve inspected states: fresh, Overview,
Sharing closed, each of the four Customise sections, name/death, all selected, Advanced, and
busy Overview with and without the manual hop opt-in. These use synthetic local state, with no
game login or connection. Heights include the status and map button:

| State | Height |
| --- | --- |
| Fresh Overview | 221px |
| Paired Overview with Drop luck and group actions | 510px |
| Sharing closed | 430px |
| Map presence Customise | 513px |
| Progress or tasks Customise | 617px |
| Loot Customise | 575px |
| Name and death location open | 516px |
| In the client open | 586px |
| Overview with Advanced open | 608px |
| Busy Overview, destination/meetup/death | 688px |

Drop luck is what made Overview taller: How dry was three lines, and the card that replaced it
shows the monster being killed, its rated drops and the odds on the next hundred kills. Every
other state measures what it did.

The panel is painted today by `docs/review-evidence/sidebar-polish-2026-10-29/SidebarPolishShot.java`,
with the quiet logger in `docs/review-evidence/sharing-sidebar-2026-10-11/`; its `fresh`, `home`
and `settings` scenes paint this part of the sidebar as it is now, and its docblock says how to run
it.

The full Java 11 build passes 341 tests in 56 classes. The added interaction checks cover group
scope, partial selection, external settings changes, tab sizing/state retention, and the
separation between data preferences and connection consent. Existing warning and snapshot
privacy tests still pass. This verifies the native UI and its configuration behaviour; the
logged-in smoke test and Plugin Hub review remain the release checks in the submission guide.

## The Stars tab, 11 October 2026

A third view beside Overview and Sharing: the map's own star list, grouped by landing site with
the worlds underneath and favourites first, filtered with the website's meanings. Expansion and
the selected world belong to this sidebar; filters and favourite sites follow the reader's
paired browser while **Sync filters with website** is on. Mining level and skill total filter
the list here and are never sent for it. Only **Pin destination** and the opt-in **Hop to
world** act, and both only from a press.

**Where the first build was wrong.** It rendered shifted right by half a column with every line
cut off at the right-hand edge, the tier picker reading "…", and the world rows clipped to their
first two columns. BoxLayout lines children up by their alignment point, and the filter row and
site cards were centred among left-aligned labels. Every child of the tab's stacks is now
left-aligned and as wide as the column, the tier picker keeps the width its longest value
needs, and a world row lays its four columns out as components rather than as an HTML table.

Painted the same way as the views above, from the website's own projection of a fixed set of
calls (`src/test/resources/companion-stars.sample.json`). Heights include the status and map
button:

| State | Height |
| --- | --- |
| The list, collapsed | 574px |
| Rimmington mine open, W330 selected | 648px |
| W330 pinned, hopping on | 648px |
| More filters open, a favourite with no star | 786px |

`SidebarPolishShot`'s `stars` scenes paint this tab today, from the same fixture.

## On the game's world map, 12 October 2026

Status: **built**. What the plugin draws on the world map is one picture, `MapPin`: a friend in
their disc's colour with their initials, the same friend faded once they have been quiet for
thirty seconds, the destination in the map's amber with a dot for a place that has no letter, a
route's steps by number, the next meetup marked M, and the player's boat in the gold rim of what
is theirs.

![](mockups/world-map-pins.png)

**A pin while its place is in view, its head on the edge while it is not** (under the top row).
A point that vanished when the map was panned away said nothing about which way to go, which is
the one thing a destination or a friend somewhere else is for. RuneLite's Party and clue plugins
make the same choice with the same API, so the edge reads the way a player already knows.

**Held at the edge, the head points and the amber one says what it is.** The edge used to hold a
bare disc: a *1* on the left border for a step to the left and for one the map had only just
scrolled past, and a number the reader had to open the sidebar to read. The head now turns its
point the way the place lies — straight out through the edge, and between the two in a corner —
and the pin the player asked about has its words beside it on the side away from the edge: the
step being walked, *Use Catherby tablet*; the destination's name when no step leads; the meetup's
title; a farm run's next stop. A friend's head points and says nothing more, because its letters
are the name and a group can be twenty-five heads. RuneLite tells a point that it is held and not
where, so `MapEdge` works the place out again from the map's centre, zoom and widget, the three
things the overlay itself reads. The words go as soon as the place is back under the head:
RuneLite lets go of a held point only once it is one and a half pictures inside the edge, and a
picture as wide as a label would have held a place in plain view at the border.

**One shape in two rims.** A pin is its head drawn out to a point on the tile, in a light rim
inside a dark one, over a small shadow where the tip stands. It was a disc with a black triangle
under it and one thin black edge, which sank into the map's dark ground and read as two marks.
The game rings its own map icons light for the same reason: the map is every colour a member's
disc can be, and an edge that is both light and dark shows on all of it.

**Drawn, not loaded**, for the reason the destination's dot always was: a bundled PNG is one more
artifact for a reviewer. The colours are the website's palette, so a friend is one colour on the
map, in its panel and here. A quiet friend's pin fades whole, rims and point with the head.

**Settings.** *Show my group on the world map* starts off and is the only thing that asks the map
for anybody's position. *Point the game's arrow at a destination* starts on, and only acts on a
destination the reader already chose to receive or pinned; it never replaces an arrow the game or
another plugin set. Both are in **In the client** above.

The picture is the real `MapPin` at three times its size on the world map's parchment colour,
from `docs/review-evidence/world-map-2026-11-11/PinShot.java`; compile it beside the plugin's own
classes (`build/classes/java/main`) and the harness classpath above. A running client is still the
check for where the pins sit among the game's own icons, and is in the submission guide's list.

## The one press at Connect

Status: **built**, on `claude/where-to-go`, step 9d of `docs/plan-where-to-go-for-a-task.md` in
`osrs-stars-map`, and not yet seen in a real client. Every setting still starts off; the press is
the opt-in.

After a first Connect to a map, a card under the connecting line, *Choose what to
share*, with one short row per choice:

- the four groups as bold checkboxes, all ticked; the loot row reads *Loot and milestones · kept
  two weeks*. A partial group shows the dash.
- *Character name*, ticked, and *Where you died*, not.
- *Drawn in this client*: *Show map destinations* and *Group on the world map*, ticked, and under
  them *Opens one connection while you're logged in.*
- *▸ What each one sends*, a fold holding each row's name over what it sends: the groups' fields in
  the Sharing tab's words, *Position and world · Training and idle time · Account type*, naming only
  what is ticked so it always says what the press will send; *Your group keeps the last two
  weeks.* under the loot fields; and the receive stream in full.
- *Sent to osrs-map.com while you're logged in; your group sees it.*, then **Share what's ticked**
  across the card, and *Customise* and *Not now* as links. Customise shows a checkbox per field
  under each row, with the two-weeks line under *Notable drops and levels*; it reads *Fewer
  details* while open.

Ticking anything in the card, Customise and Not now write nothing. The press writes the ticked
settings that are off, the way a group's checkbox does, then folds the card; the status card's
sharing line is the answer. The card follows only a Connect that showed the notice and only while
every choice it offers is still off, and it is never remembered, so an update or a restart never
brings it back. Leaving the group takes it away.

At 225px the card is 443px tall with the fold closed, so the press is in reach without scrolling;
953px with *What each one sends* open and 1,015px with Customise. `SidebarPolishShot`'s `connect`
scene paints the card closed, pointed at a port nothing listens on.

## Sharing by group, 2 November 2026

Status: **replaced** on 27 December 2026 by *Sharing in one place* at the end of this page: RuneLite's
list has no switches now, and nothing keeps any in step. It was built, after the design below was
written down: the switches in RuneLite's list and what keeps them in step, the six switches in Settings and the step after Connect, the client
settings' names, and the status card's line, each in a commit of its own. Asked on 1 November
whether the plugin had too many settings and whether sharing should simply be by group, with less
granularity, the owner said yes.

RuneLite's list for the plugin showed 39 settings: 26 about sharing, in four sections with a name
and a death among them, and 13 about what this client draws. Settings drew the same 26, one checkbox
each under a shortcut per group, and the step after Connect offered a box per field under
*Customise*. Two pairs read as the same thing — *Quest completion* beside *Full quest progress*, and
*Travel unlocks*, which is the items you carry, beside *Permanent travel unlocks and house* — and the
sidebar, RuneLite's list and the README often called one setting by three names.

### Six switches

Sharing is six switches, in this order wherever it is drawn: Settings, the step after Connect and
RuneLite's list.

- **Character name**, with *Name to show instead* under it while it is off.
- **Map presence**: *Position and world*, *Training and idle time* and *Account type*. It is the
  live-position switch, since training and the badge only ever show on your own dot.
- **Progress and travel**: the eight fields routes are ranked by.
- **Tasks and timers**: the eight tasks and observed timers.
- **Loot and milestones · kept two weeks**: the four kill, drop and announcement fields.
- **Where you died**.

A group's switch turns every field in it on, or every field off. No box is drawn per field any more,
in Settings or in the step, whose *Customise* has nothing left to open and goes; *Not now* stays.
*What each one sends*, a fold under the switches in both, still names every field in the sidebar's
words, and each switch's tooltip says what each of its fields sends, so the disclosure is as complete
as it was. RuneLite's list goes from 39 settings to 20. The 13 client settings stay as they are: they
send nothing, and that many is ordinary for a RuneLite plugin.

### What is sent does not change

The 23 fields under the four groups stay settings of their own, under the keys they always had, and
stay what `SnapshotBuilder` and the readers read: a switch is never a permission of its own, only a
way of writing fields. RuneLite's list hides them (`hidden = true`) and the sidebar no longer draws
them one by one, so the wire, the map and every test of what is sent are untouched. All but
*Position and world* have since stopped being declared at all: they are read by key, under the same
keys, and Reset turns them off in the plugin. The one press after Connect still writes exactly
the fields it names, and every one of them still starts off.

### A group shows as on only when all of it is

A player who ticked some fields of a group before this keeps exactly those. The group's switch shows
off — in Settings with the dash a partial group already had — and Settings names what is on under
it, *Partly shared: Slayer task, Clue step*, rather than hiding it. Pressing the switch turns all of
the group on, as pressing any switch that is off does, and pressing it again turns all of it off.
Nothing is shared that the player did not choose, and nothing they chose is dropped by an update.

### A stored switch for RuneLite's list

RuneLite draws a box from a stored value, so each group's switch is a setting of its own —
`shareMapPresence`, `shareProgressAndTravel`, `shareTasksAndTimers` and `shareLootAndMilestones` — in
a *What you share* section with *Character name*, *Name to show instead* and *Where you died*.
`SharingGroups` keeps each switch in step with its fields in both directions, from the plugin's
`ConfigChanged`:

- **A switch written**, by a press in RuneLite's list, writes each of its fields that differs from it.
- **A field written**, by Settings, the step after Connect or a switch's own fan-out, turns its switch
  off when the field goes off, and on when the field goes on and is the last of its group to.

A field going on never turns its switch off, which is what lets a switch's fan-out finish, and the
sidebar and the step write fields only. So nothing loops: a fan-out writes only the fields that
differ, each of their events finds the switch already agreeing, and a switch written because of a
field agrees with its fields, so its own event writes nothing.

**Which way wins is the newer press.** While the plugin runs, that is whichever was written. At a
start it cannot see the order, so it goes by what it can see:

- **The first start of this version** on a RuneLite profile writes each switch from its fields — on
  only when every field is — and never writes a field. The fields are the player's own choices from
  before switches existed, and a switch written from them only describes what is already shared. A
  marker, `sharingGroups`, then says the profile has been read. It is not one of RuneLite's settings,
  so RuneLite never writes a default for it and *Reset* leaves it alone.
- **Every later start**, and every change of RuneLite profile, finds a switch that disagrees with its
  fields only when it was pressed while the plugin was not listening — RuneLite's list shows a
  disabled plugin's settings too — so the switch wins and its fields are written. Off over a partly
  shared group agrees with its fields and changes nothing.

The fields winning every time would have been simpler and wrong once: a group switched off in
RuneLite's list while the plugin was disabled would come back on at the next start, and be shared. A
switch's event on a profile not yet read is ignored for the same reason, because RuneLite writes every
setting's default into a profile when it loads one, and so is a switch being unset, which *Reset*
does on its way to writing the default; the start that reads the profile decides.

### One name for each setting

The sidebar's words win, since the website cites them, and they are written wherever a setting is
named: Settings, the step after Connect, RuneLite's list, the README's *What you share*,
`docs/network.md` and the reviewer notes. *Travel unlocks*, the items you carry, is *Carried travel
items*, so it no longer reads like the permanent unlocks beside it; *Quest completion* is *Travel
quest completion*; *Drops and levels as they happen* is *Notable drops and levels*. The client
settings take their sidebar names too, *Show map destinations* becoming *Destinations and meetups*
because it also brings the meetups, and *In the client* is *In RuneLite* in all three places, with a
line at the foot of its fold saying that the two keys and the reminder's minutes are in RuneLite's
own settings for the plugin.

### What the status card says

*Sharing 24 character fields* named nothing, and its tooltip was one line wider than the screen in
words Settings did not use. The status card's second line speaks in the switches: *Sharing
everything*; *Sharing all but where you died* when one or two are off; the one or two that are on
when only those are; *Sharing 3 of 6 choices* otherwise; and *part of tasks and timers* for a group
partly shared. Its tooltip gives each switch a line of its own, wrapped to fit: on, off, or the
fields that are on.

### As built

The six switches are drawn as the step's rows are, bold, with a line under a partly shared group that
starts under the switch's words; the loot row says *· kept two weeks* in Settings as in the step,
because a player who turns it on there is owed the same notice. The name box sits under *Character
name* now that its fold is gone, starting under the switch's words as a partly shared group's line
does, rather than at the page's edge. Painted at 225px with the review's renderers: Settings is 335px with
the switches the one press leaves on (359 before), and 409px with two groups partly shared and the
name box out, where the same state was 457 with *Name and death location* open; *What each one sends*
adds 316px when opened. The step after Connect is 532px closed and 1,054px with its fold open, as it
was, and 1,156px with *Customise* is gone with *Customise*. `SharingGroupsTest` proves the update on
a mixed group with the real snapshot builder.

## The way there, step by step

Status: **built**, on `claude/where-to-go`, and not yet seen in a real client. It is steps 5a to 5c
of `docs/plan-where-to-go-for-a-task.md` in `osrs-stars-map`.

- **Under the destination's name**, when the map sent a route: the way being followed and
  about how long it takes, then its steps in the card's own words. With one way, its name is left out
  where the first step already says it, so *About 15s* sits over *Cast Lumbridge Home Teleport*,
  while a voyage keeps *Docking point · about 7m* over its walk to the boat. The steps are
  numbered as the website numbers them, each with the detail and notes the card prints under it.
  The numbers stand in a column of their own, 14px and right-aligned, as the website's journey row
  puts them, and a wrapped title and the lines under it start under the title's first letter.
- **The ways**, when the map offered more than one, are a strip of chips over the steps, one for
  every way and the one being followed among them, so they are compared and picked in one place.
  A chip is drawn as the website draws its own: the picture of what the way makes you use, the
  ring or the tablet, a boat for a voyage and a boot for a walk, then its name. The name is the
  map's `face` for the way, where a teleport lands or what a ride is dialled to, *Ferox Enclave*
  on a ring of dueling's chip, and the way's label where the map sends none. The chosen chip is
  filled with the website's orange, and a press on another shows that way's steps instead. The
  order is the map's and never follows the choice, the ways the account cannot take yet last with
  their pictures faded, so a press changes which chip is filled and moves nothing under the
  pointer. The line under the strip is the chosen way's time and how much more than the
  best it takes, *About 25s · 10s more than best*. The best way's line is its time alone: *best* is
  in its chip's tip, beside the way's whole label, *Lumbridge Home Teleport · about 15s · best*. A
  way not open yet still shows its steps when pressed, under *You can't take this way yet.* on a
  line of its own in the refusal pink. The strip starts a new row before a chip would pass the
  card's edge, and a name wider than the card is cut to it, with the whole name in the tip. A
  route with one way, a run's leg and an arrival show no strip.
- **A teleport step's picture** sits between its number and its words: the item's sprite or the
  spell's icon, at 16px, as the card's sprite for that row. The map sends the game's id for it and
  the client's own cache draws it; a walk, a ride, or a teleport the map has no id for stays words
  alone, and keeps the picture's place once any step of the way has one, so the words start at one x.
- **Beside the destination's name**, when a Route pressed here made it, is the picture the row that
  asked drew: the clue's scroll, a search row's sprite or world-map icon, a friend's disc as the
  world map draws them, at 16px. It stays with that press's answer, so a destination the map sends
  has none, and it is never sent: the request is built from the id, the clue and the tile alone.
- **The current step** has its number in bold amber, the colour its pin has on the world map, and
  its title bold and white. A step behind it goes grey and keeps only its title, its picture faded as
  its pin is, so what is done stops pushing the step being walked down the card. ▸ and ▾ open folds
  and mark nothing else. The step moves on when you stand within four tiles of where it ends, on its
  floor. Inside a raid's rooms nothing moves, because the tile there is not a place.
- **On arrival** the card changes shape rather than greying a route still drawn: the strip, the
  way and its steps go, and one amber line, *Arrived*, takes the way line's place. Reroute and
  Dismiss stay, Reroute because an arrival read wrongly still needs its way out. A run's leg goes
  whole, since the stop it led to already says *You're here*.
- **Reroute** sits beside **Dismiss**, and plans again from where you stand. While the answer is
  on its way the card says *Planning from where you stand…*, and a refusal is one sentence under
  the steps, in the refusal pink. A way picked over the best is kept through a Reroute while its
  first step is still the current one, where the answer still offers that way and the account can
  take it: a player who picked the ring because the home teleport was cooling down, and rerouted
  before leaving, keeps the ring. One who has already travelled gets the best way from where they
  now stand, and a new destination always starts on its best way. The pick is matched by the
  way's id, since a new answer is free to reorder its ways.
  A route ranked from no position says so above the steps. A destination with no
  way yet, a star pinned on Stars whose way has not landed or a place the map sent bare, has
  **Route** in Reroute's cell instead: it asks by the destination's own tile, as a star's Route
  does, so the card that shows a place can always lead there.
- **On the world map** each step's end has a pin with the step's number. The current one is amber
  and holds the map's edge, the ones behind it fade, and the last step leaves the destination's
  own pin uncovered. The game's arrow points at the current step's end once it is loaded.
  The destination's own pin holds the edge beside the current step's, so a player panned away sees
  where to go now and where the route ends, each head naming itself. Where the two heads would lie
  over each other, as they do when the step heads the same way as the place, the destination draws
  nothing until they part: a covered label says neither.
- **Follow**, beside Reroute, shows the step you're on in the box over the game and, while the
  Shortest Path plugin is running, has it draw each walking step as you reach it; it reads **Pause**
  while following, the word a run's card and the *Follow and pause key* use for the same act, and
  its tip says the path Shortest Path drew is cleared. It is offered wherever following shows
  either, so a route somebody sends reaches the box without Shortest Path, and one pressed here can
  take the box down. A line under the steps says when Shortest Path is drawing one, *Shortest Path
  is drawing the walk for step 2.*, so its line on the ground is never taken for this plugin's.
  Between walks it says nothing: see *What the cards said twice*.
  Reroute follows too, being your own press; a destination that merely arrives never does.

### Search, at the top of Overview

Step 6 of the same plan. A box at the top of Overview while connected, as the drop-luck list's own
box is drawn, and under it up to eight places in the website's order, each with the website's
grey line, *Bank · 2nd floor*, and the effort it measured at the right edge of its name's line,
*~40t*, so the rows' distances end on one edge and are compared by looking down it. A row the map
measured no distance for has none, and its name keeps the whole width. An item's sources carry the
website's *Sold at* or *Dropped by* heading, and a name a partial query could mean is a row of its
own, *Item · dropped by 3*. A misspelling is one button, *Did you mean abyssal whip?*, which searches
for it. A pick plans the way and fills the destination's card, so the list folds once that answer
lands; typing or Enter opens it again. A refusal leaves the rows up, so the next one is a press
away. While any card's route plans, or inside the map's wait between two, the rows take no pick and
grey their names, as every Route button greys: a pick then would only be refused, and would replace
the other card's *Planning…*. One line under the box, above the rows, says *Searching…*, *Planning
the way there…* or the map's refusal with the row's name, *Al Kharid bank: …*.

### Route beside a clue, a death, a star and a meetup

Step 8. Each card under *Now* that names a place gains the way there, planned from where you stand:
**Route back** beside the death's *Show on map*, **Route** on the meetup's card, and a clue card,
*Hard clue* over *Coordinate · Route finds the dig spot*, whose Route appears when the step names a
tile. The tile itself is the line's tooltip, as the death's is: there is nowhere in the game to
type a pair of numbers, and Route already goes to the spot.
In Stars, Route sat beside *Pin destination* for a precise site, and an approximate one had **Open on
map** there instead. Since 13 November a press on a precise site's star is the pin and the question
at once (*One press on a star* below), and Route is only beside Unpin, for a pinned star with no
way. While the map answers the button reads *Planning…*, and a refusal is one line
under it in the refusal pink, in the map's own words when it gives them, as it does for a clue step
it cannot place.
The answer fills the destination's card, as a pick from Search does, and a star's is drawn under the
star on Stars too (see *Stars* under 29 October). The line a press writes under the destination's
name is written once, so it holds nothing that ages: a meetup's day and clock, *Today 7:52 PM*, with
no countdown; a search row's words without the distance it measured from where the search was
typed, since the way line gives the route's own; and for a star only its world, since a tier and a
time left go stale by the minute and Stars keeps the star's line live. While it is there, the death's,
the clue's and the meetup's button reads **Reroute**, as a friend's does, so the card above is not
offered again as new; Dismiss gives back their own word. Route back's answer has no line under its
name: the death card keeps the age counting, and an age written at the press sat above it, older.

Under the death, the card says how long its gravestone has left, *Gravestone · 8m left*, over a
thin orange bar that is full at the first reading and drains, as RuneLite's Time Tracking draws one.
The where-to-go plan in `osrs-stars-map` (§ 5.4) left a timer out because a figure would be a
guess: how long a stone stands varies. This one is not a figure worked out here but the game's own
timer, `GRAVESTONE_DURATION`, which counts game ticks as the game's HUD script reads it. It shows
only while `GRAVESTONE_VISIBLE` says a stone stands, the session has settled, the timer reads no
more than the fifteen minutes the game itself prints, and the stone appeared after the death the
card is about; otherwise the card says only how long ago, as before. Nothing about it is sent.

### Friends and meetups under Group

Step 9, from `plan-companion-social.md`. Under the Group heading, one card per other member: their
disc as the world map draws it, their map colour with their initials, so two friends of one colour
are told apart by their letters, and presence as a dot in its corner, never as words; *W302 · near
Lumbridge Castle · Near you*, the world first so it sits in one place down the rows, and green
while you are on it, as a meetup's is; their newest news, *Woodcutting 80 · 5m ago*; then **Route**
and **Show on map** for a friend whose position the map draws. A friend who shares a world and no
place has the world alone, and one sharing neither is a name and a dot. Route
reads *Finding…* while their position is asked for, *Planning…*, then *Reroute*. A friend inside an
instance has no tile the map can plan to, so Route asks nothing and the row says *Cara is inside an
instance. Route works once they're out.* With the group
layer on, Show on map reads *On the map* and is not pressable.

Then *Meetups*: the next one whole, with its title, *Today 7:42 PM · in 1h 20m* — past twelve hours the day and
the clock alone, *Wednesday 8:59 PM*, as the line under *Now* counts, and from a quarter of an hour
before the start until it stops saying *now* the countdown in the map's amber, there as here, as the
map's own meetup card turns amber in the same window — *near Lumbridge Castle · W302*, the world
green while you are on it, as the game's friends list greens your own,
who answered as the website rolls it up — each answer somebody gave, its word, then those people's
discs with their initials, *Going* RO DA *Maybe* SU *Here* CA, starting a line of its own where the
card's edge comes, each disc's name in its tooltip — **Route**, and the four answers in a two-by-two grid with this member's own
filled, an answer pressed included while it is on its way: the pick ignores a press then rather than
greying, since a greyed button loses its fill. *On my way* is one of the four, and Route beside them tells nobody. Each meetup after
the next is one line, *▸ Wintertodt · Today 7:24 PM · W307*, that opens to the same card in place and
reads ▾ while open, as the website lists them; it is answered in the card, not from the line. *Now*
no longer carries a meetup of its own: the map's older single `event` is not read. **Meet here…** opens a form under the heading it sits on, above the meetups, and says what
became of the press there: a title, a day of the coming week, an hour and a minute in fives,
defaulting to half an hour from now, and **Make meetup**, which copies the link.
The week's meetups are taken only while *Destinations and meetups*
is on; while it is off, one grey line under the heading says why the section is empty and where the
setting is.

A friend's or a meetup's way fills Home's destination card, a tab away from the button, so when it
lands while Group is still the tab showing, the sidebar turns to Home once, with the card in view.
A refusal stays under the button that asked, a tab the player has moved to since is left as it is,
and a star's way stays on Stars, under the star.

`SidebarPolishShot`'s `group`, `meetup` and `route` scenes paint the real panel in these states at
225px with made-up names, and the README's `sidebar-group.png` is its `group` scene.

## Home, Group and Stars, with Settings behind a gear, 29 October 2026

Status: **built**, on `claude/sidebar-polish`, one commit per item. The review and the owner's
picks are `docs/plan-last-polish-pass.md` and its `plugin-findings.md` in `osrs-stars-map`; this
section says what each item changed here, in the order they landed. The sections above are kept as
they were written, so where they say *Overview* and *the Sharing tab*, read Home and Settings.

`docs/review-evidence/sidebar-polish-2026-10-29/SidebarPolishShot.java` paints the real panel in
every state below at 225px, against this branch or the commit before it; how to run it is in its
docblock.

### The structure

The tabs are **Home · Group · Stars**. Home is the search, *Now* and Drop luck. Group is the
friends, the meetups and the group's own buttons, and its tab counts the friends, *Group · 3*.
**Settings** is a page behind a gear on the status card, with an arrow back at its top: *What you
share*, then the **Advanced** fold with the map address, *Show what's sent*, *Leave group* and
*Forget kill log*. Advanced no longer hangs under every tab. Before a group is joined the tabs are
not drawn and Home is the page, because Group and Stars both ask the map as a member. The gear and
the arrow are drawn, not loaded, as the destination's dot is. On the busy state Home is 819px where
Overview was 1,243.

### Search

No type filter: eight rows already come sorted by kind, and the website's six chips need two rows
at 205px. Each row has the game's own icon beside it instead — the world map's for a bank, a ride, a
patch, a mine and, under *Sold at*, the general store's sign; the combat tab's for a monster; the
minimap's yellow dot, drawn, for a character; and an item's own sprite, by the `itemId` the map now
sends where its tables name one, or else by the item's exact name in the client's own price table.
The box is a plain field, so it can say *Search places, people, items* while empty, and item rows
have their own *Items* heading: they were drawn under the last source's, so *Bank filler* read as
one more counter under *Sold at*. Their line no longer starts *Item ·*, and each count says what it
counts, *Dropped by 3 monsters · sold in 1 shop*: a bare *Dropped by 3* sat under a heading listing
two monsters. A pick from them names the item on the destination's card, *For Abyssal whip*, since
the card takes the name of the monster or shop the route goes to. One letter in the box says *Type
one more letter.*, where it showed nothing.

### Before a group is joined

The status card says *Not connected* beside its dot, and nothing under it: the map's address was the
second line and *Character sharing paused* the third, about a connection that did not exist yet.
Then Open the map, and the code field with no heading over it, its placeholder *Paste your
connection code* and its tooltip saying where the code comes from; with a kill log, Drop luck
follows. A fresh install is 130px where it was 221. Since 26 December 2026 a line under *Not
connected* says what **Connect** is for: see *What a new player is told*.

Since `docs/plan-plugin-first.md` in `osrs-stars-map`, the one filled button says **Connect** here,
because it makes a group, and *Open the map* once there is one. A small *Have an invite?* heading
goes over the field, its placeholder *Paste an invite or code*, and **Paste** and **Join** under it:
the field is the other way in now, and the heading says which of the two a friend's message is for.

With an invite or a RuneLite code in the field, **Connect** joins it as Join would. Pasting a friend's
message and pressing the loud button is what an invited friend does first, and it made them a group
of their own and emptied the field the invite was in. The button still says *Connect*, as the
plugin-first plan has it, and its tooltip says *Join the group this invite is for*. A code alone
does not count, because its alphabet spells ordinary words; Join takes that. After Paste the field
shows the start of the message rather than the tail of the link's token.

Before a group, Paste itself joins what Connect would join from the field, an invite or a RuneLite
code: it filled the field and said *Found an invite to KQX 482. Press Join.*, and the press that
followed only confirmed it. Paste waits for Join in a group, where a stray press could move a player
out of it, and for a code alone, as Connect does.

While Connect or Join waits on the map, the status card says *Connecting…* beside an amber dot and
the line under the field is quiet; it said *Not connected* over a button reading *Connecting…*, and
the line said it again. A Connect that made no group says why on the card until the next press:
under the field it read as being about the invite. Join's refusals stay under the field, because
they are. Otherwise the dot is grey before a group, where the connection's own state coloured the
same *Not connected* amber at the login screen and grey in game.

### The step after Connect

It said *Waiting for the map* twice, once beside the dot and once under the field, and the tabs and
Home hung under the card. Now the status card says it once, nothing is drawn under the card while it
is up, and its intro is one line: *Ticked is what the map uses. Change any of it later in
Settings.* The one press, every field named, *What each one sends* and *kept two weeks* are as they
were. 738px to 544.

Since 2 November, while the step is up *Share what's ticked* is the page's one filled button, in the
orange, and *Open the map* waits above it under its own name, drawn plain rather than hidden: the
loudest thing on the page had invited a new player to the browser before choosing, where they would
appear sharing nothing. *Share what's ticked* or *Not now* closes the step and gives the orange back.

Its words were reworked the same day for a player reading them first on the Hub. The intro leads with
the fact a player weighs before sharing, *Your group sees what's ticked. Change it any time in
Settings.*, so the line over the press says only where it goes, *Sent to osrs-map.com while you're
logged in.* The drawing choices' line and the fold's last entry, *The connection to osrs-map.com*,
say what the connection brings and all it carries, the group's code, the member id and its key, in
place of *receive stream* and *member id* alone, and name the map it goes to. The card is 544px
closed and 1,078px with its fold open, from 532 and 1,054: naming the map takes the drawing choices'
line to a third line.

### Which map a button opens

*Show on map* opened the website on the death card and drew on the game's world map on a friend's.
Every button that opens the browser now says **Open website** — the death's, and an approximate
star site's, which said *Open on map* — and a friend's says **World map** (*Show on world map* does
not fit beside Route), *Hide on map* once pressed, and *On world map* while the whole group layer is
on. Since 26 December 2026 it is not there while that layer is on: see *A friend's row without a grey
button*.

Slayer's button beside Route says **Pin**. It said *World map*, but it makes the place this client's
destination, as a press on a star does on Stars: Home's card, the arrow and the world map's pin. A
friend's *World map* draws only that friend's dot, so the one word named two acts.

### The group's buttons

They were three loose rows under the meetups: *Meet here…*, *Copy invite*, and *▸ Join another
group*. *Meet here…* is now a link on the *Meetups* heading, which is drawn with or without a meetup
under it; *Copy invite* sits beside *Switch ▾*, which is always there; and *Join another group…* is
the menu's last row, under a rule, reading *Hide the code field* while the field is open. In a group
of one, which is how Connect starts every group, *Copy invite* sits instead in the card that says
*Just you so far*, under the sentence about it, and goes back beside *Switch ▾* once a friend is in.

The row has since moved over the tabs, under the orange button, where it shows on every tab. An
invite is wanted from Home as often as from Group, and at the foot of the Group tab every friend
and every meetup put the row a card further down: with three friends and two meetups the tab
painted 535px tall, and the row was its last 26. Over the tabs it is in view from the card of a
group of one, so that card is its sentence alone and *Copy invite* stays beside *Switch ▾*. Home
and Stars start 24px lower for it.

Each of these presses is answered under itself. One line above the tabs said everything, so *Invite
copied* and *Renamed to Sunday raids.* landed against the tab strip, out of sight once the Group tab
had scrolled, and pushed the tabs down a line. Copy invite and the menu's *Rename group…* now answer
on a line under *Copy invite · Switch ▾*, and Copy invite reads *Copied* for two seconds as well,
since in a group of one it sits in the card at the top of the tab. The status card's own *Rename
group…* answers in the card. *Join another group…* opens the field under the same row, *Hide the
code field* folds it there, and a refused invite is said under its Paste and Join. Before a group,
after a new map address and while the map refuses the group, the field stays under the orange button,
where nothing else offers a way in. In Settings, Apply's refusal is said under Apply, where it waited
behind Back before, and an address typed without its scheme gets https://, or http:// on this
machine, in the field rather than a refusal. Connect's own answers were already on the status card.

A line that says a press did what it asked is news for ten seconds, as a run's *Run ended.* is, and
then gives its row back: *Invite copied. It expires in 7 days.*, *Renamed to Sunday raids.*, *Left
the group.* and *Meetup made. Its link is copied.* A refusal stays until the next press, since it is
still true and still asks something of the player. Meet here's form keeps its own refusal while it
is open, and Cancel puts the refusal away with the form, where it went on under the heading. A
meetup made closes the form once: it closed it again each time the form was opened, so a second
meetup could not be made until the map's answer about the first was replaced.

A line a press leaves says by its ink, too, whether the press happened. A refusal, wherever a press
is answered — under a Route or Reroute, a search pick, a run's buttons, a friend's Route, a meetup's
answers, Meet here's form, Join and Paste, Copy invite, Rename group… and Apply — is in the pink the
status card gives a group the map refuses, the rose the website draws its own refusals in, where it
was the grey of a step's detail: *The map is busy.* read as one more line of the route, and on the
Slayer card *The map could not be reached.* ran on into *Only Slayer Tower counts for this task.* as
one paragraph. A press on its way, a wait being kept and a confirmation keep the line's grey, as
Shortest Path's notices do, and the death card keeps the card's ink, since nothing has gone wrong.
The status card's own lines are as they were. It is one pink, from one constant: a step's unmet
gate, Slayer's *Needs* line and a Wilderness star site's name are drawn in it too.

A press that meets the map's wait says how long the wait has left, and counts it down: *The map is
busy. Try again in 25s.*, or *in 2m* past a minute and a half, until the clause goes and *The map
was busy.* is left. The seconds are the wait the press's own gate holds as the line is drawn — the
one every Route, Reroute and run shares, the search's, the meetups' — five seconds after a refusal
the map words, half a minute after a failure, or the map's own Retry-After. They had been written
into the sentence when the refusal arrived, *Try again in 4s.* a minute later, or left out, *Try
Reroute again in a few seconds.* under a friend's Route for half a minute; a busy Route now says
its own words, so Reroute is named only under Reroute. Every Route the wait greys says it in its
tooltip, *The map asked to wait: 25s*, as a search row that takes no pick does, and Route here's
chat line gives the seconds left as it is said. The gates are what they were: nothing is asked
sooner, and the sidebar only says them. Both cards' *Start run* say it too. The farm run's kind of
run is not greyed by the wait: choosing one asks the map nothing, so after *End run* the next run
can be picked while *Start run* counts down.

At the login screen the status card's *Logged out* is said once, and the presses that ask the map
as a member wait for a character, greyed, since a member is a character: Reroute, Route back, the
clue's Route, a friend's and a meetup's Route, the answers, Meet here, Copy invite, the run picker
and Start run, a run's Reroute, Port tasks' Start run and Slayer's Route. Each greyed press says
why on hover: a Route, Start run and a run's Reroute *Log in to plan a route.*, the answers, Meet
here and Make meetup *Log in to answer or make a meetup.*, and Copy invite *Log in to a character
to copy an invite.* The search box goes, as it does before a group is joined, Stars says
*Log in to see stars.*, and Group, while it holds no friends to list, says *Log in to see your
group.* over the Meetups heading; friends kept through a logout stay listed, each with a grey
dot, no word for its presence and no *Near you*, since that roster is the last frame the map sent
and nothing is refreshing it. Their world and place stay, as where they were.
Each press had stayed pressable and answered with a fix for a connection nothing
was wrong with, *Connect to your map to plan a route.*, on a page with no Connect button, and a
friend's Route waited half a minute for a position the logout had stopped, then said the friend
shared none; a friend's Route still *Finding…* at the logout now stops and says to log in. What
acts here or as the player stays: Follow, Pause, Dismiss, End run, World map, Pin, Open the map,
Switch ▾ and Rename group…. End run ends the run here and says *Run ended here. Log in to end it
on the map too.* A press that still arrives, from a key or a click a refresh had not greyed yet,
says *Log in to…* in its own words, and one made in game before the map takes the member, or after
it turns one away, *Not connected to the group yet. The top of the sidebar says why.*

### A meetup's Route

A meetup was three rows of buttons: Route, then the four answers two by two. Route now sits beside
the title, and the four answers keep their grid. A meetup card is 146px where it was 186.

A friend's **Route** sits beside their name the same way, reading *Finding…*, *Planning…* and
*Reroute* there, so the words are next to the name they are about. **World map** sits under Route
in the same corner rather than on a full-width row under the card, which was a row per friend for a
button pressed now and then; the line saying where the friend is wraps in the narrower column that
leaves. With the group layer on the row has **Route** alone.

### The status card

Three lines became two. While the map is being fed the dot's green is *Connected*, said in words in
its tooltip with the last post and the stream, so the first line is the group's name and the second
what is shared, *Sharing all but where you died*, with the gear at the end of the first. While it is not,
the first line says what is happening — *Connecting…*, *Logged out*, a refusal — and the second is
the group's name. The connect step is 532px.

*Connecting…* lasts only until a post has failed. A map that is down, or that this network cannot
reach, then says *Can't reach the map · retrying*, where it said *Connecting…* for good and looked
exactly like a connection about to work; the dot stays amber until a post lands. No first line
prints an HTTP status: *The map answered 503* became *Map having trouble · retrying*, with the number
kept in the dot's tooltip for a bug report, and a full relay is *Map is full · retrying* on one line
rather than three. Each of these fits the 141px beside the dot, where *The map is having trouble ·
retrying* would leave *retrying* on a line of its own. A plugin turned on while RuneLite sits at
the login screen says *Logged out*, as a client start does, rather than *Not paired* beside the
group's name.

A refusal the map holds to is a few words in the refusal pink beside the red dot — *Needs an
invite*, *Removed from this group*, *This group was closed*, *Group gone from the map*, *Group is
full*, *Group code not accepted*, *Plugin out of date* — with the map's whole sentence in the dot's
tooltip. It was the sentence, a white column of three lines beside a dot and a gear centred on it,
and it stopped there: the field it named opened only from Switch ▾. Where an invite or a new code
answers the refusal, *Have an invite?* and the field now show under the orange button, the field
Join another group… opens, with the next step under Paste and Join: *Ask someone in Sunday raids
for an invite and paste it here.*, or, for a group that has let the player go, *Paste another
group's invite here, or press Start a new group.* *Plugin out of date*
is the one refusal no field answers, so its step is in the status card under the group's name and
opens no field: *Restart RuneLite to get the update from the Plugin Hub.*, since RuneLite updates
Hub plugins when it starts and has no button for one. The relay keeps which
refusal it was until a post lands or the code changes, not for the five minutes its sentence keeps
for one retry, so the field and the words do not go, and the group's name does not come back
green, between two refusals. The dot, the first line and the gear keep to the first line. Every
other refusal, a redirect among them, is its sentence in the same pink without the field. The rest
of the page stays as it was. Under a group that closed, removed the player or is gone, the orange
button reads *Start a new group*: there is no saved code to reconnect, so Connect's rule that it
reconnects one does not apply, and the owner chose the one press. It forgets that group alone, its
code, name and secret, keeps the member and every other remembered group, and makes a new group as
Connect does with no group, or joins the invite in the field. Leave group was the way out, and it
forgets every group that issued a secret.

### Stars

*Sync filters with website* and *Mining 72 · Skill total 1620* sat above the list as daily
controls, though both are set once. They are now the first rows of ⋯ More filters, and the levels
line says what it hides: *For Mining 72: up to T7 · worlds up to 1620 total*. *Sync filters with
website* has since been removed: the filters and favourite sites stay on this machine. *Selected world*
stays at the top, once the player picks one: nothing is picked for them, so the tab opens on the
list, a pick goes when its star leaves the feed rather than moving to another, and a pick the
filters hide is not offered until they show it again. (The head of the tab has since become the
pinned star's, and since 13 November only a star whose spot is approximate is picked: *One press
on a star* below.)

Once a star's Route is answered, its way is drawn under the star, in a card between the star's
live line and its buttons: the steps Home's destination card draws, read from the same route, with
Home's own Follow and Reroute, offered and pressable exactly when Home's are, and **Unpin** as a
button where Home has Dismiss. Star hunters hop from this tab, and steps a tab away cost them their
place in the list; Home's card still shows the same route, and nothing switches tabs. A star pinned
with no way yet keeps **Route** beside Unpin, so the way there is one press rather than Unpin, then
Route. Since 13 November that is a star whose own question came to nothing, and the button is the
way to ask again.

A star's tier is drawn in the map's own colour for it, the dark ramp of `lib/tier-color.ts`, so T7
is one pink here and in the map's list; its time left keeps the line's ink until it is under twenty
minutes, then turns amber, and red under five, the website's tones by the minutes printed. A
depleted star's *Depleted* is grey. The picked world's row is darker than it was so that every
tier's colour still reads on it, and the soon-ending red is deeper than the pink a refusal and the
Wilderness are written in.

*Pin destination* was bold on the brown Group gives the meetup answer already chosen, beside a plain
Route; it is now as plain as Route, so *Open the map* stays the one loud button and brown keeps its
one meaning. A filter chip that is on carries the orange outline of Drop luck's chosen sort, where
only a fill a few shades lighter told P2P on from F2P off.

### Drop luck's heading

The section's heading took a row of its own over a row that was empty on the left: the card's
eyebrow says *Last monster killed* or *Your pinned drop*, and nothing while the card is the monster
being killed or one opened from the list. In that empty place the card now says *Drop luck* itself,
beside *All monsters ›*, and the sidebar drops its own heading. With words in the eyebrow, under the
*Now killing* bar, or while counting is paused, the heading stays where it was. The card's wording is
unchanged.

## The RuneLite pass, 1 November 2026

A review of the sidebar as built, after the plugin stopped needing the website first, asked what
RuneLite offers that the plugin did not use and what the pictures showed was off. Each change below
was checked first against the decisions already written down here and in `osrs-stars-map`; three
proposals were dropped for that reason, and are named at the end.

### Tasks under Now

The last polish pass placed the task cards on Home "under a *Tasks* heading, below Now, one card
each", and the owner took that pick. They were built above Now, so an idle farm run's picker sat
between the search and the route being walked. Home is now the search, *Now*, *Tasks* and Drop luck.
The *Tasks* heading hides with the last visible card, as *Now*'s does.

A Slayer task with nothing left to kill folds to its row, *Gargoyles · Complete*, and the step that
changes it, *Get your next task from a Slayer master.*, until the next task is read: a place and its
Route are no use to it. The closed card ends on *OSRS Wiki ↗*, its source, and *CC BY-NC-SA 3.0 ↗*
is in the fold after the options, where the website's Slayer block keeps its licence.

### Actions are buttons

*Start run*, a run's *Pause route · Reroute · End run* and Slayer's *Route · World map* were drawn as
links, which this panel keeps for a fold's own opener; every other action, the destination card's
*Follow · Reroute · Dismiss* among them, is a small button. They are small buttons now. A run's
three share one row the card's width, rebuilt by the destination card's own `syncRow`, so a button
that comes back takes its old place. A third of the card is too narrow for *Pause route*, so the
button says *Pause* and its tip says the rest. *Customise* and *Not now* in the step after Connect,
and *Meet here…*, stay links: those were chosen as links and kept by the owner.

### This leg

A run's card lists its stops and then the steps of the leg being walked, and the leg's *Walk*,
*Board*, *Sail* and *Dock* read as more stops at the bottom of the list. A hairline and a *This leg*
heading now sit over them, shown with the steps. The steps keep words where the map sends no picture:
a walk, a ride, or a teleport the map has no id for stays words alone, and the client names no
constant for a boat's icons, so none was added.

The leg came after the last stop, so the step being walked sank as stops were finished, two stops
below the one it served. It now sits directly under the stop it leads to, between its hairline and a
second one that keeps its last numbered step from running on into the next stop's number. A stop
behind the player folds to one line that keeps its *Done* or *Visited*.

Under the heading, the leg's way line said the way the stop's own line just above it says,
*Explorer's ring 2: Teleport* twice in four lines. The stop says it once now, and the leg's length
is in the heading, *This leg · 26 tiles*, read from the way the steps show. A voyage's leg is *This
leg* alone, as its way line had no length either: its *Sail* step says how far it sails.

The heading went on 26 December 2026, and the two hairlines stay: see *A run's card, each thing once*.

### Rename beside a new group's name

A group made by Connect is *Our group* until somebody names it, and renaming lives in the menu under
*Switch ▾*, which nothing on the status card hints at. For whoever runs the group, the status card
now shows *Rename group…* under the name while it is still *Our group*; it opens the menu's own
dialog, and goes once the group has a name. A member who does not run the group never sees it. It is
a link coloured as *Meet here…* is, and *Switch ▾* and its menu are unchanged. The starting name is
the map's `DEFAULT_RUNELITE_GROUP_NAME`; if the two ever differ, the link stops showing and the menu
still renames.

### Clues by their words

The clue card offered Route only for a coordinate or a beginner map, and told a step in words to
open the website. The map's route door has placed a clue from its words since 29 October, and the
where-to-go plan listed the plugin's half as left out. A worded step now shows its words and Route,
and the press sends the clue as the snapshot carries it; the card takes the name of the place the
map reads from the words, and an emote's way goes by its STASH unit first. A step with a tile still
goes as that tile, so the words leave only when they are what the map needs.

A map above beginner has neither words nor a tile, so its card said *Read the scroll to see its step*
over a scroll the player had just read, with no Route. Each such map is a scroll of its own, which
RuneLite's clue plugin and the map's table both know by item id, so Route now sends the clue as a
worded step is sent, with its tier and scroll alone, and the map names the picture's place; the
card says *Map · Route finds where it shows*. Nothing new goes over the wire. A beginner's pictures
share one scroll, so they still go as the tile of the picture opened.

### The farm run's picker steps aside

The farm run card kept its kind of run and *Start run* above a run being walked, and there is one run
at a time, so one press replaced it. The Port tasks card already held the rule "a run already held is
the order: no second Start beside it". The farm card follows it now: the picker hides while a run is
shown, planned or ended, and comes back when the card has no run. The rule holds across the two cards
too, since the map keeps one run a member and either card's Start replaces it: while one card's run
is walked, planned or ended, the other offers no Start, and one muted line stands where it was,
*Start a run after the port run ends.* or *Start run after the current run ends.*, since the run
either waits for need not be a farm run. A finished run holds nothing back, on the other card or,
since 26 December 2026, on its own: see *A finished run folds itself*.

The farm run card starts every run but a port-task one, and is headed *Farm run*. While it holds a
sea charting run it is headed *Charting run*, over the run's own name, *Charting: Kharidian Sea*:
a charting run farms nothing. The watering can stays beside it; the Sailing icon the heading wants
is not drawn yet. A dailies run arrives as an ordinary run named *Dailies run*, which the card
shows under *Farm run* as before. The card's name and its fold's key stay `farmRun`.

### Outside the sidebar

*Route here* on a right-click of the game's world map, the step being walked in a small box over
the game, a key each for Reroute and Follow, and a farm run's missing teleports outlined in the
bank. Each is a setting under *In the client*. Only Route here sends anything, and it sends what
Route sends; `docs/network.md` and the submission guide say so. Each is information or a press of
the player's own: the menu entry is RuneLite's and acts in nothing in the game, and a key presses
the sidebar's own button, so the rule that nothing acts in the game holds.

### Proposed and not changed

- *Open website* on the death card, beside *Open the map*, is not a slip. The polish pass chose
  *Open website* for every button that opens the browser and *World map* for the game's map, and
  *Open the map* is a different request, the one that makes the browser the player.
- *Rename group…* stays in *Switch ▾*, where the plugin-first plan put it and the README names it;
  a *Groups ▾* label was turned down before. The link beside a new group's name, above, is what
  changed instead.
- No star notifications. Stars are fetched only while the Stars tab is open, and an alert would
  keep the map asking Star Miners at hours nobody is watching, against the one condition they set.
  The owner has declined star alerts once already, and on 1 November declined the version that adds
  no request, an alert from the list the open Stars tab already holds.

## The Tasks cards, 11 November 2026

The owner's complaint, over a photograph of Home with a six-place Slayer task open above three port
tasks: it is hard to follow, hard to know what to press, and Farm run, Slayer and Port tasks run
together. Measured on that scene (`docs/mockups/tasks-cards-before.png`): fourteen buttons of one
size, twelve of them six pairs of **Route** and **Pin** that differ only by the name four lines above, the same
*✓ 92 Slayer* six times, and nothing but seven pixels between one place and the next or between the
last place and the options.

What was decided before stands: the cards sit under *Tasks*, below *Now*, one card each; an action
is a button and a fold's opener is a link; the ranking picker and the Wilderness box show with the
open list and not behind a second opener. Three things changed inside that.

### One place open at a time

A Slayer place is open or closed. The open one is as every place was: its name in bold, *Best for
you*, its kinds, its labels, what it asks, and **Route** and **Pin**. A closed one is its name as a
link with the fold's own arrow, its labels, and anything it still asks for, since that is why its
name is grey; what it asks and the player has waits until it is opened. Best for you starts open,
pressing a name opens that place in its stead, and a new task or a list folded back to one place
opens Best for you again, so a card never shows a place with no Route.

The labels stay on a closed place because they are what a player compares places by, *Safespot*
against *Cannon*. Hiding them made a shorter list that had to be opened row by row to be read.

### Labels as pictures

A place's labels were a sentence joined by dots, *Multi · best with an area attack · Cannon ·
Aggressive*, two lines of grey that six places repeated. Each label is a chip now, a small picture
on the lighter grey, all on one row, and its tip says the label in full. The owner asked for the
pictures without their words, with the tip for whoever wants them.

*Multi* is the game's multi-combat swords (`SpriteID.OVERLAY_MULTIWAY`) and *Cannon* a cannon's
barrels (`ItemID.TWPART3`). The game has no picture of its own for a safespot or for aggression,
so those borrow one until something better is drawn: the Defence skill's shield and the Attack
skill's sword. *Wilderness* stays a word, in the sidebar's pink, as a Wilderness star site is.
*Unknown*, the wiki not saying whether a place is multi-combat or takes a cannon, has no chip, by
the owner's choice: it marks nothing a player can use. A place without a chip for something may
therefore be one the wiki does not know about, and its page is one press away on *OSRS Wiki ↗*.

A chip is its word until its picture arrives, so a picture the client cannot give leaves the word
and never an empty box. With the picture it keeps only what the picture cannot say, *in part* or
*maybe*. A reason after a dot, *best with an area attack*, is the tip's to say.

### A level as a chip

*✓ 92 Slayer* was a line of its own under the chips. A level a place asks for is now a chip at the
right of the same row: the skill's icon, the level, and a tick in green, a cross in the refusal
pink, or a question mark where the map could not confirm it. The icon names the skill, so the
word went, and the tip keeps the words the line had, *Needs 75 Slayer*. As before, a closed place
shows only what it still asks. A quest or an item a place asks for has no icon and keeps its line.

### Names that break in one place

A card's line fits about four words, and a place's name is the wiki's, often five or six:
*Morytania Spider Cave eastern room*. Left to wrap where it ran out, one row ended *room* and its
neighbour *eastern room*. A name that does not fit one line now breaks before its last two words,
which are what tell one room of a cave from the next; a name that fits is left whole.

### Hairlines where one thing ends

A hairline, the run card's own, sits over every place, over the notes and the fold that follow the
last one, over the kinds and sources after the options, and between two port tasks. *OSRS Wiki ↗*
and *CC BY-NC-SA 3.0 ↗* share the card's last line. The task's own note, *Only Slayer Tower counts
for this task.*, is under the list's hairline with the fold rather than under the last place's
buttons, where it read as that place's.

### A heading that folds its card

Each card's heading is a fold, with its arrow at the card's right edge: pressed, the card is its
heading alone, and the Slayer card its heading and *Araxytes · 111 left*. The choice is kept per
card (`farmRunFolded`, `slayerFolded`, `portTasksFolded`, this plugin's own settings, sent nowhere)
so a player on a task can put the other two away and find them so tomorrow. A folded card's run
still answers the route keys. The cards stand eight pixels apart rather than three.

On the scene above, Home is 1,133px tall before and 1,039 after with everything open, and 443 with
the farm run and the port tasks folded and the Slayer list at its one place
(`tasks-cards-after.png`, `tasks-cards-folded.png`).

### Proposed and not changed

- **A tab or a switch per task** (*Farm · Slayer · Ports*, one card showing). It hides a run being
  walked behind the task being read, and Home, Group and Stars were settled on 29 October. The
  fold gives the same short page without choosing for the player.
- **The options above the list.** A picker over the places reads as their caption, but it moves the
  open place down as the list opens and puts two controls between the task and its best place.
  They stay under the fold that opens them.
- **A count beside a folded heading** (*Port tasks · 3*). Not built: the source
  budget was nearly spent when the list and its chips were drawn.

## The sea charting run, 12 November 2026

A charting run's stops are named by their tasks, and a task is a sentence: *Use your spyglass to
get a good view of the Pandemonium from the cave entrance on the island*. Eight of them were eight
sentences at one weight, each with *Sail 71 tiles* in grey under it, and the card painted 597px
tall. Nothing in it could be found without reading it.

### A row to scan

A stop the map gives a tool and a leg in numbers is one row: the tool's picture, the task, and the
leg's length at the right edge with *sail* or *walk* under it. The picture says the kind of task,
which the sentence takes a line to say, and the lengths make a column where they were the last
words of eight lines. What a leg says besides its length, *ashore at The Onyx Crest*, goes under
the task in grey. A stop the map sends only words for keeps its line of words: a first leg that
boards somewhere other than the run's own mooring, which the map has no one length for.

The task gives up the length's width and wraps beside it. The card's own margin is narrower than
a length, so a task wrapped at the card's full text width lost its last letters under the length.

### How far through

Under the run's name is a bar, one step a task charted, and the count adds the tiles still to
cover, *1 of 8 charted · 270 tiles left*, while every stop ahead says its leg in numbers. With
one leg in words alone there is no total to give, and the count stands by itself.

### A charted task is one line

A stop behind the player was its whole name struck through, three lines of a sentence already
done. A name too long for the card is now cut to share one line with its word, *1. Use your
spyglass to ad… · Charted*. A farm stop's name fits and is as it was.

The same eight tasks paint 572px.

### Proposed and not built

- **A row of the tools to bring**, with those not carried outlined. A boat's cargo hold hands out
  any tool the player has not got, so nothing is missing on a run sailed by boat, and a row that
  says *1 not on you* would send a player to the bank for nothing.
- **The Sailing level a task asks for.** The run holds only tasks the player's level allows, so
  the number would be printed on every task it is true of.

## Runs and steps to scan, 12 November 2026

The sea charting run's row, bar and column were asked for every run and for the steps under them.

### A picture on every step

A teleport's step had its item or spell beside it; a walk, a boarding, a sail and a docking were
words alone, so a leg of *walk, board, sail, dock, walk* was five lines to read. A step the map
names no picture for is drawn by its kind: the minimap's walking boot for a walk, and from the
Sailing interface a boat for boarding and docking and a ship at sea for the sail. They are the
game's own sprites, by the client's constants.

The list of steps draws them, and so does a way's chip when the way has no teleport to lead with:
a boot for a walk and a boat for a voyage, whose first step is the walk to the boat. A stop's
picture in a run and the box over the game stay the step's own item or spell, so a leg that starts
with a walk still leads with its teleport, and a leg that is all walking leads with nothing. The
picture's column, kept on every step once one has a picture, is now on nearly every route.

### The bar on every run

A farm run said *2 of 3 tracked done* and a port-task run *1 of 4 stops done* in words. Both have
the charting run's bar over that line, counting what the line counts: the stops something can
witness, or every stop where nothing can. Both have counted every stop since 26 December 2026: see
*A run's card, each thing once*.

A farm run has the charting run's column too. A stop still ahead that the map priced has its
length, *29t*, at the right edge of its name's row, with no *walk* or *sail* under it because its
way is the line below, and the count ends *· 55 tiles left* when every stop ahead has a length:
*1 of 3 tracked done · 55 tiles left*. One stop the map did not price and no total is given, since
a total of some stops would read as the whole. A stop behind the player keeps its one struck line.

### A port-task run's legs in a column

A port-task stop said *Sail from Port Khazard* under its name. The map now sends that leg in
numbers too, so the stop is the charting run's row: its sail at the right edge, *from Port
Khazard* under the name, and the count adds the tiles left. Its tasks keep their lines.

A port-task stop has no picture of its own: its tasks have one each, on their own lines. See
*A picture on every port task*.

## Settings in two halves, 12 November 2026

### What makes the halves different

The page was *What you share*, six switches, and under it a fold named *In RuneLite*, eleven more
boxes. Both were lists of boxes, and the fold's name did not say what set it apart: the switches
above leave this computer, and the boxes below only change the player's own game.

Each half now says so. *What you share* has *Sent to the map and shown to your group.* under its
name. A rule ends it, and the fold is *In your game*, a name that says the rest: the line that used
to repeat it under the heading went in December 2026, to keep the page short. RuneLite's own list
names its section the same.

**Shorter again, 13 December 2026.** Settings said what a switch sends three times: the line under it,
its tooltip and *What each one sends*. The fold went from Settings, and so did the line under *What
you share* and the three headings and keys note inside *In your game*, now one list of five boxes,
always open under a heading like the page's others. *Show what's sent ›* is a link under the name.
The step after Connect keeps its own *What each one sends*, where a player agrees to share. The whole
page, house boxes included, is 516 pixels with nothing to open; it was 955 with both folds open.

### Eleven boxes to seven rows

Eleven boxes in a row, in no order, were eleven decisions. They are seven rows under three small
headings:

- **With your group:** *Group in RuneLite*, which is destinations, meetups and friends on the world
  map, and *Meetup reminder*.
- **Following a route:** *Step on screen*, with its teleport outlined in the bag, the spellbook and
  the bank, *Hint arrow to a destination*, and *Draw paths with Shortest Path*.
- **Extras:** *Boats and Route here* on the world map, and *Drop luck in chat*.

A row over several settings is on while every one of them is, and a press writes them all. Partly
on, it draws the dash a partly shared group draws, so the update changes nothing for anyone until
they press. No setting was removed: RuneLite's own list keeps all eleven apart, for a player who
wants half of a row.

*Draw paths with Shortest Path* is drawn only with that plugin installed.

The hint arrow keeps a box of its own because the game has one arrow and other plugins point it
too, and the reminder and the chat line because they are the two a player who dislikes
notifications turns off and nothing else.

### Proposed and not built here

The same pass proposed three sharing switches where there are six, with the character name
included, and Advanced without the map address and *Show what's sent*. Those change what the step
after Connect says and what a switch stands for, so they are a change of their own.

## A meetup anywhere, 12 November 2026

*Meet here…* made a meetup where the player stood, so planning one meant walking to it first. The
website has always taken one at any card, a bare spot on the map included.

A right-click on the game's world map now offers *Meet here…* beside *Route here*, while *Group in
RuneLite* is on, since a meetup is drawn only then. Choosing it brings the sidebar forward on the
Group tab with the form open, and the form says *A meetup at the spot you picked* where its own
link's says *A meetup where you stand*. The request is the one it always was, with that tile in
the place of the player's. Put away and opened again from its link, the form is back to where the
player stands, so a spot picked once is never the place of a later meetup.

### Advanced, taken off the page

*Advanced* held the map address with its *Apply*, *Show what's sent*, and the two buttons that
leave a group and forget the kill log. Only somebody running a map of their own changes the
address, and RuneLite's own list has held the setting all along, so the field and its button are
gone from the sidebar and the fold with them. *Show what's sent* and the two buttons are the page's
foot (*Show what's sent* moved into *What each one sends* in December 2026). *Show what's sent* stays because it is how a player, and every live check here, sees what
would be sent rather than being told.

## Three sharing switches, 12 November 2026

The three switches stand. The name, the death turned on once and RuneLite's six switches were changed
on 27 December 2026: see *Sharing in one place* at the end of this page.

Settings opened on six sharing switches: Character name, Map presence, Progress and travel, Tasks
and timers, Loot and milestones, Where you died. The step after Connect drew the same six and two
more for the game. A new player answered eight questions before anything worked, and most of what
the plugin does needs most of them on. Group Ironmen Tracker, Wise Old Man and Party ask none;
XP Updater and RuneProfile ask three.

The sidebar now draws three, each with what it covers in grey under it: *Where you are* (Map
presence and where you died), *Your account* (Progress and travel, Tasks and timers) and *Loot and
milestones*. The step draws those three and *Group in RuneLite*, all ticked, so one press leaves
the whole plugin working, and *Not now* still shares nothing. The character name has no switch:
the step's first line says the group sees it, the press writes it, and Settings says *Shown as
your character name* with *Use another name* beside the box for one.

One thing changes for a player who chose before. The old step left *Where you died* unticked, so
everyone who pressed it would open Settings on a dash under *Where you are*. The owner decided
that a player who shares their position has the death turned on, once, by the first start of this
version: their group already sees their dot, and the death is the tile that dot was on. Turned off
afterwards, in RuneLite's list, it stays off, and the release's update line says it was turned on.

Nothing else is written. RuneLite's list keeps its six switches and the fields are the ones they
were. A player who does not share their position, or who pressed *Not now*, is not changed. A
switch only part of which is on shows a dash and says the part in the fewer words, *Not shared:
Where you died* for one. A player who hid their name keeps it hidden, and no switch in Settings
turns it on.

## Ways as chips, and a number at the right, 13 November 2026

A review of the sidebar as released asked where a player read a sentence to find one number, and
where one mark meant two things. Built, and not yet seen in a real client: `docs/live-checks.md`
lists what to look at.

### The ways to a destination

The ways the map offered were a fold under the steps, *▸ 2 other ways*, opening a table of the
ways not being followed. A press took the pressed row out of the table and put the way left
behind in, so the rows moved under the pointer; and the chosen way's length was over the steps
while the others' were under them behind the fold, so they were never compared in one place.
Every way is a chip in a strip over the steps now, and Reroute keeps a pick until the player sets
off, where it always went back to the best way. *The way there, step by step* above says how
each is drawn.

### One edge to look down

Four lists said a number inside a sentence, at a different place in every row. Each now has it at
the right edge of the row's first line, in the line's grey, where the charting run's lengths
already made a column, and the name gives up the number's width so the two fit the card however
long the name is:

- **A search result's distance**, *~210t*, where the grey line ended *· ~210 tiles* and often
  wrapped it onto a third line.
- **A farm stop's length**, *29t*, with the tiles left in the count, as *Runs and steps to scan*
  says above.
- **An idle port task's progress**, where each task said it inside a sentence under its name,
  *Collect 3 crates at Brimhaven for Port Khazard*. The count is crates taken of those asked while
  any is still to collect, *0/3*, then crates delivered, up to *3/3*, and a bounty's parts had of
  those asked, *6/15*. The line under the name says only where: *Collect at Brimhaven for Port
  Khazard*, *Deliver to Port Khazard*, *Delivered*, *Osprey feather · hand in at Brimhaven*. A
  courier's one count changes meaning from taken to delivered, and the line under it says which.
  A bounty counts what is had and not what is owed, so every count fills the same way; where the
  game gave no total it says *9 left*, and a courier whose crates were not counted has no count.
  A running port-task run's stops are as they were.
- **How far through a route the step box is.** The box over the game named the step as *2. Walk
  to the castle's staircase*, with no word on how many steps there were, and a run's leg gave its
  step no number at all. The step is its words alone now, with *2/3* at the right of its line in
  the map's amber: the step's number, the one its pin has on the world map, of the steps in the
  way followed. A run's leg counts its own steps the same way, under the stop's number in the
  title. RuneLite's line keeps a third of the box for a right-hand text once the two do not fit
  on one line, so a step too long to sit beside the count wraps in the other two thirds.

### A world that says whether to hop

A friend's world was only in the tooltip of their dot on the game's world map, so finding which
world to hop to meant hovering each dot. It leads their row under Group now, as *Friends and
meetups under Group* says above. The destination card's second line, *W302 · T7 · 16m left*,
printed its world in the line's grey whatever world the player was on; that world is green while
the player is on it, and only the world, the note after it keeping the grey. A friend's row, a
meetup's line, a star's world and the destination's card now say the same thing the same way.

### One mark, one meaning

A star site with several worlds folded them behind *+2 ▾* and read *+2 ▴* once open, while
everywhere else in the sidebar ▾ means open and ▸ closed. The site's button reads *+2 ▸* closed
and *+2 ▾* open.

Every Route says in its tooltip what it plans, and a Slayer spot's said nothing; Port tasks'
*Start run* says what it asks the map, and the farm card's said nothing. They say *Plan the way to
this spot from where you stand* and *Ask the map for the run chosen above, starting from where you
stand*. Logged out, Route still says to log in, and while the map's wait greys either button its
tooltip still says how long is left.

### Pressed from the game

The Reroute and Follow keys and the step box's menu press the sidebar's own buttons, and which
buttons a card offers is written by a refresh that stops while the sidebar is closed or another
plugin's panel is in front. A press from the game brings every card up to date first, so it acts
on a destination that arrived since the sidebar closed, and on a Reroute whose wait has ended.
The refresh asks the map nothing.

### A map address that redirects

A redirect is not followed, so every request to that address gets the same answer until the
player changes Map address. Under a Route, a run and the star list the sidebar said so, *This map
address redirects. Check Map address in RuneLite's settings for this plugin.*, and waited five
minutes; under a meetup's answer, Meet here and the search it read as any failure, and was asked
again within half a minute. All five say it now and wait the five minutes, read in the one place
their replies from the map go through. Connect, Join, Rename and the status card's own line are
as they were.

## One press on a star, 13 November 2026

A press on a star picked it, and its card opened on **Route** and **Pin** to choose between: Route
asked the map the way and its answer pinned the star, Pin set the pin alone. Picking a search
result was already one press, and so is a star now. Built, and not yet seen in a real client:
`docs/live-checks.md` lists what to look at.

- **The press pins.** A star with a tile of its own and time left becomes the destination on the
  press, as Pin made it: the world map's pin, the arrow, Home's card, and *Pinned destination* at
  the head of the tab, which scrolls up to it. It replaces whatever was pinned. The pin is this
  client's own, so it is made at once and for every star pressed, and nothing is sent for it.
- **Then it asks the way.** Beside Unpin a greyed button reads *Planning…*, the word a pressed
  Route has always shown, from the press until the map has answered. The answer lands as a pressed
  Route's did: the chips and the steps under the star, followed from the start.
- **Asked sparingly.** A route is one of the member's on the map, a few in a row and then one every
  five seconds, so the question waits until the star has stayed the destination for 0.7 seconds,
  and until the gate every Route, Reroute and run shares is open. Pressing down the list pins each
  star and asks for the one stopped on. A press ends the wait of the press before it, so one
  question at most is waiting. If the destination is something else when the wait ends, another
  star, a place from the website, nothing, the question is dropped. With the gate shut then, by a
  wait or by another question still out, the same question waits again; that is a timer in this
  client and asks the map nothing.
- **The press was the asking.** Once pressed, the question goes whichever tab is showing and with
  the sidebar closed, and its way arrives on Home's card and in the box over the game all the same.
- **A late answer does not move the pin.** The question belongs to the pin it was asked for. A
  player who presses another star while the first is still being planned keeps the second: the
  first one's answer is dropped and nothing is said of it. Route beside Unpin is bound to its pin
  the same way.
- **No retry.** A refusal or a failure is one pink line under the pinned star, with the wait
  counting down, and the star stays pinned. Nothing asks again. **Route** beside Unpin, greyed for
  the wait, is the player's own press. The line is not carried to the next star pressed.
- **Where nobody can be asked as,** nobody logged in or no member the map takes, which on this tab
  is a press during a hop, the star is pinned and nothing is sent or said: nobody pressed Route,
  so there is no refusal to read. *Planning…* shows for the dwell and then gives way to Route.
- **Other presses.** The pinned star pressed again does nothing; Unpin is at the head. A star whose
  spot is approximate has no tile to pin, so it is still picked: its card opens on **Open website**
  and its note, and a second press folds it away. A star with no time left is not a press. A
  world's row under a fold pins that world, and the pinned world's row is the darker one, as a
  picked row was.

The star's own card has no buttons now, so it is the same height pressed as not. The head of the
tab is new when the first star is pinned, and the list moves down by its height; from one pinned
star to the next it keeps its height until a way lands.

`SidebarPolishShot` paints the two states: `stars-busy-pressed` is a star just pressed, pinned at
the head with *Planning…*, and `stars-busy-ways` the same star with its way drawn.

## RuneLite's faces at their own size, 30 November 2026

The sidebar's words looked softer than RuneLite's own panels beside them. Part of that is the
player's display: Windows at 125% scales every RuneLite panel alike, and only RuneLite's own scale
setting changes it. The rest was the plugin's. RuneLite's three fonts are pixel faces made at 16,
and the sidebar drew most of its words in the regular one shrunk to 11 or 12. A glyph is a grid of
whole pixels, and squeezed it comes out uneven: letters at different widths, and *T7 352* on a star
running into one word at 11. Bold asked for at 11, 12 or 13 was RuneLite's bold squeezed the same
way; bold asked for at 16 was already RuneLite's own bold face, which Java finds for the regular one.

Built, and painted by the sidebar renderer; not yet seen in a client, which `docs/live-checks.md`
lists. The sidebar now uses the three as RuneLite's own panels do, each at 16, through
`MapCompanionPanel.small`, `regular` and `bold`, and its `label` and `wrapped` start in the small
one. RuneLite 1.13.4's client asks for its small face in 63 places and its bold in 9, a settings
section's name and a Hub plugin's name among them, and resizes a font in 4, three of them overlays.

| Was | Now | What |
| --- | --- | --- |
| Regular at 10, 11 or 12 | Small | Nearly every line, button, box and chip: the words a card says |
| Regular at 13 to 16 | Regular | Drop luck's monster, its verdict and its counts; *Settings* over its page |
| Bold at 11, 12 or 13 | Bold | A section's name, a task card's heading, the current step, a star's tier and world, the open Slayer place, the sharing groups |
| Bold at 11 | Regular | Stars' count of sites and stars: in bold it would need 209 of the row's 205px beside *Updated just now* |

The small face is about 11% wider than the regular one at 11, on the same 12px line, so more lines
wrap, and a bold heading stands 4px taller than it did. Every scene grows a little or not at all:

| State | Before | After |
| --- | --- | --- |
| Home, busy | 1,005px | 1,033px |
| Home, the three task cards | 877px | 928px |
| Group | 539px | 559px |
| Stars, busy | 942px | 945px |
| Settings | 383px | 409px |
| The step after Connect | 464px | 481px |

Nothing is cut. A wrapped line is wrapped by its markup at its column's width, and a width measured
from a neighbour — a chip's, a count's, a fold's — measures the new face, so neither assumed the old
metrics. Two rows did:

- **Stars' filter row.** The tier picker took the 72px the look and feel gives any box, so the row
  wanted 217px of 205, and GridBag took the difference from the chips: *P…*, *F…*, *S…*. It was 3px
  over before, which pushed *⋯* a pixel past the edge. The picker now takes the 49px *T9+* needs,
  the width its comment always said it kept, and the chips share what is left.
- **A Drop luck list row's chip.** Five sprites beside a chip was a count that fitted *Very dry now*
  at 10; in the small face it passed the row's edge onto a line the row has no height for, which
  `DropLuckPanelTest` caught. The chip now takes its width first and the sprites what is left: five
  beside *Dry now*, four beside *Very dry now*.

The unit tests lay the sidebar out under Metal with RuneLite's font, where a box has no 72px least,
so the filter row is held by the renderer rather than a test. A copy of it that reports every label
or button narrower than its words, or past its row, found the *⋯* in all ten Stars scenes before and
nothing in any of the 48 scenes after.

### Proposed and not changed

- **The current step stays bold.** *The way there, step by step* set its title bold and white; in
  the bold face at 16 it is the largest line on its card, as a heading would be.
- **The world map and the box over the game** keep their own fonts: this is the sidebar's change.
  The world map's pins already use the small face.
- **A display at 125%** stays the player's choice in Windows and RuneLite; the plugin cannot draw
  sharper than the panel it is given.

## What the cards said twice, 26 December 2026

A review of the sidebar as released asked which lines a player reads and can do nothing with. Painted by the sidebar renderer and not yet seen in
a client, which `docs/live-checks.md` lists.

### Shortest Path, only while it draws

*Shortest Path draws each walk when you reach it.* stood under every route and every stop of a run,
and asked nothing of anybody. It is gone. *Shortest Path is drawing the walk for step 2.* stays: it
explains a line on the ground.

### A run's card, each thing once

- **The count is of every stop**, *1 of 4 done · 297 tiles left*, and the bar over it too. It was *1
  of 3 tracked done* over four numbered stops, where *tracked* is the plugin's own word for a stop it
  can witness. This reverses what *The bar on every run* settled. A stop that can only be visited
  now counts as done once it was: its row still says *Visited*, and the line of a finished run keeps
  the two apart. The count takes stops wherever they are on the list, so one replanted before its
  turn is in it. A port-task run says *1 of 4 stops done* as before and a charting run *charted*,
  where a task passed over with *Skip* counts for neither the bar nor the words.
- **No heading over the leg's steps.** *This leg · 26 tiles* said the length at the right edge of the
  stop just above it. The two hairlines stay, and set the steps apart from the stops.
- **What will tick a birdhouse** is said under the one the player is on. A birdhouse run said *Ticks
  when Time Tracking sees it seeded* under all four.

The farm run's second stop paints 309px where it painted 379.

### A finished run folds itself

The card of a finished run kept every struck stop and *Before you leave*, and hid the kinds of run
until *End run* was pressed on a run already over; the Port tasks card hid the tasks held the same
way. With the last stop done the picker and *Start run* are back at the top, and under them stand the
run's name, its bar, full, and *Run finished · 3 done, 1 visited*, until the next run takes their
place. The Port tasks card's tasks and *Start run* are back over the bar and *Run finished · 4 done*;
its heading names its one kind of run, so no name is repeated. *The farm run's picker steps aside*
hid the picker so a run being walked is not lost, and a finished run has nothing to lose.

With no End run to press, what that press took down goes by itself: the run's pins leave the world
map with the last stop, and a map restart no longer says a finished run was lost. *Cancel*, while a
new run is planned over a finished one, calls off the plan and says so on the card that was pressed.

The map still holds the run until the next one or three hours, and knows only the ticks a snapshot shows
it, so RuneLite closed and opened again in that time was sent the same run with stops to walk. The id
of the run a character last finished is kept (`farmRunFinished`, the character's own setting, sent
nowhere), and that run is not taken up again. A run with a stop left is, as before.

The finished farm run paints 133px where it painted 208, and a finished charting run 133 where it
painted 250.

### The ways fold once you are on your way

The short list of ways and *Prefer carried* stood over the steps from the first to the last, so the
step being walked was under three rows about a choice already made. Until the first step is done the
card is as it was. From the second step on only the list's link is left under the destination's name,
*All 6 routes ▾* in its own blue, and a press on it opens every way with *Prefer carried* beside it,
until it is folded again. For somebody still choosing, opening it also opens a quicker locked way on
what it needs; on the way it stays shut, and names its first need as every lock in that list does. A way picked from the opened list starts at its own first step, with the list
still open; Reroute shows the short list again, being a new choice. A first step that is a walk of a
few tiles is done at once, so the list folds at once there. The strip of chips a map without the
ranking sends is as it was.

### A friend's row without a grey button

With *Group on the world map* on, every friend's row carried a grey *On world map*, a button that did
nothing and repeated a choice made in Settings. The row has *Route* alone then, and nothing takes the
button's place. With that layer off, *World map* and *Hide on map* are as they were.

## What a new player is told, 26 December 2026

The same review followed a player who has just installed the plugin and knows none of its words. Painted by the sidebar renderer and not yet seen in a
client.

### What Connect is for

The first page was *Not connected*, *Connect* and an invite field, and the one sentence that said
more was the button's tooltip. The status card says it now, in five short grey lines under *Not
connected*: *Connect for step-by-step routes, farm runs and stars from osrs-map.com, alone or with
friends. You choose what to share next.* A player comes from the Hub's own line about the plugin, so
what was missing was that it works alone and that nothing is shared yet. The name is the server
Connect will ask, the player's own map address included, and the line goes once a group is joined.
The button has no tooltip there, except over a pasted invite, which it joins. A fresh install is
217px where it was 157; *Before a group is joined* kept that page bare for a reader who already knew
what the button was for.

### The first run in the list, and the last one picked

The farm run card opened on *Ready now*, which can only be planned from patches the plugin has seen
the player's crops in. A new player has shown it none, so the first press on *Start run* was refused
in pink, with *Herb run*, which works at once, one line lower in a closed list. The list opens on
*Herb run* and *Ready now* is second; the other nine keep their order.

It also went back to its first line each time RuneLite started. What was picked last is kept now
(`farmRunKind`, by the kind the map plans, this plugin's own setting, sent nowhere) and is what the
card opens on, so somebody who starts *Ready now* every day picks it once and finds it there from then
on. With nothing kept, or a kind this version does not list, the card opens on *Herb run*.

This plugin waits for the website's part of this. That leaves the patches a player's quests, diaries
or Farming level do not open yet out of a run started here, once *Your account* is shared. Without it
a new player's first herb run can begin at a patch behind a quest.

### Four sentences

- **Who sees it.** The sharing step opened with *Your group sees your character name and what's
  ticked*, to somebody whose group Connect had made a second before. It says who that is: *People
  invited to this group see what's ticked.* (It named the character name too until the next day, when
  the name joined *Your account*.)
- **What Not now leaves.** Its tooltip said that nothing is shared. *Search, routes and stars still
  work* stands in it now.
- **An empty Group tab.** The map sends the friends who are on, so *Just you so far* was said to a
  group of five whose others were offline. It reads *Nobody else is on right now. Copy invite adds a
  friend.*, which is true of both, and names the button over the tabs.
- **Shortest Path.** Nothing in the sidebar told a player without it that walks can be drawn on the
  ground. *Follow*'s tooltip does, while that plugin is not running. No line was added to a card.

### Drop luck's answer, under the drop it is about

The verdict, *Had*, *Since last drop*, the strip and *Next 100 kills* stood under every drop and a
hairline, so on Nex they were the last thing in the sidebar, and pressing another drop changed words
that were out of sight. They open right under the row picked now, with no line between, and the
other drops follow. The card opens on *Any unique*, its first row, or on the first drop where a page
lists no uniques, so the answer is at the top of it. The first eight rows of a long table and *Show
all* stay.

This turns round what the map wrote on 14 November 2026 and the sidebar had followed since: details
under the row "would have moved the answer of every card for the sake of three" long tables. It was
not three cards here. The map's card is a page of its own with the answer in view, and keeps its
order; the sidebar's is a column under four other cards, where every table with more than a few drops
pushed its answer off the screen.

The cost is that a press on a lower drop closes the answer above it and the rows move up by its
height. So the press brings the row and its answer into view when that would take them off the top of
the sidebar, as a press on a star does on Stars; with both in view nothing scrolls.

*212 kills counted* under a card said the card's own second line again, or, under Barrows, counted
monsters that were not on it. It is under **All monsters** alone. The separate Drop Luck plugin
changed the same way on the same day.

## Connect shares, 27 December 2026

A player pressed Connect, then chose what to share in a step with every box already ticked, then had
the same three boxes in Settings and six switches cut another way on RuneLite's own page. The choice is not needed: a group is people the player invited, and the map's
routes, runs and friends are made of what is shared. Other plugins that share with a group ask nothing
when they connect, and the two that show live positions let the place be hidden, the Wilderness and
PvP worlds apart. Seen as pictures of the real panel, not yet in a client: `docs/live-checks.md`
lists what to look at.

- **Connect is the choice.** The line over it says what the group sees and that Settings can hide the
  player's position; its tooltip has the rest. The step after it is gone, so a first Connect opens on
  Home. Settings before it says *Nothing yet. Connect starts sharing with your group*, since every
  box is still off there and an empty one would say the opposite of what the press does.
- **One box, Where you are,** and *Hide me in the Wilderness* under it, there while something of the
  place is shared. It starts off. Hidden, the dot, the world and a death there are not sent; what the
  player does, their kills and their drops are.
- **No box for the account or the loot.** Leave group stops them. A player who shares less, from an
  older version, reads *Not shared:* and what, with **Share these too** beside it, which turns on
  exactly those and never the place. Nothing on the page takes them back one by one.
- **The name.** The group sees the character's. A field for another, *Name your group sees*, stood empty
  until somebody typed in it and needed a line to say that empty meant the character's, so it is gone. A name typed in an older
  version still wins, since the character's was not shared: *Your group sees you as* and that name, with
  **Show my character's name** beside it.
- **The line over Connect is four lines, not seven.** It says what comes from the map in a few words, then
  what the group sees, the name included. That Settings can hide the place moved to its tooltip.
  The same evening it went to three: *Routes, Slayer, farm runs, stars and more. Share your location and progress
  with your group.* The seven things listed are in the tooltip and in Settings.
- **RuneLite's page shows no sharing choice.** The name, the name to show instead, the four group
  switches, *Where you died*, both halves of *Group in RuneLite* and *Minutes before a meetup* left it:
  23 settings became 13, the map's address and what the plugin draws in the game, which is the
  heading the page opens on. What is still read is hidden there and keeps its key and its value. The
  reminder's tooltip says the five minutes that page used to show.
- **The four switches were copies**, drawn nowhere once that page stopped drawing them. They are gone,
  and so is the code that kept them in step with their fields.
- **An update never shares more.** The first start on an older profile deletes the four switches. One
  that had been turned off while the plugin was disabled takes its fields off with it, as it would
  have at that start; one found on turns nothing on. The rule of 12 November that turned *Where you
  died* on once for a player who shares their position is gone too. Every version since 1.3.0 could keep
  a typed name while the character name was the one shown: that typed name is cleared, switches or no
  switches in the profile, so the group sees the name it saw. 1.2.0 showed the typed one over the
  character's, so a profile last opened there keeps it and the character name goes off.
- **A dash turns off.** *Where you are* partly shared shows a dash, and pressing it used to turn all of
  it on, so a player who meant to stop sharing shared what they had left out. It turns all of it off
  now. The rows under *In your game* still turn on from a dash, since they only draw here, but for
  *Group in RuneLite*: either half of it keeps a connection open, so pressing its dash closes it.
- **Two lines that were not true.** The tooltip of *Boats and Route here* ended *Nothing leaves this
  computer*, though Route here sends the spot and where you stand; a row over several settings says
  each one's own line now. The note under *Loot and milestones* left out the kills, and read as if two
  weeks were how long all of it is kept: *kills, drops and levels; news kept two weeks*.

## A trip in time, a walk in tiles, 27 December 2026

A row read *Fremennik sea boots 31t* over a step that read *Walk 23t*. Both were right: the map prices
a whole trip in tiles run, the cast and the ride included, and the step is the walk alone. Side by side
they read as a mistake, and nothing in the sidebar said what the letter was. The website's list already
said the time, and now the sidebar does too.

- **A way says its time**, *5s*, *20s*, *1m30s*, *7m*: to the nearest five seconds under a minute, in
  half minutes up to five and in whole ones above, from the same sum as the website (`TravelTime` here,
  `lib/travel-units.ts` there). There is no space, as in a star's *~46m left*, but no *~* either: the
  mark on every row was too much, and the tooltip says *about 20s, at running pace*. Never less
  than *5s*, since even a cast is a menu and a press.
- **A difference is said the same way**, *saves 30s* on a locked way and *About 30s slower than yours*
  under an opened one, and one under two and a half seconds is not claimed: *About the same time as
  yours*. The order still comes from the exact price, so two ways in a row may say the same time.
- **A walk says its tiles in the word**, *Walk 23 tiles east*, in the sidebar and in the box over the
  game. The map still sends the letter, which older versions print; `RouteWire` spells it out as it
  reads the step.
- **Runs and Search keep tiles**, *29t* at a stop, *104 tiles left* and *~210t* on a found place, as
  the website's do.
- **The room.** *20s* takes no more than *72t* did, so the longest pair at Chambers of Xeric bank keeps
  its spaces. Seen as pictures of the real panel, not yet in a client.

## Connect is the one choice, 27 December 2026

Most of the options above, *Show what's sent* and *Where you are* among them, were there only for the way
sharing used to work. A group is people the player invited,
and most of the page existed to describe states only an older version could leave: partly shared, not
shared, *Share these too*, a typed name.

- **Connect shares everything, and there is no choice per field.** The 27 settings, *Where you are* and the
  lines about what is left out are gone. The one setting is *Hide me in the Wilderness*. To stop, leave the
  group or turn the plugin off.
- **Show what's sent is gone.** It printed JSON, which few players read. Every field is listed in
  [Network and storage](network.md#what-your-group-sees), and the source is public.
- **Nobody shares more than before without pressing Connect.** A player who shared everything, under the
  character's own name, notices nothing. Anybody else keeps the group and sees *Press Connect* over the
  line that says what the group sees, with nothing sent until the press. This replaces the rules of the
  sections above for reading an older profile, so what they say about dashes, switches and typed names is
  history.
- **The status card says nothing about sharing while all is well.** *Sharing everything* was true of every
  connected player, so it said nothing. *Hidden in the Wilderness* shows while that box is on.
- **Other cards stopped asking.** Farm run and Port tasks said which choice to turn on before a run could
  start. There is none left to turn on.
- **The meetup reminder is always five minutes.** The number could be changed only on RuneLite's page,
  which no longer showed it.

### Every card is on Home before it has anything, 31 December 2026

Farm run and Slayer were always on Home, and a clue, Port tasks and Drop luck came only with a scroll
held, a task held or a kill counted, so a player who had not done any of it could not know they were
there. All five show once connected. *Clue scroll* says *Get one and it shows at the top, with the way
there.*, and steps aside for the card in *Now* that a held clue has always had. Port tasks says *Take
one from a port's task board and it shows here.*, as Slayer says where its task comes from, and until
the game has settled it says to wait instead: a player with tasks is never told to take one. Drop luck
says *Kill a monster and your drop luck shows here.* under its heading. Neither that nor the clue's line
is said at the login screen, where there is no character to ask it of. A destination and a grave still
show only while there is one: those are events, not something to go and start.

## A picture on every port task, 1 January 2027

The Port tasks card was the one card of words alone: three bounties read as three paragraphs, where a
farm stop and a route step each start with a picture.

- **The crate or the part, 16px, at the left of the task.** The names and the lines under them start in
  one column beside it. A delivered task's picture fades with its words.
- **A crate says which port it is for.** The game paints its crates in thirty liveries, one for each port
  a courier delivers to, so three couriers are told apart as they are in the hold.
- **A run's task lines have the same pictures.** One a task rather than one a stop, since a port may take
  one task's crates and hand over another's.
- **Read here, and sent nowhere.** The game's own task table names the item, and the client draws it. The
  map still sends a run's tasks by id and words. Until the slots are read there is no picture and no
  place kept for one.

Seen as pictures of the real panel, not yet in a client.

## A monster's own picture, 1 January 2027

Bosses had their hiscore icon on Drop luck, and every other monster was its name alone. The Slayer card
had no picture of what the task is at all.

- **The Slayer task starts with its monster**, 25px, the size of a boss icon, and keeps it while the card
  is folded. **Boss versions** have their boss icons.
- **Drop luck has the same pictures**, on the card and in *All monsters*.
- **The pictures are items the game draws of a monster**: most from its Slayer skill guide, the rest masks,
  ensouled heads, a house's guards and the Thieving guide's people. `game-reads.txt` lists them by the
  names the Slayer tasks and the kills use.
- **Never a stand-in.** RuneLite's own Slayer box shows a feather for birds and an amulet for ghosts. Beside
  a name that already says it, that reads as something to bring. Fire giants, ghosts, crocodiles and the
  others the game has no picture of are their names, with no gap held.

Seen as pictures of the real panel, not yet in a client.

## One list for every way into a group, 1 January 2027

A player shown *Switch ▾* asked what the code beside each group was for, what *Switch* did that *Join* did
not, and what to do with a code a friend had typed in the game rather than sent as a link. The sidebar had a
button for each way in, *Paste*, *Join*, *Join my clan's group* in two places and *Join another group…* in a
menu, and nothing that said how they differed.

- **Two parts, two words.** *Your other groups* are ones this RuneLite is in already: **Switch** goes there and
  asks nobody. The lines under them are for one it is not in: **Join** beside the clan's name, **Join** beside the box for an
  invite, and **Ask ▾** beside a friend's.
- **In the sidebar, not a menu.** **Join or switch ▾** opens it under itself and folds it. A menu cannot hold a
  box to type in, and closed on the press that was to be read about.
- **One button, Join, whatever is in the box.** With nothing in it, a press reads the clipboard once and joins the
  invite there. *Paste* was a word for what the button did rather than for what the player wanted. A group's code alone is
  only put in the box, as before, because its letters can spell a word.
- **Names without codes.** The code admits nobody new to a group somebody runs, so beside a name it was only a
  question. It shows when two remembered groups have one name, where it is the only difference.
- **A code for the game's chat.** A link cannot be typed or pressed there. **Invite friends** copies the link,
  with one button, and the card under it has eight characters for the same invite, in the largest type in the
  sidebar, with how long they work. They always have a digit, so no word is ever taken for one.
- **Bob's group.** Two friends who each pressed Connect had two groups called *Our group*. A new one is called after
  the character who made it. *Our group* is left to a group made on the login screen until somebody logs in, and to
  groups that had the name already.
- **One card before a group.** The first screen was the status card, a wide orange button, a heading, *Or join
  friends*, and a second card with a box that took three things. Asked what Connect did that Join did not, a player
  could not say. Every way in is now a line of the one card, each with what it is and its press at the same edge:
  *Your own group*, *Alone, or invite friends*, **Connect**; the clan; the box; *A friend's group*. Connect is the
  orange one, and small because its line says what it is for. In a group the wide orange button is **Open the map**, as before.
- **One short line under *Not connected*.** It had three: what Connect was for, and what a group sees. There
  are four ways to start, so a sentence that began with *Connect* spoke of one of them, and whoever installed the plugin has
  just read what it does. *Your group sees where you are.* stays, since RuneLite's warning at the install speaks of the
  map's server and not of the other players. The rest is in its tooltip.
- **A friend is picked, not typed.** A friend's name went in the same box, and nothing on the screen said it
  could. Only a friend who looks online can be asked, and the game's list has every one of them, so a list needs no
  box: **Ask ▾** opens it, in order of name, and a press of a name asks. Past six names it keeps its height and
  scrolls. It cannot say who has the plugin: that would take sending everybody's friends list to the map, which their
  friends never agreed to.
- **A world, in the game's own colours.** Each name has its world beside it, green on the player's own and yellow on
  another, as the game's friends list draws them. The word *online* over the list said less, and a coloured dot
  alone had to be explained. Any world will do, which the hover says.
- **The friends come last.** Their list opens under their line, and with the box under it every opening pushed
  the box down.
- **A way that is not there yet keeps its line.** With no friend online the line says so, and that both need private
  chat on; in no clan, *Join a clan in the game, then join its group here.* Hidden, as both were, nobody in that place
  could know there was such a way.
- **Somebody presses Let in.** A friends list holds people met once, and a group shows where everybody is, so
  being a friend only lets somebody ask. The question is over everything else in the sidebar, in every tab, since it
  is the one thing there that another person is waiting for, and it goes by itself when they stop.
- **Invite friends, and Done.** It was *Copy invite*, over *Or type this code in the game:*. Seen in the game, a player
  asked who was to type it and where, and wanted to put the card away while the code still worked. The button says what it
  is for, the card what happened and what to do with the code, *Or tell them this code:*, and **Done** hides the card and ends nothing.
- **One open at a time.** With the list open too, a code to give away stood over a box to type one in. Opening either folds
  the other. All three under one button was drawn and not taken: inviting is pressed most and would be two presses, and it
  brings people here where the others take the player away.
- **Rename group is in Settings.** It was the last line of the list, in orange under *A friend's group*, and read as
  renaming the friend's. It is beside **Leave group**, under *Your group*, and says how it went there.
- **Left out.** A friend's chat channel as a way in, which was built and taken out: it needed a second setting
  for who may join, and it let people in whom nobody had looked at. And a right-click on a friend in the game's list, which would have put the map's invites in the game's
  menus, and a second button to copy the code: it is there to be typed.
