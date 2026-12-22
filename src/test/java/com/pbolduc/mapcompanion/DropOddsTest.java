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
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * The cases {@code lib/drop-luck.test.ts} pins on the map's side, with the same numbers.
 *
 * <p>The sidebar and the map each do this arithmetic, and the point of pinning the same cases in
 * both suites is that a change of threshold or wording on one side fails the other's tests rather
 * than leaving two surfaces telling one player two different things.
 */
public class DropOddsTest
{
	private static final double WHIP = 512;

	@Test
	public void fourWhipsWhereTwoIsUsualIsLucky()
	{
		assertEquals(DropOdds.Luck.LUCKY, DropOddsTestSupport.luck(4, 1024, WHIP));
		assertEquals("~2", DropOdds.usual(DropOdds.Kills.of(1024), DropOdds.Rate.of(WHIP)));
	}

	@Test
	public void sevenHundredKillsSinceTheLastIsDrierThanThreeQuarters()
	{
		assertEquals("75", DropOdds.percent(DropOdds.within(WHIP, 700)));
		assertEquals("dry right now", DropOdds.now(DropOdds.within(WHIP, 700)));
		assertEquals("Lucky overall, dry right now.", DropOddsTestSupport.verdict(4, 1024, 700, WHIP));
	}

	/** 74.5% prints as 75 and must be called dry: the word reads the printed number. */
	@Test
	public void theWordFollowsThePrintedPercentageNotTheOneBehindIt()
	{
		double share = DropOdds.within(WHIP, 700);
		assertTrue("the unrounded share is under the threshold", share < 0.75);
		assertEquals("dry right now", DropOdds.now(share));
	}

	@Test
	public void theRestOfATask()
	{
		assertEquals("24", DropOdds.percent(DropOdds.within(WHIP, 143)));
	}

	/** One word for both halves is said once; the card used to say "dry" twice in one sentence. */
	@Test
	public void aVerdictIsSaidOnceWhereOverallAndNowAgree()
	{
		assertEquals("Dry, overall and now.", DropOddsTestSupport.verdict(1, 1500, 800, WHIP));
		assertEquals("About normal, overall and now.", DropOddsTestSupport.verdict(2, 1024, 300, WHIP));
	}

	@Test
	public void nothingYetSaysOneThingOnce()
	{
		assertEquals("Very dry right now.", DropOddsTestSupport.verdict(0, 880 * 2, 880 * 2, WHIP));
		assertEquals("Dry right now.", DropOddsTestSupport.verdict(0, 880, 880, WHIP));
	}

	/**
	 * A row says its rate, whole, as the wiki prints it: the owner asked that "1 in 469.1" lose its
	 * decimal, so 5,012.5 is no longer kept either. How many is usual moved to the details' "Had".
	 */
	@Test
	public void everyRatedRowSaysItsRateInWholeNumbers()
	{
		assertEquals("1 in 32,000", DropOdds.rateLine(DropOdds.Rate.of(32000), false, 1));
		assertEquals(DropOdds.Luck.NONE, DropOddsTestSupport.luck(0, 1024, 32000));
		assertEquals("1 in 5,013", DropOdds.rateLine(DropOdds.Rate.of(5012.5), false, 1));
		assertEquals("under 0.1", DropOdds.usual(DropOdds.Kills.of(10), DropOdds.Rate.of(32000)));
	}

	@Test
	public void aFinishedWaitIsComparedFromWhicheverSideItFellOn()
	{
		assertEquals("luckier than 86% of players", DropOddsTestSupport.waitComparison(80, WHIP));
		assertEquals("drier than 78% of players", DropOddsTestSupport.waitComparison(780, WHIP));
	}

	@Test
	public void aWaitStillGoingSaysHowManyAreInTheSamePlaceUntilTheMedian()
	{
		assertEquals(">99% of players would still be waiting too", DropOddsTestSupport.waitSoFar(2, WHIP));
		assertEquals("drier than 75% of players", DropOddsTestSupport.waitSoFar(700, WHIP));
		assertEquals("drier than 50% of players", DropOddsTestSupport.waitSoFar(355, WHIP));
	}

	/** A "than" never carries ">": the map's lib/drop-luck.test.ts pins the same three. */
	@Test
	public void aThanSaysNinetyNineRatherThanMoreThanNinetyNine()
	{
		assertEquals("drier than 99% of players", DropOddsTestSupport.waitSoFar(4000, WHIP));
		assertEquals("drier than 99% of players", DropOddsTestSupport.waitComparison(4000, WHIP));
		assertEquals("luckier than 99% of players", DropOddsTestSupport.waitComparison(2, WHIP));
		assertEquals("a number alone keeps its mark", ">99", DropOdds.percent(DropOdds.within(WHIP, 4000)));
	}

	@Test
	public void percentagesNeverRoundAPossibilityAway()
	{
		assertEquals("<1", DropOdds.percent(0.001));
		assertEquals(">99", DropOdds.percent(0.9999));
		assertEquals("0", DropOdds.percent(0));
		assertEquals("100", DropOdds.percent(1));
	}

