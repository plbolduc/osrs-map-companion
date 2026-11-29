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

import com.google.inject.Singleton;
import java.util.*;
import javax.annotation.Nullable;

/**
 * How many crates the hold of the boat you are standing on carries.
 *
 * <p>A courier run that collects every pickup before any drop-off is only a plan if the crates fit,
 * and the map must not assume they do. The hold says how many: its tier is the cargo hold object the
 * boat carries, and its size the hull's, both read as the Hub's Sailing plugin reads them
 * ({@code CargoHoldTier} and {@code SizeClass} at the commit pinned in the map's
 * {@code docs/review-evidence/sailing-reader-sources-2026-10-30.md}), and the capacities below are
 * that model's table. An Ultimate Ironman's hold carries the table's last column whatever its size.
 * The objects' ids are a table in {@code cargo-holds.txt}, which {@code GameIdsTest} holds to the
 * client's names for them; see {@link Resources} for why a table is not code.
 *
 * <p>Objects are kept per world view, because a boat is a world view of its own and every boat in
 * the scene spawns a hold. Only the one the local player stands in is believed: that is the boat
 * being sailed, and it is remembered as the last boat aboard through a hop until the session ends. A boat with no
 * hold, or one never stood on this session, has no capacity rather than zero; the map then plans as
 * if nothing more than one task's crates fit.
 *
 * <p>Client thread only, like the spawn events that feed it.
 */
@Singleton
public class CargoHolds
{
	/** Tier by tier, each hold in its raft, skiff and sloop forms with and without cargo drawn: cargo-holds.txt's holds. */
	static final int[][] HOLDS = table("holds");

	/** Raft, skiff and sloop hulls, each in the seven woods: cargo-holds.txt's hulls. */
	static final int[][] HULLS = table("hulls");

	/** Crates by tier: a raft's, a skiff's, a sloop's, then an Ultimate Ironman's at any size. */
	static final int[][] CAPACITY = {
		{20, 30, 40, 4},
		{30, 45, 60, 5},
		{45, 60, 75, 6},
		{60, 90, 120, 7},
		{80, 120, 160, 8},
		{105, 150, 210, 9},
		{120, 180, 240, 10},
	};

	private static final int ULTIMATE = 3;
	private static final Map<Integer, Integer> TIER_OF = index(HOLDS);
	private static final Map<Integer, Integer> SIZE_OF = index(HULLS);

	private final Map<Integer, Integer> tierByView = new HashMap<>();
	private final Map<Integer, Integer> sizeByView = new HashMap<>();
	/** {tier, size} of the boat last stood on, or null. */
	private int[] aboard;

	void spawned(int view, int objectId)
	{
		Integer tier = TIER_OF.get(objectId);
		if (tier != null)
		{
			tierByView.put(view, tier);
		}
		Integer size = SIZE_OF.get(objectId);
		if (size != null)
		{
			sizeByView.put(view, size);
		}
	}

	void despawned(int view, int objectId)
	{
		if (TIER_OF.containsKey(objectId))
		{
			tierByView.remove(view);
		}
		if (SIZE_OF.containsKey(objectId))
		{
			sizeByView.remove(view);
		}
	}

	void unloaded(int view)
	{
		tierByView.remove(view);
		sizeByView.remove(view);
	}

	/**
	 * The player is in world view {@code view}; a boat whose hold and hull are both in sight becomes
	 * the one remembered. Standing ashore changes nothing: the boat moored there is still the boat.
	 */
	void standingIn(int view, boolean topLevel)
	{
		if (topLevel)
		{
			return;
		}
		Integer tier = tierByView.get(view);
		Integer size = sizeByView.get(view);
		if (tier != null && size != null)
		{
			aboard = new int[] {tier, size};
		}
	}

	/** Crates the remembered boat's hold carries, or null when no boat with a hold was stood on. */
	@Nullable
	Integer capacity(boolean ultimate)
	{
		return aboard == null ? null : CAPACITY[aboard[0]][ultimate ? ULTIMATE : aboard[1]];
	}

	/**
	 * A session ended. The scene's holds go, since their view ids change with it; the boat last
	 * stood on goes too unless it was a hop, which is the same character with the same boat.
	 */
	void reset(boolean hop)
	{
		tierByView.clear();
		sizeByView.clear();
		if (!hop)
		{
			aboard = null;
		}
	}

	private static Map<Integer, Integer> index(int[][] rows)
	{
		Map<Integer, Integer> out = new HashMap<>();
		for (int i = 0; i < rows.length; i++)
		{
			for (int id : rows[i])
			{
				out.put(id, i);
			}
		}
		return out;
	}

	/** One kind of row of cargo-holds.txt, in the file's order, which is its tier or size. */
	private static int[][] table(String kind)
	{
		List<int[]> rows = new ArrayList<>();
		for (String line : Resources.lines("/cargo-holds.txt"))
		{
			String[] cells = line.split("\\|");
			if (cells[0].equals(kind))
			{
				rows.add(Arrays.stream(cells[1].split(",")).mapToInt(Integer::parseInt).toArray());
			}
		}
		return rows.toArray(new int[0][]);
	}
}
