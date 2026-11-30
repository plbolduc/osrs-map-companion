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
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashSet;
import net.runelite.api.Client;
import net.runelite.api.WorldType;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Notification;
import net.runelite.client.events.ServerNpcLoot;
import net.runelite.client.game.ItemStack;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * Joining and enabling sharing are different choices, at both places a player can make them.
 *
 * <p>The snapshot checks use the real builder against a logged-in, paired harness client.
 * The warning RuneLite requires is the install's, from the Hub manifest; no setting repeats it.
 * Sidebar choices are exercised in SharingControlsTest, including cancellation with sharing already
 * selected.
 */
public class SharingConsentTest
{
	@Test
	public void aPairedFreshInstallSendsOnlyItsMembershipEnvelope()
	{
		Fixture fixture = new Fixture();
		JsonObject sent = fixture.sent();
		assertEquals(new HashSet<>(Arrays.asList("v", "member", "sentAtMs")), sent.keySet());
		assertEquals(new HashSet<>(Arrays.asList("id", "nick")), sent.getAsJsonObject("member").keySet());
		assertEquals("Me", sent.getAsJsonObject("member").get("nick").getAsString());
		assertFalse(fixture.config.showDestination());
		assertFalse(fixture.config.notifyMeetups().isEnabled());
		assertFalse(fixture.config.showGroupOnWorldMap());
	}

	@Test
	public void explicitSharingChoicesSendOnlyTheChosenCharacterFields()
	{
		Fixture fixture = new Fixture();
		fixture.config.set("sharePosition", true);
		fixture.config.set(MapCompanionConfig.KEY_SHARE_NAME, true);
		JsonObject sent = fixture.sent();
		assertEquals(new HashSet<>(Arrays.asList("v", "member", "sentAtMs", "world", "worldFlags", "instanced", "pos")),
			sent.keySet());
		assertEquals("Example", sent.getAsJsonObject("member").get("characterName").getAsString());
		assertEquals(444, sent.get("world").getAsInt());
		assertEquals(3222, sent.getAsJsonObject("pos").get("x").getAsInt());
		assertFalse(sent.has("skills"));
		assertFalse(sent.has("accountType"));
		assertFalse(sent.has("idleMs"));
		assertFalse(sent.has("milestones"));

		fixture.config.set(MapCompanionConfig.KEY_SHARE_NAME, false);
		assertFalse(fixture.sent().getAsJsonObject("member").has("characterName"));
	}

	/**
	 * One choice decides what the group sees. The map lets any nickname but "Me" win over the
	 * character name, so a ticked name sends "Me" whatever the box holds, and an empty box sends
	 * "Me" rather than a placeholder that would read as somebody's chosen name.
	 */
	@Test
	public void theGroupSeesTheCharacterNameOrTheAliasNeverAnAliasOverTheName()
	{
		Fixture fixture = new Fixture();
		fixture.config.nickname("Scout");
		fixture.config.set(MapCompanionConfig.KEY_SHARE_NAME, true);
		JsonObject member = fixture.sent().getAsJsonObject("member");
		assertEquals("Me", member.get("nick").getAsString());
		assertEquals("Example", member.get("characterName").getAsString());

		fixture.config.set(MapCompanionConfig.KEY_SHARE_NAME, false);
		assertEquals("Scout", fixture.sent().getAsJsonObject("member").get("nick").getAsString());

		for (String none : new String[]{"", "   ", " Me "})
		{
			fixture.config.nickname(none);
			assertEquals("'" + none + "'", "Me", fixture.sent().getAsJsonObject("member").get("nick").getAsString());
		}
	}

