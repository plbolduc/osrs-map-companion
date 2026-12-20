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

import com.pbolduc.mapcompanion.LootLog.Notable;
import java.util.*;
import javax.annotation.*;
import javax.inject.*;
import lombok.AllArgsConstructor;
import net.runelite.client.game.*;

/**
 * The reward events that are not one kill each, and what the game shows that prices them: a reward
 * pool's searches, a raid's points. The plugin hands this what it reads; this decides what to count.
 *
 * <p>Nothing here is a guess. A receipt whose count or points could not be read is noted, as a shared
 * kill of a boss priced for a player alone is, and not counted: a wait that may or may not include it
 * has no price.
 *
 * <h2>Reward pools</h2>
 *
 * <p>RuneLite's loot tracker reports a Tempoross or Wintertodt search as one receipt, and a Big-search
 * of five as one receipt too (runelite#19994). The game's own count of rewards left falls by one a
 * search, so the fall beside a receipt is how many searches it was. Both arrive with the search's own
 * tick, so a receipt is settled at the next game tick, with every fall seen by then.
 *
 * <h2>Raids</h2>
 *
 * <p>The Chambers' points are read on the line that ends the raid, as RuneLite's raids plugin reads
 * them, and its mode on the completion count that follows: the Challenge Mode flag reads 0 for a raider
 * who is not the party's leader. The chest's receipt comes later, when it is searched. The Tombs' points
 * reach the client only at the raid's end, as the player's own; a team's total never does, so a team
 * raid is priced only where the Tombs of Amascut plugin shares it.
 */
@Singleton
class RewardReaders
{
	static final String TEMPOROSS_RECEIPT = "Reward pool (Tempoross)",
		WINTERTODT_RECEIPT = "Reward cart (Wintertodt)",
		TEMPOROSS = "Tempoross",
		WINTERTODT = "Wintertodt";
	/** A fall with no receipt by then was a search with nothing to show, or one the tracker missed: not counted. */
	static final int STALE_TICKS = 3;
	/** The line every Chambers raid ends on. */
	static final String XERIC_COMPLETE = "Congratulations - your raid is complete!";
	/** The LlemonDuck Tombs of Amascut plugin's message with a raid's points, its team's total among them. */
	static final String AMASCUT_PLUGIN = "tombs-of-amascut", AMASCUT_POINTS = "raidCompletedPoints";
	/** Every raider's starting points, which the game's own count leaves out and another plugin may not. */
	static final int AMASCUT_START = 5_000;

	private final LootLog log;

	/** Last known count of rewards remaining in each pool. */
	private final Map<String, Integer> counters = new HashMap<>();
	/** Searches spent by pool and tick. Each decrease expires independently. */
	private final Map<String, Map<Integer, Integer>> spent = new HashMap<>();
	/** Receipts waiting for the tick to end, paired with the matching pool. */
	private final List<Receipt> receipts = new ArrayList<>();

	@AllArgsConstructor
	private static final class Receipt
	{
		final String pool;
		final List<ItemStack> items;
	}

	/** The Chambers raid just ended: team points, personal points, and whether Challenge Mode, null until read. */
	@Nullable
	private int[] xericPoints;
	@Nullable
	private Boolean xericChallenge;
	/** The Tombs: the player's own points at the end, and another plugin's report of the team's. */
	private int amascutPersonal;
	@Nullable
	private int[] amascutShared;
	/** A team raid went uncounted for want of its total, not yet said; see {@link #takeTeamUncounted}. */
	private boolean teamUncounted;

	@Inject
	RewardReaders(LootLog log)
	{
		this.log = log;
	}

	/** A pool's count of rewards left, read whenever it changes. */
	void counter(String pool, int value, int tick)
	{
		Integer before = counters.put(pool, value);
		if (before != null && value < before)
		{
			spent.computeIfAbsent(pool, k -> new HashMap<>()).merge(tick, before - value, Integer::sum);
		}
	}

	/** A reward pool's receipt from the loot tracker, settled at the tick's end; see {@link #tick}. */
	void searched(String pool, Collection<ItemStack> items)
	{
		receipts.add(new Receipt(pool, new ArrayList<>(items)));
	}

