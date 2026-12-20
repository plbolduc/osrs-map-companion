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
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import net.runelite.client.events.ServerNpcLoot;
import net.runelite.client.game.ItemStack;
import org.junit.Test;

/**
 * The reward events that are not one kill each: a pool's searches counted by its own counter, a
 * raid priced by its points, and a receipt nothing could price left uncounted.
 */
public class RewardReadersTest
{
	private static final int HARPOONFISH = 90_101;
	private static final int BOW = 90_102;
	private static final int FANG = 90_103;
	private static final int MAUL = 90_104;
	private static final int COINS = 995;

	private final HarnessGame game = new HarnessGame();
	private final HarnessStore store = new HarnessStore();
	private final LootLog log = new LootLog(game.client(), store, new Gson(), LootLog.NotableItems.NONE);
	private final RewardReaders rewards = new RewardReaders(log);

	public RewardReadersTest()
	{
		game.nameItem(HARPOONFISH, "Big harpoonfish");
		game.nameItem(BOW, "Twisted bow");
		game.nameItem(FANG, "Osmumten's fang");
		game.nameItem(MAUL, "Granite maul");
		game.nameItem(COINS, "Coins");
	}

	@Nullable
	private LootLog.Monster monster(String npc)
	{
		return DropLuckView.find(log.monsters(), npc);
	}

	private static List<ItemStack> items(int... ids)
	{
		ItemStack[] stacks = new ItemStack[ids.length];
		for (int i = 0; i < ids.length; i++)
		{
			stacks[i] = new ItemStack(ids[i], 1);
		}
		return Arrays.asList(stacks);
	}

	private LootLog.Drop drop(String npc, String item)
	{
		for (LootLog.Drop drop : monster(npc).drops)
		{
			if (drop.item.equals(item))
			{
				return drop;
			}
		}
		throw new AssertionError(item);
	}

	/** A Big-search is one receipt and five searches, which the counter of rewards left says. */
	@Test
	public void aBigSearchIsFiveSearchesByTheCounter()
	{
		rewards.counter(RewardReaders.TEMPOROSS, 120, 10);
		rewards.counter(RewardReaders.TEMPOROSS, 115, 11);
		rewards.searched(RewardReaders.TEMPOROSS, items(COINS, HARPOONFISH));
		List<LootLog.Notable> drops = rewards.tick(11);
		assertEquals(5, monster("Tempoross").kills);
		assertEquals("search", monster("Tempoross").unit);
		assertEquals(1, drops.size());
		assertEquals("Big harpoonfish after 5 recorded searches", DropLuckView.chatLine(drops.get(0)).split(" — ")[0]);
		/* One search more, the counter one lower. */
		rewards.counter(RewardReaders.TEMPOROSS, 114, 20);
		rewards.searched(RewardReaders.TEMPOROSS, items(COINS));
		rewards.tick(20);
		assertEquals(6, monster("Tempoross").kills);
	}

	/** A receipt with no fall beside it has no count, and a fall with no receipt had nothing to count. */
	@Test
	public void aReceiptWithoutItsCountIsNotCounted()
	{
		rewards.searched(RewardReaders.WINTERTODT, items(COINS));
		rewards.tick(5);
		assertNull("seen, not counted", monster("Wintertodt"));
		rewards.counter(RewardReaders.WINTERTODT, 30, 6);
		rewards.counter(RewardReaders.WINTERTODT, 29, 7);
		rewards.tick(7);
		rewards.tick(7 + RewardReaders.STALE_TICKS + 1);
		rewards.searched(RewardReaders.WINTERTODT, items(COINS));
		rewards.tick(20);
		assertNull("the old fall is not this receipt's", monster("Wintertodt"));
	}

	/** A pool is counted from its counter, never from a monster's loot of the same name. */
	@Test
	public void aPoolIsNeverCountedFromLoot()
	{
		log.record(new ServerNpcLoot(game.npc("Tempoross"), items(HARPOONFISH)), null);
		assertNull(monster("Tempoross"));
	}

