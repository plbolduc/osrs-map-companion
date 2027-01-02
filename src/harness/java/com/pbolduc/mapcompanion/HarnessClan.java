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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import net.runelite.api.clan.ClanChannel;
import net.runelite.api.clan.ClanChannelMember;
import net.runelite.api.clan.ClanMember;
import net.runelite.api.clan.ClanRank;
import net.runelite.api.clan.ClanSettings;
import net.runelite.api.clan.ClanTitle;

/**
 * A clan as a story says it is: who is in it, at which rank, and who is in its chat on which world.
 *
 * <p>Like the rest of {@link HarnessGame} it repeats what it was told and works nothing out. A rank has
 * a name only if the story gave it one, and somebody in the chat need not be in the clan.
 */
final class HarnessClan
{
	private final String name;
	private final Map<Integer, String> titles = new TreeMap<>();
	private final Map<String, Integer> ranks = new LinkedHashMap<>();
	private final Map<String, Integer> chat = new LinkedHashMap<>();

	HarnessClan(String name)
	{
		this.name = name;
	}

	synchronized HarnessClan title(int rank, String called)
	{
		titles.put(rank, called);
		return this;
	}

	/** In the clan at a rank, or out of it when {@code rank} is null. */
	synchronized HarnessClan member(String who, Integer rank)
	{
		put(ranks, who, rank);
		return this;
	}

	/** In the clan's chat on a world, or out of it when {@code world} is null. */
	synchronized HarnessClan chat(String who, Integer world)
	{
		put(chat, who, world);
		return this;
	}

	private static void put(Map<String, Integer> of, String who, Integer value)
	{
		if (value == null)
		{
			of.remove(who);
			return;
		}
		of.put(who, value);
	}

	ClanSettings settings()
	{
		Map<String, Function<Object[], Object>> answers = new HashMap<>();
		answers.put("getName", args -> name);
		answers.put("getMembers", args -> members(ranks, ClanMember.class, "getRank", ClanRank::new));
		answers.put("titleForRank", args ->
		{
			int rank = ((ClanRank) args[0]).getRank();
			String called = titles.get(rank);
			return called == null ? null : new ClanTitle(rank, called);
		});
		return HarnessGame.proxy(ClanSettings.class, answers);
	}

	ClanChannel channel()
	{
		Map<String, Function<Object[], Object>> answers = new HashMap<>();
		answers.put("getName", args -> name);
		answers.put("getMembers", args -> members(chat, ClanChannelMember.class, "getWorld", world -> world));
		return HarnessGame.proxy(ClanChannel.class, answers);
	}

	private synchronized <T> List<T> members(Map<String, Integer> of, Class<T> type, String method, Function<Integer, Object> value)
	{
		List<T> members = new ArrayList<>();
		of.forEach((who, held) ->
		{
			Map<String, Function<Object[], Object>> answers = new HashMap<>();
			answers.put("getName", args -> who);
			answers.put(method, args -> value.apply(held));
			members.add(HarnessGame.proxy(type, answers));
		});
		return members;
	}
}
