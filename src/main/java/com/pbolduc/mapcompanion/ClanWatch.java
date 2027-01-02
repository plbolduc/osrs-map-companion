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

import com.pbolduc.mapcompanion.RelayResponse.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;
import javax.annotation.*;
import javax.inject.*;
import lombok.*;
import net.runelite.api.*;
import net.runelite.api.clan.*;
import net.runelite.client.util.Text;

/**
 * The player's clan as the game holds it: which one, the player's rank in it, and whether somebody
 * the map names is in it, high enough, and in its chat on the world they say.
 *
 * <p><b>The list never leaves this client.</b> A group its leader opened to a clan takes members the
 * clan's own ranks admit, and the map cannot see a clan. So it asks the plugins of players who
 * pressed one of the clan's buttons for that group ({@link Pairing#vouches}) about one name at a
 * time, and what goes back is one word. Nothing is read for the map before such a press, and no
 * name goes out that the map did not send.
 *
 * <p><b>Unknown is not no.</b> A clan that has not loaded, another clan's question, or a client that
 * is in no clan chat answers {@code unknown}, and the map asks somebody else.
 *
 * <p>The game is read on the client thread; questions arrive on OkHttp's.
 */
@Singleton
class ClanWatch
{
	/** The clan changes by the day, and the sidebar that shows it refreshes by the second. */
	private static final long READ_MS = 3_000L;

	/** A rank somebody may choose as the lowest that gets in, by the name the clan gave it. */
	@AllArgsConstructor
	static final class Rank
	{
		final int rank;
		final String name;

		@Override
		public String toString()
		{
			return Words.format("clan.andUp", name);
		}
	}

	/** This character in its clan. {@code ranks} is empty for a player who may not open a group to it. */
	@AllArgsConstructor
	static final class Mine
	{
		final String clan, player, rankName;
		/** In the clan's chat, which is where somebody letting a player in looks for them. */
		final boolean chatting;
		final List<Rank> ranks;
	}

	private static final class Asked
	{
		ClanCheck check;
		long atMs;
		boolean answered;
	}

	private final Client client;
	@Getter
	@Nullable
	private volatile Mine mine;
	/** This character's name, in a clan or not, which the group it makes is called after. */
	@Getter
	@Nullable
	private volatile String player;
	/** The game's friends list: each name with the world they are on, or 0 for one who looks offline. Never sent. */
	@Getter
	private volatile Map<String, Integer> friends = Map.of();
	/** Who the map says is asking this player to be let in, and those the game bears out, by the question's id. */
	@Setter
	@Nullable
	private volatile List<ClanCheck> friendAsks;
	@Getter
	private volatile Map<String, String> waiting = Map.of();
	private long readAtMs;
	private final Map<String, Asked> asked = new LinkedHashMap<>();

	@Inject
	ClanWatch(Client client)
	{
		this.client = client;
	}

	/** Who the player is in their clan, for the sidebar. Client thread, every tick. */
	void observe(long now)
	{
		if (player != null && now - readAtMs < READ_MS)
		{
			return;
		}
		readAtMs = now;
		var local = client.getLocalPlayer();
		player = local == null ? null : SnapshotBuilder.sanitizeCharacterName(local.getName());
		var list = client.getFriendContainer();
		var all = new LinkedHashMap<String, Integer>();
		for (var friend : list == null ? new Friend[0] : list.getMembers())
		{
			all.put(tidy(friend.getName()), friend.getWorld());
		}
		/* None at all, just after a hop, is a list still on its way. The last one stands until a logout. */
		friends = all.isEmpty() ? friends : all;
		var settings = client.getClanSettings();
		var me = self(settings);
		if (me == null)
		{
			mine = null;
			return;
		}
		var ranks = new ArrayList<Rank>();
		if (leads(me))
		{
			for (int rank = 0; rank <= ClanRank.OWNER.getRank(); rank++)
			{
				var name = title(settings, rank);
				if (name != null && ranks.stream().noneMatch(listed -> listed.name.equals(name)))
				{
					ranks.add(new Rank(rank, name));
				}
			}
		}
		var name = title(settings, me.getRank().getRank());
		mine = new Mine(tidy(settings.getName()), tidy(client.getLocalPlayer().getName()), name == null ? "" : name,
			client.getClanChannel() != null, ranks);
	}

	/** Logged out: no character, so no clan, and nobody to answer as. */
	void forget()
	{
		mine = null;
		player = null;
		friends = Map.of();
		friendAsks = null;
		waiting = Map.of();
		ask(null, 0L);
	}

	/** A friend as the game's list spells them, with their world, or null for a name that is not on it. */
	@Nullable
	Map.Entry<String, Integer> friend(@Nullable String name)
	{
		return friends.entrySet().stream().filter(one -> same(one.getKey(), name)).findFirst().orElse(null);
	}

