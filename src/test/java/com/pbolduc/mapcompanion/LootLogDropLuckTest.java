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
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import net.runelite.api.Item;
import net.runelite.client.events.ServerNpcLoot;
import net.runelite.client.game.ItemStack;
import org.junit.Test;

/**
 * What drop luck added to the kill log: every monster, the collection items beside the rated
 * ones, when each monster was last killed, the pin, and the order the wire keeps under its cap.
 */
public class LootLogDropLuckTest
{
	private static final int WHIP = 4151;
	private static final int COINS = 995;
	private static final int VISAGE = 11286;
	private static final int VORKI = 21992;
	private static final int BONES = 526;
	/* Made up: only the names given below matter to these tests. */
	private static final int EYE = 90_001;
	private static final int FANG = 90_002;
	private static final int CLUE = 90_003;
	private static final int VENOM = 90_004;
	private static final int SHARK = 90_005;
	private static final int AXE_HEAD = 90_006;
	private static final int GOLD_RING = 90_007;
	private static final int CONTRACT = 90_008;
	private static final int CLOTH = 90_009;
	private static final int PAGES = 90_010;
	private static final int HILT = 90_011;
	private static final int VESTIGE = 90_012;
	private static final int CHESTPLATE = 90_013;
	private static final int HELM = 90_014;

	private final HarnessGame game = new HarnessGame();
	private final HarnessStore store = new HarnessStore();
	private final Set<Integer> collection = new HashSet<>(Arrays.asList(VISAGE, VORKI, WHIP));
	private boolean catalogReady = true;
	private long now = 1_000_000_000L;
	private final LootLog log = new LootLog(game.client(), store, new Gson(), new LootLog.NotableItems()
	{
		@Override
		public boolean ready()
		{
			return catalogReady;
		}

		@Override
		public boolean notable(int itemId)
		{
			return collection.contains(itemId);
		}

		@Override
		public boolean pet(int itemId)
		{
			return itemId == VORKI;
		}

		@Override
		public Integer idFor(String name)
		{
			return "Abyssal head".equals(name) ? Integer.valueOf(7979) : "Hydra's eye".equals(name) ? Integer.valueOf(EYE)
				: "Ultor vestige".equals(name) ? Integer.valueOf(VESTIGE) : null;
		}
	});

	public LootLogDropLuckTest()
	{
		game.nameItem(WHIP, "Abyssal whip");
		game.nameItem(COINS, "Coins");
		game.nameItem(VISAGE, "Draconic visage");
		game.nameItem(VORKI, "Vorki");
		game.nameItem(BONES, "Bones");
		game.nameItem(EYE, "Hydra's eye");
		game.nameItem(FANG, "Hydra's fang");
		game.nameItem(CLUE, "Clue scroll (elite)");
		game.nameItem(VENOM, "Coagulated venom");
		game.nameItem(SHARK, "Raw shark");
		game.nameItem(AXE_HEAD, "Executioner's axe head");
		game.nameItem(GOLD_RING, "Gold ring");
		game.nameItem(CONTRACT, "Contract of Oathplate Acquisition");
		game.nameItem(CLOTH, "Mokhaiotl cloth");
		game.nameItem(PAGES, "Desiccated page");
		game.nameItem(CHESTPLATE, "Bandos chestplate");
		game.nameItem(HELM, "Dharok's helm");
		log.clock(() -> now);
	}

	private void kill(String npc, int... items)
	{
		ItemStack[] stacks = new ItemStack[items.length];
		for (int i = 0; i < items.length; i++)
		{
			stacks[i] = new ItemStack(items[i], 1);
		}
		log.record(new ServerNpcLoot(game.npc(npc), Arrays.asList(stacks)), null);
	}

	private LootLog.Monster monster(String npc)
	{
		LootLog.Monster found = DropLuckView.find(log.monsters(), npc);
		assertNotNull(npc + " is tracked", found);
		return found;
	}

	/** Whether any of a monster's drops has a rate, which is where odds can be given. */
	private static boolean rated(LootLog.Monster monster)
	{
		return monster.drops.stream().anyMatch(drop -> drop.oneIn != null);
	}

	@Test
	public void aMonsterWithNoRateIsCountedAndListed()
	{
		kill("Chicken", BONES);
		kill("Chicken", BONES);
		LootLog.Monster chicken = monster("Chicken");
		assertEquals(2, chicken.kills);
		assertTrue("bones are not notable", chicken.drops.isEmpty());
		assertFalse(rated(chicken));
		assertEquals("and it travels, with no drops and a whole list", 2,
			DropLuckView.find(log.monsters(), "Chicken").kills);
	}

	/**
	 * Sol Heredit has no rate on file, because the Colosseum's chest pays out, not the monster; a
	 * collection item it drops is counted. These tests named the Corporeal Beast, then Nex, Zalcano
	 * and Yama, until each got rates.
	 */
	@Test
	public void aCollectionItemFromAnUnratedMonsterIsKeptWithItsWait()
	{
		kill("Sol Heredit", BONES);
		kill("Sol Heredit", BONES);
		kill("Sol Heredit", VISAGE);
		kill("Sol Heredit", BONES);
		LootLog.Drop visage = monster("Sol Heredit").drops.get(0);
		assertEquals("Draconic visage", visage.item);
		assertEquals(1, visage.obtained);
		assertEquals(1, visage.sinceLast);
		assertNull("no rate, so never any odds", visage.oneIn);
		assertEquals(VISAGE, visage.itemId);
	}

	@Test
	public void aPetIsNotCountedBecauseItsArrivalIsNotReliablySeen()
	{
		kill("Sol Heredit", VORKI);
		assertTrue(monster("Sol Heredit").drops.isEmpty());
	}

	/** A kill the vocabulary could not judge moves the window rather than inventing a drought. */
	@Test
	public void killsTheCatalogCouldNotJudgeAreNotWatchedForCollectionItems()
	{
		catalogReady = false;
		kill("Sol Heredit", VISAGE);
		assertTrue("not judged, so not counted", monster("Sol Heredit").drops.isEmpty());
		catalogReady = true;
		kill("Sol Heredit", VISAGE);
		LootLog.Drop visage = monster("Sol Heredit").drops.get(0);
		assertEquals(1, visage.obtained);
	}

	@Test
	public void aRatedDropStaysRatedAndAZeroRowHasItsPictureFromTheVocabulary()
	{
		kill("Abyssal demon", COINS);
		LootLog.Monster demon = monster("Abyssal demon");
		assertTrue(rated(demon));
		LootLog.Drop head = null;
		for (LootLog.Drop drop : demon.drops)
		{
			if (drop.item.equals("Abyssal head"))
			{
				head = drop;
			}
		}
		assertNotNull("every rated drop is on the card, zero included", head);
		assertEquals(0, head.obtained);
		assertEquals(7979, head.itemId);
		assertNotNull(head.oneIn);
	}

	@Test
	public void theCurrentMonsterIsTheLastKilledForTenMinutes()
	{
		kill("Abyssal demon", COINS);
		now += 60_000L;
		kill("Gargoyle", COINS);
		assertEquals("Gargoyle", log.current());
		now += LootLog.CURRENT_MS;
		assertEquals("Gargoyle", log.current());
		now += 1;
		assertNull("past ten minutes it is the last monster killed, not the one being killed", log.current());
	}

