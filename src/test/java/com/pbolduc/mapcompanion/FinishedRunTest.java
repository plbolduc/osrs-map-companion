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
import com.google.gson.JsonObject;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * A run finished before RuneLite closes, and what the map sends at the next start.
 *
 * <p>The map keeps a run for up to three hours and knows only the ticks a snapshot shows it. A finished
 * run's card has no End run since 26 December 2026, so nothing cleared it, and the same run came back
 * with its stops to walk again.
 *
 * <p>The ticks are the plugin's own, from {@link CompanionLoop} in the harness. The run's stops are
 * places of the player's own, finished by standing at them, so no patch has to be witnessed. Each
 * character's settings outlive a start, as RuneLite's do; everything else is made again.
 */
public class FinishedRunTest
{
	private static final String EPOCH = "contract-relay-epoch";

	private final Gson gson = new Gson();
	private final Map<String, HarnessStore> characters = new HashMap<>();
	private String playing = "Example";
	private HarnessMain harness;
	private long revision;

	public FinishedRunTest()
	{
		start();
	}

	@Test
	public void aFinishedRunDoesNotComeBackAtTheNextStart() throws Exception
	{
		send("tonights-run");
		walk(4);
		assertNull("finished", held().next());
		send("tonights-run");
		tick();
		assertEquals("and stays on its card while RuneLite is open", "tonights-run", held().run.id);
		assertNull(held().next());

		start();
		send("tonights-run");
		assertNull("the map sends it back as one to walk", held());
		send("tonights-run");
		tick();
		assertNull("and again with every frame", held());

		send("the-run-after-it");
		assertEquals("a new run, or another group's, is not the one that was finished", "the-run-after-it", held().run.id);
		assertEquals(1, held().next().n);
	}

	/** RuneLite closed in the middle of a run takes it up again, as before, a run after a finished one too. */
	@Test
	public void aRunWithAStopLeftComesBackAtTheNextStart() throws Exception
	{
		send("first-run");
		walk(3);
		start();
		send("first-run");
		assertEquals("first-run", held().run.id);
		walk(4);
		assertNull(held().next());

		send("second-run");
		walk(3);
		start();
		send("second-run");
		assertEquals("second-run", held().run.id);
	}

	/**
	 * A Reroute pressed before the last stop is answered after it, with that stop at another number,
	 * so the run has a stop to walk again. It is the run held, so it is taken as it always was, and it
	 * is no longer a finished one: the next start gets it back.
	 */
	@Test
	public void aRerouteAnsweredAfterTheLastStopOpensTheRunAgain() throws Exception
	{
		send("rerouted-run");
		walk(4);
		assertNull(held().next());

		RelayResponse.FarmRun answer = run("rerouted-run");
		answer.stops.get(3).n = 5;
		harness.loop.farmRunState.acceptFor(member(), EPOCH, answer, ++revision, System.currentTimeMillis());
		assertEquals(5, held().next().n);
		say("{\"cmd\":\"move\",\"x\":3222,\"y\":3218}");
		tick();
		assertEquals(5, held().next().n);

		start();
		send("rerouted-run");
		assertNotNull("it was not finished when RuneLite closed", held());
	}

	/** Each character's finished run is its own: one finishing a run neither hides nor brings back another's. */
	@Test
	public void eachCharacterKeepsItsOwnFinishedRun() throws Exception
	{
		send("the-mains-run");
		walk(4);

		change("Alt");
		send("the-alts-run");
		assertEquals("the-alts-run", held().run.id);
		walk(4);
		assertNull(held().next());

		change("Example");
		send("the-mains-run");
		assertNull(held());
		change("Alt");
		send("the-alts-run");
		assertNull(held());
	}

	/** RuneLite started, and the character logged in for its first tick, before the map is heard. */
	private void start()
	{
		harness = new HarnessMain("http://127.0.0.1:9", 0L, new PrintStream(new ByteArrayOutputStream()));
		ConfigStore settings = harness.loop.settings;
		harness.loop.settings = new ConfigStore()
		{
			@Override
			public String get(String key)
			{
				return settings.get(key);
			}

			@Override
			public void set(String key, String value)
			{
				settings.set(key, value);
			}

			@Override
			public void unset(String key)
			{
				settings.unset(key);
			}

			@Override
			public ConfigStore character()
			{
				return characters.computeIfAbsent(playing, name -> new HarnessStore());
			}
		};
		say("{\"cmd\":\"login\",\"name\":\"" + playing + "\",\"world\":444,\"x\":3222,\"y\":3218}");
		tick();
	}

	private void change(String character)
	{
		say("{\"cmd\":\"logout\"}");
		playing = character;
		harness.loop.end(SessionEnd.SWITCH);
		say("{\"cmd\":\"login\",\"name\":\"" + character + "\",\"world\":444,\"x\":3222,\"y\":3218}");
		tick();
	}

	/** The map's frame for this character: the run as it holds it, with no stop behind the player. */
	private void send(String id) throws Exception
	{
		assertTrue(harness.loop.farmRunState.acceptFor(member(), EPOCH, run(id), ++revision, System.currentTimeMillis()));
	}

	/** Stand at each of the first {@code stops} for a tick. */
	private void walk(int stops)
	{
		for (RelayResponse.FarmStop stop : held().run.stops.subList(0, stops))
		{
			say("{\"cmd\":\"move\",\"x\":" + stop.tile.x + ",\"y\":" + stop.tile.y + "}");
			tick();
		}
	}

	private RelayResponse.FarmRun run(String id) throws Exception
	{
		RelayResponse.FarmRun run = gson.fromJson(
			new String(getClass().getResourceAsStream("/contract/farm-run.json").readAllBytes(), StandardCharsets.UTF_8),
			RelayResponse.FarmRun.class);
		run.id = id;
		run.stops.forEach(stop ->
		{
			stop.patchIds = Collections.emptyList();
			stop.birdhouseId = null;
			stop.done = false;
			stop.visited = false;
		});
		return run;
	}

	private FarmRunState.View held()
	{
		return harness.loop.farmRunState.view();
	}

	private String member()
	{
		return harness.loop.identity.id();
	}

	private void tick()
	{
		say("{\"cmd\":\"tick\"}");
	}

	private void say(String command)
	{
		harness.handle(gson.fromJson(command, JsonObject.class));
	}
}