	/**
	 * A drake's tooth is 1/2,560 off task and 1/512 on. Three hundred kills off and a hundred on is
	 * priced by both — 27% would have had one — and by neither rate alone (11% or 18% off, 82% on).
	 */
	@Test
	public void aMixedWaitIsPricedByBothRates()
	{
		DropOdds.Rate tooth = new DropOdds.Rate(2560, 512.0, "on task");
		DropOdds.Kills wait = new DropOdds.Kills(300, 100, 0, 0);
		assertEquals("27", DropOdds.percent(DropOdds.within(tooth, wait)));
		assertEquals("11", DropOdds.percent(DropOdds.within(2560, 300)));
		assertEquals("1 in 512 on task", DropOdds.rateLine(tooth, true, 1));
		assertEquals("1 in 2,560", DropOdds.rateLine(tooth, false, 1));
		assertEquals("one in thirty task kills of a 1/512 drop: 94% would have none",
			DropOdds.Luck.VERY_LUCKY, DropOdds.luck(1, new DropOdds.Kills(0, 30, 0, 0), tooth));
	}

	@Test
	public void aRateWithOneRateIsTheMixedFormWithNoBoostedKills()
	{
		DropOdds.Rate whip = DropOdds.Rate.of(WHIP);
		assertEquals(DropOdds.within(WHIP, 700), DropOdds.within(whip, DropOdds.Kills.of(700)), 0);
		assertEquals(DropOddsTestSupport.atLeast(4, 1024, 1.0 / WHIP), DropOdds.atLeast(4, DropOdds.Kills.of(1024), 1.0 / WHIP, 1.0 / WHIP), 1e-12);
	}

	@Test
	public void aRateFoldedFromTwoRollsPrintsWholeAsEveryRateDoes()
	{
		assertEquals("512", DropOdds.grouped(1 / (1 - Math.pow(1 - 1.0 / 1024, 2))));
		assertEquals("6,554", DropOdds.grouped(1 / (1 - Math.pow(1 - 1.0 / 13107, 2))));
	}

	/** The map's lib/drop-luck.test.ts pins the same two values: the fingerprints must agree. */
	@Test
	public void theRatedDropsFingerprintIsTheMapsToo()
	{
		assertEquals("e933764e", ratedKey("Drake", "Drake's tooth", "slayer-task"));
		assertEquals("a5ab08c4", ratedKey("Abyssal demon", "Abyssal whip", null));
	}

	/** One table row's fingerprint, built the way Gson builds the bundled table's rows. */
	static String ratedKey(String npc, String item, String when)
	{
		LootLog.Rate rate = new LootLog.Rate();
		rate.npc = npc;
		rate.item = item;
		if (when != null)
		{
			rate.boost = new LootLog.Boost();
			rate.boost.when = when;
		}
		return LootLog.ratedKey(java.util.Collections.singletonList(rate));
	}

	/** The map's `toFixed(1)` rounds the double's exact value; the sidebar now does the same. */
	@Test
	public void oneDecimalRoundsLikeTheMap()
	{
		assertEquals("0.9", DropOdds.oneDecimal(0.95));
		assertEquals("8.9", DropOdds.oneDecimal(8.95));
		assertEquals("~0.9", DropOdds.usual(DropOdds.Kills.of(950), DropOdds.Rate.of(1000)));
	}

	/**
	 * Past two hundred drops the normal curve takes over: the exact sum underflowed there and
	 * called 780 drops in 200,000 kills of a 1/250 drop "very dry", and its cost grew as the square.
	 */
	@Test
	public void hugeCountsStayFastAndHonest()
	{
		assertEquals(DropOdds.Luck.DRY, DropOddsTestSupport.luck(780, 200_000, 250));
		assertEquals(DropOdds.Luck.NORMAL, DropOddsTestSupport.luck(800, 200_000, 250));
		long started = System.nanoTime();
		DropOddsTestSupport.luck(5_000_000, 10_000_000, 2);
		assertTrue("a malformed count cannot stall the sidebar", System.nanoTime() - started < 50_000_000L);
		assertEquals(DropOddsTestSupport.atLeast(150, 30_000, 1.0 / 250), DropOdds.atLeast(150, DropOdds.Kills.of(30_000), 1.0 / 250, 1.0 / 250), 0);
	}

	/** On a Lizardmen task with the diary done, the rest of the task is priced at the diary's rate. */
	@Test
	public void aDiaryRateHoldsForTheRestOfASlayerTask()
	{
		LootLog.Drop talisman = new LootLog.Drop("Xeric's talisman (inert)", -1, 0, 50, 50, 50, 50, 250.0, 125.0, LootLog.KOUREND_EASY_DIARY,
			0, 0, 0, 0, 1, true, null);
		LootLog.Monster lizardman = new LootLog.Monster("Lizardman", 50, 0, java.util.Collections.singletonList(talisman), false, "kill", 0, null);
		DropLuckView.Detail detail = DropLuckView.detail(lizardman, talisman, 100, true);
		assertEquals(DropOdds.percent(DropOdds.within(125, 100)) + "% chance", detail.aheadValue);
		assertEquals("Rest of this Slayer task (100 kills)", detail.aheadLabel);
	}

