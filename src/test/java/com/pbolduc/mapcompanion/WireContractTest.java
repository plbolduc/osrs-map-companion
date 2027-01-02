/*
 * Copyright (c) 2026, pbolduc
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 *
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
 * FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
 * DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
 * SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
 * CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
 * OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
 * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package com.pbolduc.mapcompanion;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import org.junit.Test;

/**
 * The wire format, as two files both repositories read.
 *
 * <p>{@code snapshot.json} is what this plugin sends, produced here from the real
 * {@link CompanionSnapshot} with every field populated and serialized by Gson exactly as
 * {@link RelayClient} does. {@code reply.json} is what this plugin reads back, and it is parsed
 * here into the real {@link RelayResponse}. The map's {@code lib/plugin-contract.test.ts} reads
 * the same two files from this repository: it runs the snapshot through its normalizer and
 * asserts nothing is dropped, and it asserts its own reply carries every key the reply fixture
 * does, and that a destination's {@code route} is the one it describes. That replaces the map
 * reading these {@code .java} files with regular expressions, which
 * broke on formatting and could not see a field it did not already know to look for.
 *
 * <p>The checks here are about completeness, both ways, because an incomplete fixture proves
 * nothing and a stale one proves the wrong thing: a field added to either class and left out of
 * its fixture fails, naming the field, and so does a key the reply or stream fixture keeps after
 * the field that read it is gone. When the
 * snapshot's shape changes on purpose, regenerate its fixture with {@code CONTRACT_WRITE=1
 * ./gradlew test --tests '*WireContractTest*'} and commit it — the map's check then says whether
 * the map still reads everything, which is the point of having the file.
 */
public class WireContractTest
{
	private static final Path SNAPSHOT = Paths.get("src", "test", "resources", "contract", "snapshot.json");
	private static final Path REPLY = Paths.get("src", "test", "resources", "contract", "reply.json");
	/** A frame on the held stream with members asked for; the map's contract test reads it too. */
	private static final Path STREAM = Paths.get("src", "test", "resources", "contract", "stream.json");
	/**
	 * The map's port-task run, which the map's contract test holds equal to its own. The reply and
	 * the stream carry a farm run, whose stops have no task ticks and sail no voyage, so this is the
	 * fixture that vouches for those two fields of a stop: see {@link #withPortTaskStops}.
	 */
	private static final Path PORT_TASK_RUN = Paths.get("src", "test", "resources", "contract", "port-task-run.json");

	@Test
	public void theSnapshotFixtureIsWhatThisPluginSends() throws IOException
	{
		CompanionSnapshot snapshot = everyFieldSet();
		assertEveryFieldSet("CompanionSnapshot", snapshot);
		String sent = new Gson().toJson(snapshot);
		if ("1".equals(System.getenv("CONTRACT_WRITE")))
		{
			JsonElement tree = parse(sent);
			String pretty = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(tree);
			Files.createDirectories(SNAPSHOT.getParent());
			Files.write(SNAPSHOT, (pretty + "\n").getBytes(StandardCharsets.UTF_8));
		}
		String committed = new String(Files.readAllBytes(SNAPSHOT), StandardCharsets.UTF_8);
		assertEquals("the snapshot's shape changed; regenerate the fixture (see the class comment) and "
					 + "let the map's contract test say whether it still reads everything",
					 parse(committed), parse(sent));
	}

	@Test
	public void theReplyFixtureFillsEveryFieldThisPluginReads() throws IOException
	{
		String committed = new String(Files.readAllBytes(REPLY), StandardCharsets.UTF_8);
		RelayResponse reply = new Gson().fromJson(committed, RelayResponse.class);
		withPortTaskStops(reply.directive.run);
		withComparisons(reply.directive.destination.route);
		assertEveryFieldSet("RelayResponse", reply);
		assertTrue(reply.claimed);
		assertEquals("Sunday hunt", reply.groupName);
		assertEquals(Integer.valueOf(302), reply.directive.destination.world);
	}

