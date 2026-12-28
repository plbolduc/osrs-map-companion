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
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.BinaryOperator;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Hitsplat;
import net.runelite.api.HitsplatID;
import net.runelite.api.NPC;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.events.ServerNpcLoot;
import net.runelite.client.game.ItemStack;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.http.api.loottracker.LootRecordType;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import org.junit.Test;

/**
 * Drop luck through the plugin's own subscriptions, not {@link LootLog}'s methods: which chat type,
 * which text and which event fields reach the log. Every LootLog test calls the log directly, so a
 * wrong message type or an uncleaned line would pass all of them.
 */
public class DropLuckWiringTest
{
	private static final int BONES = 526;
	private static final char NBSP = (char) 0xA0;

	private final HarnessGame game = new HarnessGame();
	private final HarnessStore store = new HarnessStore();
	private final HarnessConfig config = new HarnessConfig(store, "http://localhost");
	private final LootLog log = new LootLog(game.client(), store, new Gson(), LootLog.NotableItems.NONE);
	private final List<String> said = new ArrayList<>();
	private final MapCompanionPlugin plugin = TestLoop.in(new MapCompanionPlugin()
	{
		@Override
		void say(String head, String line)
		{
			said.add(head + line);
		}
	});

	public DropLuckWiringTest()
	{
		game.login("Example", 444, 3222, 3218, 0);
		game.nameItem(BONES, "Bones");
		/* Unpaired, so no reward is observed; the chat line it would print needs a chat manager. */
		config.set("dropLuckChat", false);
		CollectionItemCatalog catalog = new RewardTestClient().catalog();
		plugin.loop.pairing = new Pairing(store, new Gson());
		plugin.loop.rewardObserver = new RewardObserver(game.client(), catalog, catalog::contains);
		TestLoop.set(plugin, "client", game.client());
		TestLoop.set(plugin, "config", config);
		TestLoop.set(plugin, "settings", store);
		TestLoop.set(plugin, "assignmentReader", new AssignmentReader(game.client()));
		TestLoop.set(plugin, "lootLog", log);
	}

	private void kill(String npc)
	{
		plugin.onServerNpcLoot(new ServerNpcLoot(game.npc(npc), Collections.singletonList(new ItemStack(BONES, 1))));
	}

	private void chat(String text)
	{
		plugin.onChatMessage(new ChatMessage(null, ChatMessageType.GAMEMESSAGE, "", text, "", 0));
	}

	private LootLog.Drop drop(String npc, String item)
	{
		LootLog.Monster monster = DropLuckView.find(log.monsters(), npc);
		assertNotNull(npc, monster);
		return monster.drops.stream().filter(d -> d.item.equals(item)).findFirst().orElse(null);
	}

	/** The game's line may carry its colour, or a non-breaking space; the pet is counted either way. */
	@Test
	public void aPetLineIsReadWithoutItsTags()
	{
		kill("Cerberus");
		chat("<col=ef1020>You have a funny feeling like you're being followed.</col>");
		assertEquals(1, drop("Cerberus", "Hellpuppy").obtained);
		game.tick();
		game.tick();
		kill("Cerberus");
		/* Said in public chat beside a kill no line has taken yet, so only the message type stops it. */
		plugin.onChatMessage(new ChatMessage(null, ChatMessageType.PUBLICCHAT, "Someone",
			"You have a funny feeling like you're being followed.", "", 0));
		assertEquals("another player saying it is no pet", 1, drop("Cerberus", "Hellpuppy").obtained);
		chat("You have a funny feeling like you're" + NBSP + "being followed.");
		assertEquals(2, drop("Cerberus", "Hellpuppy").obtained);
		chat("You have a funny feeling like you're being followed.");
		assertEquals("one line, one pet", 2, drop("Cerberus", "Hellpuppy").obtained);
	}

	/** The MVP line with a non-breaking space in it still restores Nex's 10%. */
	@Test
	public void theMvpLineIsReadWithoutItsTags()
	{
		log.onHitsplat("Nex", true, false, 50, game.client().getTickCount());
		log.onHitsplat("Nex", false, true, 50, game.client().getTickCount());
		kill("Nex");
		chat("<col=ff0000>You were the MVP for" + NBSP + "this fight.</col>");
		assertEquals(0.5, drop("Nex", "Ancient hilt").shareWatched, 1e-9);
	}