	@Test
	public void theWireCarriesRecencyTheCurrentMonsterAndThePin()
	{
		kill("Abyssal demon", COINS);
		now += 60_000L;
		kill("Gargoyle", COINS);
		log.pin("Abyssal demon", "Abyssal whip");
		now += 5_000L;
		CompanionSnapshot.Loot loot = log.snapshot(true);
		assertEquals("the pinned monster first, whatever its age", "Abyssal demon", loot.npcs.get(0).npc);
		assertEquals("Gargoyle", loot.npcs.get(1).npc);
		assertEquals(Long.valueOf(65_000L), loot.npcs.get(0).lastKillMsAgo);
		assertEquals(Long.valueOf(5_000L), loot.npcs.get(1).lastKillMsAgo);
		assertEquals("Gargoyle", loot.current);
		assertNull("unknown is absent, never false", loot.currentOnTask);
		assertEquals("Abyssal demon", loot.pinned.npc);
		assertEquals("Abyssal whip", loot.pinned.item);
	}

	@Test
	public void aPrivatePetPinStaysLocalAndDoesNotReorderTheSharedList()
	{
		kill("Cerberus", COINS);
		now += 60_000L;
		kill("Gargoyle", COINS);
		log.pin("Cerberus", "Hellpuppy");

		CompanionSnapshot.Loot shared = log.snapshot(false);
		assertNull(shared.pinned);
		assertEquals("Gargoyle", shared.npcs.get(0).npc);
		assertEquals("Hellpuppy", log.pin()[1]);
		assertEquals("Hellpuppy", log.snapshot(true).pinned.item);
		assertEquals("Cerberus", log.snapshot(true).npcs.get(0).npc);

		log.pin("Abyssal demon", "Abyssal whip");
		assertEquals("Abyssal whip", log.snapshot(false).pinned.item);
	}


	@Test
	public void aTaskKillIsMarkedOnTheWire()
	{
		log.onTick(1, 42, 150);
		kill("Abyssal demon", COINS);
		log.onTick(2, 42, 149);
		assertEquals(Boolean.TRUE, log.snapshot(true).currentOnTask);
		assertEquals(Integer.valueOf(149), log.taskRemaining("Abyssal demon"));
	}

	@Test
	public void mostRecentlyKilledComesFirstSoTheCapKeepsTheGrindStartedToday()
	{
		for (int i = 0; i < 50; i++)
		{
			kill("Old grind", COINS);
		}
		now += 60_000L;
		kill("Today", COINS);
		assertEquals("Today", log.snapshot(true).npcs.get(0).npc);
	}

	@Test
	public void pastTheCapTheLeastRecentlyKilledGoesButNeverThePinnedOne()
	{
		kill("Pinned grind", COINS);
		log.pin("Pinned grind", "Coins");
		now += 1;
		kill("Oldest", COINS);
		for (int i = 0; i < LootLog.MAX_MONSTERS - 1; i++)
		{
			now += 1;
			kill("Monster " + i, COINS);
		}
		List<LootLog.Monster> all = log.monsters();
		assertEquals(LootLog.MAX_MONSTERS, all.size());
		assertNotNull("the pin is the grind they told us they care about", DropLuckView.find(all, "Pinned grind"));
		assertNull("the least recently killed made room", DropLuckView.find(all, "Oldest"));
	}

	/** Kill enough other names, once each and for nothing, to push out every monster the log may forget. */
	private void passBy(int monsters)
	{
		for (int i = 0; i < monsters; i++)
		{
			now += 1;
			kill("Passer-by " + i, COINS);
		}
	}

	/**
	 * The least recently killed went whatever it held, so three hundred names killed once each forgot a
	 * grind of 1,500 kills. A monster with odds has a wait to lose, had anything or not, and one with none
	 * has what fell; a passer-by has neither, so passers-by make room for each other first.
	 */
	@Test
	public void aGrindOutlivesThePassersByThatFillTheLog()
	{
		for (int i = 0; i < 1500; i++)
		{
			kill("Zulrah", COINS);
		}
		kill("Goblin", VISAGE);
		passBy(LootLog.MAX_MONSTERS + 50);
		List<LootLog.Monster> all = log.monsters();
		assertEquals(LootLog.MAX_MONSTERS, all.size());
		assertEquals("dry the whole way, which is what the card is for", 1500, monster("Zulrah").kills);
		assertEquals("a count of what fell, with no odds", 1, drop("Goblin", "Draconic visage").obtained);
		assertNull("the first passers-by made room", DropLuckView.find(all, "Passer-by 51"));
		assertNotNull(DropLuckView.find(all, "Passer-by 52"));
	}

	/**
	 * With something to lose everywhere, the least recently killed goes as before. A passer-by still gets
	 * in, being what the player is killing now, and is then the first to make room for the next.
	 */
	@Test
	public void aLogFullOfHistoriesForgetsTheLeastRecentlyKilled()
	{
		kill("Pinned grind", VISAGE);
		log.pin("Pinned grind", "Draconic visage");
		kill("Back to it", VISAGE);
		kill("Left long ago", VISAGE);
		kill("Left long ago", VISAGE);
		for (int i = 3; i < LootLog.MAX_MONSTERS; i++)
		{
			now += 1;
			kill("Keeper " + i, VISAGE);
		}
		kill("Back to it", VISAGE);
		passBy(3);
		List<LootLog.Monster> all = log.monsters();
		assertEquals(LootLog.MAX_MONSTERS, all.size());
		assertNull("killed twice, and least recently", DropLuckView.find(all, "Left long ago"));
		assertNotNull("met before it, and killed since", DropLuckView.find(all, "Back to it"));
		assertNotNull("the pin stays, killed before any of them", DropLuckView.find(all, "Pinned grind"));
		assertNotNull("one history made room for three passers-by", DropLuckView.find(all, "Keeper 3"));
		assertNull(DropLuckView.find(all, "Passer-by 1"));
		assertNotNull("never the one just added", DropLuckView.find(all, "Passer-by 2"));
	}

	/** Two last killed at one moment, as a barrage or a log with no times has them: the shorter count goes. */
	@Test
	public void ofTwoLastKilledTogetherTheOneKilledLessGoes()
	{
		kill("Killed often", COINS);
		kill("Killed often", COINS);
		kill("Killed once", COINS);
		passBy(LootLog.MAX_MONSTERS - 1);
		List<LootLog.Monster> all = log.monsters();
		assertNotNull(DropLuckView.find(all, "Killed often"));
		assertNull(DropLuckView.find(all, "Killed once"));
	}

	@Test
	public void forgettingTheLogForgetsThePinToo()
	{
		kill("Abyssal demon", COINS);
		log.pin("Abyssal demon", "Abyssal whip");
		log.clear();
		assertNull(log.pin());
	}

	/** A rate leaving the table must not leave its row looking like a collection item. */
	@Test
	public void aRatedRowDoesNotSurviveAsACollectionRowWhenItsRateGoes() throws Exception
	{
		kill("Abyssal demon", WHIP);
		java.lang.reflect.Field field = LootLog.class.getDeclaredField("tracked");
		field.setAccessible(true);
		@SuppressWarnings("unchecked")
		java.util.Map<String, List<Object>> tracked = (java.util.Map<String, List<Object>>) field.get(log);
		tracked.put("abyssal demon", Collections.emptyList());
		kill("Abyssal demon", COINS);
		assertTrue(monster("Abyssal demon").drops.isEmpty());
	}

