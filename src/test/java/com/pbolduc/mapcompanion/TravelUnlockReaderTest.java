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

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;
import static org.junit.Assert.*;

/** Login zeroes and unrecognised encodings must never withdraw a route. */
public class TravelUnlockReaderTest
{
	@Test
	public void settlesEachSessionAndReadsOnlyKnownValues()
	{
		Map<Integer, Integer> bits = new HashMap<>();
		bits.put(11175, 0);
		bits.put(11176, 1);
		bits.put(11177, 9);
		bits.put(2187, 4);
		Client client = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[] {Client.class},
			(proxy, method, args) ->
			{
				if (method.getName().equals("getVarbitValue"))
				{
					Integer value = bits.get((Integer) args[0]);
					if (value == null) throw new IllegalStateException("unreadable");
					return value;
				}
				if (method.getName().equals("getVarpValue")) return 256;
				throw new UnsupportedOperationException(method.getName());
			});
		TravelUnlockReader reader = new TravelUnlockReader(client);
		assertNull(reader.read(100_000));
		reader.onSessionResumed(100_000);
		assertNull(reader.house(114_999));
		reader.onSessionResumed(114_000); // Zone loading must not restart the clock.
		Map<String, Boolean> states = reader.read(115_000);
		assertEquals(Boolean.FALSE, states.get("ates-darkfrost"));
		assertEquals(Boolean.TRUE, states.get("ates-twilight-temple"));
		assertFalse(states.containsKey("ates-ralos-rise"));
		assertFalse(states.containsKey("ates-kastori"));
		assertEquals(Boolean.TRUE, states.get("quetzal-fortis-colosseum"));
		assertEquals(Boolean.FALSE, states.get("quetzal-kastori"));
		assertEquals("rellekka", reader.house(115_000));
		reader.onSessionEnded();
		assertNull(reader.read(200_000));
		reader.onSessionResumed(200_000);
		assertNull(reader.read(214_999));
		assertNotNull(reader.read(215_000));
	}

	/** Showing a fire cape and sacrificing one both keep the inner city open; a value past them says nothing. */
	@Test
	public void readsTheInnerCityOpenFromEitherWayOfShowingAFireCape()
	{
		for (int[] c : new int[][] {{0, 0}, {1, 1}, {2, 1}, {3, -1}})
		{
			Map<Integer, Integer> bits = new HashMap<>();
			bits.put(TravelUnlockReader.MOR_UL_REK_ACCESS_VARBIT, c[0]);
			Client client = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[] {Client.class},
				(proxy, method, args) ->
				{
					if (method.getName().equals("getVarbitValue"))
					{
						Integer value = bits.get((Integer) args[0]);
						if (value == null) throw new IllegalStateException("unreadable");
						return value;
					}
					if (method.getName().equals("getVarpValue")) return 0;
					throw new UnsupportedOperationException(method.getName());
				});
			TravelUnlockReader reader = new TravelUnlockReader(client);
			reader.onSessionResumed(0);
			Map<String, Boolean> states = reader.read(60_000);
			if (c[1] < 0) assertFalse(String.valueOf(c[0]), states.containsKey("mor-ul-rek-inner-city"));
			else assertEquals(String.valueOf(c[0]), c[1] == 1, states.get("mor-ul-rek-inner-city"));
		}
	}

	/** One visit must never open the other charter stop, the fairy ring or the tree. */
	@Test
	public void eachVisitChangesOnlyItsOwnRouteAfterTheAccountSettles()
	{
		HarnessGame game = new HarnessGame();
		TravelUnlockReader reader = new TravelUnlockReader(game.client());
		int[] bits = {VarbitID.PORT_ROBERTS_VISITED, VarbitID.DEEPFIN_POINT_VISITED,
			VarbitID.GRIMSTONE_VISITED, VarbitID.LAGUNA_AURORAE_VISITED};
		String[] keys = {"visited-port-roberts", "visited-deepfin-point", "visited-grimstone", "visited-laguna-aurorae"};
		reader.onSessionResumed(0);
		assertNull(reader.read(1_000));
		for (int current = 0; current < bits.length; current++)
		{
			for (int i = 0; i < bits.length; i++)
			{
				game.setVarbit(bits[i], i == current ? 1 : 0);
			}
			Map<String, Boolean> read = reader.read(60_000);
			for (int i = 0; i < bits.length; i++)
			{
				assertEquals(keys[i], i == current, read.get(keys[i]));
			}
			game.setVarbit(bits[current], 2);
			assertFalse("an unknown value cannot lock or open a route", reader.read(60_000).containsKey(keys[current]));
		}
	}

	/** One boss's tablet must never open another boss's landing on the ring of shadows. */
	@Test
	public void eachTabletOpensOnlyItsOwnRingOfShadowsLanding()
	{
		HarnessGame game = new HarnessGame();
		TravelUnlockReader reader = new TravelUnlockReader(game.client());
		int[] bits = {VarbitID.DT2_LASSAR_TELEPORT, VarbitID.DT2_STRANGLEWOOD_TELEPORT,
			VarbitID.DT2_SCAR_TELEPORT, VarbitID.DT2_GHORROCK_TELEPORT};
		String[] keys = {"ring-of-shadows-lassar", "ring-of-shadows-stranglewood", "ring-of-shadows-scar",
			"ring-of-shadows-ghorrock"};
		reader.onSessionResumed(0);
		assertNull(reader.read(1_000));
		for (int current = 0; current < bits.length; current++)
		{
			for (int i = 0; i < bits.length; i++)
			{
				game.setVarbit(bits[i], i == current ? 1 : 0);
			}
			Map<String, Boolean> read = reader.read(60_000);
			for (int i = 0; i < bits.length; i++)
			{
				assertEquals(keys[i], i == current, read.get(keys[i]));
			}
		}
	}

	@Test
	public void houseNumbersFollowTheGameRatherThanTheSettingsMenuOrder()
	{
		assertEquals("rellekka", TravelUnlockReader.houseFrom(4));
		assertEquals("hosidius", TravelUnlockReader.houseFrom(7));
		assertEquals("aldarin", TravelUnlockReader.houseFrom(9));
		assertNull(TravelUnlockReader.houseFrom(0));
		assertNull(TravelUnlockReader.houseFrom(10));
		assertNull(TravelUnlockReader.houseFrom(-1));
	}
}