	/** The map's lib/drop-luck.test.ts pins the same: a wait of none says what happened, with no strip. */
	@Test
	public void aDropOnTheLastKillSaysSoRatherThanComparingAWaitOfNone()
	{
		LootLog.Drop whip = new LootLog.Drop("Abyssal whip", -1, 4, 0, 1024, 0, 0, WHIP, null, null, 0, 0, 0, 0, 1, true, null);
		LootLog.Monster demon = new LootLog.Monster("Abyssal demon", 1024, 0, java.util.Collections.singletonList(whip), false, "kill", 0, null);
		DropLuckView.Detail detail = DropLuckView.detail(demon, whip, null, false);
		assertEquals("0 kills", detail.sinceValue);
		assertEquals("it came with the last kill", detail.sinceComparison);
		assertTrue("no strip", detail.drierThan < 0);
		assertEquals("Lucky overall, fine right now.", detail.verdict);
		LootLog.Drop fresh = new LootLog.Drop("Avernic treads", -1, 0, 0, 0, 0, 0, 540.0, null, null, 0, 0, 0, 0, 1, true, null);
		LootLog.Monster doom = new LootLog.Monster("Doom of Mokhaiotl", 3, 0, java.util.Collections.singletonList(fresh), false, "run", 0, null);
		DropLuckView.Detail none = DropLuckView.detail(doom, fresh, null, false);
		assertEquals("no runs counted for it yet", none.sinceComparison);
		assertTrue(none.drierThan < 0);
	}

	@Test
	public void noneObtainedFarBelowTheMeanIsDry()
	{
		assertEquals(DropOdds.Luck.VERY_DRY, DropOddsTestSupport.luck(0, 2300, WHIP));
		assertEquals(DropOdds.Luck.NORMAL, DropOddsTestSupport.luck(2, 1024, WHIP));
	}

	/** A monster killed {@code kills} times, each drop a unique as {name, 1 in, kills since the last}. */
	private static LootLog.Monster monster(String npc, int kills, Object[]... drops)
	{
		List<LootLog.Drop> out = new ArrayList<>();
		for (Object[] drop : drops)
		{
			int since = (int) drop[2];
			out.add(new LootLog.Drop((String) drop[0], -1, since == kills ? 0 : 1, since, kills, 0, 0,
				((Number) drop[1]).doubleValue(), null, null, 0, 0, 0, 0, 1, true, null));
		}
		return new LootLog.Monster(npc, kills, 0, out, false, "kill", 0, null);
	}

	/**
	 * The same, none of its drops a unique: the rows the list's weighing is about, as the map's
	 * lib/drop-luck.test.ts writes them. A unique adds to Any unique, which the list now judges too.
	 */
	private static LootLog.Monster pieces(LootLog.Monster monster)
	{
		List<LootLog.Drop> out = new ArrayList<>();
		for (LootLog.Drop d : monster.drops)
		{
			out.add(new LootLog.Drop(d.item, -1, d.obtained, d.sinceLast, d.watched, 0, 0, d.oneIn, null, null, 0, 0, 0, 0, 1,
				false, null));
		}
		return new LootLog.Monster(monster.npc, monster.kills, 0, out, false, monster.unit, 0, null);
	}

	private static final LootLog.Monster GORILLA = pieces(monster("Demonic gorilla", 3000,
		new Object[] {"Zenyte shard", 300, 130}, new Object[] {"Ballista limbs", 500, 900},
		new Object[] {"Ballista spring", 500, 300}, new Object[] {"Light frame", 750, 500},
		new Object[] {"Heavy frame", 1500, 700}, new Object[] {"Monkey tail", 1500, 400}));
	private static final LootLog.Monster CERBERUS = pieces(monster("Cerberus", 2700,
		new Object[] {"Eternal crystal", 520, 100}, new Object[] {"Pegasian crystal", 520, 50},
		new Object[] {"Primordial crystal", 520, 2600}, new Object[] {"Smouldering stone", 520, 300},
		new Object[] {"Jar of Souls", 2000, 800}));
	private static final LootLog.Monster DEMON = pieces(monster("Abyssal demon", 1024,
		new Object[] {"Abyssal whip", 512, 700}, new Object[] {"Abyssal head", 6000, 1024},
		new Object[] {"Abyssal dagger", 32000, 1024}));

	/**
	 * The list's chip, on the map's numbers. Six drops each ordinary alone are not a dry monster,
	 * though the limbs' 900 kills is drier than 83% of players: one of six that dry is usual.
	 */
	@Test
	public void theDriestOfSeveralDropsIsWeighedAgainstHowManyCouldBeThatDry()
	{
		DropLuckView.Standing gorilla = DropLuckView.standing(GORILLA, null);
		assertEquals("Ballista limbs", gorilla.drop.item);
		assertEquals("34", DropOdds.percent(gorilla.drierThan));
		assertEquals(DropOdds.Luck.NONE, DropLuckView.dryNow(gorilla));
	}