	/**
	 * The group's friends and meetups, in the shape the map describes in {@code lib/contract/social.json}:
	 * the fixtures carry that description as it stands, on the reply and on the stream alike, and
	 * this holds the plugin to reading every leaf of it as what it is.
	 */
	@Test
	public void theFixturesCarryTheMapsFriendsAndMeetups() throws IOException
	{
		for (Path fixture : new Path[]{REPLY, STREAM})
		{
			String committed = new String(Files.readAllBytes(fixture), StandardCharsets.UTF_8);
			RelayResponse.Directive directive = fixture == REPLY
				? new Gson().fromJson(committed, RelayResponse.class).directive
				: new Gson().fromJson(committed, RelayResponse.StreamDirective.class);
			assertEquals(3, directive.roster.size());
			RelayResponse.RosterRow cara = directive.roster.get(0);
			assertEquals("cara", cara.id);
			assertEquals("#f472b6", cara.colour);
			assertEquals("online", cara.presence);
			assertEquals("near Lumbridge Castle", cara.near);
			assertEquals(Boolean.TRUE, cara.nearYou);
			assertTrue(cara.routable);
			assertEquals("Woodcutting 80", cara.news.title);
			assertEquals("Woodcutting", cara.news.skill);
			assertEquals("nothing to say of a friend who is not killing anything", null, cara.luck);
			assertEquals("Nex · very dry right now", directive.roster.get(1).luck);
			assertEquals("Abyssal whip", directive.roster.get(1).news.title);
			assertEquals("a drop names its item, whose sprite the news line draws", Integer.valueOf(4151), directive.roster.get(1).news.itemId);
			assertEquals("a friend who shares no position has no world and no landmark", null, directive.roster.get(2).near);

			assertEquals(1, directive.events.size());
			RelayResponse.Meetup hunt = directive.events.get(0);
			assertEquals("star-hunt", hunt.id);
			assertEquals(Integer.valueOf(302), hunt.world);
			assertEquals(1800003600000L, hunt.startsAtMs);
			assertEquals("maybe", hunt.mine);
			assertEquals(4, hunt.who.size());
			assertEquals("arrived", hunt.who.get(3).answer);
			assertEquals(Boolean.TRUE, hunt.who.get(1).you);
		}
	}

	/**
	 * A destination's route, in the shape the map describes in {@code lib/contract/destination-route.json}.
	 *
	 * <p>The fixture carries that description as it stands, and the map's contract test holds the two
	 * to each other leaf for leaf; this holds the plugin to reading every leaf of it as what it is —
	 * the walk that has no floor reads as no floor, not as one, and the unpriced way as unpriced.
	 */
	@Test
	public void theReplyFixtureCarriesTheMapsRoute() throws IOException
	{
		String committed = new String(Files.readAllBytes(REPLY), StandardCharsets.UTF_8);
		RelayResponse.Route route = new Gson().fromJson(committed, RelayResponse.class).directive.destination.route;
		assertEquals("shared", route.origin);
		assertEquals(4, route.options.size());
		RelayResponse.RouteOption best = route.options.get(0);
		assertTrue(best.best);
		assertEquals(Integer.valueOf(52), best.tiles);
		assertEquals("method", best.steps.get(0).slot);
		assertEquals("Standard spellbook", best.steps.get(0).detail);
		assertEquals(Arrays.asList("Ten seconds to cast, and a combat hit stops it"), best.steps.get(0).notes);
		assertTrue("a teleport is not a walk", !best.steps.get(0).walk);
		assertEquals("a spell's picture is its icon's sprite", Integer.valueOf(356), best.steps.get(0).spriteId);
		assertEquals("and not an item", null, best.steps.get(0).itemId);
		assertEquals("a walk has no picture", null, best.steps.get(1).spriteId);
		assertTrue(best.steps.get(1).walk);
		assertEquals(Integer.valueOf(2), best.steps.get(1).at.plane);
		RelayResponse.RouteOption walk = route.options.get(1);
		assertTrue(!walk.best);
		assertEquals(null, walk.tiles);
		assertEquals(null, walk.steps.get(0).at.plane);
		assertEquals(3208, walk.steps.get(0).at.x);
		RelayResponse.RouteStep tablet = route.options.get(2).steps.get(0);
		assertEquals("an item's picture is its sprite", Integer.valueOf(8008), tablet.itemId);
		assertEquals(null, tablet.spriteId);
		RelayResponse.RouteOption sail = route.options.get(3);
		assertEquals(Arrays.asList("boarding-walk", "board", "sail", "dock"),
					 Arrays.asList(sail.steps.get(0).slot, sail.steps.get(1).slot, sail.steps.get(2).slot, sail.steps.get(3).slot));
		assertTrue("the walk to the boat is a walk", sail.steps.get(0).walk);
		assertTrue("boarding is not", !sail.steps.get(1).walk);
		assertEquals("Port Sarim", sail.voyage.from);
		assertEquals("Catherby", sail.voyage.to);
		assertEquals(5, sail.voyage.line.length);
		assertEquals(2797, sail.voyage.line[4][0]);
		assertEquals("met", sail.voyage.gates.get(0).tier);
		assertEquals("a voyage's fixture survives this plugin's own reader whole",
					 new Gson().toJson(sail.voyage), new Gson().toJson(RouteWire.voyage(sail.voyage)));

		String streamed = new String(Files.readAllBytes(STREAM), StandardCharsets.UTF_8);
		RelayResponse.StreamDirective frame = new Gson().fromJson(streamed, RelayResponse.StreamDirective.class);
		assertEquals("the stream carries the same route the reply does",
					 new Gson().toJson(route), new Gson().toJson(frame.destination.route));
	}

