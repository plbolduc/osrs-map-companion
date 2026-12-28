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
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * What leaves the player's machine, held to a list.
 *
 * <p>RuneLite shows a warning when the plugin is installed, the README names the server, and the
 * line over Connect says what a group sees. These tests make a new field or a new request a deliberate
 * line in a diff, so none of those is changed in one commit and explained in another.
 */
public class NetworkDisclosureTest
{
	/** The page a player reads before installing names the server, the address it sees and what a route sends. */
	@Test
	public void theReadmeNamesTheServer()
	{
		String readme = flattened(read("README.md"));
		assertTrue(readme.contains("The plugin sends data to my server, osrs-map.com, which sees your IP address."));
		assertTrue(readme.contains("Planning a route sends the tile you stand on."));
	}

	/**
	 * Every address this plugin sends a request to has its own line in the reviewer notes' list of
	 * requests.
	 *
	 * <p>The test below holds what a snapshot carries. A new request carries no snapshot field at all,
	 * so a door added to a client would go past it: the paths are read out of the source's strings,
	 * and each must be named as the notes name a request, its method and path in bold.
	 */
	@Test
	public void everyRequestThePluginMakesIsListedForTheReviewer() throws IOException
	{
		Set<String> paths = new TreeSet<>();
		try (java.util.stream.Stream<java.nio.file.Path> sources = Files.list(Paths.get("src/main/java/com/pbolduc/mapcompanion")))
		{
			for (java.nio.file.Path source : (Iterable<java.nio.file.Path>) sources::iterator)
			{
				Matcher matcher = Pattern.compile("\"/?(api/companion/[a-z/]+)\"")
					.matcher(new String(Files.readAllBytes(source), StandardCharsets.UTF_8));
				while (matcher.find())
				{
					paths.add(matcher.group(1));
				}
			}
		}
		assertTrue("the leave door is among them", paths.contains("api/companion/leave"));
		String notes = read("docs/plugin-hub-submission.md");
		List<String> unlisted = new ArrayList<>();
		for (String path : paths)
		{
			if (!Pattern.compile("\\*\\*(GET|POST|PUT|PATCH|DELETE) /" + Pattern.quote(path) + "(\\*\\*|\\?)").matcher(notes).find())
			{
				unlisted.add(path);
			}
		}
		assertEquals("the plugin sends to these, and the reviewer notes do not list them", new ArrayList<String>(), unlisted);
	}

	/**
	 * The shape of the wire itself, asked of the wire classes rather than of one file that writes them:
	 * a drop's baseline and a reward's type are set in {@link LootLog} and {@link MilestoneOutbox}, not
	 * in {@link SnapshotBuilder}.
	 *
	 * <p>It makes adding a field a deliberate line in a diff. What each is, is listed in
	 * {@code docs/network.md}, and a new kind of information asks for Connect again.
	 */
	@Test
	public void everyFieldOnTheWireIsAccountedFor()
	{
		Map<String, String> expected = new TreeMap<>();
		expected.put("ActiveSkill", "msSinceLastDrop, skill, xpGained5m");
		expected.put("Assignment", "detail, name, observedMsAgo, state");
		expected.put("Birdhouse", "id, observedMsAgo, state");
		expected.put("Boat", "dock, focus, port, slot");
		expected.put("Clue", "coordTile, itemId, mapTile, text, tier");
		expected.put("CompanionSnapshot", "accountType, activeSkill, birdhouses, boats, capabilities, clue, dailies, death, "
					 + "detailsTruncated, diaries, diaryRewards, farming, farmingContract, garden, house, hunterRumour, idleMs, instanceLayout, instanced, loot, mahoganyHome, member, "
					 + "milestones, mortimerOffer, portTasks, pos, questLog, questStates, runReceiverVersion, seaCharts, sentAtMs, skills, slayer, slayerPreferences, stashUnits, travelUnlocks, v, world, worldFlags");
		expected.put("Death", "msAgo, tile");
		expected.put("Drop", "boostedSinceLast, boostedWatched, item, killsAtLast, obtained, obtainedAtWindow, shareSinceLast, "
					 + "shareWatched, sharedSinceLast, sharedWatched, trackedSinceKill");
		expected.put("Farming", "patches, progressVersion");
		expected.put("Loot", "current, currentOnTask, npcs, pinned");
		expected.put("Member", "characterName, id, nick");
		expected.put("Milestone", "collectionNew, id, item, itemId, kind, level, msAgo, npc, quantity, "
					 + "quest, region, rewardType, sequence, session, skill, source, tier");
		expected.put("MortimerTask", "mortifier, taskId, taskName, value");
		expected.put("Npc", "drops, dropsComplete, kills, lastKillMsAgo, npc, ratedKey");
		expected.put("Pin", "item, npc");
		expected.put("PortTaskSlot", "delivered, remaining, slot, state, taken, taskId");
		expected.put("PortTasks", "hold, slots");
		expected.put("Patch", "completedMsAgo, completionId, id, observedMsAgo, produce, readyInMaxMs, readyInMinMs, stagesLeft, state");
		expected.put("RewardSource", "kind, name");
		expected.put("Slayer", "areaName, remaining, taskName");
		expected.put("SlayerPreferences", "hideWilderness, order, seenRevision, v");
		expected.put("Tile", "plane, x, y");

		assertEquals("the shape of the wire changed. Every field here leaves the player's machine, so "
					 + "docs/network.md has to say so in this same commit, and a new kind of information "
					 + "has to raise Pairing.DISCLOSURE_VERSION, then pin "
					 + "the new shape here.", expected, wireShape());
	}