	/**
	 * The list judges Any unique on its own wait too, beside the pieces' weighed one, so a monster
	 * whose card and Home say dry right now says Dry now in the list. Barrows at 120 chests, a piece at
	 * chest 40 and two at 100: 24 pieces at one rate can never earn the chip alone. Nex at 300 kills
	 * with a Torva helm at 245 and no vambraces stays dry on the vambraces: Any unique is not one more
	 * piece in their weighing, or it would take that chip away. The map's lib/drop-luck.test.ts pins
	 * the same two.
	 */
	@Test
	public void theListJudgesAnyUniqueOnItsOwnWaitBesideThePieces()
	{
		Object[][] pieces = new Object[24][];
		for (int i = 0; i < 24; i++)
		{
			pieces[i] = new Object[] {"Barrows piece " + i, 350.143, i == 0 ? 80 : i < 3 ? 20 : 120};
		}
		LootLog.Monster barrows = new LootLog.Monster("Barrows", 120, 0, monster("Barrows", 120, pieces).drops, false, "chest", 0, null);
		DropLuckView.Standing at = DropLuckView.standing(barrows, null);
		assertEquals(DropLuckView.ANY, at.drop.item);
		assertEquals("76", DropOdds.percent(at.drierThan));
		assertEquals(DropOdds.Luck.DRY, DropLuckView.dryNow(at));
		assertEquals("Any unique: 20 chests since the last", DropLuckView.standingNote(at, barrows));
		for (Object[] piece : pieces)
		{
			piece[2] = (int) piece[2] + 60;
		}
		LootLog.Monster later = new LootLog.Monster("Barrows", 180, 0, monster("Barrows", 180, pieces).drops, false, "chest", 0, null);
		assertEquals(DropOdds.Luck.VERY_DRY, DropLuckView.dryNow(DropLuckView.standing(later, null)));
		assertEquals("Barrows", DropLuckView.list(Arrays.asList(CERBERUS, later), "", DropLuckView.Sort.DRIEST, null).get(0).npc);

		LootLog.Monster nex = monster("Nex", 300, new Object[] {"Ancient hilt", 469.09, 300}, new Object[] {"Nihil horn", 234.55, 300},
			new Object[] {"Torva full helm (damaged)", 234.55, 55}, new Object[] {"Torva platebody (damaged)", 234.55, 300},
			new Object[] {"Torva platelegs (damaged)", 234.55, 300}, new Object[] {"Zaryte vambraces", 156.36, 300});
		DropLuckView.Standing vambraces = DropLuckView.standing(nex, null);
		assertEquals("Zaryte vambraces", vambraces.drop.item);
		assertEquals("85", DropOdds.percent(vambraces.drierThan));
		assertEquals(DropOdds.Luck.DRY, DropLuckView.dryNow(vambraces));
	}

	/**
	 * A raid as its log has it after 100 at the table's own rate, its one unique an Ancestral hat: the
	 * table gives it a row for Any unique, and marks no piece a unique for one to be added up from.
	 */
	private static LootLog.Monster raid(int sinceLast)
	{
		return new LootLog.Monster(RaidOdds.XERIC, 100, 0, pieces(monster(RaidOdds.XERIC, 100,
			new Object[] {DropLuckView.ANY, 10, sinceLast}, new Object[] {"Arcane prayer scroll", 300 / 7.0, 100},
			new Object[] {"Dexterous prayer scroll", 300 / 7.0, 100}, new Object[] {"Ancestral hat", 150, sinceLast},
			new Object[] {"Ancestral robe bottom", 150, 100}, new Object[] {"Ancestral robe top", 150, 100},
			new Object[] {"Dragon hunter crossbow", 150, 100}, new Object[] {"Twisted buckler", 150, 100},
			new Object[] {"Dinh's bulwark", 200, 100}, new Object[] {"Dragon claws", 200, 100},
			new Object[] {"Elder maul", 300, 100}, new Object[] {"Kodai insignia", 300, 100},
			new Object[] {"Twisted bow", 300, 100})).drops, false, "raid", 0, null);
	}

	/**
	 * A raid's own Any unique row is judged as one added up is: on its own wait, and never as one more
	 * piece. Twenty raids since the last unique is dry on the card, and the two scrolls' 100 raids
	 * without one weighed three ways hid it. With a unique two raids ago the scrolls speak, weighed two
	 * ways and not three. The map's lib/drop-luck.test.ts pins the same raids.
	 */
	@Test
	public void aRaidsOwnAnyUniqueRowIsJudgedOnItsOwnWaitAndIsNotAPiece()
	{
		DropLuckView.Standing dry = DropLuckView.standing(raid(20), null);
		assertEquals(DropLuckView.ANY, dry.drop.item);
		assertEquals("88", DropOdds.percent(dry.drierThan));
		assertEquals("Dry now", DropLuckView.nowWord(DropLuckView.dryNow(dry)));
		assertEquals("Any unique: 20 raids since the last", DropLuckView.standingNote(dry, raid(20)));

		DropLuckView.Standing scroll = DropLuckView.standing(raid(2), null);
		assertEquals("Arcane prayer scroll", scroll.drop.item);
		assertEquals("82", DropOdds.percent(scroll.drierThan));
		assertEquals("Dry now", DropLuckView.nowWord(DropLuckView.dryNow(scroll)));
	}

