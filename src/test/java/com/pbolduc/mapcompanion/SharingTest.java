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
import java.lang.reflect.Method;
import java.util.*;
import net.runelite.client.config.*;
import net.runelite.client.events.ProfileChanged;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Connect is the one choice: before it nothing goes out, and after it the group sees everything.
 *
 * <p>Versions before 1.13.0 had a choice for each thing shared. Now
 * connecting to a group of one's own friends is the choice, and the old ones are gone. An update
 * still shares nothing more than a player had: one who shared all of it stays connected, and anyone
 * else presses Connect once.
 */
public class SharingTest
{
	private static final JoinCode CODE = JoinCode.parse("ABC234-K7PQ2M3X");
	private static final String SECRET = "K7PQ2M3XABCDEFGHJKMNPQRSTVWXYZ23";

	/** Connect turns on the box that receives what the group shares, and no other setting. */
	@Test
	public void aFirstConnectTurnsOnGroupInRuneLiteAndNothingElse()
	{
		Fixture fixture = new Fixture();
		assertFalse(fixture.pairing.hasServerConsent());
		assertFalse(fixture.config.showDestination() || fixture.config.showGroupOnWorldMap());

		assertTrue(fixture.connect(true));
		assertTrue(fixture.pairing.hasServerConsent());
		assertEquals(new HashSet<>(Arrays.asList("showDestination", "showGroupOnWorldMap")), fixture.turnedOn);
		assertFalse("a sound or a pop-up is the player's to ask for", fixture.config.notifyMeetups().isEnabled());
		assertFalse("and so is hiding", fixture.config.hideInWilderness());
	}

	/** Another map is asked about by name first, and a No connects nothing. */
	@Test
	public void aCancelledConnectSharesNothing()
	{
		Fixture fixture = new Fixture();
		assertFalse(fixture.connect(false));
		assertTrue(fixture.turnedOn.isEmpty());
		assertFalse(fixture.pairing.hasServerConsent());
	}

	@Test
	public void hidingInTheWildernessFirstIsKeptByConnect()
	{
		Fixture fixture = new Fixture();
		fixture.config.set("hideInWilderness", true);
		assertTrue(fixture.connect(true));
		assertTrue(fixture.config.hideInWilderness());
	}

	/** A map approved already is not asked about again, and a box the player turned off since stays off. */
	@Test
	public void aSecondConnectChangesNoSetting()
	{
		Fixture fixture = new Fixture();
		assertTrue(fixture.connect(true));
		fixture.config.set("showDestination", false);
		fixture.turnedOn.clear();
		assertTrue(Sharing.connect(fixture.pairing, JoinCode.parse("DEF567"), () ->
		{
			fail("an approved map asks nothing");
			return true;
		}, fixture.store));
		assertTrue(fixture.turnedOn.isEmpty());
	}

	/** Every field on under the character's name, as a first Connect of 1.12.0 left it: nothing to do. */
	@Test
	public void aPlayerWhoSharedEverythingStaysConnected()
	{
		for (String name : new String[]{null, "", " Me "})
		{
			Fixture fixture = new Fixture().older();
			fixture.put("nickname", name);
			assertFalse("not before it is settled", fixture.pairing.hasServerConsent());
			fixture.turnedOn.clear();
			Sharing.settle(fixture.pairing, fixture.store);
			assertTrue("name '" + name + "'", fixture.pairing.hasServerConsent());
			assertTrue("and no setting is turned on", fixture.turnedOn.isEmpty());
			Sharing.settle(fixture.pairing, fixture.store);
			assertTrue("nor is it undone by the next start", fixture.pairing.hasServerConsent());
		}
		Fixture before = new Fixture().older();
		Sharing.OLD_SWITCHES.forEach(before.store::unset);
		Sharing.settle(before.pairing, before.store);
		assertTrue("a profile from before the switches", before.pairing.hasServerConsent());
	}

	/** Any one thing kept back, or never offered to them, and nothing more is sent until they press Connect. */
	@Test
	public void aPlayerWhoKeptAnythingBackPressesConnectOnce()
	{
		List<String> keys = new ArrayList<>(Sharing.OLD_CHOICES);
		keys.addAll(Sharing.OLD_SWITCHES);
		keys.add("nickname");
		for (String key : keys)
		{
			for (String value : key.equals("nickname") ? new String[]{"Scout"} : Sharing.OLD_CHOICES.contains(key) ? new String[]{"false", null} : new String[]{"false"})
			{
				Fixture fixture = new Fixture().older();
				fixture.put(key, value);
				Sharing.settle(fixture.pairing, fixture.store);
				String said = key + "=" + value;
				assertFalse(said, fixture.pairing.hasServerConsent());
				assertEquals("the group waits: " + said, "ABC234", fixture.pairing.code());
				assertEquals("Press Connect", ConnectCard.statusWords(true, false, false, null, Health.WAITING, "", null));

				/* The orange button, with nothing in the field, connects to the same group. */
				assertEquals(ConnectCard.OrangePress.JOIN, ConnectCard.orangePress("ABC234", false, ""));
				assertTrue(Sharing.connect(fixture.pairing, JoinCode.parse("ABC234"), () -> true, fixture.store));
				assertTrue(said, fixture.pairing.hasServerConsent());
				Sharing.settle(fixture.pairing, fixture.store);
				assertTrue("the next start leaves it: " + said, fixture.pairing.hasServerConsent());
			}
		}
	}

	/** The old choices, all of them: a key left out of the list would let an update share it unasked. */
	@Test
	public void theOldChoicesAreTheTwentySevenOlderVersionsStored()
	{
		assertEquals(27, new HashSet<>(Sharing.OLD_CHOICES).size());
		for (String key : Arrays.asList("sharePosition", "shareName", "shareDeath", "shareLoot", "shareMilestones", "sharePets",
			"shareCollectionLog", "shareDailies", "shareSeaCharts", "shareSlayer", "shareClue"))
		{
			assertTrue(key, Sharing.OLD_CHOICES.contains(key));
		}
	}