	@Test
	public void theStreamFixtureFillsEveryFieldThisPluginReads() throws IOException
	{
		String committed = new String(Files.readAllBytes(STREAM), StandardCharsets.UTF_8);
		RelayResponse.StreamDirective frame = new Gson().fromJson(committed, RelayResponse.StreamDirective.class);
		withPortTaskStops(frame.run);
		withComparisons(frame.destination.route);
		/* A friend's question has no clan in it, and is read into the clan question's class for the rest. */
		frame.friendAsks.get(0).clan = "none";
		assertEveryFieldSet("StreamDirective", frame);
		assertEquals("Big Rob", frame.members.get(0).name);
		assertEquals(Integer.valueOf(302), frame.members.get(0).world);
	}

	/**
	 * The other half of completeness: every key the reply and stream fixtures carry is one this
	 * plugin reads. The map's contract test proves its reply carries every key in these two files,
	 * so a key left here after its field went keeps the map proving it sends something nothing
	 * reads. Each fixture goes through its class and back, nulls kept, and a key that does not
	 * come back is named. The map's own descriptions ({@code farm-run.json}, {@code search.json}
	 * and the rest) are not held to this: the map keeps them equal to its copy, and the plugin
	 * reading a part of one is how they are meant to be read.
	 */
	@Test
	public void theReplyAndStreamFixturesCarryOnlyKeysThisPluginReads() throws IOException
	{
		Gson gson = new GsonBuilder().serializeNulls().create();
		Map<Path, Class<?>> fixtures = new LinkedHashMap<>();
		fixtures.put(REPLY, RelayResponse.class);
		fixtures.put(STREAM, RelayResponse.StreamDirective.class);
		List<String> unread = new ArrayList<>();
		for (Map.Entry<Path, Class<?>> fixture : fixtures.entrySet())
		{
			String committed = new String(Files.readAllBytes(fixture.getKey()), StandardCharsets.UTF_8);
			collectUnread(fixture.getKey().getFileName() + ":", parse(committed),
				gson.toJsonTree(gson.fromJson(committed, fixture.getValue())), unread);
		}
		assertEquals("keys a fixture carries that its class does not read; drop them, so the map stops "
			+ "proving it sends them", Collections.emptyList(), unread);
	}