	/** A real drought survives the weighing: 2,600 kills among four crystals at one rate. */
	@Test
	public void aLongDroughtAmongEquallyCommonDropsIsStillVeryDry()
	{
		DropLuckView.Standing cerberus = DropLuckView.standing(CERBERUS, null);
		assertEquals("Primordial crystal", cerberus.drop.item);
		assertEquals("97", DropOdds.percent(cerberus.drierThan));
		assertEquals(DropOdds.Luck.VERY_DRY, DropLuckView.dryNow(cerberus));
		assertEquals("Very dry now", DropLuckView.nowWord(DropLuckView.dryNow(cerberus)));
		assertEquals("Primordial crystal: 2,600 kills since the last", DropLuckView.standingNote(cerberus, CERBERUS));
	}

	/** The chip's tooltip counts what the monster counts, as the card does; the map pins the same chests. */
	@Test
	public void theChipsTooltipCountsChestsAtBarrows()
	{
		LootLog.Drop helm = new LootLog.Drop("Dharok's helm", -1, 1, 300, 400, 0, 0, 350.14, null, null, 0, 0, 0, 0, 1, true, null);
		LootLog.Monster barrows = new LootLog.Monster("Barrows", 400, 0, java.util.Collections.singletonList(helm), false, "chest", 0, null);
		assertEquals("Dharok's helm: 300 chests since the last", DropLuckView.standingNote(DropLuckView.standing(barrows, null), barrows));
	}

	/** A dagger at 1 in 32,000 cannot be dry after 1,024 kills, so it does not dilute the whip. */
	@Test
	public void aDropTooRareToBeDryYetDoesNotDiluteTheOthers()
	{
		DropLuckView.Standing demon = DropLuckView.standing(DEMON, null);
		assertEquals("Abyssal whip", demon.drop.item);
		assertEquals("75", DropOdds.percent(demon.drierThan));
		assertEquals(DropOdds.Luck.DRY, DropLuckView.dryNow(demon));
		/* The list's word is about the wait, since the card's chip beside the same whip is overall luck. */
		assertEquals("Dry now", DropLuckView.nowWord(DropLuckView.dryNow(demon)));
	}

	/** Pinned is chosen before looking, so it is judged on its own wait and nothing else is. */
	@Test
	public void aPinnedDropIsJudgedOnItsOwnWait()
	{
		String[] pin = {"Demonic gorilla", "Ballista limbs"};
		DropLuckView.Standing pinned = DropLuckView.standing(GORILLA, pin);
		assertEquals("83", DropOdds.percent(pinned.drierThan));
		assertEquals(DropOdds.Luck.DRY, DropLuckView.dryNow(pinned));
		assertEquals("a pin on another monster changes nothing here",
			"34", DropOdds.percent(DropLuckView.standing(GORILLA, new String[] {"Cerberus", "Jar of Souls"}).drierThan));
	}

	@Test
	public void driestSortsByTheSameStandingTheChipShows()
	{
		List<LootLog.Monster> order = DropLuckView.list(Arrays.asList(GORILLA, DEMON, CERBERUS), "", DropLuckView.Sort.DRIEST, null);
		assertEquals("Cerberus", order.get(0).npc);
		assertEquals("Abyssal demon", order.get(1).npc);
		assertEquals("Demonic gorilla", order.get(2).npc);
		assertNull("a monster with no rated drop has no standing",
			DropLuckView.standing(new LootLog.Monster("Hill Giant", 40, 0, new ArrayList<>(), false, "kill", 0, null), null));
		assertEquals(DropOdds.Luck.NONE, DropLuckView.dryNow(null));
	}

	/**
	 * A shared kill is the player's share of one: two kills at 0.5 each leave as many still waiting
	 * as one kill alone, and expect as many drops.
	 */
	@Test
	public void aSharedKillIsPricedAsTheShareOfOne()
	{
		DropOdds.Rate rate = DropOdds.Rate.of(100);
		DropOdds.Kills shared = new DropOdds.Kills(3, 0, 2, 1.0);
		assertEquals(DropOddsTestSupport.stillWaiting(100, 4), DropOdds.stillWaiting(rate, shared), 1e-12);
		assertEquals(5, shared.total());
		assertEquals("a run deep in the Doom is worth more than its one claim", 7.0, new DropOdds.Kills(0, 0, 2, 7.0).share, 0);
		assertEquals(DropOddsTestSupport.atLeast(1, 4, 0.01), DropOdds.atLeast(1, shared, 0.01, 0.01), 1e-12);
	}

