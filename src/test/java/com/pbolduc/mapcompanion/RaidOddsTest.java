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
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

/**
 * The raid arithmetic, held to the figures the wiki prints beside its rules: a slip in a weight or a
 * breakpoint shows as the page's own number disagreeing.
 */
public class RaidOddsTest
{
	private static final double EPS = 1e-9;

	@Test
	public void aRaidAtTheReferenceIsWorthOneAndNothingIsWorthNothing()
	{
		assertEquals(1, RaidOdds.worth(0.1, 10), EPS);
		assertEquals(0, RaidOdds.worth(0, 10), EPS);
		/* Two reference raids leave 0.81 waiting, which one raid at 19% does too. */
		assertEquals(2, RaidOdds.worth(0.19, 10), EPS);
		assertEquals(RaidOdds.MAX_WORTH, RaidOdds.worth(1, 10), EPS);
	}

	/** "For every 8,676 total points obtained, a 1% chance", one unique per roll, the receiver by points. */
	@Test
	public void theChambersPriceAUniqueByThePointsAndShareThemByThePlayers()
	{
		assertEquals(30_000 / 867_600.0, RaidOdds.xeric("Any unique", false, 30_000, 30_000), EPS);
		assertEquals(30_000 / 867_600.0 * 2 / 60, RaidOdds.xeric("Twisted bow", false, 30_000, 30_000), EPS);
		/* Challenge Mode's scrolls weigh 12 of 56, so a bow is 2 of 56. */
		assertEquals(30_000 / 867_600.0 * 2 / 56, RaidOdds.xeric("Twisted bow", true, 30_000, 30_000), EPS);
		/* A quarter of a team's points, a quarter of its chance. */
		assertEquals(120_000 / 867_600.0 / 4, RaidOdds.xeric("Any unique", false, 120_000, 30_000), EPS);
		/* "855,000 points" give "65.7%" and then "a 32.85% chance" at a second. */
		double first = 570_000 / 867_600.0;
		assertEquals(0.657, first, 0.0001);
		assertEquals(0.3285, 285_000 / 867_600.0, 0.0001);
		assertEquals(1 - (1 - first) * (1 - 285_000 / 867_600.0), RaidOdds.xeric("Any unique", false, 855_000, 855_000), EPS);
		assertEquals(0, RaidOdds.xeric("Bones", false, 30_000, 30_000), EPS);
	}

	/** The wiki's worked example: "raid level 400 ... 3,700 points" for 1%, and never past 55%. */
	@Test
	public void theTombsPriceAUniqueByTheirLevelAndCapIt()
	{
		assertEquals(0.10, RaidOdds.amascut("Any unique", 400, 37_000, 37_000), EPS);
		/* A team of eight at 25,000 each, past what 55% takes at level 500. */
		assertEquals(0.55, RaidOdds.amascut("Any unique", 500, 200_000, 200_000), EPS);
		/* Past 310 a level counts a third, past 430 a sixth: 310 + 120/3 + 70/6. */
		double scaled = 310 + 120 / 3.0 + 70 / 6.0;
		assertEquals(10_000 / (100 * (10_500 - 20 * scaled)) / 2, RaidOdds.amascut("Any unique", 500, 10_000, 5_000), EPS);
	}

	/** The page's table, every column, at the levels it prints: 1/3.43 for a fang at 300, 1/5.5 at 500. */
	@Test
	public void theTombsWeightsFollowThePagesTable()
	{
		assertArrayEquals(new int[] {10, 70, 70, 30, 20, 20, 20}, RaidOdds.amascutWeights(300));
		assertArrayEquals(new int[] {10, 60, 60, 30, 20, 20, 20}, RaidOdds.amascutWeights(350));
		assertArrayEquals(new int[] {10, 40, 50, 30, 20, 20, 20}, RaidOdds.amascutWeights(400));
		assertArrayEquals(new int[] {10, 40, 40, 30, 20, 20, 20}, RaidOdds.amascutWeights(450));
		assertArrayEquals(new int[] {10, 30, 35, 30, 20, 20, 20}, RaidOdds.amascutWeights(500));
		assertArrayEquals("a level between steps is its step's", RaidOdds.amascutWeights(400), RaidOdds.amascutWeights(404));
		double[][] printed = {{300, 3.43, 8}, {350, 3.67, 7.33}, {400, 4.75, 6.33}, {450, 4.5, 6}, {500, 5.5, 5.5}};
		for (double[] row : printed)
		{
			int level = (int) row[0];
			double any = RaidOdds.amascut("Any unique", level, 20_000, 20_000);
			assertEquals("fang at " + level, row[1], any / RaidOdds.amascut("Osmumten's fang", level, 20_000, 20_000), 0.01);
			assertEquals("ward at " + level, row[2], any / RaidOdds.amascut("Elidinis' ward", level, 20_000, 20_000), 0.01);
		}
	}

