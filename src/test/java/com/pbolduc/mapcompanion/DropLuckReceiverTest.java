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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.PluginMessage;
import static org.junit.Assert.*;
import org.junit.Test;

/** Cover both startup orders and the boundary between a local log and the snapshot we may share. */
public class DropLuckReceiverTest
{
	private final EventBus bus = new EventBus();
	private final Gson gson = new Gson();
	private final DropLuckReceiver receiver = new DropLuckReceiver(gson);
	private final List<String> sent = new ArrayList<>();

	public DropLuckReceiverTest()
	{
		bus.register(this);
		receiver.start(bus);
	}

	@Subscribe
	public void onPluginMessage(PluginMessage message)
	{
		if ("mapcompanion".equals(message.getNamespace()))
		{
			sent.add(message.getName());
		}
		else
		{
			receiver.receive(message);
		}
	}

	@Test
	public void bothStartupOrdersAndStopping()
	{
		bus.post(new PluginMessage("other", "ready"));
		bus.post(new PluginMessage("mapdropluck", "ready"));
		assertEquals(List.of("hello", "hello"), sent);
		bus.post(HarnessLoot.message(2000L));
		assertNotNull(receiver.snapshot(true, 2000));
		receiver.stop();
		bus.post(new PluginMessage("mapdropluck", "ready"));
		bus.post(HarnessLoot.message(3000L));
		assertNull(receiver.snapshot(true, 3000));
		assertEquals(List.of("hello", "hello", "bye"), sent);
	}

	@Test
	public void theRealHeartbeatAgesOnceAndOutlivesNeitherPluginNorCharacter()
	{
		bus.post(HarnessLoot.message(2000L));
		CompanionSnapshot.Loot loot = receiver.snapshot(false, 3000L);
		assertEquals(Long.valueOf(1050), loot.npcs.get(0).lastKillMsAgo);
		assertEquals("Abyssal whip", loot.pinned.item);
		loot.npcs.clear();
		assertEquals(Long.valueOf(1050), receiver.snapshot(true, 3000L).npcs.get(0).lastKillMsAgo);
		assertNull(receiver.snapshot(false, 1999L));
		assertNull(receiver.snapshot(false, 2001L + DropLuckReceiver.EXPIRES_MS));
		receiver.clear();
		assertNull(receiver.snapshot(false, 3000L));
		assertNull(receiver.snapshot(true, 3000L));
	}

	@Test
	public void collectionRowsAreLocalEvenAfterARead()
	{
		Map<String, Object> data = new HashMap<>(HarnessLoot.message(1000L).getData());
		data.put("withoutPets", data.get("withoutPets").toString().replace("\"collection\":false", "\"collection\":true"));
		bus.post(new PluginMessage("mapdropluck", "loot", data));
		CompanionSnapshot.Loot loot = receiver.snapshot(false, 1000L);
		assertTrue(loot.npcs.get(0).drops.get(0).collection);
		assertFalse(gson.toJson(loot).contains("collection"));
	}

	@Test
	public void petFreeReadingsNeverFallBackToTheOtherCopyOrAnUnfilteredPin()
	{
		Map<String, Object> data = new HashMap<>(HarnessLoot.message(1000L).getData());
		data.remove("filteredPins");
		bus.post(new PluginMessage("mapdropluck", "loot", data));
		assertNull(receiver.snapshot(false, 1000L).pinned);
		assertNotNull(receiver.snapshot(true, 1000L).pinned);
		data.remove("withoutPets");
		bus.post(new PluginMessage("mapdropluck", "loot", data));
		assertNull(receiver.snapshot(false, 1000L));
		assertNotNull(receiver.snapshot(true, 1000L));
	}

	@Test
	public void emptyOrInvalidReadingsReplaceTheLastCharacter()
	{
		for (Object bad : List.of("{}", "null", "bad", "{\"npcs\":[null]}", 5, "x".repeat(1_048_577)))
		{
			bus.post(HarnessLoot.message(2000L));
			bus.post(new PluginMessage("mapdropluck", "loot", Map.of("builtAtMs", 2000L, "version", 1, "withPets", bad)));
			assertNull(receiver.snapshot(true, 2000L));
			assertNull(receiver.snapshot(false, 2000L));
		}
		Map<String, Object> next = new HashMap<>(HarnessLoot.message(2000L).getData());
		next.put("version", 2);
		bus.post(new PluginMessage("mapdropluck", "loot", next));
		assertNull(receiver.snapshot(false, 2000L));
		bus.post(HarnessLoot.message(2000L));
		bus.post(new PluginMessage("mapdropluck", "loot", Map.of("version", 1, "builtAtMs", 2001L)));
		assertNull(receiver.snapshot(true, 2001L));
	}
}