	private static void collectUnread(String path, JsonElement committed, JsonElement read, List<String> unread)
	{
		if (committed.isJsonObject())
		{
			for (Map.Entry<String, JsonElement> entry : committed.getAsJsonObject().entrySet())
			{
				String key = path.endsWith(":") ? path + entry.getKey() : path + "." + entry.getKey();
				if (read.isJsonObject() && read.getAsJsonObject().has(entry.getKey()))
				{
					collectUnread(key, entry.getValue(), read.getAsJsonObject().get(entry.getKey()), unread);
				}
				else
				{
					unread.add(key);
				}
			}
		}
		else if (committed.isJsonArray())
		{
			JsonArray items = committed.getAsJsonArray();
			for (int i = 0; i < items.size(); i++)
			{
				String key = path + "[" + i + "]";
				if (read.isJsonArray() && read.getAsJsonArray().size() > i)
				{
					collectUnread(key, items.get(i), read.getAsJsonArray().get(i), unread);
				}
				else
				{
					unread.add(key);
				}
			}
		}
	}

	/**
	 * A snapshot with every field populated, using values the map's normalizer accepts — an
	 * unknown account type or patch state would be dropped on the map's side for the right
	 * reason and read as drift.
	 */
	static CompanionSnapshot everyFieldSet()
	{
		CompanionSnapshot s = new CompanionSnapshot();
		s.runReceiverVersion = 1;
		s.slayerPreferences = new CompanionSnapshot.SlayerPreferences();
		s.member = new CompanionSnapshot.Member("b3f1c2d4-0000-4000-8000-000000000000", "Zezima");
		s.member.characterName = "Zezima";
		s.accountType = "gim";
		s.world = 444;
		s.worldFlags = Arrays.asList("members");
		s.pos = tile(3185, 3436, 1);
		s.instanced = true;
		s.instanceLayout = "copy";
		Map<String, Integer> skills = new LinkedHashMap<>();
		skills.put("Mining", 72);
		skills.put("Agility", 61);
		skills.put("Total", 1650);
		s.skills = skills;
		Map<String, String> quests = new LinkedHashMap<>();
		quests.put("Lost City", "finished");
		quests.put("Fairytale II - Cure a Queen", "in_progress");
		s.questStates = quests;
		s.questLog = new LinkedHashMap<>(quests);
		s.questLog.put("Cook's Assistant", "finished");
		Map<String, String> diaries = new HashMap<>();
		diaries.put("Falador", "hard");
		s.diaries = diaries;
		s.travelUnlocks = new HashMap<>();
		s.travelUnlocks.put("ates-darkfrost", true);
		s.travelUnlocks.put("ates-ralos-rise", false);
		s.house = "rellekka";
		s.garden = new GardenChoices();
		s.garden.fairyRing = 1700000000000L;
		s.garden.spiritTree = -1700000000001L;
		CompanionSnapshot.Boat moored = new CompanionSnapshot.Boat();
		moored.slot = 1;
		moored.dock = 6;
		moored.port = "Catherby";
		moored.focus = "greater";
		/* A capsized boat: at no dock, so the map leaves it out of where voyages start. */
		CompanionSnapshot.Boat capsized = new CompanionSnapshot.Boat();
		capsized.slot = 3;
		capsized.focus = "none";
		s.boats = Arrays.asList(moored, capsized);
		CompanionSnapshot.Birdhouse house = new CompanionSnapshot.Birdhouse();
		house.id = "meadow-north";
		house.state = "seeded";
		house.observedMsAgo = 120_000;
		s.birdhouses = Arrays.asList(house);
		s.hunterRumour = AssignmentReader.assignment("Red salamander", "Wolf");
		s.mahoganyHome = AssignmentReader.assignment("Jess", "Expert");
		s.farmingContract = AssignmentReader.assignment("Snapdragon", "herb");
		/* Port Sarim spice delivery, its one crate collected; the tern bounty with 9 of 15 feathers owed. */
		s.portTasks = new CompanionSnapshot.PortTasks();
		s.portTasks.slots = Arrays.asList(
			portSlot(0, "courier", 2, 1, 0, null),
			portSlot(1, "bounty", 438, null, null, 9),
			portSlot(2, "empty", null, null, null, null),
			portSlot(3, "locked", null, null, null, null),
			portSlot(4, "unknown", null, null, null, null));
		s.portTasks.hold = 60;
		s.seaCharts = Arrays.asList(0, 3, 167);
		CompanionSnapshot.MortimerTask gargoyles = new CompanionSnapshot.MortimerTask();
		gargoyles.taskId = 46;
		gargoyles.taskName = "Gargoyles";
		gargoyles.mortifier = "superior";
		gargoyles.value = 250;
		CompanionSnapshot.MortimerTask kurask = new CompanionSnapshot.MortimerTask();
		kurask.taskId = 45;
		kurask.taskName = "Kurask";
		kurask.mortifier = "quantity";
		kurask.value = -20;
		s.mortimerOffer = Arrays.asList(gargoyles, kurask);
		s.dailies = new LinkedHashMap<>();
		s.dailies.put("zaff-battlestaves", true);
		s.dailies.put("bert-sand", false);
		s.stashUnits = new HashMap<>();
		s.stashUnits.put(28960, true);
		Map<String, String> rewards = new HashMap<>();
		rewards.put("Varrock", "medium");
		s.diaryRewards = rewards;

		/**
		 * Built by the real outbox rather than by hand, so the fixture carries the kinds and the
		 * field sets the plugin actually emits — `reward` and `level` each fill a
		 * different subset of one class. Only the two random values, the event id and the
		 * session, are pinned — to fixed UUIDs, because the map refuses anything else there and
		 * `UUID.randomUUID()` is what the outbox really sends.
		 */
		MilestoneOutbox outbox = new MilestoneOutbox();
		outbox.reward(new RewardObservation("item", "Abyssal whip", 4151, 1, "npc", "Abyssal demon", true, 1_000L), 1_000L);
		outbox.levelUp("Mining", 72, 2_000L);
		outbox.quest("Dragon Slayer I", 3_000L);
		outbox.diary("Varrock", "hard", 3_000L);
		List<CompanionSnapshot.Milestone> milestones = outbox.take(5_000L);
		for (CompanionSnapshot.Milestone m : milestones)
		{
			m.id = String.format("00000000-0000-4000-8000-%012d", m.sequence);
			m.session = "11111111-1111-4111-8111-111111111111";
		}
		s.milestones = milestones;
		s.detailsTruncated = true;
		s.capabilities = Arrays.asList("amuletOfGlory", "dramenStaff");

		s.slayer = new CompanionSnapshot.Slayer();
		s.slayer.taskName = "Kalphites";
		s.slayer.remaining = 43;
		s.slayer.areaName = "Kalphite Lair";

		s.clue = new CompanionSnapshot.Clue();
		s.clue.tier = "hard";
		s.clue.text = "Talk to the bartender.";
		s.clue.itemId = 2722;
		s.clue.coordTile = tile(3094, 3491, 0);
		s.clue.mapTile = tile(3167, 3360, 0);

		CompanionSnapshot.Patch patch = new CompanionSnapshot.Patch();
		patch.id = "falador-herb";
		patch.state = "growing";
		patch.produce = "Ranarr weed";
		patch.stagesLeft = 4;
		patch.readyInMinMs = 60 * 60_000L;
		patch.readyInMaxMs = 80 * 60_000L;
		patch.observedMsAgo = 1_000L;
		patch.completionId = "replant-26";
		patch.completedMsAgo = 5_000L;
		s.farming = new CompanionSnapshot.Farming();
		s.farming.patches = Arrays.asList(patch);
		s.farming.progressVersion = 1;

		CompanionSnapshot.Drop whip = new CompanionSnapshot.Drop();
		whip.item = "Abyssal whip";
		whip.obtained = 1;
		whip.killsAtLast = 100;
		whip.trackedSinceKill = 3;
		whip.boostedSinceLast = 12;
		whip.boostedWatched = 40;
		whip.sharedSinceLast = 4;
		whip.shareSinceLast = 1.5;
		whip.sharedWatched = 10;
		whip.shareWatched = 4.25;
		CompanionSnapshot.Npc demon = new CompanionSnapshot.Npc();
		demon.npc = "Abyssal demon";
		demon.kills = 120;
		demon.drops = Arrays.asList(whip);
		demon.dropsComplete = true;
		demon.lastKillMsAgo = 90_000L;
		demon.ratedKey = "0a1b2c3d";
		/*
		 * More rows than the map once kept for a monster, so its contract test proves it reads every
		 * row this plugin can send: nine Barrows pieces had, which an ordinary log has by chest 200.
		 */
		CompanionSnapshot.Npc barrows = new CompanionSnapshot.Npc();
		barrows.npc = "Barrows";
		barrows.kills = 200;
		barrows.drops = new ArrayList<>();
		for (int i = 0; i < 9; i++)
		{
			CompanionSnapshot.Drop piece = new CompanionSnapshot.Drop();
			piece.item = "Barrows piece " + (i + 1);
			piece.obtained = 1;
			piece.killsAtLast = 20 * (i + 1);
			piece.trackedSinceKill = 0;
			/* As though a later piece's watching had begun after chest 20: the first piece had its one by then. */
			piece.obtainedAtWindow = i == 0 ? 1 : null;
			barrows.drops.add(piece);
		}
		barrows.dropsComplete = true;
		s.loot = new CompanionSnapshot.Loot();
		s.loot.npcs = Arrays.asList(demon, barrows);
		s.loot.current = "Abyssal demon";
		s.loot.currentOnTask = true;
		s.loot.pinned = new CompanionSnapshot.Pin();
		s.loot.pinned.npc = "Abyssal demon";
		s.loot.pinned.item = "Abyssal whip";

		s.death = new CompanionSnapshot.Death();
		s.death.tile = tile(3222, 3218, 0);
		s.death.msAgo = 60_000L;

		s.activeSkill = new CompanionSnapshot.ActiveSkill();
		s.activeSkill.skill = "Mining";
		s.activeSkill.msSinceLastDrop = 1_500L;
		s.idleMs = 0L;
		s.sentAtMs = 1_800_000_000_000L;
		return s;
	}