	/** Expire old decreases before a receipt can consume them, even after a gap in ticks. */
	List<Notable> tick(int tick)
	{
		var drops = new ArrayList<Notable>();
		for (var batch : spent.values())
		{
			batch.keySet().removeIf(at -> tick - at > STALE_TICKS);
		}
		for (var receipt : receipts)
		{
			var batch = spent.remove(receipt.pool);
			int searches = batch == null ? 0 : batch.values().stream().mapToInt(Integer::intValue).sum();
			drops.addAll(searches < 1 || searches > LootLog.MAX_SEARCHES
				? log.noteEvent(receipt.pool) : log.recordSearches(receipt.pool, receipt.items, searches));
		}
		receipts.clear();
		return drops;
	}

	/** The Chambers raid's end: the team's points and the player's, as the game shows them then. */
	void xericComplete(int team, int personal)
	{
		xericPoints = new int[] {team, personal};
		xericChallenge = null;
	}

	/** The completion count that follows the raid's end, which names its mode. */
	void xericMode(boolean challenge)
	{
		if (xericPoints != null)
		{
			xericChallenge = challenge;
		}
	}

	/** The Chambers' chest, searched: priced by the raid's points, or noted where they were not read. */
	List<Notable> xericChest(Collection<ItemStack> items)
	{
		int[] points = xericPoints;
		Boolean challenge = xericChallenge;
		xericPoints = null;
		xericChallenge = null;
		if (points == null || challenge == null || points[0] <= 0 || points[1] <= 0)
		{
			return log.noteEvent(RaidOdds.XERIC);
		}
		return log.recordRaid(RaidOdds.XERIC, items, item -> RaidOdds.xeric(item, challenge, points[0], points[1]));
	}

	/** The player's own Tombs points, net of the start, sent at the raid's end; a reset to 0 is ignored. */
	void amascutPoints(int personal)
	{
		if (personal > 0)
		{
			amascutPersonal = personal;
		}
	}

	/** The Tombs of Amascut plugin's report of a raid's points: its {@code totalPoints} and {@code personalPoints}. */
	void amascutShared(Map<String, Object> data)
	{
		Object total = data.get("totalPoints");
		Object personal = data.get("personalPoints");
		amascutShared = total instanceof Number && personal instanceof Number
			? new int[] {((Number) total).intValue(), ((Number) personal).intValue()} : null;
	}

	/**
	 * The Tombs' chest: priced alone from the player's points, with a team from the team's where the
	 * Tombs of Amascut plugin reported them for this raid, and otherwise noted.
	 *
	 * @param metadata the loot tracker's {raid level, team size, damage}
	 */
	List<Notable> amascutChest(Collection<ItemStack> items, @Nullable Object metadata)
	{
		int personal = amascutPersonal;
		int[] shared = amascutShared;
		amascutPersonal = 0;
		amascutShared = null;
		int[] raid = metadata instanceof int[] && ((int[]) metadata).length >= 2 ? (int[]) metadata : null;
		Integer team = raid == null || personal <= 0 ? null : amascutTeam(raid[1], personal, shared);
		if (team == null)
		{
			teamUncounted |= raid != null && raid[1] > 1 && personal > 0 && shared == null;
			return log.noteEvent(RaidOdds.AMASCUT);
		}
		int level = raid[0];
		return log.recordRaid(RaidOdds.AMASCUT, items, item -> RaidOdds.amascut(item, level, team, personal));
	}

	/**
	 * The team's points net of the start: the player's own alone, and with others the shared total
	 * where its own count of the player's agrees with the game's — net as it is, or with the 5,000
	 * start in, which is then taken off every raider. Any other disagreement prices nothing.
	 */
	@Nullable
	static Integer amascutTeam(int size, int personal, @Nullable int[] shared)
	{
		if (size == 1)
		{
			return personal;
		}
		if (size < 1 || shared == null || shared[0] < personal)
		{
			return null;
		}
		if (shared[1] == personal)
		{
			return shared[0];
		}
		if (shared[1] == personal + AMASCUT_START && shared[0] - AMASCUT_START * size >= personal)
		{
			return shared[0] - AMASCUT_START * size;
		}
		return null;
	}

	/**
	 * Whether a team raid went uncounted because no plugin shared its total, once: the plugin then says
	 * how to have them counted. A raid that disagreed with a shared total is not this, nor one alone.
	 */
	boolean takeTeamUncounted()
	{
		boolean was = teamUncounted;
		teamUncounted = false;
		return was;
	}

	/** A new character or a reload: nothing read for the last one prices anything for this one. */
	void reset()
	{
		teamUncounted = false;
		counters.clear();
		spent.clear();
		receipts.clear();
		xericPoints = null;
		xericChallenge = null;
		amascutPersonal = 0;
		amascutShared = null;
	}
}