	/** A drake killed on its task, then off it: the wait is split by which rate priced each kill. */
	@Test
	public void aTaskKillIsCountedApartForADropWithATaskRate()
	{
		game.nameItem(22966, "Drake's tooth");
		log.onTick(1, 42, 150);
		kill("Drake", COINS);
		log.onTick(2, 42, 149);
		kill("Drake", COINS);
		log.onTick(3, 42, 148);
		log.onTick(500, 0, 0);
		kill("Drake", COINS);
		LootLog.Drop tooth = null;
		for (LootLog.Drop drop : monster("Drake").drops)
		{
			if (drop.item.equals("Drake's tooth"))
			{
				tooth = drop;
			}
		}
		assertNotNull(tooth);
		assertEquals(3, tooth.sinceLast);
		assertEquals("the second kill was seen to move the counter; the first taught it", 1, tooth.boostedSinceLast);
		assertEquals(Double.valueOf(512), tooth.boostOneIn);
		assertEquals(LootLog.SLAYER_TASK, tooth.boostWhen);
		CompanionSnapshot.Drop wire = null;
		for (CompanionSnapshot.Drop drop : DropLuckViewTestSupport.npc(log.snapshot(true), "Drake").drops)
		{
			if (drop.item.equals("Drake's tooth"))
			{
				wire = drop;
			}
		}
		assertNotNull("a row with boosted kills is information, and travels", wire);
		assertEquals(Integer.valueOf(1), wire.boostedSinceLast);
		assertEquals(Integer.valueOf(1), wire.boostedWatched);
	}

	/**
	 * The game says nothing about diaries for fifteen seconds after each login and hop. A diary
	 * cannot be undone, so the last real reading stands in, kept with the character's log — and
	 * only a diary never once read restarts the talisman's window.
	 */
	@Test
	public void anUnreadDiaryUsesTheLastReadingAndOnlyANeverReadOneRestarts()
	{
		ServerNpcLoot coins = new ServerNpcLoot(game.npc("Lizardman"), Arrays.asList(new ItemStack(COINS, 1)));
		log.record(coins, null);
		assertEquals("never read: the window restarts", 0, monster("Lizardman").drops.get(0).watched);
		log.record(coins, true);
		log.record(coins, true);
		LootLog.Drop talisman = monster("Lizardman").drops.get(0);
		assertEquals(2, talisman.boostedWatched);
		log.reload();
		log.record(coins, null);
		talisman = monster("Lizardman").drops.get(0);
		assertEquals("a relog's silent window keeps the history", 3, talisman.watched);
		assertEquals("and prices the kill at the diary's rate", 3, talisman.boostedWatched);
		assertTrue(log.boosts("Lizardman", LootLog.KOUREND_EASY_DIARY));
		assertFalse(log.boosts("Abyssal demon", LootLog.KOUREND_EASY_DIARY));
	}

	/** Luck over the kills a drop was watched for: a rate that arrived at kill 500 is not dry on 1,024. */
	@Test
	public void overallLuckCountsOnlyTheKillsADropWasWatchedFor()
	{
		store.set(LootLog.STORE_KEY, "{\"Abyssal demon\":{\"kills\":1024,\"collectionSince\":0,"
			+ "\"obtained\":{\"Abyssal whip\":2},\"killsAtLast\":{\"Abyssal whip\":900},\"trackedSince\":{\"Abyssal whip\":800}}}");
		/* A game tick has read which world this is; the list goes by that, since Swing's thread asks for it. */
		log.onTick(1, 0, 0);
		LootLog.Drop whip = null;
		for (LootLog.Drop drop : monster("Abyssal demon").drops)
		{
			if (drop.item.equals("Abyssal whip"))
			{
				whip = drop;
			}
		}
		assertEquals(224, whip.watched);
		assertEquals("two in 224 watched kills of a 1/512 drop is very lucky",
			DropOdds.Luck.VERY_LUCKY, DropLuckView.rowLuck(monster("Abyssal demon"), whip));
		assertEquals("over all 1,024 kills the same two would have read as ordinary",
			DropOdds.Luck.NORMAL, DropOddsTestSupport.luck(2, 1024, 512));
	}

	/** The chat line counts what the card counts: a Barrows piece is announced after chests, not kills. */
	@Test
	public void theChatLineCountsChestsAtBarrows()
	{
		for (int i = 0; i < 39; i++)
		{
			log.recordEvent("Barrows", Collections.emptyList(), null, true);
		}
		List<LootLog.Notable> drops = log.recordEvent("Barrows", Collections.singletonList(new ItemStack(HELM, 1)), null, true);
		String line = DropLuckView.chatLine(drops.get(0));
		assertTrue(line, line.startsWith("Dharok's helm after 40 recorded chests — "));
	}

	@Test
	public void theChatLineComparesTheWaitAndSaysNothingWithoutARate()
	{
		for (int i = 0; i < 79; i++)
		{
			kill("Abyssal demon", COINS);
		}
		List<LootLog.Notable> drops = log.record(new ServerNpcLoot(game.npc("Abyssal demon"),
			Collections.singletonList(new ItemStack(WHIP, 1))), null);
		assertEquals(1, drops.size());
		assertEquals(80, drops.get(0).wait);
		/* The first one the log has seen: the kills before it were never counted, and the line says so. */
		assertEquals("Abyssal whip after 80 recorded kills — luckier than 86% of players.", DropLuckView.chatLine(drops.get(0)));
		for (int i = 0; i < 779; i++)
		{
			kill("Abyssal demon", COINS);
		}
		List<LootLog.Notable> second = log.record(new ServerNpcLoot(game.npc("Abyssal demon"),
			Collections.singletonList(new ItemStack(WHIP, 1))), null);
		assertEquals("a wait between two drops is a whole wait, and is said plainly",
			"Abyssal whip after 780 kills — drier than 78% of players.", DropLuckView.chatLine(second.get(0)));

		List<LootLog.Notable> visage = log.record(new ServerNpcLoot(game.npc("Sol Heredit"),
			Collections.singletonList(new ItemStack(VISAGE, 1))), null);
		assertNull("the game prints its own line for a collection item", DropLuckView.chatLine(visage.get(0)));
	}

	/** The ring comes a piece at a time, so a piece is a drop of the set, counted once a kill. */
	@Test
	public void aPieceOfASetCountsAsOneDropOfTheSet()
	{
		for (int i = 0; i < 99; i++)
		{
			kill("Alchemical Hydra", BONES);
		}
		kill("Alchemical Hydra", BONES, EYE);
		kill("Alchemical Hydra", BONES);
		kill("Alchemical Hydra", BONES, FANG);
		LootLog.Monster hydra = monster("Alchemical Hydra");
		LootLog.Drop ring = hydra.drops.stream().filter(d -> d.item.equals("Brimstone ring piece")).findFirst().orElse(null);
		assertNotNull("the set is one row", ring);
		assertEquals(2, ring.obtained);
		assertEquals(0, ring.sinceLast);
		assertNotNull(ring.oneIn);
		assertTrue("no row of its own for a piece", hydra.drops.stream().noneMatch(d -> d.item.equals("Hydra's eye") || d.item.equals("Hydra's fang")));
		assertEquals("a piece that has fallen draws the row", FANG, ring.itemId);
	}

	@Test
	public void aSetThatHasNotFallenIsDrawnWithItsFirstPiece()
	{
		kill("Alchemical Hydra", BONES);
		LootLog.Drop ring = monster("Alchemical Hydra").drops.stream()
			.filter(d -> d.item.equals("Brimstone ring piece")).findFirst().orElse(null);
		assertNotNull(ring);
		assertEquals(EYE, ring.itemId);
	}

	/**
	 * A destroyed corpse rolls none of Araxxor's loot, so it is not a kill the fang could have
	 * fallen on; a harvest is, and so is one whose only other drop could not be read.
	 */
	@Test
	public void anAraxxorWhoseLootWasGivenUpIsNotCounted()
	{
		kill("Araxxor", SHARK);
		kill("Araxxor", CLUE, VENOM);
		kill("Araxxor");
		kill("Araxxor", SHARK, CLUE);
		assertEquals(2, monster("Araxxor").kills);
		kill("Araxxor", 99_999);
		assertEquals("an unreadable item is never taken for a destroy", 3, monster("Araxxor").kills);
	}