	private static CompanionSnapshot.Tile tile(int x, int y, int plane)
	{
		return new CompanionSnapshot.Tile(x, y, plane);
	}

	/** The instance parser, because the client's Gson (2.8.5) predates the static one. */
	@SuppressWarnings("deprecation")
	private static JsonElement parse(String json)
	{
		return new JsonParser().parse(json);
	}

	/**
	 * Every public instance field of this plugin's own classes is non-null, walking into nested
	 * objects, lists and maps. For a list of one class, a field counts as set when any element
	 * sets it — which is how the two kinds of milestone share one class — and that holds at every
	 * depth: a friend's news is a level for one friend and a drop for the next, so its skill and its
	 * item are each vouched for by whichever friend's news has one.
	 */
	private static CompanionSnapshot.PortTaskSlot portSlot(int slot, String state, Integer taskId, Integer taken,
		Integer delivered, Integer remaining)
	{
		CompanionSnapshot.PortTaskSlot w = new CompanionSnapshot.PortTaskSlot();
		w.slot = slot;
		w.state = state;
		w.taskId = taskId;
		w.taken = taken;
		w.delivered = delivered;
		w.remaining = remaining;
		return w;
	}

	/**
	 * The reply's run with the port-task fixture's stops beside its own, so a stop's fields are set
	 * when either kind of run sets them. Every other field of a run is still the reply's own to fill:
	 * the port-task fixture brings nothing to bring, no patch and no item.
	 */
	private static void withPortTaskStops(RelayResponse.FarmRun run) throws IOException
	{
		String json = new String(Files.readAllBytes(PORT_TASK_RUN), StandardCharsets.UTF_8);
		RelayResponse.FarmRun ports = new Gson().fromJson(json, RelayResponse.FarmRun.class);
		assertEquals(FarmRunWire.PORT_TASKS, ports.kind);
		List<RelayResponse.FarmStop> stops = new ArrayList<>(run.stops);
		stops.addAll(ports.stops);
		/* And the sea charting fixture's, which vouch for a stop's tool and its leg in numbers. */
		Path charting = PORT_TASK_RUN.resolveSibling("sea-chart-run.json");
		stops.addAll(new Gson().fromJson(new String(Files.readAllBytes(charting), StandardCharsets.UTF_8), RelayResponse.FarmRun.class).stops);
		run.stops = stops;
	}

