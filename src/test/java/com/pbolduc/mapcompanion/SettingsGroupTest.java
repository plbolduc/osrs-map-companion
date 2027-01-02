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
import java.util.List;
import javax.swing.AbstractButton;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * Settings has the group's two rare presses side by side under <i>Your group</i>: its name, for whoever
 * runs it, and the way out. Rename was the last line of Join or switch ▾, where it read as part of
 * <i>A friend's group</i> over it.
 */
public class SettingsGroupTest
{
	private final TestSidebar sidebar = new TestSidebar();

	public SettingsGroupTest() throws Exception
	{
	}

	@Test
	public void renameIsBesideLeaveForWhoeverRunsTheGroup() throws Exception
	{
		refresh();
		assertTrue(words().toString(), words().contains("Your group") && words().contains("Leave group"));
		assertFalse("the map would refuse it", words().contains("Rename group"));

		sidebar.plugin.noteGroupOwner(sidebar.pairing.serverUrl(), sidebar.pairing.code(), true);
		refresh();
		int at = words().indexOf("Your group");
		assertEquals(List.of("Your group", "Rename group", "Leave group"), words().subList(at, at + 3));
	}

	/** Pressed here, it is answered here: the lines the group's own buttons say are on the page behind. */
	@Test
	public void aRenameIsAnsweredUnderTheButton() throws Exception
	{
		/* A group with no secret yet, so the press stops at its first sentence and opens no dialog. */
		assertTrue(sidebar.pairing.connect(JoinCode.parse("DEF567"), () -> true));
		sidebar.plugin.noteGroupOwner(sidebar.pairing.serverUrl(), "DEF567", true);
		refresh();
		SwingUtilities.invokeAndWait(() -> ((AbstractButton) named(settings(), "settings.rename")).doClick());
		refresh();
		assertTrue(words().toString(), words().contains("Log in once while connected, then rename the group."));
	}

	@Test
	public void withNoGroupThereIsNothingAboutOne() throws Exception
	{
		sidebar.pairing.leave();
		refresh();
		assertFalse(words().toString(), words().contains("Your group") || words().contains("Leave group") || words().contains("Rename group"));
	}

	private void refresh() throws Exception
	{
		SwingUtilities.invokeAndWait(() -> settings().refresh(!sidebar.pairing.code().isEmpty()));
	}

	private SettingsPage settings()
	{
		return (SettingsPage) find(sidebar.panel, SettingsPage.class);
	}

	/** What the page shows, a hidden part and everything in it left out. */
	private List<String> words()
	{
		List<String> out = new ArrayList<>();
		collect(settings(), out);
		return out;
	}

	private static void collect(Container in, List<String> out)
	{
		for (Component child : in.getComponents())
		{
			if (!child.isVisible())
			{
				continue;
			}
			if (child instanceof JLabel || child instanceof AbstractButton)
			{
				out.addAll(SidebarWords.words(child));
			}
			else if (child instanceof Container)
			{
				collect((Container) child, out);
			}
		}
	}

	private static Component find(Container in, Class<?> kind)
	{
		for (Component child : in.getComponents())
		{
			Component found = kind.isInstance(child) ? child : child instanceof Container ? find((Container) child, kind) : null;
			if (found != null)
			{
				return found;
			}
		}
		return null;
	}

	private static Component named(Container in, String name)
	{
		for (Component child : in.getComponents())
		{
			Component found = name.equals(child.getName()) ? child : child instanceof Container ? named((Container) child, name) : null;
			if (found != null)
			{
				return found;
			}
		}
		return null;
	}
}
