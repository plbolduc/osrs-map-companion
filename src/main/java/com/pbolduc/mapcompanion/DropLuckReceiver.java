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
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.Map;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.PluginMessage;
import static com.pbolduc.mapcompanion.CompanionSnapshot.*;

/**
 * One in-memory heartbeat from Drop Luck. A plugin has its own class loader, so the two exchange
 * just strings and numbers on RuneLite's local bus. No reading or writing the other plugin's config.
 *
 * <p>The two strings differ even when no pet has dropped. A monster's rate fingerprint, the pin and
 * its rows all depend on the player's pet sharing choice. Pick a whole reading at send time, never
 * fall back to the other. Decode afresh because the size trimmer edits the snapshot in place.
 */
@Singleton
final class DropLuckReceiver
{
	private static final String SOURCE = "mapdropluck";
	/** More than two ten-tick heartbeats. Disabling the log must never freeze its last kill in time. */
	static final int EXPIRES_MS = 15_000;
	private static final int MAX_CHARS = 1_048_576;

	private final Gson gson;
	@Nullable
	private EventBus bus;
	@Nullable
	private String withPets, withoutPets;
	private long built;
	private boolean filteredPins;

	@Inject
	DropLuckReceiver(Gson gson)
	{
		this.gson = gson;
	}

	/** Start and stop run on the EDT. A ready message may arrive on either side of start. */
	synchronized void start(EventBus events)
	{
		clear();
		bus = events;
		events.post(new PluginMessage(MapCompanionConfig.GROUP, "hello"));
	}

	synchronized void stop()
	{
		EventBus events = bus;
		bus = null;
		clear();
		if (events != null)
		{
			events.post(new PluginMessage(MapCompanionConfig.GROUP, "bye"));
		}
	}

	/** A character, profile or world change must not lend the next session even a single reading. */
	synchronized void clear()
	{
		withPets = withoutPets = null;
		built = 0;
	}

	synchronized boolean receive(PluginMessage message)
	{
		if (bus == null || !SOURCE.equals(message.getNamespace()))
		{
			return false;
		}
		if ("ready".equals(message.getName()))
		{
			start(bus);
			return false;
		}
		if (!"loot".equals(message.getName()))
		{
			return false;
		}
		Map<String, Object> data = message.getData();
		clear();
		if (data != null && Integer.valueOf(1).equals(data.get("version")) && data.get("builtAtMs") instanceof Long)
		{
			built = (Long) data.get("builtAtMs");
			filteredPins = Boolean.TRUE.equals(data.get("filteredPins"));
			withPets = bounded(data.get("withPets"));
			withoutPets = bounded(data.get("withoutPets"));
		}
		return true;
	}

	@Nullable
	private static String bounded(Object value)
	{
		return value instanceof String && ((String) value).length() <= MAX_CHARS ? (String) value : null;
	}

	@Nullable
	synchronized Loot snapshot(boolean pets, long nowMs)
	{
		String json = pets ? withPets : withoutPets;
		if (json == null || built <= 0 || nowMs < built || nowMs - built > EXPIRES_MS)
		{
			return null;
		}
		try
		{
			JsonObject reading = gson.fromJson(json, JsonObject.class);
			JsonArray rows = reading.getAsJsonArray("npcs");
			/* One past the cap is how the producer reports a longer log to SnapshotTrimmer. */
			if (rows == null || rows.size() == 0 || rows.size() > SnapshotTrimmer.MAX_LOOT_NPCS + 1)
			{
				return null;
			}
			Loot loot = gson.fromJson(reading, Loot.class);
			/* Early v1 producers could name the hidden pet through a pin. */
			if (!pets && !filteredPins)
			{
				loot.pinned = null;
			}
			for (int i = 0; i < rows.size(); i++)
			{
				Npc npc = loot.npcs.get(i);
				if (npc == null || npc.npc == null || npc.npc.isBlank() || npc.kills < 1)
				{
					return null;
				}
				if (npc.lastKillMsAgo != null)
				{
					npc.lastKillMsAgo = Math.addExact(Math.max(0, npc.lastKillMsAgo), nowMs - built);
				}
				if (npc.drops == null)
				{
					continue;
				}
				JsonArray drops = rows.get(i).getAsJsonObject().getAsJsonArray("drops");
				for (int j = 0; j < drops.size(); j++)
				{
					/* This is local trimming metadata. The actual wire field stays transient. */
					JsonObject row = drops.get(j).getAsJsonObject();
					Drop drop = npc.drops.get(j);
					if (drop == null || drop.item == null || drop.item.isBlank())
					{
						return null;
					}
					drop.collection = row.has("collection") && row.get("collection").getAsBoolean();
				}
			}
			return loot;
		}
		catch (RuntimeException malformed)
		{
			/* An incompatible local message cannot block the rest of a member's snapshot. */
			return null;
		}
	}
}