	/**
	 * Every monster whose loot can be given up, by what still falls when it is, in any case: a kill
	 * that dropped only those things counts nothing, and one that dropped anything else counts. Araxxor
	 * keeps the elite clue, the venom and the Konar key; a Royal Titans sacrifice a hard or elite clue;
	 * a titan whose loot went for pages those clues and the pages, which are still the fight's for Bran.
	 */
	@Test
	public void lootGivenUpIsKnownByEveryThingThatStillFalls()
	{
		int key = 90_050;
		int hard = 90_051;
		game.nameItem(key, "BRIMSTONE KEY");
		game.nameItem(hard, "Clue scroll (hard)");
		kill("Araxxor", key);
		kill("Araxxor", CLUE, VENOM, key);
		assertNull("a destroyed corpse", DropLuckView.find(log.monsters(), "Araxxor"));
		kill("Araxxor", hard);
		kill("Araxxor", PAGES, VENOM);
		assertEquals("a hard clue or a page is no destroyed corpse's", 2, monster("Araxxor").kills);
		for (String titan : new String[] {"Branda the Fire Queen", "Eldric the Ice King"})
		{
			kill(titan, hard, CLUE, PAGES);
			game.tick();
			game.tick();
			game.tick();
			assertNull("pages taken at " + titan, DropLuckView.find(log.monsters(), titan));
		}
		assertEquals("pages taken are still the fight's", 2, monster("Royal Titans").kills);
		kill("Branda the Fire Queen", hard);
		game.tick();
		game.tick();
		game.tick();
		kill("Eldric the Ice King", CLUE);
		game.tick();
		game.tick();
		game.tick();
		assertEquals("a sacrifice is nobody's", 2, monster("Royal Titans").kills);
		kill("Eldric the Ice King", hard, VENOM);
		assertEquals("anything else is a looted titan", 1, monster("Eldric the Ice King").kills);
		assertEquals(3, monster("Royal Titans").kills);
	}

	private LootLog.Drop drop(String npc, String item)
	{
		return monster(npc).drops.stream().filter(d -> d.item.equals(item)).findFirst().orElse(null);
	}

	/** A pet is never in the loot: the game's line after the kill counts it, against that kill. */
	@Test
	public void aPetIsCountedFromTheGamesLineAgainstTheKillItCameWith()
	{
		for (int i = 0; i < 40; i++)
		{
			kill("Cerberus", BONES);
			game.tick();
		}
		List<LootLog.Notable> said = log.onPetMessage(game.client().getTickCount());
		LootLog.Drop pup = drop("Cerberus", "Hellpuppy");
		assertEquals(1, pup.obtained);
		assertEquals(0, pup.sinceLast);
		assertEquals("Hellpuppy", said.get(0).item);
		assertEquals("one message, one pet", 0, log.onPetMessage(game.client().getTickCount()).size());
		assertEquals(1, drop("Cerberus", "Hellpuppy").obtained);
	}

	/** The line can come before the loot; it waits a tick for its kill. */
	@Test
	public void aPetLineBeforeItsKillWaitsForIt()
	{
		kill("Cerberus", BONES);
		game.tick();
		game.tick();
		game.tick();
		assertTrue(log.onPetMessage(game.client().getTickCount()).isEmpty());
		kill("Cerberus", BONES);
		assertEquals(1, drop("Cerberus", "Hellpuppy").obtained);
	}

	/**
	 * A chinchompa kills Kree'arra and a Flight Kilisa on one tick, and the bodyguard's loot can come
	 * second. The pet is Kree'arra's, the latest kill with a pet row, whichever order the loot came in.
	 */
	@Test
	public void aPetGoesToTheBossNotTheMinionKilledOnTheSameTick()
	{
		kill("Kree'arra", BONES);
		kill("Flight Kilisa", BONES);
		log.onPetMessage(game.client().getTickCount());
		assertEquals(1, drop("Kree'arra", "Pet Kree'arra").obtained);
		game.tick();
		game.tick();
		log.onPetMessage(game.client().getTickCount());
		kill("Flight Kilisa", BONES);
		assertEquals("a line before its loot waits past the minion", 1, drop("Kree'arra", "Pet Kree'arra").obtained);
		kill("Kree'arra", BONES);
		assertEquals(2, drop("Kree'arra", "Pet Kree'arra").obtained);
	}

	/** Scurrius shared is not counted, and its pet is not handed to the Cerberus kill a tick before. */
	@Test
	public void aKillThatIsNotCountedKeepsItsPetFromTheKillBesideIt()
	{
		kill("Cerberus", BONES);
		game.tick();
		log.onHitsplat("Scurrius", false, true, 10, game.client().getTickCount());
		kill("Scurrius", BONES);
		log.onPetMessage(game.client().getTickCount());
		assertEquals(0, drop("Cerberus", "Hellpuppy").obtained);
	}

	/** A pet from woodcutting finds no kill, and counts nothing anywhere. */
	@Test
	public void aPetWithNoKillBesideItCountsNothing()
	{
		kill("Cerberus", BONES);
		for (int i = 0; i < 5; i++)
		{
			game.tick();
		}
		log.onPetMessage(game.client().getTickCount());
		for (int i = 0; i < 5; i++)
		{
			game.tick();
		}
		kill("Cerberus", BONES);
		assertEquals(0, drop("Cerberus", "Hellpuppy").obtained);
	}

	/**
	 * Callisto hands its unique to one player by damage, so a kill others shared is the player's
	 * share of one: 30 of 100 damage is 0.3 of a kill at the claws' rate. Its pet is counted alone,
	 * and a shared kill leaves it where it was. A monster priced per kill pays no attention.
	 */
	@Test
	public void aTeamBossCountsASharedKillAsTheShareOfIt()
	{
		int tick = game.client().getTickCount();
		log.onHitsplat("Callisto", true, false, 30, tick);
		log.onHitsplat("Callisto", false, true, 70, tick);
		kill("Callisto", BONES);
		assertEquals(1, monster("Callisto").kills);

		assertFalse(monster("Callisto").solo);
		LootLog.Drop claws = drop("Callisto", "Claws of Callisto");
		assertEquals(1, claws.sharedWatched);
		assertEquals(0.3, claws.shareWatched, 1e-9);
		assertEquals(0, claws.watchedKills().ordinary);
		LootLog.Drop cub = drop("Callisto", "Callisto cub");
		assertEquals("a pet counted alone takes no share", 0, cub.shareWatched, 1e-9);
		kill("Callisto", BONES);
		assertEquals("a kill with nobody else's hit is a whole one", 1, drop("Callisto", "Claws of Callisto").watchedKills().ordinary);
		log.onHitsplat("Abyssal demon", false, true, 50, game.client().getTickCount());
		kill("Abyssal demon", BONES);
		assertEquals("another player's hit means nothing on a monster priced per kill", 1, monster("Abyssal demon").kills);
	}

	/**
	 * The cub's row counts Callisto alone, so a kill shared with a team is worth nothing to it, and a
	 * cub that arrives on one is not counted either: against no kills it would read "Very lucky"
	 * forever. The same cub on a kill alone is counted.
	 */
	@Test
	public void aPetOnAKillItsRowDidNotCountIsNotCounted()
	{
		int tick = game.client().getTickCount();
		log.onHitsplat("Callisto", true, false, 30, tick);
		log.onHitsplat("Callisto", false, true, 70, tick);
		kill("Callisto", BONES);
		assertTrue("no chat line for it", log.onPetMessage(game.client().getTickCount()).isEmpty());
		assertEquals(0, drop("Callisto", "Callisto cub").obtained);
		assertEquals("the kill still counts for the claws", 1, drop("Callisto", "Claws of Callisto").sharedWatched);
		for (int i = 0; i <= LootLog.SHARED_TICKS; i++)
		{
			game.tick();
		}
		kill("Callisto", BONES);
		assertEquals(1, log.onPetMessage(game.client().getTickCount()).size());
		assertEquals(1, drop("Callisto", "Callisto cub").obtained);
	}