	/**
	 * A Chambers raid read at its end and searched later: the bow counts as itself and as any unique,
	 * worth what 30,000 points of 30,000 were, and the chat says the bow once.
	 */
	@Test
	public void aChambersRaidIsPricedByItsPoints()
	{
		rewards.xericComplete(30_000, 30_000);
		rewards.xericMode(false);
		List<LootLog.Notable> drops = rewards.xericChest(items(BOW, COINS));
		assertEquals(1, drops.size());
		assertEquals("Twisted bow", drops.get(0).item);
		LootLog.Monster raids = monster(RaidOdds.XERIC);
		assertEquals("raid", raids.unit);
		assertEquals(1, raids.kills);
		LootLog.Drop any = drop(RaidOdds.XERIC, "Any unique");
		assertEquals(1, any.obtained);
		assertEquals(1, any.sharedWatched);
		assertEquals(RaidOdds.worth(30_000 / 867_600.0, 10), any.shareWatched, 1e-3);
		assertEquals(1, drop(RaidOdds.XERIC, "Twisted bow").obtained);
		assertEquals(0, drop(RaidOdds.XERIC, "Kodai insignia").obtained);
		/* Its rate is the average the raid counted had: 30,000 points, 1 in 28.9 for any unique. */
		assertEquals("1 in 29", DropLuckView.rowDetail(raids, any, false));
	}

	/** Without its mode, or its points, a raid is seen and not counted. */
	@Test
	public void aChambersRaidUnreadIsNotCounted()
	{
		rewards.xericComplete(30_000, 30_000);
		rewards.xericChest(items(BOW));
		assertNull(monster(RaidOdds.XERIC));
		rewards.xericMode(true);
		rewards.xericChest(items(BOW));
		assertNull("a mode with no raid's end before it prices nothing", monster(RaidOdds.XERIC));
	}

	@Test
	public void aRaidRowSaysThePointsDecideBeforeAnyRaid()
	{
		rewards.amascutPoints(10_000);
		rewards.amascutChest(items(COINS), new int[] {300, 1, 0});
		LootLog.Monster tombs = monster(RaidOdds.AMASCUT);
		assertEquals(1, tombs.kills);
		assertTrue(DropLuckView.rowDetail(tombs, drop(RaidOdds.AMASCUT, "Any unique"), false).startsWith("1 in "));
		assertEquals("Last completed", DropLuckView.context(tombs, false, null, System.currentTimeMillis()).substring(0, 14));
	}

	/** Alone, the player's points are the team's; with a team, only a shared total that agrees with them. */
	@Test
	public void aTombsTeamIsPricedOnlyWithItsTotal()
	{
		rewards.amascutPoints(20_000);
		rewards.amascutChest(items(FANG), new int[] {400, 3, 0});
		assertNull("a team's total was never sent", monster(RaidOdds.AMASCUT));
		assertTrue("which the player is told how to fix", rewards.takeTeamUncounted());
		assertFalse("once", rewards.takeTeamUncounted());

		Map<String, Object> shared = new HashMap<>();
		shared.put("totalPoints", 75_000);
		shared.put("personalPoints", 25_000);
		rewards.amascutPoints(20_000);
		rewards.amascutShared(shared);
		rewards.amascutChest(items(FANG), new int[] {400, 3, 0});
		assertEquals(1, monster(RaidOdds.AMASCUT).kills);
		assertEquals(1, drop(RaidOdds.AMASCUT, "Osmumten's fang").obtained);
		assertFalse("a team counted needs no telling", rewards.takeTeamUncounted());
		rewards.amascutPoints(20_000);
		rewards.amascutChest(items(FANG), new int[] {400, 1, 0});
		assertFalse("nor a raid alone", rewards.takeTeamUncounted());

		assertEquals(Integer.valueOf(20_000), RewardReaders.amascutTeam(1, 20_000, null));
		assertEquals("net, as the game's", Integer.valueOf(60_000), RewardReaders.amascutTeam(3, 20_000, new int[] {60_000, 20_000}));
		assertEquals("gross, the start off each", Integer.valueOf(60_000), RewardReaders.amascutTeam(3, 20_000, new int[] {75_000, 25_000}));
		assertNull("another raid's", RewardReaders.amascutTeam(3, 20_000, new int[] {60_000, 18_000}));
	}

