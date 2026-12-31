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

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import net.runelite.api.GameState;
import net.runelite.api.events.GameStateChanged;
import net.runelite.client.events.ServerNpcLoot;
import net.runelite.client.game.ItemStack;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * What Home shows a player with nothing going on: every card there is, each with a line saying what
 * fills it. Port tasks and Drop luck were hidden until they had something, so a player who had not
 * sailed or killed anything yet could not know they were there.
 */
public class SidebarHomeTest
{
	private static final String NO_KILLS = "Kill a monster and your drop luck shows here.";
	private final TestSidebar sidebar = new TestSidebar();
	private final LootLog log = sidebar.injector.getInstance(LootLog.class);

	public SidebarHomeTest() throws Exception
	{
		log.onTick(1, 0, 0);
	}

	/** The labels a player sees after a refresh, leaving out whatever is hidden or sits in something hidden. */
	private List<String> seen() throws Exception
	{
		/* Opening the sidebar queues its refresh, so the words are read after it has run. */
		SwingUtilities.invokeAndWait(sidebar.panel::onActivate);
		SwingUtilities.invokeAndWait(sidebar.panel::onDeactivate);
		TestSidebar.settle();
		List<String> out = new ArrayList<>();
		SwingUtilities.invokeAndWait(() -> collect(sidebar.panel, out));
		return out;
	}

	private static void collect(Component at, List<String> out)
	{
		if (!at.isVisible())
		{
			return;
		}
		if (at instanceof JLabel && ((JLabel) at).getText() != null)
		{
			out.add(SidebarWords.plain(((JLabel) at).getText()));
		}
		if (at instanceof Container)
		{
			for (Component child : ((Container) at).getComponents())
			{
				collect(child, out);
			}
		}
	}

	@Test
	public void everyCardIsThereBeforeItHasAnything() throws Exception
	{
		List<String> seen = seen();
		assertTrue(seen.toString(), seen.containsAll(Arrays.asList("Farm run", "Slayer",
			"Port tasks", "Your port tasks appear here once the game has settled.", "Drop luck", NO_KILLS)));
	}

	@Test
	public void aKillTakesThePlaceOfTheLine() throws Exception
	{
		sidebar.game.nameItem(995, "Coins");
		log.record(new ServerNpcLoot(sidebar.game.npc("Goblin"), Arrays.asList(new ItemStack(995, 1))), null);
		List<String> seen = seen();
		assertFalse(seen.toString(), seen.contains(NO_KILLS));
		assertTrue(seen.toString(), seen.contains("Goblin"));
	}

	/** With no character there is no log to be empty, so nothing is said about one. */
	@Test
	public void theLoginScreenDoesNotAskForAKill() throws Exception
	{
		GameStateChanged event = new GameStateChanged();
		event.setGameState(GameState.LOGIN_SCREEN);
		sidebar.plugin.onGameStateChanged(event);
		List<String> seen = seen();
		assertTrue(seen.toString(), seen.contains("Logged out"));
		assertFalse(seen.toString(), seen.contains(NO_KILLS));
	}
}