	/**
	 * The next hundred are priced at what the player's own kills have been worth. The map's
	 * lib/drop-luck.test.ts pins the same two: a team Nex, and a Doom claimed deep.
	 */
	@Test
	public void theNextHundredArePricedAtWhatThePlayersOwnKillsHaveBeenWorth()
	{
		/* 22 kills alone and 190 at a quarter of the damage: about a third of a kill each, not one. */
		LootLog.Drop team = new LootLog.Drop("Any", -1, 0, 212, 212, 0, 0, 43 / 1.1, null, null, 190, 47.5, 190, 47.5, 1, true, null);
		LootLog.Monster nex = new LootLog.Monster("Nex", 212, 0, java.util.Collections.singletonList(team), false, "kill", 0, null);
		DropLuckView.Detail detail = DropLuckView.detail(nex, team, null, false);
		assertEquals("Next 100 kills", detail.aheadLabel);
		assertEquals("57% chance", detail.aheadValue);
		/* Three runs worth thirty delve-9 kills: a run is ten, and a hundred runs a thousand. */
		LootLog.Drop treads = new LootLog.Drop("Any", -1, 0, 3, 3, 0, 0, 540.0, null, null, 3, 30, 3, 30, 1, true, null);
		LootLog.Monster doom = new LootLog.Monster("Doom of Mokhaiotl", 3, 0, java.util.Collections.singletonList(treads), false, "run", 0, null);
		DropLuckView.Detail run = DropLuckView.detail(doom, treads, null, false);
		assertEquals("Next 100 runs", run.aheadLabel);
		assertEquals("84% chance", run.aheadValue);
		assertEquals("a task's line keeps the task's whole kills",
			DropOdds.percent(DropOdds.within(43 / 1.1, 50)) + "% chance", DropLuckView.detail(nex, team, 50, false).aheadValue);
	}

	/**
	 * "Any unique" adds a boss's rated drops up, the pet apart. Nex's six are the wiki's own 1/43,
	 * and three in 212 kills alone is dry while each item alone is normal. The map's
	 * lib/drop-luck.test.ts pins the same Nex.
	 */
	@Test
	public void anyUniqueIsNexsOwnRollAndDryWhereEachItemIsNormal()
	{
		LootLog.Monster nex = nex(0);
		LootLog.Drop any = DropLuckView.anyUnique(nex);
		assertEquals("1 in 43, +10% as MVP", DropLuckView.rowDetail(nex, any, false));
		List<String> rows = new ArrayList<>();
		for (LootLog.Drop drop : nex.drops)
		{
			rows.add(DropLuckView.rowDetail(nex, drop, false));
		}
		assertEquals(java.util.Arrays.asList("1 in 172", "1 in 258", "1 in 258", "1 in 258", "1 in 258", "1 in 516", "1 in 500"), rows);
		assertEquals(3, any.obtained);
		assertEquals(75, any.sinceLast);
		assertEquals(DropOdds.Luck.DRY, DropLuckView.rowLuck(nex, any));
		for (LootLog.Drop drop : nex.drops.subList(0, 5))
		{
			assertEquals(drop.item, DropOdds.Luck.NORMAL, DropLuckView.rowLuck(nex, drop));
		}
		DropLuckView.Detail detail = DropLuckView.detail(nex, any, null, false);
		assertEquals("Dry, overall and now.", detail.verdict);
		assertEquals("3 (usual ~5.4)", detail.had);
		assertEquals("75 kills", detail.sinceValue);
		assertEquals("drier than 86% of players", detail.sinceComparison);
		assertEquals("93% chance", detail.aheadValue);
		assertEquals(DropLuckView.ANY, DropLuckView.selected(nex, null, null).item);
		assertEquals("Nihil horn", DropLuckView.selected(nex, "Nihil horn", null).item);
		assertEquals("Zaryte vambraces", DropLuckView.selected(nex, null, new String[] {"Nex", "Zaryte vambraces"}).item);
	}

	/**
	 * A row a table gained in an update is watched from the upgrade, the others from before. Refusing
	 * them for good, as this once did, took Any unique from everybody who had killed the monster
	 * already; the row is priced over the kills every row was watched for instead. The map's
	 * lib/drop-luck.test.ts pins the same Nex and the same two rows.
	 */
	@Test
	public void anyUniqueIsPricedOverTheKillsEveryRowWasWatchedFor()
	{
		/* The hilt watched from kill 50: the platelegs at 64, the horn at 120, the vambraces at 137 all fall inside. */
		LootLog.Drop from50 = DropLuckView.anyUnique(nex(50));
		assertEquals(Arrays.asList(3, 162, 75), Arrays.asList(from50.obtained, from50.watched, from50.sinceLast));
		/* From kill 130: the platelegs and the horn fell before the window, the vambraces in it. */
		LootLog.Drop from130 = DropLuckView.anyUnique(nex(130));
		assertEquals(Arrays.asList(1, 82, 75), Arrays.asList(from130.obtained, from130.watched, from130.sinceLast));
		/* Two had, the last inside the window: how many of the two fell inside is a count nobody kept. */
		assertNull(DropLuckView.anyUnique(twoRows(2, 40, null)));
		LootLog.Drop before = DropLuckView.anyUnique(twoRows(2, 150, null));
		assertEquals(Arrays.asList(0, 100, 100), Arrays.asList(before.obtained, before.watched, before.sinceLast));
		/* Unless the log kept the old row's count as the window opened: one of the two was before it. */
		LootLog.Drop kept = DropLuckView.anyUnique(twoRows(2, 40, 1));
		assertEquals(Arrays.asList(1, 100, 40), Arrays.asList(kept.obtained, kept.watched, kept.sinceLast));
	}