	/**
	 * A Nex kill where none of the player's hits were seen is a share of nothing: it is worth nothing
	 * to her rows, and the hilt that fell on it is not counted against them.
	 */
	@Test
	public void aDropOnAShareOfNothingIsNotCounted()
	{
		game.nameItem(HILT, "Ancient hilt");
		log.onHitsplat("Nex", false, true, 100, game.client().getTickCount());
		kill("Nex", HILT);
		LootLog.Drop hilt = drop("Nex", "Ancient hilt");
		assertEquals(0, hilt.obtained);
		assertEquals(1, hilt.sharedWatched);
		assertEquals(0, hilt.shareWatched, 0);
	}

	/** Scurrius's pet is the top damage's alone, so a kill another player hit is not counted at all. */
	@Test
	public void aBossPricedAloneSkipsAKillOthersHit()
	{
		log.onHitsplat("Scurrius", false, true, 10, game.client().getTickCount());
		kill("Scurrius", BONES);
		assertNull("shared, so not counted", DropLuckView.find(log.monsters(), "Scurrius"));
		for (int i = 0; i <= LootLog.SHARED_TICKS; i++)
		{
			game.tick();
		}
		kill("Scurrius", BONES);
		assertEquals("a fight goes stale after a minute without a hit", 1, monster("Scurrius").kills);
		assertTrue(monster("Scurrius").solo);
		assertTrue(DropLuckView.context(monster("Scurrius"), false, null, now).endsWith("1 solo kill"));
	}

	/**
	 * Nex's uniques are priced for a player alone, who is her MVP. A shared kill counts its share,
	 * and loses the MVP's 10% where the game did not name the player MVP — before the loot or just
	 * after it. Her minions' damage is hers.
	 */
	@Test
	public void nexWeighsAShareByTheMvpLine()
	{
		int tick = game.client().getTickCount();
		log.onHitsplat("Nex", true, false, 40, tick);
		log.onHitsplat("Fumus", true, false, 10, tick);
		log.onHitsplat("Nex", false, true, 50, tick);
		kill("Nex", BONES);
		assertEquals(0.5 / 1.1, drop("Nex", "Ancient hilt").shareWatched, 1e-9);
		assertEquals("the pet holds no MVP bonus", 0.5, drop("Nex", "Nexling").shareWatched, 1e-9);
		log.onMvpMessage(game.client().getTickCount());
		assertEquals("named MVP just after the loot", 0.5, drop("Nex", "Ancient hilt").shareWatched, 1e-9);
		game.tick();
		log.onMvpMessage(game.client().getTickCount());
		log.onHitsplat("Nex", true, false, 25, game.client().getTickCount());
		log.onHitsplat("Nex", false, true, 75, game.client().getTickCount());
		kill("Nex", BONES);
		assertEquals("named MVP just before it", 0.75, drop("Nex", "Ancient hilt").shareWatched, 1e-9);
	}

	/**
	 * The hilt fell on a shared kill and the MVP line came a tick later. The credit belongs to the kill
	 * the hilt's wait starts after, so the wait holds neither kill nor share — the map refuses a share
	 * with no kill under it, and would read the wait differently from the sidebar.
	 */
	@Test
	public void anMvpLineAfterTheLootCreditsTheKillADropFellOn()
	{
		game.nameItem(HILT, "Ancient hilt");
		log.onHitsplat("Nex", true, false, 50, game.client().getTickCount());
		log.onHitsplat("Nex", false, true, 50, game.client().getTickCount());
		kill("Nex", HILT);
		game.tick();
		log.onMvpMessage(game.client().getTickCount());
		LootLog.Drop hilt = drop("Nex", "Ancient hilt");
		assertEquals(1, hilt.obtained);
		assertEquals(0, hilt.sharedSinceLast);
		assertEquals(0, hilt.shareSinceLast, 0);
		assertEquals("the kill itself is credited", 0.5, hilt.shareWatched, 1e-9);
		CompanionSnapshot.Drop wire = DropLuckViewTestSupport.npc(log.snapshot(true), "Nex").drops.stream()
			.filter(d -> d.item.equals("Ancient hilt")).findFirst().orElse(null);
		assertEquals(Integer.valueOf(0), wire.sharedSinceLast);
		assertEquals(Double.valueOf(0), wire.shareSinceLast);
	}

	/** The MVP line is the kill's two ticks after its loot, and no longer: a third is another fight's. */
	@Test
	public void anMvpLineCountsForTheKillUpToTwoTicksAfterIt()
	{
		for (int late = 2; late <= 3; late++)
		{
			log.onHitsplat("Nex", true, false, 50, game.client().getTickCount());
			log.onHitsplat("Nex", false, true, 50, game.client().getTickCount());
			kill("Nex", BONES);
			for (int i = 0; i < late; i++)
			{
				game.tick();
			}
			log.onMvpMessage(game.client().getTickCount());
			for (int i = 0; i <= LootLog.SHARED_TICKS; i++)
			{
				game.tick();
			}
		}
		assertEquals("credited at two ticks, not at three", 0.5 + 0.5 / 1.1, drop("Nex", "Ancient hilt").shareWatched, 1e-9);
	}

	/**
	 * A shared kill travels on every row it moved, a never-dropped one included, since without the row
	 * the map would read whole kills; to the thousandth, and only where there were shared kills. It
	 * survives a save and a reload.
	 */
	@Test
	public void sharedKillsTravelAndSurviveAReload()
	{
		log.onHitsplat("Nex", true, false, 1, game.client().getTickCount());
		log.onHitsplat("Nex", false, true, 2, game.client().getTickCount());
		kill("Nex", BONES);
		kill("Abyssal demon", BONES);
		CompanionSnapshot.Loot loot = log.snapshot(true);
		CompanionSnapshot.Drop hilt = DropLuckViewTestSupport.npc(loot, "Nex").drops.stream()
			.filter(d -> d.item.equals("Ancient hilt")).findFirst().orElse(null);
		assertNotNull("never dropped, and sent for its shared kill", hilt);
		assertEquals(Integer.valueOf(1), hilt.sharedWatched);
		assertEquals(Double.valueOf(0.303), hilt.shareWatched);
		assertEquals(Integer.valueOf(1), hilt.sharedSinceLast);
		assertEquals(Double.valueOf(0.303), hilt.shareSinceLast);
		for (CompanionSnapshot.Drop drop : DropLuckViewTestSupport.npc(loot, "Abyssal demon").drops)
		{
			assertNull("a monster fought alone sends what it always did", drop.sharedWatched);
		}

		log.reload();
		log.onTick(1, 0, 0);
		assertEquals(1 / 3.0 / 1.1, drop("Nex", "Ancient hilt").shareWatched, 1e-9);
		assertEquals(1, drop("Nex", "Ancient hilt").sharedSinceLast);
	}

	/** A shared counter stored as null, or a pair that is not one, is repaired rather than losing the log. */
	@Test
	public void aStoredNullSharedCounterKeepsTheLog()
	{
		store.set(LootLog.STORE_KEY, "{\"Nex\":{\"kills\":12,\"collectionSince\":0,\"weighted\":null,"
			+ "\"sharedAtLast\":{\"Ancient hilt\":null},\"sharedAtStart\":{\"Nihil horn\":[1]}},"
			+ "\"Abyssal demon\":{\"kills\":5,\"collectionSince\":0}}");
		log.onTick(1, 0, 0);
		assertEquals(12, monster("Nex").kills);
		assertEquals(5, monster("Abyssal demon").kills);
		kill("Nex", BONES);
		assertEquals(13, monster("Nex").kills);
	}