	/** The Grotesque Guardians' loot arrives as Dusk's, and is counted as theirs. */
	@Test
	public void duskIsTheGuardians()
	{
		log.record(new ServerNpcLoot(game.npc("Dusk"), items(MAUL)), null);
		assertNull(monster("Dusk"));
		assertEquals(1, drop("Grotesque Guardians", "Granite maul").obtained);
	}

	/** A drop in the counter expires before a receipt on the first tick outside the window. */
	@Test
	public void aLateReceiptCannotConsumeExpiredSearches()
	{
		for (String pool : Arrays.asList(RewardReaders.TEMPOROSS, RewardReaders.WINTERTODT))
		{
			rewards.counter(pool, 20, 9);
			rewards.counter(pool, 15, 10);
			int last = 10 + RewardReaders.STALE_TICKS;
			for (int tick = 10; tick <= last; tick++)
			{
				rewards.tick(tick);
			}
			rewards.searched(pool, items(COINS));
			rewards.tick(last + 1);
			assertNull(pool, monster(pool));
			rewards.counter(pool, 14, 20);
			rewards.searched(pool, items(COINS));
			rewards.tick(20 + RewardReaders.STALE_TICKS);
			assertEquals("last valid tick", 1, monster(pool).kills);
		}
	}

	/** A later fall must not renew an older one's lifetime, even within a single batch. */
	@Test
	public void onlyTheUnexpiredFallsJoinAReceipt()
	{
		String pool = RewardReaders.WINTERTODT;
		rewards.counter(pool, 30, 9);
		rewards.counter(pool, 25, 10);
		rewards.counter(pool, 24, 11);
		rewards.counter(pool, 22, 11);
		rewards.searched(pool, items(COINS));
		rewards.tick(11 + RewardReaders.STALE_TICKS);
		assertTrue("the recent decreases still count", monster(pool) != null);
		assertEquals(3, monster(pool).kills);
		rewards.counter(pool, 21, 20);
		rewards.counter(pool, 16, 21 + RewardReaders.STALE_TICKS);
		rewards.searched(pool, items(COINS));
		rewards.tick(21 + RewardReaders.STALE_TICKS);
		assertEquals(8, monster(pool).kills);
	}

	private static final String GUARDIANS = "Grotesque Guardians";

	/** A pre-alias log can count kills without knowing any of the rated rewards. */
	@Test
	public void duskKillsBecomeGuardiansWithoutBackdatingTheOdds()
	{
		store.set(LootLog.STORE_KEY, "{\"Dusk\":{\"kills\":2,\"lastKillMs\":1234}}");
		store.set(LootLog.PIN_KEY, "Dusk\nGranite maul");
		log.onTick(1, 0, 0);
		assertNull(monster("Dusk"));
		assertEquals(2, monster(GUARDIANS).kills);
		assertEquals(1234, monster(GUARDIANS).lastKillMs);
		assertEquals(0, drop(GUARDIANS, "Granite maul").watched);
		assertEquals(GUARDIANS, log.pin()[0]);
		log.record(new ServerNpcLoot(game.npc("Dusk"), items(MAUL)), null);
		assertEquals(3, monster(GUARDIANS).kills);
		assertEquals(1, drop(GUARDIANS, "Granite maul").watched);
		assertEquals(1, drop(GUARDIANS, "Granite maul").obtained);
		assertEquals(1, drop(GUARDIANS, "Noon").sinceLast);
		assertEquals(1, log.snapshot(true).npcs.size());
		log.flush();
		assertFalse(store.get(LootLog.STORE_KEY).contains("\"Dusk\""));
	}

