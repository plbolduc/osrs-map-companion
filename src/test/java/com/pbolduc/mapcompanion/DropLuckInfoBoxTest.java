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
import java.awt.Color;
import java.util.Collections;
import net.runelite.client.events.ServerNpcLoot;
import net.runelite.client.game.ItemStack;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** The box over the game speaks only about a monster with odds, and in four characters. */
public class DropLuckInfoBoxTest
{
	private final HarnessGame game = new HarnessGame();
	private final LootLog log = new LootLog(game.client(), new HarnessStore(), new Gson(), LootLog.NotableItems.NONE);

	public DropLuckInfoBoxTest()
	{
		game.login("Example", 444, 3222, 3218, 0);
		game.nameItem(995, "Coins");
		game.nameItem(4151, "Abyssal whip");
	}

	private void kills(String npc, int n)
	{
		for (int i = 0; i < n; i++)
		{
			log.record(new ServerNpcLoot(game.npc(npc), Collections.singletonList(new ItemStack(995, 1))), null);
		}
	}

	private DropLuckInfoBox.Glance glance(String npc)
	{
		return DropLuckInfoBox.glance(DropLuckView.find(log.monsters(), npc), log.pin());
	}

	@Test
	public void aMonsterWithOddsShowsTheWaitOnItsLeadDrop()
	{
		kills("Abyssal demon", 40);
		DropLuckInfoBox.Glance glance = glance("Abyssal demon");
		assertNotNull(glance);
		assertEquals("40", glance.text);
		assertEquals("early in a 1 in 512 wait is no colour", Color.WHITE, glance.color);
		assertTrue(glance.tooltip, glance.tooltip.startsWith("Abyssal demon</br>Abyssal whip: 40 kills so far</br>"));
	}

	@Test
	public void aLongWaitIsColouredAsTheCardColoursIt()
	{
		kills("Abyssal demon", 2000);
		assertEquals(DropLuckPanel.VERY_DRY, glance("Abyssal demon").color);
		assertEquals("2k", glance("Abyssal demon").text);
	}

	/**
	 * A count with no odds behind it is noise, so a monster whose only drop is a collection item
	 * with no rate gets no box, and nor does no monster at all.
	 */
	@Test
	public void aMonsterWithoutOddsGetsNoBox()
	{
		game.nameItem(90_001, "Strange trinket");
		LootLog.NotableItems trinket = new LootLog.NotableItems()
		{
			@Override
			public boolean ready()
			{
				return true;
			}

			@Override
			public boolean notable(int itemId)
			{
				return itemId == 90_001;
			}
		};
		LootLog collections = new LootLog(game.client(), new HarnessStore(), new Gson(), trinket);
		collections.record(new ServerNpcLoot(game.npc("Man"), Collections.singletonList(new ItemStack(90_001, 1))), null);
		LootLog.Monster man = DropLuckView.find(collections.monsters(), "Man");
		assertNotNull("the trinket is counted", man);
		assertNull(DropLuckInfoBox.glance(man, null));
		assertNull(DropLuckInfoBox.glance(null, null));
	}

	@Test
	public void countsFitInFourCharacters()
	{
		assertEquals("999", DropLuckInfoBox.compact(999));
		assertEquals("1k", DropLuckInfoBox.compact(1000));
		assertEquals("1.2k", DropLuckInfoBox.compact(1250));
		assertEquals("12k", DropLuckInfoBox.compact(12_345));
	}
}
