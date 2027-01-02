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
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Connect is the one choice: before it nothing goes out, and after it the group sees everything.
 *
 * <p>Versions before 1.13.0 had a choice for each thing shared. Now
 * connecting to a group of one's own friends is the choice, and the old ones are gone. An update
 * still shares nothing a player had not agreed to: after one from such a version they press Connect once.
 */
public class SharingTest
{
	private static final JoinCode CODE = JoinCode.parse("ABC234-K7PQ2M3X");
	private static final String SECRET = "K7PQ2M3XABCDEFGHJKMNPQRSTVWXYZ23";

	/** Connect changes no setting: what the group sends shows because the player is connected. */
	@Test
	public void connectTurnsNoSettingOn()
	{
		Fixture fixture = new Fixture();
		assertFalse(fixture.pairing.hasServerConsent());
		assertTrue(fixture.connect(true));
		assertTrue(fixture.pairing.hasServerConsent());
		assertEquals(Collections.emptySet(), fixture.turnedOn);
		assertFalse("a sound or a pop-up is the player's to ask for", fixture.config.notifyMeetups().isEnabled());
		assertFalse("and so is hiding", fixture.config.hideInWilderness());
	}

	/** A map approved already is not asked about again. */
	@Test
	public void aSecondConnectAsksNothing()
	{
		Fixture fixture = new Fixture();
		assertTrue(fixture.connect(true));
		assertTrue(fixture.pairing.connect(JoinCode.parse("DEF567"), () ->
		{
			fail("an approved map asks nothing");
			return true;
		}));
	}

	/**
	 * A Connect pressed before 1.13.0 was for the choices that version had, whatever they were, even all
	 * of them. So nothing is sent until the player presses it once more, and then it holds.
	 */
	@Test
	public void aConnectFromBeforeThatVersionIsPressedOnceMore()
	{
		for (String shared : new String[]{"true", "false", null})
		{
			Fixture fixture = new Fixture().older();
			fixture.put("sharePosition", shared);
			assertFalse(fixture.pairing.hasServerConsent());
			assertNull("so nothing can be signed for the map", fixture.pairing.signed("member-1"));
			assertEquals("their group waits", "ABC234", fixture.pairing.code());
			assertEquals("Press Connect", ConnectCard.statusWords(true, false, false, null, Health.WAITING, "", null));

			/* The orange button, with nothing in the field, connects to the same group: OrangePressTest presses it. */
			assertTrue(fixture.pairing.connect(JoinCode.parse("ABC234"), () -> true));
			assertTrue(fixture.pairing.hasServerConsent());
			assertTrue("the next start leaves it", new Pairing(fixture.store, new Gson()).hasServerConsent());
		}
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
	 * RuneLite's page offers nothing the sidebar already does, the Wilderness box, and nothing nobody but
	 * the map's developer changes, its address. Everything left is under one heading, which is open.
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
				assertFalse("no choice per field: " + item.keyName(), item.keyName().startsWith("share"));
				(item.hidden() ? hidden : visible).add(item.keyName());
				if (!item.hidden())
				{
					sections.add(item.section());
				}
			}
		}
		assertEquals(new TreeSet<>(Arrays.asList("showBoatsOnWorldMap", "destinationHintArrow", "drawWithShortestPath",
			"routeHereOnWorldMap", "showStepOnScreen", "outlineStepTeleport", "rerouteHotkey", "followHotkey", "markFarmRunInBank",
			"notifyMeetups", "dropLuckChat", "dropLuckBox")), visible);
		assertTrue("declared, so RuneLite's Reset puts them back",
			hidden.containsAll(Arrays.asList("hideInWilderness", "relayUrl")));
		assertEquals(Collections.singleton(MapCompanionConfig.clientSection), sections);
		for (java.lang.reflect.Field field : MapCompanionConfig.class.getDeclaredFields())
		{
			if (field.isAnnotationPresent(ConfigSection.class))
			{
				assertTrue(field.getName() + " has a setting to show", sections.contains(field.get(null)));
				assertFalse(field.getName(), field.getAnnotation(ConfigSection.class).closedByDefault());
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

		/** A profile as 1.12.0 kept it, connected, with the approval that version stored. */
		Fixture older()
		{
			assertTrue(connect(true));
			store.set(Pairing.KEY_SERVER_CONSENT, store.get(Pairing.KEY_SERVER_CONSENT).replace("\"2\"", "\"1\""));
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
			return pairing.connect(CODE, () -> answer);
		}
	}
}
