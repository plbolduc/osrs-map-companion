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
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;

public class GardenChoicesTest
{
	@Test
	public void aLateReplyCannotUndoAClickOrWriteToAnotherCharacter()
	{
		ConfigStore profile = new HarnessStore();
		GardenChoices.choose(profile, true, true);
		GardenChoices first = GardenChoices.read(profile);
		first.spiritTree = 100;
		GardenChoices.choose(profile, true, false);
		GardenChoices.adopt(profile, "other", first);
		assertEquals(0, GardenChoices.read(profile).spiritTree);
		GardenChoices.adopt(profile, profile.scopeKey(), first);
		GardenChoices saved = GardenChoices.read(profile);
		assertTrue(saved.fairyRing < 0);
		assertEquals(100, saved.spiritTree);
	}

	/**
	 * The line under the two boxes is for a player who has not connected; Connect syncs them.
	 */
	@Test
	public void theHintNamesThePressThatSyncsTheBoxes() throws Exception
	{
		TestSidebar sidebar = new TestSidebar();
		SwingUtilities.invokeAndWait(() ->
		{
			JLabel hint = (JLabel) named(sidebar.panel, "settings.gardenHint");
			sidebar.panel.act(MapCompanionPanel.Act.FOLLOW);
			assertFalse("synced needs no line", hint.isVisible());

			String approved = sidebar.store.get(Pairing.KEY_SERVER_CONSENT);
			sidebar.store.unset(Pairing.KEY_SERVER_CONSENT);
			sidebar.panel.act(MapCompanionPanel.Act.FOLLOW);
			assertEquals("Connect to sync these with your map.", words(hint));
			sidebar.store.set(Pairing.KEY_SERVER_CONSENT, approved);
			sidebar.panel.act(MapCompanionPanel.Act.FOLLOW);
			assertFalse("synced needs no line", hint.isVisible());
		});
	}

	private static Component named(Container parent, String name)
	{
		for (Component child : parent.getComponents())
		{
			Component found = name.equals(child.getName()) ? child : child instanceof Container ? named((Container) child, name) : null;
			if (found != null)
			{
				return found;
			}
		}
		return null;
	}

	private static String words(JLabel label)
	{
		return label.isVisible() ? label.getText().replaceAll("<[^>]+>", "").trim() : "";
	}
}