	/**
	 * Vardorvis is one name and one NPC id at three combat levels: the ordinary fight, the awakened
	 * one with three times the unique table, and the quest's. Each priced level is its own monster,
	 * and the quest's is not counted.
	 */
	@Test
	public void aBossIsCountedUnderTheVersionItsLevelNames()
	{
		log.record(new ServerNpcLoot(RewardTestClient.npc("Vardorvis", 784), Arrays.asList(new ItemStack(BONES, 1))), null);
		log.record(new ServerNpcLoot(RewardTestClient.npc("Vardorvis", 1136), Arrays.asList(new ItemStack(AXE_HEAD, 1))), null);
		log.record(new ServerNpcLoot(RewardTestClient.npc("Vardorvis", 572), Arrays.asList(new ItemStack(AXE_HEAD, 1))), null);
		assertEquals(1, monster("Vardorvis").kills);
		assertEquals(0, drop("Vardorvis", "Executioner's axe head").obtained);
		assertEquals(1, monster("Vardorvis (awakened)").kills);
		LootLog.Drop axe = drop("Vardorvis (awakened)", "Executioner's axe head");
		assertEquals(1, axe.obtained);
		assertEquals(1088 / 3.0, axe.oneIn, 1e-9);
	}

	/**
	 * The awakened fight rolls the pet as the ordinary one does, after the whole table, so its pet
	 * line counts under the awakened version, at the ordinary rate.
	 */
	@Test
	public void anAwakenedBossesPetCountsUnderTheAwakenedVersion()
	{
		log.record(new ServerNpcLoot(RewardTestClient.npc("Vardorvis", 1136), Arrays.asList(new ItemStack(BONES, 1))), null);
		log.onPetMessage(game.client().getTickCount());
		LootLog.Drop butch = drop("Vardorvis (awakened)", "Butch");
		assertEquals(1, butch.obtained);
		assertEquals(3000, butch.oneIn, 1e-9);
		assertEquals(1088 / 9.0, drop("Vardorvis (awakened)", "Chromium ingot").oneIn, 1e-9);
	}

	/**
	 * A vestige is three steps the game shows, a gold ring first; each step is one drop of its
	 * progress, and the row is drawn with the vestige.
	 */
	@Test
	public void aGoldRingIsAStepOfTheVestige()
	{
		log.record(new ServerNpcLoot(RewardTestClient.npc("Vardorvis", 784), Arrays.asList(new ItemStack(GOLD_RING, 1))), null);
		log.record(new ServerNpcLoot(RewardTestClient.npc("Vardorvis", 784), Arrays.asList(new ItemStack(GOLD_RING, 2))), null);
		LootLog.Drop progress = drop("Vardorvis", "Ultor vestige progress");
		assertEquals(2, progress.obtained);
		assertEquals(1088 / 3.0, progress.oneIn, 1e-9);
		assertEquals("drawn with the vestige it is progress towards, never the gold ring that fell", VESTIGE, progress.itemId);
		assertEquals("the map's lib/drop-luck.test.ts pins the same rule",
			"Hydra's eye", LootLog.setPicture("Brimstone ring piece", Arrays.asList("Hydra's eye", "Hydra's fang", "Hydra's heart")));
		assertEquals("Noxious pommel", LootLog.setPicture("Noxious halberd piece", Arrays.asList("Noxious pommel", "Noxious point", "Noxious blade")));
	}

	/**
	 * A Yama contract is spent on the fight it starts, whose unique is guaranteed: the kill after one
	 * leaves the inventory is not counted, and the next one is.
	 */
	@Test
	public void aYamaKillAfterAContractIsNotCounted()
	{
		log.onInventory(new Item[] {new Item(CONTRACT, 2)});
		log.onInventory(new Item[] {new Item(CONTRACT, 1)});
		kill("Yama", BONES);
		assertNull("the contract's fight", DropLuckView.find(log.monsters(), "Yama"));
		kill("Yama", BONES);
		assertEquals(1, monster("Yama").kills);
	}

	/** Contracts are counted per login: another character's, gone at the switch, spent nothing. */
	@Test
	public void aContractHeldBeforeALoginIsNotSpentByIt()
	{
		log.onInventory(new Item[] {new Item(CONTRACT, 2)});
		log.reload();
		log.onInventory(new Item[0]);
		kill("Yama", BONES);
		assertEquals(1, monster("Yama").kills);
	}

	/** A Barrows chest is priced for all six brothers' rolls, and one opened with fewer is not counted. */
	@Test
	public void aBarrowsChestCountsOnlyWithAllSixBrothers()
	{
		log.recordEvent("Barrows", Arrays.asList(new ItemStack(BONES, 1)), null, false);
		assertNull("five brothers, fewer rolls", DropLuckView.find(log.monsters(), "Barrows"));
		log.recordEvent("Barrows", Arrays.asList(new ItemStack(BONES, 1)), null, true);
		assertEquals(1, monster("Barrows").kills);
		assertEquals(350.14, drop("Barrows", "Ahrim's hood").oneIn, 0.01);
		assertTrue("a chest is opened, not killed", DropLuckView.context(monster("Barrows"), false, null, now).endsWith("1 recorded chest"));
	}

	/**
	 * A Doom run claimed at delve 3 rolled delve 2 and delve 3: the cloth at 1/2,500 and 1/2,000, the
	 * eye only at 1/2,000, each in kills at its delve-9 rate. A claim with no delve is not counted.
	 */
	@Test
	public void aDoomRunIsWorthEveryDelveItRolled()
	{
		log.recordEvent("Doom of Mokhaiotl", Arrays.asList(new ItemStack(CLOTH, 1)), null, false);
		assertNull(DropLuckView.find(log.monsters(), "Doom of Mokhaiotl"));
		log.recordEvent("Doom of Mokhaiotl", Arrays.asList(new ItemStack(BONES, 1)), 3, false);
		double per = Math.log1p(-1 / 540.0);
		assertEquals((Math.log1p(-1 / 2500.0) + Math.log1p(-1 / 2000.0)) / per,
			drop("Doom of Mokhaiotl", "Mokhaiotl cloth").shareWatched, 1e-9);
		assertEquals(Math.log1p(-1 / 2000.0) / per, drop("Doom of Mokhaiotl", "Eye of Ayak (uncharged)").shareWatched, 1e-9);
		assertEquals(0, drop("Doom of Mokhaiotl", "Avernic treads").shareWatched, 1e-9);
		log.recordEvent("Doom of Mokhaiotl", Arrays.asList(new ItemStack(CLOTH, 1)), 12, false);
		assertEquals(1, drop("Doom of Mokhaiotl", "Mokhaiotl cloth").obtained);
		assertEquals("three delves past the ninth are three kills at its rate", 3 + 1,
			LootLog.delveWorth(Arrays.asList(1350.0, 540.0), 12) - LootLog.delveWorth(Arrays.asList(1350.0, 540.0), 9) + 1, 1e-9);
	}

