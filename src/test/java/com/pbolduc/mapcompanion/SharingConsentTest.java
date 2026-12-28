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
import com.google.gson.JsonObject;
import com.google.inject.AbstractModule;
import com.google.inject.Guice;
import com.google.inject.Injector;
import java.util.Arrays;
import net.runelite.api.Client;
import net.runelite.api.WorldType;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.events.ServerNpcLoot;
import net.runelite.client.game.ItemStack;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * What the real builder puts in a snapshot for a logged-in, paired harness client: everything, but the
 * place of a player who hides it in the Wilderness. Whether one is built at all is Connect's: see
 * SharingTest and Pairing's tests.
 */
public class SharingConsentTest
{
	@Test
	public void theGroupSeesTheCharacterWhole()
	{
		Fixture fixture = new Fixture();
		fixture.game.nameItem(526, "Bones");
		fixture.lootLog.record(new ServerNpcLoot(fixture.game.npc("Cerberus"), Arrays.asList(new ItemStack(526, 1))), null);
		fixture.lootLog.onPetMessage(fixture.game.client().getTickCount());

		JsonObject sent = fixture.settled();
		assertTrue(sent.keySet().toString(), sent.keySet().containsAll(Arrays.asList("v", "member", "sentAtMs", "world", "worldFlags",
			"instanced", "pos", "skills", "accountType", "questLog", "loot")));
		assertEquals("Example", sent.getAsJsonObject("member").get("characterName").getAsString());
		assertEquals(444, sent.get("world").getAsInt());
		assertEquals(3222, sent.getAsJsonObject("pos").get("x").getAsInt());

		JsonObject cerberus = sent.getAsJsonObject("loot").getAsJsonArray("npcs").get(0).getAsJsonObject();
		assertTrue(cerberus.get("dropsComplete").getAsBoolean());
		assertTrue("a pet is a drop like the others", drops(cerberus).contains("Hellpuppy"));
		assertFalse("an untouched row is the default", drops(cerberus).contains("Eternal crystal"));
		assertEquals("the whole table's fingerprint, which the map's lib/drop-luck.test.ts pins too", "daa8be3c", cerberus.get("ratedKey").getAsString());
	}

	/** "Me" is the map's word for no nickname, so it shows the character's name. One typed in an older version is not read. */
	@Test
	public void theGroupSeesTheCharactersNameWhateverWasTypedOnce()
	{
		Fixture fixture = new Fixture();
		fixture.store.set("nickname", "Scout");
		JsonObject member = fixture.sent().getAsJsonObject("member");
		assertEquals("Me", member.get("nick").getAsString());
		assertEquals("Example", member.get("characterName").getAsString());
	}