	/** A legacy pin must use the canonical table's pet-sharing choice, even before the next kill. */
	@Test
	public void aDuskPinRespectsGuardianPetPrivacy()
	{
		store.set(LootLog.STORE_KEY, "{\"Dusk\":{\"kills\":2}}");
		store.set(LootLog.PIN_KEY, "Dusk\nNoon");
		log.onTick(1, 0, 0);
		assertNull(log.snapshot(false).pinned);
		assertEquals(GUARDIANS, log.snapshot(true).pinned.npc);
		assertEquals("Noon", log.snapshot(true).pinned.item);
	}

	/** An old collection sighting cannot price every pre-upgrade kill as watched. */
	@Test
	public void anUnratedDuskSightingCannotBackfillTheDropTable()
	{
		store.set(LootLog.STORE_KEY, "{\"Dusk\":{\"kills\":40,\"collection\":[\"Granite maul\"],"
			+ "\"obtained\":{\"Granite maul\":1},\"killsAtLast\":{\"Granite maul\":30},"
			+ "\"trackedSince\":{\"Granite maul\":11}}}");
		int tick = game.client().getTickCount();
		log.onTick(tick - 1, 1, 10);
		log.onTick(tick, 1, 9);
		log.record(new ServerNpcLoot(game.npc("Dusk"), items(COINS)), null);
		assertEquals(41, monster(GUARDIANS).kills);
		assertEquals(1, drop(GUARDIANS, "Granite maul").watched);
		assertEquals(1, drop(GUARDIANS, "Granite maul").sinceLast);
		assertEquals(0, drop(GUARDIANS, "Granite maul").obtained);
		assertEquals(Integer.valueOf(9), log.taskRemaining(GUARDIANS));
	}

	/** A v4 player can already have both keys, including a rated drop and older collection rows. */
	@Test
	public void alreadySplitLogsKeepRatedWindowsAndCollectionDropsInEitherOrder()
	{
		String old = "\"Dusk\":{\"kills\":2,\"lastKillMs\":100,\"collectionSince\":0,"
			+ "\"collection\":[\"Token\"],\"obtained\":{\"Token\":1},\"killsAtLast\":{\"Token\":2},"
			+ "\"trackedSince\":{\"Token\":0},\"itemIds\":{\"Token\":123}}";
		String rated = "\"Grotesque Guardians\":{\"kills\":4,\"lastKillMs\":200,"
			+ "\"trackedSince\":{\"Granite maul\":1},\"obtained\":{\"Granite maul\":1},"
			+ "\"killsAtLast\":{\"Granite maul\":3}}";
		for (String rows : Arrays.asList(old + "," + rated, rated + "," + old))
		{
			store.set(LootLog.STORE_KEY, "{" + rows + "}");
			for (int load = 0; load < 2; load++)
			{
				var restored = new LootLog(game.client(), store, new Gson(), LootLog.NotableItems.NONE);
				restored.onTick(1, 0, 0);
				var history = restored.monsters();
				assertEquals(1, history.size());
				var boss = history.get(0);
				assertEquals(GUARDIANS, boss.npc);
				assertEquals(6, boss.kills);
				assertEquals(200, boss.lastKillMs);
				var maul = boss.drops.stream().filter(d -> d.item.equals("Granite maul")).findFirst().orElseThrow();
				assertEquals(1, maul.obtained);
				assertEquals(3, maul.watched);
				assertEquals(1, maul.sinceLast);
				var token = boss.drops.stream().filter(d -> d.item.equals("Token")).findFirst().orElseThrow();
				assertEquals(1, token.obtained);
				assertEquals(123, token.itemId);
				var sent = restored.snapshot(true).npcs.get(0);
				assertEquals(6, sent.kills);
				var row = sent.drops.stream().filter(d -> d.item.equals("Granite maul")).findFirst().orElseThrow();
				assertEquals(3, row.trackedSinceKill.intValue());
				assertEquals(5, row.killsAtLast.intValue());
				restored.flush();
			}
		}
	}
}