	/** A hitsplat on an NPC, read as the game marks it: the player's own, or another player's. */
	private void hit(String npc, int type, int amount)
	{
		HitsplatApplied event = new HitsplatApplied();
		event.setActor((NPC) Proxy.newProxyInstance(NPC.class.getClassLoader(), new Class<?>[] {NPC.class},
			(proxy, method, args) -> "getName".equals(method.getName()) ? npc : null));
		event.setHitsplat(new Hitsplat()
		{
			@Override
			public int getHitsplatType()
			{
				return type;
			}

			@Override
			public int getAmount()
			{
				return amount;
			}

			@Override
			public int getDisappearsOnGameCycle()
			{
				return 0;
			}
		});
		plugin.onHitsplatApplied(event);
	}

	/** Callisto's hits arrive as the game's own types, and a share is read from them in the right order. */
	@Test
	public void hitsplatsGiveASharedKillItsShare()
	{
		hit("Callisto", HitsplatID.DAMAGE_ME, 30);
		hit("Callisto", HitsplatID.DAMAGE_OTHER, 70);
		hit("Callisto", HitsplatID.POISON, 50);
		kill("Callisto");
		assertEquals("a poison is nobody's share", 0.3, drop("Callisto", "Claws of Callisto").shareWatched, 1e-9);
	}

	private void reward(String name, Object metadata)
	{
		plugin.onLootReceived(new LootReceived(name, -1, LootRecordType.EVENT,
			Collections.singletonList(new ItemStack(BONES, 1)), 1, metadata));
	}

	/** The chest counts only once the game says all six brothers died; five is fewer rolls. */
	@Test
	public void aBarrowsChestReadsTheSixBrothersFromTheGame()
	{
		int[] brothers = {VarbitID.BARROWS_KILLED_AHRIM, VarbitID.BARROWS_KILLED_DHAROK, VarbitID.BARROWS_KILLED_GUTHAN,
			VarbitID.BARROWS_KILLED_KARIL, VarbitID.BARROWS_KILLED_TORAG, VarbitID.BARROWS_KILLED_VERAC};
		for (int i = 0; i < 5; i++)
		{
			game.setVarbit(brothers[i], 1);
		}
		reward("Barrows", null);
		assertNull("five brothers", DropLuckView.find(log.monsters(), "Barrows"));
		game.setVarbit(brothers[5], 1);
		reward("Barrows", null);
		assertEquals(1, DropLuckView.find(log.monsters(), "Barrows").kills);
	}

	/** The Doom's run is counted at the delve the loot tracker's event carries, and not without one. */
	@Test
	public void aDoomRunIsCountedAtTheDelveItsEventCarries()
	{
		reward("Doom of Mokhaiotl", null);
		assertNull(DropLuckView.find(log.monsters(), "Doom of Mokhaiotl"));
		reward("Doom of Mokhaiotl", 3);
		double per = Math.log1p(-1 / 540.0);
		assertEquals((Math.log1p(-1 / 2500.0) + Math.log1p(-1 / 2000.0)) / per,
			drop("Doom of Mokhaiotl", "Mokhaiotl cloth").shareWatched, 1e-9);
	}

	@Test
	public void chambersCombinesTheEndMessageAndTheChestOnce()
	{
		game.setVarbit(VarbitID.RAIDS_CLIENT_PARTYSCORE, 60_000);
		game.setVarp(VarPlayerID.RAIDS_PLAYERSCORE, 30_000);
		plugin.onChatMessage(new ChatMessage(null, ChatMessageType.FRIENDSCHATNOTIFICATION, "",
			RewardReaders.XERIC_COMPLETE, "", 0));
		chat("Your completed Chambers of Xeric count is: 1.");
		reward(RaidOdds.XERIC, null);
		reward(RaidOdds.XERIC, null);
		LootLog.Monster raid = DropLuckView.find(log.monsters(), RaidOdds.XERIC);
		assertNotNull(raid);
		assertEquals(1, raid.kills);
		assertEquals("raid", raid.unit);
		assertEquals("1 in 29", DropLuckView.rowDetail(raid, drop(raid.npc, "Any unique"), false));
	}

	/**
	 * The completion count is a kill count, which the game's *Filter out boss kill-count with spam-filter*
	 * can send as a filtered line. The chest is priced by the mode that line names, so a raid whose line was
	 * passed over was never counted. Every type is tried: only the two the game alone sends may count one,
	 * and the same words typed in any chat may not.
	 */
	@Test
	public void aFilteredCompletionCountStillCountsTheRaid()
	{
		game.setVarbit(VarbitID.RAIDS_CLIENT_PARTYSCORE, 60_000);
		game.setVarp(VarPlayerID.RAIDS_PLAYERSCORE, 30_000);
		for (ChatMessageType type : ChatMessageType.values())
		{
			int before = raids();
			plugin.onChatMessage(new ChatMessage(null, ChatMessageType.FRIENDSCHATNOTIFICATION, "",
				RewardReaders.XERIC_COMPLETE, "", 0));
			plugin.onChatMessage(new ChatMessage(null, type, "",
				"Your completed Chambers of Xeric count is: <col=ff0000>12</col>.", "", 0));
			reward(RaidOdds.XERIC, null);
			boolean fromTheGame = type == ChatMessageType.GAMEMESSAGE || type == ChatMessageType.SPAM;
			assertEquals(type.name(), fromTheGame ? 1 : 0, raids() - before);
		}
	}