	/** As with the stop kinds above, one real journey cannot exercise every
	 * picture, unmet requirement and combination of ways. The website holds all
	 * three examples to actual route output, including the cap on directions. */
	private static void withComparisons(RelayResponse.Route route) throws IOException
	{
		Gson gson = new Gson();
		List<RelayResponse.RouteOption> options = new ArrayList<>(route.options);
		List<RelayResponse.RoutePreview> previews = new ArrayList<>();
		if (route.compare != null)
		{
			previews.addAll(route.compare);
		}
		List<RelayResponse.Route> examples = new ArrayList<>();
		examples.add(gson.fromJson(Files.readString(REPLY.resolveSibling("route-comparison.json")), RelayResponse.Route.class));
		examples.addAll(Arrays.asList(gson.fromJson(Files.readString(REPLY.resolveSibling("route-extras.json")), RelayResponse.Route[].class)));
		for (RelayResponse.Route example : examples)
		{
			RelayResponse.Route clean = RouteWire.normalize(example);
			options.addAll(clean.options);
			if (clean.compare != null)
			{
				previews.addAll(clean.compare);
			}
		}
		route.options = options;
		route.compare = previews;
	}

	private static void assertEveryFieldSet(String path, Object value)
	{
		List<String> missing = new ArrayList<>();
		collectUnset(path, value, missing);
		if (!missing.isEmpty())
		{
			fail("fields the fixture leaves unset, so the contract cannot vouch for them: " + missing);
		}
	}

