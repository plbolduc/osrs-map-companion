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

import java.util.*;
import lombok.experimental.*;

/**
 * What one raid's chance at each unique was, for the player, from the points the game shows at its
 * end — and what that raid is worth to a row of the rate table.
 *
 * <p>A raid's row holds the chance in a reference raid whose unique chance is 1 in 10 and wholly the
 * player's (the map's {@code RAID_REFERENCE}), since no one rate is any raid's. A raid is worth the
 * reference raids that would leave the same chance of still waiting, which is exact for a wait over
 * raids of any mix of points, as a Doom run's delves are ({@link LootLog#delveWorth}).
 *
 * <p>Each raid hands out one unique a roll, so a row's chance is the item's share of the unique table
 * times the roll's, never the items added up. Every figure is the wiki's or Jagex's, quoted with its
 * source in docs/research; where a rule is the wiki's reading rather than Jagex's, the comment says so.
 */
@UtilityClass
class RaidOdds
{
	final String XERIC = "Chambers of Xeric", AMASCUT = "Tombs of Amascut";
	/** The row a raid's uniques all count under. */
	private final String ANY = DropLuckView.ANY;
	/** The most one raid is worth, which the map refuses a kill past; a reference raid's 1 in 10 keeps every raid well under. */
	final double MAX_WORTH = 100;

	/** A raid with this chance at a row whose reference rate is 1 in {@code oneIn}, in reference raids. */
	double worth(double chance, double oneIn)
	{
		if (!(chance > 0) || !(oneIn > 1))
		{
			return 0;
		}
		return Math.min(MAX_WORTH, Math.log1p(-Math.min(chance, 1 - 1e-12)) / Math.log1p(-1 / oneIn));
	}

	/**
	 * The Chambers of Xeric: "For every 8,676 total points obtained, a 1% chance", "capped at 65.7%
	 * (570,000 points)", the rest rolling again, "Up to six unique rewards" (Ancient chest). Which
	 * player a unique goes to follows their points, "higher points giving a greater chance at it"; the
	 * share as their points over the team's is the wiki calculator's and every plugin's, never stated
	 * by Jagex, and is the one estimate here. Each roll's receiver is taken as drawn on its own.
	 */
	final int XERIC_ROLL = 570_000;
	final double XERIC_ALL = 867_600;
	final int XERIC_ROLLS = 6;
	/** Out of 60 in a normal raid and 56 in Challenge Mode, since 12 August 2026: {normal, challenge}. */
	private final Map<String, int[]> XERIC_WEIGHTS = new HashMap<>();
	final int XERIC_TOTAL = 60, XERIC_CHALLENGE_TOTAL = 56;

	static
	{
		for (var row : GameReads.rows("xeric"))
		{
			XERIC_WEIGHTS.put(row[0], new int[] {Integer.parseInt(row[1]), Integer.parseInt(row[2])});
		}
	}

	/** The player's chance at {@code item}, or at any unique, in one Chambers raid. */
	double xeric(String item, boolean challenge, int team, int personal)
	{
		if (team <= 0 || personal <= 0)
		{
			return 0;
		}
		double fraction = 1;
		if (!ANY.equals(item))
		{
			var weight = XERIC_WEIGHTS.get(item);
			if (weight == null)
			{
				return 0;
			}
			fraction = challenge ? (double) weight[1] / XERIC_CHALLENGE_TOTAL : (double) weight[0] / XERIC_TOTAL;
		}
		double share = Math.min(1, (double) personal / team);
		double miss = 1;
		long left = Math.min(team, (long) XERIC_ROLL * XERIC_ROLLS);
		for (; left > 0; left -= XERIC_ROLL)
		{
			miss *= 1 - Math.min(left, XERIC_ROLL) / XERIC_ALL * share * fraction;
		}
		return 1 - miss;
	}

	/**
	 * The Tombs of Amascut: "1% chance ... for every 10,500 − 20 × RL total reward points", RL the raid
	 * level with its effect a third past 310 and a sixth past 430, "maximum rate of 55%", and "Only one
	 * player per raid can receive a unique", by their share of the points (Chest (Tombs of Amascut);
	 * Jagex, 2022: "% of the unique being in your name is directly equivalent to the % of points").
	 * Points here are net of the 5,000 every raider starts with, which "are subtracted when calculating
	 * loot and purple percentage", as the game's own counter of them is. The breakpoints are the wiki's
	 * and two plugins', Jagex having said only that the chance past 300 was reduced.
	 */
	double amascut(String item, int level, int team, int personal)
	{
		if (team <= 0 || personal <= 0 || level < 0)
		{
			return 0;
		}
		double scaled = level <= 310 ? level : level <= 430 ? 310 + (level - 310) / 3.0 : 350 + (level - 430) / 6.0;
		double raid = Math.min(0.55, team / (100 * (10_500 - 20 * scaled)));
		double mine = raid * Math.min(1, (double) personal / team);
		var weights = amascutWeights(level);
		double total = 0;
		double wanted = 0;
		for (int i = 0; i < AMASCUT_ITEMS.length; i++)
		{
			total += weights[i];
			/*
			 * An item rolled under its raid level takes "an additional 1/50 roll"; missing it gives an
			 * untradeable instead: the fang and the lightbearer under 50, the rest under 150.
			 */
			double kept = level < (i == FANG || i == LIGHTBEARER ? 50 : 150) ? 1 / 50.0 : 1;
			if (ANY.equals(item) || AMASCUT_ITEMS[i].equals(item))
			{
				wanted += weights[i] * kept;
			}
		}
		return mine * wanted / total;
	}

	/** In the order the weights are kept. */
	final String[] AMASCUT_ITEMS = {"Tumeken's shadow (uncharged)", "Osmumten's fang", "Lightbearer",
		"Elidinis' ward", "Masori mask", "Masori body", "Masori chaps"};
	private final int FANG = 1, LIGHTBEARER = 2;

	/**
	 * The unique table's weights at a raid level: shadow 10, fang 70, lightbearer 70, ward 30, each
	 * Masori piece 20, out of 240, with the fang's and the lightbearer's taken down "every 5 Levels"
	 * past 300 (Module:Chart_data/toa_unique_weights; its floor(x × 0.2) is x / 5 here, in whole numbers). The wiki's table agrees at 350, 400, 450 and 500.
	 */
	int[] amascutWeights(int level)
	{
		/* Both lose one per five levels from 300 to 500, with two exceptions. The fang
		 * loses twice as fast from 350 to 400 then holds at 40 until 450. Lightbearer
		 * loses one per ten above 450. Only completed steps count. */
		int steps = (Math.max(300, Math.min(level, 500)) - 300) / 5;
		int fang = 70 - steps;
		if (level > 350 && level < 450)
		{
			fang = Math.max(40, 60 - 2 * (steps - 10));
		}
		int lightbearer = level > 450 ? 40 - (steps - 30) / 2 : 70 - steps;
		return new int[] {10, fang, lightbearer, 30, 20, 20, 20};
	}
}