	/** "An additional 1/50 roll" for an item under its level: the fang under 50, the ward under 150. */
	@Test
	public void anItemUnderItsLevelTakesAFiftiethMore()
	{
		double fang = RaidOdds.amascut("Osmumten's fang", 100, 10_000, 10_000);
		double ward = RaidOdds.amascut("Elidinis' ward", 100, 10_000, 10_000);
		assertEquals(70 / 30.0 * 50, fang / ward, 1e-6);
		assertEquals(1, RaidOdds.amascut("Osmumten's fang", 49, 10_000, 10_000)
			/ RaidOdds.amascut("Elidinis' ward", 49, 10_000, 10_000) * 30 / 70, 1e-6);
	}

	/**
	 * The bundled table and this class must name the same items at the same weights: a raid row's rate
	 * is the reference raid's 1 in 10 times its table over its weight, and a weight here that differs
	 * would price every raid against a row that says something else.
	 */
	@Test
	public void theTablesReferenceRatesAreTheseWeights()
	{
		JsonObject table = new Gson().fromJson(new InputStreamReader(getClass().getResourceAsStream("/unique-rates.json"),
			StandardCharsets.UTF_8), JsonObject.class);
		int raids = 0;
		for (JsonElement element : table.getAsJsonArray("rates"))
		{
			JsonObject row = element.getAsJsonObject();
			if (!row.has("unit") || !"raid".equals(row.get("unit").getAsString()))
			{
				continue;
			}
			raids++;
			String npc = row.get("npc").getAsString();
			String item = row.get("item").getAsString();
			double oneIn = row.get("oneIn").getAsDouble();
			/*
			 * At a raid whose unique chance is the reference's 1 in 10, every row is worth one reference
			 * raid: 86,760 Chambers points in a normal raid; 65,000 Tombs points at level 200, 6,500 a 1%.
			 */
			double chance = RaidOdds.XERIC.equals(npc) ? RaidOdds.xeric(item, false, 86_760, 86_760)
				: RaidOdds.amascut(item, 200, 65_000, 65_000);
			assertEquals(npc + "|" + item, 1, RaidOdds.worth(chance, oneIn), 1e-9);
			if (row.has("pieces"))
			{
				JsonArray pieces = row.getAsJsonArray("pieces");
				assertEquals(npc, RaidOdds.XERIC.equals(npc) ? 12 : RaidOdds.AMASCUT_ITEMS.length, pieces.size());
			}
		}
		assertEquals("both raids' rows", 13 + 8, raids);
	}

	@Test
	public void theFangStopsLosingWeightForFiftyLevelsAndLightbearerSlowsAt450()
	{
		assertArrayEquals(RaidOdds.amascutWeights(300), RaidOdds.amascutWeights(0));
		assertArrayEquals(new int[] {10, 58, 59, 30, 20, 20, 20}, RaidOdds.amascutWeights(355));
		assertArrayEquals(new int[] {10, 40, 41, 30, 20, 20, 20}, RaidOdds.amascutWeights(449));
		assertArrayEquals(new int[] {10, 39, 40, 30, 20, 20, 20}, RaidOdds.amascutWeights(455));
		assertArrayEquals(new int[] {10, 38, 39, 30, 20, 20, 20}, RaidOdds.amascutWeights(460));
		assertArrayEquals(RaidOdds.amascutWeights(500), RaidOdds.amascutWeights(600));
	}
}