	private static void collectUnset(String path, Object value, List<String> missing)
	{
		if (value == null)
		{
			missing.add(path);
			return;
		}
		if (value instanceof Map)
		{
			if (((Map<?, ?>) value).isEmpty())
			{
				missing.add(path + " (empty)");
			}
			return;
		}
		if (value instanceof Collection)
		{
			Collection<?> items = (Collection<?>) value;
			if (items.isEmpty())
			{
				missing.add(path + " (empty)");
				return;
			}
			Object first = items.iterator().next();
			if (!ours(first.getClass()))
			{
				return;
			}
			for (Field field : publicFields(first.getClass()))
			{
				List<String> unsetInEvery = null;
				for (Object item : items)
				{
					if (read(field, item) != null)
					{
						List<String> nested = new ArrayList<>();
						collectUnset(path + "[]." + field.getName(), read(field, item), nested);
						if (unsetInEvery == null)
						{
							unsetInEvery = nested;
						}
						else
						{
							unsetInEvery.retainAll(nested);
						}
					}
				}
				if (unsetInEvery == null)
				{
					missing.add(path + "[]." + field.getName());
				}
				else
				{
					missing.addAll(unsetInEvery);
				}
			}
			return;
		}
		if (!ours(value.getClass()))
		{
			return;
		}
		for (Field field : publicFields(value.getClass()))
		{
			collectUnset(path + "." + field.getName(), read(field, value), missing);
		}
	}

	private static boolean ours(Class<?> type)
	{
		return type.getName().startsWith("com.pbolduc.mapcompanion.");
	}

	private static List<Field> publicFields(Class<?> type)
	{
		List<Field> out = new ArrayList<>();
		for (Field field : type.getFields())
		{
			if (!Modifier.isStatic(field.getModifiers()))
			{
				out.add(field);
			}
		}
		return out;
	}

	private static Object read(Field field, Object owner)
	{
		try
		{
			return field.get(owner);
		}
		catch (IllegalAccessException e)
		{
			throw new AssertionError(e);
		}
	}
}