	/**
	 * Every remote feature starts off, and none asks "Are you sure?" with RuneLite's warning.
	 *
	 * <p>RuneLite asks for its warning "either on the plugin, or on the configuration option", and it
	 * shows the Hub manifest's on Install, so a setting repeating it would ask again about a decision
	 * already made. The warning that is kept is pinned here instead, where its removal from the
	 * submission guide fails a build.
	 *
	 * <p>Chosen by key since sharing became six switches: the 23 fields under the four groups are
	 * settings with no box, still what is sent, and the four switches RuneLite's list shows for them
	 * are settings of their own. Both kinds start off, so the count is the 28 it was and the four
	 * switches. All but one field are read by key and declared nowhere, so they are counted from
	 * {@link SharingFields}, off in a store nothing has written.
	 */
	@Test
	public void everyRemoteFeatureStartsOffAndTheWarningIsTheInstallsAlone() throws Exception
	{
		MapCompanionConfig config = new MapCompanionConfig() {};
		int remoteFeatures = 0;
		java.util.Set<String> declared = new java.util.HashSet<>();
		for (Method method : MapCompanionConfig.class.getDeclaredMethods())
		{
			ConfigItem item = method.getAnnotation(ConfigItem.class);
			if (item != null)
			{
				declared.add(item.keyName());
			}
			/* The meetup reminder is a RuneLite notification setting, off while its enabled flag is. */
			if (item != null && (method.getReturnType() == boolean.class || method.getReturnType() == Notification.class)
				&& (item.keyName().startsWith("share")
				|| method.getName().equals("showDestination") || method.getName().equals("notifyMeetups")
				|| method.getName().equals("showGroupOnWorldMap")))
			{
				Object value = method.invoke(config);
				assertEquals(method.getName(), false, value instanceof Notification ? ((Notification) value).isEnabled() : value);
				assertEquals(method.getName(), "", item.warning());
				remoteFeatures++;
			}
		}
		/* A field under a group RuneLite does not declare is read by key: never written, it is off, and no setting carries a warning for it. */
		HarnessStore fresh = new HarnessStore();
		for (SharingFields.Section section : SharingFields.GROUPS)
		{
			for (SharingFields.Field field : section.fields)
			{
				if (!declared.contains(field.key))
				{
					assertFalse(field.key, field.on(config, fresh));
					remoteFeatures++;
				}
			}
		}
		assertEquals(34, remoteFeatures);

		String guide = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("docs", "plugin-hub-submission.md")),
			java.nio.charset.StandardCharsets.UTF_8);
		java.util.regex.Matcher manifest = java.util.regex.Pattern.compile("(?m)^[ \t]*warning=(.+)$").matcher(guide);
		assertTrue("the Hub manifest in the submission guide carries the install warning", manifest.find());
		assertTrue(manifest.group(1), manifest.group(1).contains("IP address") && manifest.group(1).contains("third-party"));
	}

	/**
	 * Pets ride on Notable drops and levels with Include pet rewards, as their announcements do, so
	 * Observed kills and drops alone sends no pet row, and whether a pet was had is not told. The list
	 * is whole but for the pet, and says so by its fingerprint: taken over the rows less their pets, a
	 * third shape the map agrees on, so it reads the pet alone as not shared. This sent the monster as
	 * not whole, with every untouched row spelled out, until that cost a withheld log three times the
	 * bytes and printed Some drop history is missing under every pet monster. The map's
	 * lib/drop-luck.test.ts pins the same Cerberus fingerprint.
	 */
	@Test
	public void aPetCountGoesOnlyWherePetsAreShared()
	{
		Fixture fixture = new Fixture();
		fixture.config.set("shareLoot", true);
		fixture.game.nameItem(526, "Bones");
		fixture.lootLog.record(new ServerNpcLoot(fixture.game.npc("Cerberus"), Arrays.asList(new ItemStack(526, 1))), null);
		fixture.lootLog.onPetMessage(fixture.game.client().getTickCount());

		JsonObject cerberus = fixture.sent().getAsJsonObject("loot").getAsJsonArray("npcs").get(0).getAsJsonObject();
		assertEquals("Cerberus", cerberus.get("npc").getAsString());
		assertTrue(cerberus.get("dropsComplete").getAsBoolean());
		assertFalse(drops(cerberus).contains("Hellpuppy"));
		assertFalse("an untouched row is the default, as it is with pets shared", drops(cerberus).contains("Eternal crystal"));
		String withheld = cerberus.get("ratedKey").getAsString();
		assertEquals("the fingerprint of Cerberus' rows less the Hellpuppy", "94265e35", withheld);

		fixture.config.set(MapCompanionConfig.KEY_SHARE_MILESTONES, true);
		fixture.config.set(MapCompanionConfig.KEY_SHARE_PETS, true);
		cerberus = fixture.sent().getAsJsonObject("loot").getAsJsonArray("npcs").get(0).getAsJsonObject();
		assertTrue(cerberus.get("dropsComplete").getAsBoolean());
		assertTrue(drops(cerberus).contains("Hellpuppy"));
		assertFalse(drops(cerberus).contains("Eternal crystal"));
		assertEquals("with the pet, the whole table's fingerprint", "daa8be3c", cerberus.get("ratedKey").getAsString());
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
		fixture.config.set("sharePosition", true);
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

		private Fixture()
		{
			game.login("Example", 444, 3222, 3218, 0);
			store.set(MapCompanionConfig.KEY_PAIRING_CODE, "ABC234");
			builder = Guice.createInjector(new AbstractModule()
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
			}).getInstance(SnapshotBuilder.class);
		}

		private JsonObject sent()
		{
			return gson.toJsonTree(builder.build(1000L)).getAsJsonObject();
		}
	}
}