	private int raids()
	{
		LootLog.Monster raid = DropLuckView.find(log.monsters(), RaidOdds.XERIC);
		return raid == null ? 0 : raid.kills;
	}

	@Test
	public void tombsCombinesThePersonalScoreWithTheTeamMessage()
	{
		TestLoop.set(plugin, "shortestPath", new ShortestPath(event -> {}));
		VarbitChanged points = new VarbitChanged();
		points.setVarpId(VarPlayerID.TOA_PERSONAL_CONTRIBUTION);
		points.setValue(20_000);
		plugin.onVarbitChanged(points);
		plugin.onPluginMessage(new PluginMessage("tombs-of-amascut", "raidCompletedPoints",
			Map.of("totalPoints", 60_000, "personalPoints", 20_000)));
		reward(RaidOdds.AMASCUT, new int[]{400, 3});
		assertEquals(1, drop(RaidOdds.AMASCUT, "Any unique").sharedWatched);
	}

	private void counter(int id, int value)
	{
		VarbitChanged event = new VarbitChanged();
		event.setVarbitId(id);
		event.setValue(value);
		plugin.onVarbitChanged(event);
	}

	@Test
	public void receiptsCountSearchesWithTheBoxOffInEitherEventOrder()
	{
		config.set("dropLuckBox", false);
		counter(VarbitID.TEMPOROSS_REWARDPERMITS, 8);
		counter(VarbitID.WINT_REWARD_POOL, 9);
		counter(VarbitID.TEMPOROSS_REWARDPERMITS, 3);
		reward(RewardReaders.TEMPOROSS_RECEIPT, null);
		reward(RewardReaders.WINTERTODT_RECEIPT, null);
		counter(VarbitID.WINT_REWARD_POOL, 7);
		plugin.updateDropLuck();
		plugin.updateDropLuck();
		assertEquals(5, DropLuckView.find(log.monsters(), RewardReaders.TEMPOROSS).kills);
		assertEquals(2, DropLuckView.find(log.monsters(), RewardReaders.WINTERTODT).kills);
	}

	/** Kills nobody saw this plugin count are said once to have come from the Drop Luck plugin. */
	@Test
	public void aHistoryCopiedFromTheDropLuckPluginIsSaidOnce()
	{
		config.set("dropLuckBox", false);
		HarnessStore theirs = new HarnessStore();
		theirs.set(LootLog.STORE_KEY, "{\"Abyssal demon\":{\"kills\":12,\"lastKillMs\":1}}");
		BinaryOperator<String> read = theirs::getScoped;
		TestLoop.put(LootLog.class, log, "dropLuck", read);
		plugin.updateDropLuck();
		assertEquals("nothing is read yet", Collections.emptyList(), said);
		kill("Abyssal demon");
		plugin.updateDropLuck();
		plugin.updateDropLuck();
		assertEquals(13, DropLuckView.find(log.monsters(), "Abyssal demon").kills);
		assertEquals(Collections.singletonList("Drop luck: Your kill history came over from the Drop Luck plugin."), said);
	}

	@Test
	public void changingCharactersDropsUnmatchedRewardReceipts()
	{
		config.set("dropLuckBox", false);
		counter(VarbitID.WINT_REWARD_POOL, 3);
		reward(RewardReaders.WINTERTODT_RECEIPT, null);
		plugin.onRuneScapeProfileChanged(new RuneScapeProfileChanged(null, "next"));
		counter(VarbitID.WINT_REWARD_POOL, 1);
		plugin.updateDropLuck();
		assertNull(DropLuckView.find(log.monsters(), RewardReaders.WINTERTODT));
	}

	@Test
	public void bothGauntletsCountUnderTheirOwnHunllef()
	{
		for (String npc : new String[]{"Crystalline Hunllef", "Corrupted Hunllef"})
		{
			kill(npc);
			LootLog.Monster monster = DropLuckView.find(log.monsters(), npc);
			assertNotNull(npc, monster);
			assertEquals(1, monster.kills);
			assertNotNull(drop(npc, "Enhanced crystal weapon seed"));
		}
	}
}