	/** A row watched for the last 100 of 300 kills, and one watched for all 300 with its own history. */
	private static LootLog.Monster twoRows(int obtained, int sinceLast, Integer atWindow)
	{
		return new LootLog.Monster("Monster", 300, 0, Arrays.asList(
			new LootLog.Drop("New", -1, 0, 100, 100, 0, 0, 500.0, null, null, 0, 0, 0, 0, 1, true, null),
			new LootLog.Drop("Old", -1, obtained, sinceLast, 300, 0, 0, 500.0, null, null, 0, 0, 0, 0, 1, true, atWindow)), false, "kill", 0, null);
	}

	/**
	 * One rated drop has nothing to add up; nor are rows whose kills split differently between two
	 * rates, or a Doom run, worth a different amount to each drop, one wait. The map's
	 * lib/drop-luck.test.ts pins the same three.
	 */
	@Test
	public void anyUniqueAbstainsWhereTheDropsAreNotOneWait()
	{
		assertNull(DropLuckView.anyUnique(monster("Abyssal demon", 100, new Object[] {"Abyssal whip", 512, 100})));
		List<LootLog.Drop> drake = Arrays.asList(
			new LootLog.Drop("Drake's tooth", -1, 0, 10, 10, 0, 0, 2560.0, 512.0, LootLog.SLAYER_TASK, 0, 0, 0, 0, 1, true, null),
			new LootLog.Drop("Drake's claw", -1, 0, 10, 10, 4, 4, 2560.0, 512.0, LootLog.SLAYER_TASK, 0, 0, 0, 0, 1, true, null));
		assertNull("a task's kills split differently", DropLuckView.anyUnique(new LootLog.Monster("Drake", 10, 0, drake, false, "kill", 0, null)));
		LootLog.Monster doom = new LootLog.Monster("Doom of Mokhaiotl", 10, 0, monster("Doom of Mokhaiotl", 10,
			new Object[] {"Mokhaiotl cloth", 540, 10}, new Object[] {"Avernic treads", 540, 10}).drops, false, "run", 0, null);
		assertNull("a Doom run", DropLuckView.anyUnique(doom));
		assertNotNull("the same rows counted per kill add up", DropLuckView.anyUnique(new LootLog.Monster("Doom of Mokhaiotl", 10, 0, doom.drops, false, "kill", 0, null)));
		/* Rated rows the table does not call uniques add up to nothing, however many there are. */
		assertNull("no uniques", DropLuckView.anyUnique(new LootLog.Monster("Abyssal demon", 100, 0, Arrays.asList(
			new LootLog.Drop("Abyssal whip", -1, 0, 100, 100, 0, 0, 512.0, null, null, 0, 0, 0, 0, 1, false, null),
			new LootLog.Drop("Abyssal head", -1, 0, 100, 100, 0, 0, 6000.0, null, null, 0, 0, 0, 0, 1, false, null)), false, "kill", 0, null)));
	}

	/**
	 * A drake's four uniques are each better on a task, counted from one counter of task kills and
	 * restarted together, so their kills split the same way and add up to one wait at two rates:
	 * 1 in 1,019 off task, 1 in 204 on. This row abstained on any boosted drop until that was seen to
	 * hold. The map's lib/drop-luck.test.ts pins the same drake.
	 */
	@Test
	public void anyUniqueAddsUpDropsBoostedTogetherOnATask()
	{
		List<LootLog.Drop> drake = new ArrayList<>();
		for (Object[] row : new Object[][] {{"Drake's tooth", 2560.0, 512.0}, {"Drake's claw", 2560.0, 512.0},
			{"Dragon knife", 10000.0, 2000.0}, {"Dragon thrownaxe", 10000.0, 2000.0}})
		{
			drake.add(new LootLog.Drop((String) row[0], -1, 0, 300, 300, 120, 120, (Double) row[1], (Double) row[2],
				LootLog.SLAYER_TASK, 0, 0, 0, 0, 1, true, null));
		}
		LootLog.Monster monster = new LootLog.Monster("Drake", 300, 0, drake, false, "kill", 0, null);
		LootLog.Drop any = DropLuckView.anyUnique(monster);
		assertNotNull("four drops boosted together are one wait", any);
		assertEquals("1,019", DropOdds.grouped(any.oneIn));
		assertEquals("204", DropOdds.grouped(any.boostOneIn));
		assertEquals(Arrays.asList(300, 120, 300, 120), Arrays.asList(any.watched, any.boostedWatched, any.sinceLast, any.boostedSinceLast));
		assertEquals(LootLog.SLAYER_TASK, any.boostWhen);
	}