	/**
	 * A Doom run is counted once, where it is claimed, at every delve it went through. Should the
	 * game also post NPC loot for the Doom at a delve, that is no run of its own: counted, a run of
	 * three delves would be three whole runs beside the claim, and a cloth in one would be had twice.
	 */
	@Test
	public void npcLootFromTheDoomIsNoRunOfItsOwn()
	{
		kill("Doom of Mokhaiotl", BONES);
		kill("Doom of Mokhaiotl", CLOTH);
		assertNull("no run before its claim", DropLuckView.find(log.monsters(), "Doom of Mokhaiotl"));
		log.recordEvent("Doom of Mokhaiotl", Arrays.asList(new ItemStack(CLOTH, 1)), 3, false);
		kill("Doom of Mokhaiotl", BONES);
		assertEquals("the claim is the one run", 1, monster("Doom of Mokhaiotl").kills);
		assertEquals(1, drop("Doom of Mokhaiotl", "Mokhaiotl cloth").obtained);
	}

	/**
	 * A Royal Titan is counted only when looted: "Take pages" leaves nothing but pages and clues. In a
	 * duo the crown counts the player's share of the damage to both titans, whichever is looted.
	 */
	@Test
	public void aRoyalTitanCountsOnlyALootedKillAndASharedOneByShare()
	{
		kill("Branda the Fire Queen", PAGES);
		assertNull("pages taken instead of loot", DropLuckView.find(log.monsters(), "Branda the Fire Queen"));
		int tick = game.client().getTickCount();
		log.onHitsplat("Eldric the Ice King", true, false, 60, tick);
		log.onHitsplat("Branda the Fire Queen", false, true, 40, tick);
		kill("Branda the Fire Queen", BONES);
		assertEquals(1, monster("Branda the Fire Queen").kills);
		assertEquals(0.6, drop("Branda the Fire Queen", "Fire element staff crown").shareWatched, 1e-9);
		assertTrue(DropLuckView.context(monster("Branda the Fire Queen"), false, null, now).endsWith("1 recorded kill, 1 shared"));
		assertEquals(75.0, drop("Branda the Fire Queen", "Fire element staff crown").oneIn, 0);
	}

	/** A fight whose pages were taken still ended: a partner's damage in it does not reach the next one, alone. */
	@Test
	public void takingPagesEndsTheFightItsDamageWasIn()
	{
		int tick = game.client().getTickCount();
		log.onHitsplat("Eldric the Ice King", true, false, 50, tick);
		log.onHitsplat("Branda the Fire Queen", false, true, 50, tick);
		kill("Branda the Fire Queen", PAGES);
		game.tick();
		log.onHitsplat("Branda the Fire Queen", true, false, 100, game.client().getTickCount());
		kill("Branda the Fire Queen", BONES);
		LootLog.Drop crown = drop("Branda the Fire Queen", "Fire element staff crown");
		assertEquals("a fight alone is a whole kill", 1, crown.watchedKills().ordinary);
		assertEquals(0, crown.sharedWatched);
		/* Bran was Branda's row here until it became the fight's: the shared fight is not one of its kills, the one alone is. */
		assertEquals(1, monster("Royal Titans").kills);
		assertEquals(0, drop("Royal Titans", "Bran").sharedWatched);
	}

	/**
	 * Bran is rolled once a Royal Titans fight, at whichever titan is looted, so a fight counts one kill
	 * of "Royal Titans" whichever it was, and neither titan has a Bran of its own. The titan is still
	 * the monster being killed.
	 */
	@Test
	public void aRoyalTitansFightCountsOnceForBranWhicheverTitanIsLooted()
	{
		int tick = game.client().getTickCount();
		log.onHitsplat("Branda the Fire Queen", true, false, 300, tick);
		log.onHitsplat("Eldric the Ice King", true, false, 300, tick);
		kill("Branda the Fire Queen", BONES);
		game.tick();
		now += 60_000;
		kill("Eldric the Ice King", BONES);
		assertEquals(2, monster("Royal Titans").kills);
		assertEquals(1, monster("Branda the Fire Queen").kills);
		assertEquals(1, monster("Eldric the Ice King").kills);
		assertNull(drop("Branda the Fire Queen", "Bran"));
		assertNull(drop("Eldric the Ice King", "Bran"));
		LootLog.Drop bran = drop("Royal Titans", "Bran");
		assertEquals(0, bran.obtained);
		assertEquals(2, bran.watched);
		assertEquals(3000.0, bran.oneIn, 0);
		assertEquals("Eldric the Ice King", log.current());
	}

	/**
	 * A fight and its looted titan share their last kill, and the fight has every kill, so after three
	 * solo fights at Branda and a trip to the bank the card opened on Royal Titans and its one row,
	 * Bran, with the crown behind All monsters. Past being killed now, as while it is, the card opens
	 * on the titan. The map's lib/drop-luck.test.ts pins the same log.
	 */
	@Test
	public void aFightsLastKillOpensTheTitanNotTheFight()
	{
		for (int i = 0; i < 3; i++)
		{
			kill("Branda the Fire Queen", BONES);
			game.tick();
		}
		now += 11 * 60_000;
		assertNull("nothing is being killed now", log.current());
		LootLog.Monster shown = DropLuckView.defaultMonster(log.monsters(), log.current(), null);
		assertEquals("Branda the Fire Queen", shown.npc);
		assertEquals("Fire element staff crown", DropLuckView.selected(shown, null, null).item);
	}