	/** A player whose group waits can still leave it, and the map that issued their key is still told. */
	@Test
	public void leavingAGroupThatWaitsStillTellsItsMap()
	{
		Fixture fixture = new Fixture().older();
		fixture.pairing.rememberSecret(fixture.pairing.serverUrl(), "ABC234", "member-1", SECRET);
		assertFalse(fixture.pairing.hasServerConsent());
		assertEquals(1, fixture.pairing.leave().size());
		assertEquals("", fixture.pairing.code());
	}

	/** RuneLite changes profile without restarting a plugin that is on in both. */
	@Test
	public void changingRuneLiteProfileSettlesTheNewOne() throws Exception
	{
		Fixture fixture = new Fixture().older();
		MapCompanionPlugin plugin = TestLoop.in(new MapCompanionPlugin());
		TestLoop.set(plugin, "config", fixture.config);
		TestLoop.set(plugin, "settings", fixture.store);
		plugin.loop.pairing = fixture.pairing;
		plugin.onProfileChanged(new ProfileChanged());
		assertTrue(fixture.pairing.hasServerConsent());
	}

	/** The first login after the update says so in chat to a player whose group waits, and the news to the others. */
	@Test
	public void theUpdatesChatLineSaysToPressConnect()
	{
		assertEquals(UpdateNotice.CONNECT, UpdateNotice.due(new HarnessStore(), true, true));
		assertEquals(UpdateNotice.LINE, UpdateNotice.due(new HarnessStore(), true, false));
		assertNull(UpdateNotice.due(new HarnessStore(), false, false));
	}

	/** Over Connect: the three parts, that the Wilderness can be hidden, how long news is kept, and the connection. */
	@Test
	public void theTooltipSaysTheRest()
	{
		String tip = Sharing.tip("osrs-map.com");
		for (String said : Arrays.asList("<b>Where you are</b>", "<b>Your account</b>", "<b>Loot and milestones</b>",
			"in the Wilderness and on PvP worlds", "two weeks", "keeps a connection to osrs-map.com open"))
		{
			assertTrue(said + " in " + tip, tip.contains(said));
		}
	}

	/**
	 * RuneLite's page offers nothing the sidebar already does: not the Wilderness box, neither half of
	 * Group in RuneLite. A section with no setting left would still be drawn, empty, so each has one, and
	 * the page opens on the one with twelve: with both closed it was two headings and no setting.
	 */
	@Test
	public void runeLitesPageShowsNoSharingChoiceAndNoDouble() throws Exception
	{
		Set<String> visible = new TreeSet<>(), sections = new HashSet<>(), hidden = new TreeSet<>();
		for (Method method : MapCompanionConfig.class.getDeclaredMethods())
		{
			ConfigItem item = method.getAnnotation(ConfigItem.class);
			if (item != null)
			{
				assertEquals("the warning is the install's alone: " + item.keyName(), "", item.warning());
				assertFalse("no choice per field: " + item.keyName(), Sharing.OLD_CHOICES.contains(item.keyName()));
				(item.hidden() ? hidden : visible).add(item.keyName());
				if (!item.hidden())
				{
					sections.add(item.section());
				}
			}
		}
		assertEquals(new TreeSet<>(Arrays.asList("relayUrl", "showBoatsOnWorldMap", "destinationHintArrow", "drawWithShortestPath",
			"routeHereOnWorldMap", "showStepOnScreen", "outlineStepTeleport", "rerouteHotkey", "followHotkey", "markFarmRunInBank",
			"notifyMeetups", "dropLuckChat", "dropLuckBox")), visible);
		assertTrue("declared, so RuneLite's Reset puts them back",
			hidden.containsAll(Arrays.asList("hideInWilderness", "showDestination", "showGroupOnWorldMap")));
		for (java.lang.reflect.Field field : MapCompanionConfig.class.getDeclaredFields())
		{
			if (field.isAnnotationPresent(ConfigSection.class))
			{
				assertTrue(field.getName() + " has a setting to show", sections.contains(field.get(null)));
				assertEquals(field.getName(), !field.get(null).equals(MapCompanionConfig.clientSection),
					field.getAnnotation(ConfigSection.class).closedByDefault());
			}
		}
	}

	/** A fresh install's settings, with every one turned on recorded. */
	private static final class Fixture
	{
		final HarnessStore store = new HarnessStore();
		final HarnessConfig config = new HarnessConfig(store, MapCompanionConfig.DEFAULT_MAP_URL);
		final Pairing pairing = new Pairing(store, new Gson());
		final Set<String> turnedOn = new LinkedHashSet<>();

		Fixture()
		{
			store.onChanged(key ->
			{
				if (store.on(key)) turnedOn.add(key);
			});
		}

		/** A profile as 1.12.0 kept it, connected and sharing everything, with the approval that version stored. */
		Fixture older()
		{
			assertTrue(connect(true));
			store.set(Pairing.KEY_SERVER_CONSENT, store.get(Pairing.KEY_SERVER_CONSENT).replace("\"2\"", "\"1\""));
			Sharing.OLD_CHOICES.forEach(key -> store.set(key, "true"));
			Sharing.OLD_SWITCHES.forEach(key -> store.set(key, "true"));
			return this;
		}

		void put(String key, String value)
		{
			if (value == null)
			{
				store.unset(key);
			}
			else
			{
				store.set(key, value);
			}
		}

		boolean connect(boolean answer)
		{
			return Sharing.connect(pairing, CODE, () -> answer, store);
		}
	}
}