	/**
	 * A {@code transient} field is the one kind left out of the shape above, because Gson never writes
	 * one: RuneLite's {@code RuneLiteAPI.GSON} keeps Gson's default exclusion of transient and static
	 * fields. This holds that to an actual serialisation, so a field cannot leave the machine by
	 * being marked transient under a Gson that writes it anyway.
	 */
	@Test
	public void aTransientFieldNeverLeavesTheMachine() throws ReflectiveOperationException
	{
		int checked = 0;
		for (Class<?> type : CompanionSnapshot.class.getDeclaredClasses())
		{
			for (Field field : type.getDeclaredFields())
			{
				if (Modifier.isTransient(field.getModifiers()))
				{
					Constructor<?> make = type.getDeclaredConstructor();
					make.setAccessible(true);
					String json = new Gson().toJson(make.newInstance());
					assertTrue(type.getSimpleName() + "." + field.getName() + " was written: " + json,
							   !json.contains("\"" + field.getName() + "\""));
					checked++;
				}
			}
		}
		assertTrue("Drop.collection is transient, so at least it is checked", checked > 0);
	}

	/** Each wire class and its instance fields, sorted, read from the classes rather than a writer. */
	private static Map<String, String> wireShape()
	{
		List<Class<?>> types = new ArrayList<>();
		types.add(CompanionSnapshot.class);
		types.addAll(Arrays.asList(CompanionSnapshot.class.getDeclaredClasses()));
		Map<String, String> shape = new TreeMap<>();
		for (Class<?> type : types)
		{
			Set<String> names = new TreeSet<>();
			for (Field field : type.getDeclaredFields())
			{
				/* Transient is not sent, which aTransientFieldNeverLeavesTheMachine holds to Gson. */
				if (field.isSynthetic() || Modifier.isStatic(field.getModifiers())
					|| Modifier.isTransient(field.getModifiers()))
				{
					continue;
				}
				names.add(field.getName());
			}
			if (!names.isEmpty())
			{
				shape.put(type.getSimpleName(), String.join(", ", names));
			}
		}
		return shape;
	}

	/** Blockquote markers and line breaks flattened, so a rewrapped paragraph is the same text. */
	private static String flattened(String markdown)
	{
		StringBuilder sb = new StringBuilder();
		for (String line : markdown.split("\n"))
		{
			sb.append(line.startsWith("> ") ? line.substring(2) : line).append(' ');
		}
		return sb.toString().replaceAll("\\s+", " ");
	}

	private static String read(String name)
	{
		String path = name.endsWith(".java")
					  ? "src/main/java/com/pbolduc/mapcompanion/" + name
					  : name;
		try
		{
			return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
		}
		catch (IOException e)
		{
			throw new AssertionError("could not read " + path + " — this test runs from the "
									 + "project directory, which is where Gradle puts it", e);
		}
	}
}