	/**
	 * Only what the wiki lists as uniques, read from the bundled table through a real log. The
	 * Tormented demon's page files its claw and synapse under "Unique" and the Magic longbow (u) under
	 * "Other": added in, the longbow made the row 1 in 126 for the page's 1 in 250. The Kraken's page
	 * lists no uniques, so it has no Any unique and opens on a drop; this test once added its tentacle
	 * and trident up to 1 in 225, its jar apart. The map's lib/drop-luck.test.ts pins the same two.
	 */
	@Test
	public void anyUniqueAddsUpOnlyTheUniquesThePageListsAndAbstainsWhereItListsNone()
	{
		HarnessGame game = new HarnessGame();
		game.nameItem(995, "Coins");
		LootLog log = new LootLog(game.client(), new HarnessStore(), new com.google.gson.Gson(), LootLog.NotableItems.NONE);
		for (String npc : new String[] {"Tormented Demon", "Kraken"})
		{
			log.record(new net.runelite.client.events.ServerNpcLoot(game.npc(npc),
				java.util.Collections.singletonList(new net.runelite.client.game.ItemStack(995, 1))), null);
		}
		LootLog.Monster demon = DropLuckView.find(log.monsters(), "Tormented Demon");
		assertEquals("1 in 250", DropLuckView.rowDetail(demon, DropLuckView.anyUnique(demon), false));
		LootLog.Drop longbow = null;
		for (LootLog.Drop drop : demon.drops)
		{
			longbow = "Magic longbow (u)".equals(drop.item) ? drop : longbow;
		}
		assertFalse("the longbow is no unique", longbow.unique);
		assertEquals("1 in 255", DropLuckView.rowDetail(demon, longbow, false));
		LootLog.Monster kraken = DropLuckView.find(log.monsters(), "Kraken");
		assertNull(DropLuckView.anyUnique(kraken));
		assertEquals("Kraken tentacle", DropLuckView.selected(kraken, null, null).item);
	}

	/**
	 * A God Wars minion's page lists its general's armour under "Unique table" and the godsword shards
	 * under "Godsword shard table", and both are what it is farmed for: Flight Kilisa's three Armadyl
	 * pieces and three shards, Zakl'n Gritch's spear and the same shards, each about 1 in 464. The
	 * map's lib/drop-luck.test.ts pins the same two.
	 */
	@Test
	public void anyUniqueAtAGodWarsMinionAddsUpItsArmourAndItsShards()
	{
		HarnessGame game = new HarnessGame();
		game.nameItem(995, "Coins");
		LootLog log = new LootLog(game.client(), new HarnessStore(), new com.google.gson.Gson(), LootLog.NotableItems.NONE);
		for (String npc : new String[] {"Flight Kilisa", "Zakl'n Gritch"})
		{
			log.record(new net.runelite.client.events.ServerNpcLoot(game.npc(npc),
				java.util.Collections.singletonList(new net.runelite.client.game.ItemStack(995, 1))), null);
			LootLog.Monster minion = DropLuckView.find(log.monsters(), npc);
			int adds = 0;
			for (LootLog.Drop drop : minion.drops)
			{
				adds += DropLuckView.adds(drop) ? 1 : 0;
			}
			assertEquals(npc, "Flight Kilisa".equals(npc) ? 6 : 4, adds);
			assertEquals(npc, "1 in 464", DropLuckView.rowDetail(minion, DropLuckView.anyUnique(minion), false));
		}
	}

	/** Nex alone, 212 kills: the platelegs at kill 64, the horn at 120, the vambraces at 137. */
	private static LootLog.Monster nex(int hiltWatchedFrom)
	{
		Object[][] rows = {
			{"Zaryte vambraces", 172, 137}, {"Nihil horn", 258, 120}, {"Torva full helm (damaged)", 258, null},
			{"Torva platebody (damaged)", 258, null}, {"Torva platelegs (damaged)", 258, 64}, {"Ancient hilt", 516, null},
		};
		List<LootLog.Drop> out = new ArrayList<>();
		for (Object[] row : rows)
		{
			Integer at = (Integer) row[2];
			int watched = "Ancient hilt".equals(row[0]) ? 212 - hiltWatchedFrom : 212;
			out.add(new LootLog.Drop((String) row[0], -1, at == null ? 0 : 1, at == null ? watched : 212 - at, watched, 0, 0,
				(Integer) row[1] / 1.1, null, null, 0, 0, 0, 0, 1.1, true, null));
		}
		out.add(new LootLog.Drop("Nexling", -1, 0, 212, 212, 0, 0, 500.0, null, null, 0, 0, 0, 0, 1, false, null));
		return new LootLog.Monster("Nex", 212, 0, out, false, "kill", 0, null);
	}
}
