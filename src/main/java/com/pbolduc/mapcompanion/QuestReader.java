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

import com.google.inject.*;
import java.util.*;
import net.runelite.api.*;

/**
 * Travel quests and the separately opted-in full quest log use the same public RuneLite API.
 * The travel whitelist is generated from the map's transport requirements; sharing it does not
 * authorize sharing the rest of the log. Names are the join key on both sides, so unknown names
 * and unreadable states remain unknown rather than failed requirements.
 *
 * <p>The full log settles after each login and is cached for thirty seconds: Quest.getState runs
 * a client script per quest, and rereading the entire log for each position update would put
 * unnecessary work on the game thread. Session changes discard the cached account state, and so
 * does the quest completion scroll, so a quest just finished gates a route at the next snapshot
 * rather than half a minute later.
 */
@Singleton
public class QuestReader extends SettlingReader
{
	/**
	 * Display names, spelled as the game spells them, because that is also how the map's transport
	 * table spells them — the join is on the string and there is no translation layer. Listed in
	 * travel-quests.txt.
	 */
	static final Set<String> GATED_QUESTS = Collections.unmodifiableSet(new HashSet<>(Resources.lines("/travel-quests.txt")));

	/** The map currently uses every client spelling. QuestReaderTest checks the full list. */
	static String mapName(String clientName)
	{
		return clientName;
	}

	private final Client client;
	private Map<String, String> log;
	private long logReadAt;
	private Map<String, String> travel;
	private long travelReadAt;

	@Inject
	QuestReader(Client client)
	{
		this.client = client;
	}

	/**
	 * Every whitelisted quest and where this account stands on it. Must run on the client thread.
	 *
	 * <p><b>Why states and not a list of the finished ones.</b> A list of finished quests cannot
	 * express the difference between a quest that is not done and a quest that could not be read,
	 * and the map's router needs that difference: the first marks a route unusable and the second
	 * has to leave the reader's own manually entered answer standing. Naming every requested quest and
	 * saying which of the states each is in states this plugin's <i>coverage</i> as well as its
	 * result, so a quest missing from the map is one nobody asked about rather than one somebody
	 * has not done.
	 *
	 * <p>{@code in_progress} is reported and deliberately proves very little. A quest half done can
	 * open a door or a travel gate — the fairy rings work partway through Fairytale II — but the client
	 * cannot say <i>which</i> step, so the map leaves those neither open nor shut. A route whose table
	 * row asks for the whole quest stays shut. Only {@code finished} proves a gate.
	 *
	 * <p>The vocabulary is the map's: {@code finished}, {@code in_progress}, {@code not_started},
	 * {@code unknown} — see {@code lib/companion-progress.ts}, which turns anything else it is sent
	 * into {@code unknown} rather than dropping the row.
	 */
	public Map<String, String> readStates(long now)
	{
		/*
		 * Cached for the same thirty seconds as the full log. Each read runs a client script per
		 * quest, 80 of them, and a snapshot goes out every two to six seconds; a quest finished in
		 * the meantime reaches the map one cache later, which is soon enough for a route.
		 */
		if (travel == null || now < travelReadAt || now - travelReadAt >= 30_000L)
		{
			travel = new LinkedHashMap<>();
			for (var quest : Quest.values())
			{
				var name = mapName(quest.getName());
				if (GATED_QUESTS.contains(name))
				{
					travel.put(name, stateOf(quest));
				}
			}
			travelReadAt = now;
		}
		return new LinkedHashMap<>(travel);
	}

	/**
	 * Whether quest states can be believed yet. Right after a login every quest reads as not
	 * started, and a confident "not started" marks quest-gated routes unusable on the map, so the
	 * travel quests wait out the same window as the full log.
	 */
	boolean settled(long now)
	{
		return settle.settled(now);
	}

	@Override
	public void onSessionEnded()
	{
		super.onSessionEnded();
		clearLog();
		travel = null;
	}

	void clearLog()
	{
		log = null;
	}

	/** The completion scroll: a quest just finished, so the next read asks the game. */
	void onQuestScroll()
	{
		clearLog();
		travel = null;
	}

	/** The whole log, read apart from the quests that gate travel. */
	public Map<String, String> readLog(long now)
	{
		if (!settle.settled(now))
		{
			return null;
		}
		if (log == null || now < logReadAt || now - logReadAt >= 30_000L)
		{
			log = new LinkedHashMap<>();
			for (var quest : Quest.values())
			{
				log.put(mapName(quest.getName()), stateOf(quest));
			}
			logReadAt = now;
		}
		return new LinkedHashMap<>(log);
	}

	private String stateOf(Quest quest)
	{
		try
		{
			var state = quest.getState(client);
			if (state == QuestState.FINISHED)
			{
				return "finished";
			}
			if (state == QuestState.IN_PROGRESS)
			{
				return "in_progress";
			}
			if (state == QuestState.NOT_STARTED)
			{
				return "not_started";
			}
		}
		catch (RuntimeException e)
		{
			/** Falls through to unknown, which is honest and is what the map abstains on. */
		}
		return "unknown";
	}
}