	/**
	 * Keep {@link #waiting}, and name whoever is new in it, for the chat box. Anybody can tell the map a
	 * name, so a question is shown once the game has that friend on the world it gives, and then for as
	 * long as it is asked: a hop reaches the two at different moments. Client thread, every tick.
	 */
	List<String> knocks()
	{
		var asks = friendAsks;
		var shown = new LinkedHashMap<String, String>();
		var fresh = new ArrayList<String>();
		for (var ask : asks == null ? List.<ClanCheck>of() : asks)
		{
			var one = friend(ask.name);
			var before = waiting.containsKey(ask.id);
			if (one != null && (before || one.getValue().equals(ask.world)))
			{
				shown.put(ask.id, one.getKey());
				if (!before)
				{
					fresh.add(one.getKey());
				}
			}
		}
		waiting = shown;
		return fresh;
	}

	/** The questions a stream's frame carried, in place of the last frame's. Null is none. */
	synchronized void ask(@Nullable List<ClanCheck> checks, long now)
	{
		var before = new HashMap<>(asked);
		asked.clear();
		if (checks != null)
		{
			for (var check : checks)
			{
				var question = before.getOrDefault(check.id, new Asked());
				question.atMs = question.check == null ? now : question.atMs;
				question.check = check;
				asked.put(check.id, question);
			}
		}
	}

	/**
	 * What can be said now, each question once. Somebody on another world than they told the map has
	 * usually just hopped, and the clan's chat hears of it a few seconds before or after the map does,
	 * so that answer alone waits as long as the question allows. Client thread, every tick.
	 */
	synchronized List<ClanSaid> answers(long now)
	{
		var said = new ArrayList<ClanSaid>();
		for (var question : asked.values())
		{
			var word = question.answered ? null : says(question.check);
			if (word != null && !(word.equals("world") && now - question.atMs < question.check.waitMs))
			{
				question.answered = true;
				said.add(new ClanSaid(question.check.id, word));
			}
		}
		return said;
	}

	/** One of the map's five words for a question, from the clan as it stands. Client thread. */
	String says(ClanCheck check)
	{
		var settings = client.getClanSettings();
		var channel = client.getClanChannel();
		if (self(settings) == null || !same(settings.getName(), check.clan) || channel == null)
		{
			return "unknown";
		}
		var member = find(settings.getMembers(), ClanMember::getName, check.name);
		if (member == null)
		{
			return "absent";
		}
		if (member.getRank().getRank() < check.minRank)
		{
			return "rank";
		}
		/* With no world asked about, in the chat on any: a name nobody is playing is not the player's own. */
		return chatting(check.name, check.world) ? "yes" : "world";
	}

	/**
	 * Whether a group the map offered is the clan's own: opened by somebody who leads the clan, and
	 * this player let in by somebody in its chat now. The map takes a clan's name on trust, so without
	 * this anybody could open a group under it and be sent where its members are. The world that
	 * somebody is on is not compared: a hop is told to the map seconds late. Client thread.
	 */
	boolean proves(ClanOffer offer)
	{
		var voucher = offer.voucher;
		return mayOpen(offer.name, offer.openedBy) && voucher != null && chatting(voucher.name, null);
	}

	/** Whether the clan has that player as its owner, a deputy or an administrator. Client thread. */
	boolean mayOpen(String clan, @Nullable String player)
	{
		var settings = client.getClanSettings();
		return settings != null && same(settings.getName(), clan)
			&& leads(find(settings.getMembers(), ClanMember::getName, player));
	}

	private boolean chatting(@Nullable String player, @Nullable Integer world)
	{
		var channel = client.getClanChannel();
		var member = channel == null ? null : find(channel.getMembers(), ClanChannelMember::getName, player);
		return member != null && (world == null || member.getWorld() == world);
	}

	@Nullable
	private ClanMember self(@Nullable ClanSettings settings)
	{
		var me = client.getLocalPlayer();
		return settings == null || me == null ? null : find(settings.getMembers(), ClanMember::getName, me.getName());
	}

	private static boolean leads(@Nullable ClanMember member)
	{
		return member != null && member.getRank().getRank() >= ClanRank.ADMINISTRATOR.getRank();
	}

	@Nullable
	private static String title(ClanSettings settings, int rank)
	{
		var title = settings.titleForRank(new ClanRank(rank));
		return title == null || Words.blank(title.getName()) ? null : tidy(title.getName());
	}

	@Nullable
	private static <T> T find(List<T> list, Function<T, String> name, @Nullable String wanted)
	{
		return list.stream().filter(one -> same(name.apply(one), wanted)).findFirst().orElse(null);
	}

	/** One name as the game counts names: case, and a space, a hyphen and an underscore, are the same. */
	static boolean same(@Nullable String a, @Nullable String b)
	{
		return a != null && b != null && Text.toJagexName(tidy(a)).equalsIgnoreCase(Text.toJagexName(tidy(b)));
	}

	/** A name as it is shown and sent: no tags, and plain spaces for the game's own. */
	private static String tidy(@Nullable String name)
	{
		return name == null ? "" : RouteWire.oneLine(Text.removeTags(name).replace('\u00a0', ' '));
	}
}