	/**
	 * RuneLite asks for its warning "either on the plugin, or on the configuration option", and it shows
	 * the Hub manifest's on Install. It is pinned here, where its removal from the submission guide fails
	 * a build.
	 */
	@Test
	public void theWarningIsTheInstalls() throws Exception
	{
		String guide = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("docs", "plugin-hub-submission.md")),
			java.nio.charset.StandardCharsets.UTF_8);
		java.util.regex.Matcher manifest = java.util.regex.Pattern.compile("(?m)^[ \t]*warning=(.+)$").matcher(guide);
		assertTrue("the Hub manifest in the submission guide carries the install warning", manifest.find());
		assertTrue(manifest.group(1), manifest.group(1).contains("IP address") && manifest.group(1).contains("third-party"));
	}

	/**
	 * The world kinds the map reads, each by the name the map's normalizer whitelists, in this order
	 * and no other: a world RuneLite flags with anything else sends none of it. Each kind alone sends
	 * its own name, every kind at once sends the eight, and a client that names no kinds sends an
	 * empty list rather than leaving the position's world unexplained.
	 */
	@Test
	public void aWorldIsSentAsTheEightKindsTheMapReads()
	{
		Object[][] kinds = {{WorldType.MEMBERS, "members"}, {WorldType.PVP, "pvp"}, {WorldType.HIGH_RISK, "high_risk"},
			{WorldType.DEADMAN, "deadman"}, {WorldType.SEASONAL, "league"}, {WorldType.TOURNAMENT_WORLD, "tournament"},
			{WorldType.BETA_WORLD, "beta"}, {WorldType.QUEST_SPEEDRUNNING, "speedrun"}};
		Fixture fixture = new Fixture();
		java.util.List<String> all = new java.util.ArrayList<>();
		for (Object[] kind : kinds)
		{
			fixture.game.worldTypes(java.util.EnumSet.of((WorldType) kind[0]));
			assertEquals(kind[1].toString(), Arrays.asList(kind[1]), flags(fixture.sent()));
			all.add((String) kind[1]);
		}
		fixture.game.worldTypes(java.util.EnumSet.allOf(WorldType.class));
		assertEquals(all, flags(fixture.sent()));
		fixture.game.worldTypes(java.util.EnumSet.of(WorldType.SKILL_TOTAL, WorldType.NOSAVE_MODE));
		assertEquals("a kind the map does not read is not sent", Arrays.asList(), flags(fixture.sent()));
		fixture.game.worldTypes(null);
		assertEquals(Arrays.asList(), flags(fixture.sent()));
	}

	private static final java.util.List<String> PLACE = Arrays.asList("pos", "world", "worldFlags", "instanced");

	/**
	 * Hide me in the Wilderness: there, and anywhere on a PvP or Deadman world, nothing of the place goes,
	 * the world included, and all the rest does. A step out of it and the place is back. Off, as it starts,
	 * the place goes everywhere, as it always did.
	 */
	@Test
	public void hiddenInTheWildernessNothingOfThePlaceGoes()
	{
		Fixture fixture = new Fixture();
		fixture.game.setVarbit(VarbitID.INSIDE_WILDERNESS, 1);
		assertTrue("it starts off", fixture.settled().keySet().containsAll(PLACE));

		fixture.config.set("hideInWilderness", true);
		JsonObject hidden = fixture.settled();
		assertTrue(hidden.toString(), java.util.Collections.disjoint(hidden.keySet(), PLACE));
		assertTrue("the rest still goes", hidden.has("skills"));

		fixture.game.setVarbit(VarbitID.INSIDE_WILDERNESS, 0);
		assertTrue(fixture.settled().keySet().containsAll(PLACE));

		for (WorldType kind : new WorldType[]{WorldType.PVP, WorldType.DEADMAN, WorldType.HIGH_RISK, WorldType.MEMBERS})
		{
			fixture.game.worldTypes(java.util.EnumSet.of(kind));
			assertEquals(kind.name(), kind == WorldType.PVP || kind == WorldType.DEADMAN, !fixture.settled().has("pos"));
		}
		fixture.game.worldTypes(null);
		assertTrue("a client that names no kinds is no PvP world", fixture.settled().has("pos"));
	}

	/**
	 * For a moment after a login or a hop the game's flag reads zero wherever the player is, so a player
	 * who logs in out there would show until it arrives. The place waits for the session to settle.
	 */
	@Test
	public void thePlaceWaitsForTheGameToSayWhereItIs()
	{
		Fixture fixture = new Fixture();
		assertTrue("not for anybody else", fixture.sent().has("pos"));
		fixture.config.set("hideInWilderness", true);
		assertFalse(fixture.sent().has("pos"));
		assertTrue(fixture.settled().has("pos"));
		fixture.quests.onSessionEnded();
		fixture.builder.ended(SessionEnd.HOP);
		assertFalse("nor right after a hop", fixture.sent().has("pos"));
	}

	/** A death out there would show the place after the player has left it, so it stays too; one elsewhere goes. */
	@Test
	public void aDeathInTheWildernessStaysHiddenAfterLeaving()
	{
		Fixture fixture = new Fixture();
		fixture.deaths.onSessionResumed(0L);
		fixture.game.setVarbit(VarbitID.INSIDE_WILDERNESS, 1);
		fixture.deaths.record(new ActorDeath(fixture.game.client().getLocalPlayer()));
		fixture.game.setVarbit(VarbitID.INSIDE_WILDERNESS, 0);
		long now = System.currentTimeMillis() + 1_000L;
		assertTrue("it starts off", fixture.at(now).has("death"));
		fixture.config.set("hideInWilderness", true);
		assertFalse(fixture.at(now).has("death"));

		fixture.deaths.record(new ActorDeath(fixture.game.client().getLocalPlayer()));
		assertTrue("a later one elsewhere", fixture.at(now + 1_000L).has("death"));
		fixture.deaths.onSessionEnded();
		fixture.deaths.record(new ActorDeath(fixture.game.client().getLocalPlayer()));
		assertFalse("one the game could not yet place", fixture.at(now + 1_000L).has("death"));
	}

	private static java.util.List<String> flags(JsonObject sent)
	{
		java.util.List<String> flags = new java.util.ArrayList<>();
		sent.getAsJsonArray("worldFlags").forEach(flag -> flags.add(flag.getAsString()));
		return flags;
	}

	private static java.util.List<String> drops(JsonObject npc)
	{
		java.util.List<String> items = new java.util.ArrayList<>();
		npc.getAsJsonArray("drops").forEach(drop -> items.add(drop.getAsJsonObject().get("item").getAsString()));
		return items;
	}

	private static final class Fixture
	{
		private final HarnessGame game = new HarnessGame();
		private final HarnessStore store = new HarnessStore();
		private final HarnessConfig config = new HarnessConfig(store, "http://localhost");
		private final Gson gson = new Gson();
		private final LootLog lootLog = new LootLog(game.client(), store, gson, LootLog.NotableItems.NONE);
		private final SnapshotBuilder builder;
		private final QuestReader quests;
		private final DeathWatcher deaths;

		private Fixture()
		{
			game.login("Example", 444, 3222, 3218, 0);
			store.set(MapCompanionConfig.KEY_PAIRING_CODE, "ABC234");
			Injector injector = Guice.createInjector(new AbstractModule()
			{
				@Override
				protected void configure()
				{
					bind(Client.class).toInstance(game.client());
					bind(Gson.class).toInstance(gson);
					bind(MapCompanionConfig.class).toInstance(config);
					bind(ConfigStore.class).toInstance(store);
					bind(MemberIdentity.class).toInstance(new MemberIdentity(store));
					bind(LootLog.class).toInstance(lootLog);
					bind(FarmingObserver.class).toInstance(new FarmingObserver(game.client(), store, gson));
					bind(BirdhouseReader.class).toInstance(new BirdhouseReader(key -> null));
				}
			});
			builder = injector.getInstance(SnapshotBuilder.class);
			quests = injector.getInstance(QuestReader.class);
			deaths = injector.getInstance(DeathWatcher.class);
		}

		private JsonObject sent()
		{
			return at(1000L);
		}

		/** What goes once the session has settled, fifteen seconds in. */
		private JsonObject settled()
		{
			quests.onSessionResumed(0L);
			return at(20_000L);
		}

		private JsonObject at(long now)
		{
			return gson.toJsonTree(builder.build(now)).getAsJsonObject();
		}
	}
}