	/**
	 * Every monster in the bundled table with a pet, fifty kills each: not sharing pets sends no more
	 * than sharing them. Withheld, every such monster went as not whole with its every untouched row
	 * spelled out, about three times the bytes, in a snapshot whose budget gives up the kill log first.
	 */
	@Test
	public void withholdingPetsCostsNoMoreBytesThanSharingThem() throws java.io.IOException
	{
		String table = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src", "main", "resources",
			"unique-rates.json")), java.nio.charset.StandardCharsets.UTF_8);
		Set<String> pets = new HashSet<>();
		for (com.google.gson.JsonElement row : new com.google.gson.JsonParser().parse(table).getAsJsonObject().getAsJsonArray("rates"))
		{
			com.google.gson.JsonObject rate = row.getAsJsonObject();
			if (rate.has("pet") && rate.get("pet").getAsBoolean())
			{
				pets.add(rate.get("npc").getAsString());
			}
		}
		assertTrue(pets.size() > 30);
		for (String npc : pets)
		{
			for (int i = 0; i < 50; i++)
			{
				kill(npc, BONES);
			}
		}
		Gson gson = new Gson();
		int shared = gson.toJson(log.snapshot(true)).length();
		int withheld = gson.toJson(log.snapshot(false)).length();
		assertTrue(withheld + " bytes withheld against " + shared + " shared", withheld <= shared);
		for (CompanionSnapshot.Npc npc : log.snapshot(false).npcs)
		{
			assertEquals(npc.npc, Boolean.TRUE, npc.dropsComplete);
		}
	}

	/** The pet's line, after a fight looted at either titan, is Bran's. */
	@Test
	public void aPetLineAfterARoyalTitansFightCreditsBran()
	{
		kill("Branda the Fire Queen", BONES);
		game.tick();
		kill("Eldric the Ice King", BONES);
		List<LootLog.Notable> said = log.onPetMessage(game.client().getTickCount());
		assertEquals("Bran", said.get(0).item);
		assertEquals("Royal Titans", said.get(0).npc);
		assertEquals(1, drop("Royal Titans", "Bran").obtained);
		assertEquals(0, drop("Royal Titans", "Bran").sinceLast);
	}

	/**
	 * "Take pages" gives up the loot for pages, and the pet is still rolled: that fight is one of
	 * Bran's, though not a crown's. "Sacrifice" gives up the loot for twice the pet's chance and hands
	 * over nothing or only a clue, which the log cannot tell from the rest, so it counts for nothing:
	 * not the fight, and not a Bran it gives.
	 */
	@Test
	public void takingPagesCountsForBranAndASacrificeCountsNothing()
	{
		kill("Eldric the Ice King", PAGES, CLUE);
		assertEquals(1, monster("Royal Titans").kills);
		assertNull("no crown's kill", DropLuckView.find(log.monsters(), "Eldric the Ice King"));
		for (int i = 0; i < 3; i++)
		{
			game.tick();
			game.tick();
			game.tick();
		}
		kill("Eldric the Ice King", CLUE);
		game.tick();
		game.tick();
		game.tick();
		kill("Branda the Fire Queen");
		assertTrue("its pet is no Bran counted", log.onPetMessage(game.client().getTickCount()).isEmpty());
		assertEquals(1, monster("Royal Titans").kills);
		assertEquals(0, drop("Royal Titans", "Bran").obtained);
		assertNull(DropLuckView.find(log.monsters(), "Branda the Fire Queen"));
	}

	/** A duo's fight is a share for a crown, and nothing for Bran: the pet's rate does not follow damage. */
	@Test
	public void aRoyalTitansFightOthersHitCountsNothingForBran()
	{
		int tick = game.client().getTickCount();
		log.onHitsplat("Eldric the Ice King", true, false, 60, tick);
		log.onHitsplat("Branda the Fire Queen", false, true, 40, tick);
		kill("Eldric the Ice King", BONES);
		assertEquals(0.6, drop("Eldric the Ice King", "Ice element staff crown").shareWatched, 1e-9);
		assertNull(DropLuckView.find(log.monsters(), "Royal Titans"));
		assertTrue(log.onPetMessage(game.client().getTickCount()).isEmpty());
	}

	/** Outside an instance the canyon shaman is counted, warhammer and all. */
	@Test
	public void theCanyonShamanCountsItsWarhammer()
	{
		kill("Lizardman shaman", BONES);
		assertNotNull(drop("Lizardman shaman", "Dragon warhammer"));
		assertEquals(1, monster("Lizardman shaman").kills);
	}

	/**
	 * General Graardor as 1.9.0 left him and the table that gained his shards found him: the armour
	 * watched from the first kill, the shards from kill 800. A chestplate before the update and one
	 * after is a long-time grinder's usual log, and Any unique abstained on it for good, since the
	 * window only grows. The chestplate's count when the shards' watching began is kept as they begin,
	 * so the one inside the window is counted, through a reload and on the wire. The map's
	 * lib/drop-luck.test.ts pins the same log.
	 */
	@Test
	public void anyUniqueCountsAnOlderRowsDropsInsideTheWindowATableUpdateOpened()
	{
		store.set(LootLog.STORE_KEY, "{\"General Graardor\":{\"kills\":800,\"collectionSince\":0,"
			+ "\"obtained\":{\"Bandos chestplate\":1,\"Bandos tassets\":0,\"Bandos boots\":0,\"Bandos hilt\":0},"
			+ "\"killsAtLast\":{\"Bandos chestplate\":300},"
			+ "\"trackedSince\":{\"Bandos chestplate\":0,\"Bandos tassets\":0,\"Bandos boots\":0,\"Bandos hilt\":0}}}");
		log.onTick(1, 0, 0);
		for (int kill = 801; kill <= 1000; kill++)
		{
			kill("General Graardor", kill == 900 ? CHESTPLATE : BONES);
		}
		LootLog.Drop any = DropLuckView.anyUnique(monster("General Graardor"));
		assertNotNull("two chestplates, the last inside the window, no longer abstain", any);
		assertEquals(Arrays.asList(1, 200, 100), Arrays.asList(any.obtained, any.watched, any.sinceLast));

		log.flush();
		log.reload();
		log.onTick(2, 0, 0);
		LootLog.Drop reloaded = DropLuckView.anyUnique(monster("General Graardor"));
		assertNotNull("the count at the window is kept with the log", reloaded);
		assertEquals(1, reloaded.obtained);

		CompanionSnapshot.Npc wire = DropLuckViewTestSupport.npc(log.snapshot(true), "General Graardor");
		Map<String, Integer> atWindow = new HashMap<>();
		for (CompanionSnapshot.Drop drop : wire.drops)
		{
			atWindow.put(drop.item, drop.obtainedAtWindow);
		}
		assertEquals("the older row says how many it had when the window opened", Integer.valueOf(1),
			atWindow.get("Bandos chestplate"));
		assertNull("the newest rows, which open the window, say nothing", atWindow.get("Godsword shard 1"));
	}

	/** The map receives the same rows and privacy choices as in the standalone plugin's contract. */
	@Test
	public void integratedLogMatchesBothStandaloneSnapshots() throws Exception
	{
		var gson = new Gson();
		var history = new LootLog(game.client(), store, gson, LootLog.NotableItems.NONE);
		game.nameItem(13247, "Hellpuppy");
		history.clock(() -> 950);
		history.record(new ServerNpcLoot(game.npc("Abyssal demon"),
			Collections.singletonList(new ItemStack(WHIP, 1))), null);
		history.clock(() -> 980);
		history.record(new ServerNpcLoot(game.npc("Cerberus"),
			Collections.singletonList(new ItemStack(COINS, 1))), null);
		history.onPetMessage(game.client().getTickCount());
		history.pin("Abyssal demon", "Abyssal whip");
		history.clock(() -> 1000);

		/* The old bridge carried the transient trim hint in memory. Only the map payload omits it. */
		var bridge = new GsonBuilder().excludeFieldsWithModifiers(Modifier.STATIC).create();
		assertFalse(gson.toJson(history.snapshot(true)).contains("\"collection\""));
		var pair = new JsonObject();
		pair.add("withPets", bridge.toJsonTree(history.snapshot(true)));
		pair.add("withoutPets", bridge.toJsonTree(history.snapshot(false)));
		var expected = Files.readString(Path.of("src/test/resources/contract/bridge.json"));
		assertEquals(gson.fromJson(expected, JsonObject.class), pair);
	}

	/** The pet and the crown have separate odds but came from one fight. */
	@Test
	public void titansCountFightsOnceInBothTotals()
	{
		kill("Eldric the Ice King", BONES);
		assertEquals("1 kill across 2 sources", DropLuckPanel.countedText(log.monsters()));
		assertEquals("1 observed loot kill across 2 monsters", log.summary());
		kill("Branda the Fire Queen", BONES);
		assertEquals("2 kills across 3 sources", DropLuckPanel.countedText(log.monsters()));
		assertEquals(2, monster("Royal Titans").kills);
		assertEquals(1, monster("Eldric the Ice King").kills);
		assertEquals(1, monster("Branda the Fire Queen").kills);
	}

	/** Pages count for Bran alone. A shared kill counts for the crown alone. Both still count once. */
	@Test
	public void sharedAndPagesOnlyFightsSurviveTheOverlap()
	{
		String titan = "Branda the Fire Queen";
		kill(titan, PAGES);
		assertEquals("1 kill counted", DropLuckPanel.countedText(log.monsters()));
		int tick = game.client().getTickCount();
		log.onHitsplat(titan, true, false, 60, tick);
		log.onHitsplat(titan, false, true, 40, tick);
		kill(titan, BONES);
		assertEquals("2 kills across 2 sources", DropLuckPanel.countedText(log.monsters()));
		kill(titan, BONES);
		assertEquals("3 kills across 2 sources", DropLuckPanel.countedText(log.monsters()));
		log.recordEvent("Barrows", Arrays.asList(new ItemStack(COINS, 1)), null, true);
		assertEquals("4 attempts across 3 sources", DropLuckPanel.countedText(log.monsters()));
		log.flush();
		var restored = new LootLog(game.client(), store, new Gson(), LootLog.NotableItems.NONE);
		restored.onTick(1, 0, 0);
		assertEquals("4 attempts across 3 sources", DropLuckPanel.countedText(restored.monsters()));
	}
}
