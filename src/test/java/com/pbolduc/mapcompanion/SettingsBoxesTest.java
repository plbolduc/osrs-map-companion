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
import java.awt.Component;
import java.awt.Container;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Notification;
import org.junit.Test;
import static org.junit.Assert.*;

/** Choices select data without dialogs; Connect alone grants network approval for the server. */
public class SettingsBoxesTest
{
	/**
	 * One box over what is shared, where the player is in the Wilderness, and this client's eight rows. It
	 * was 34 boxes while each field had one, then two over the position.
	 */
	@Test
	public void drawingThePageWritesNothingAndEverySettingIsUnderABox() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			HarnessStore store = new HarnessStore();
			HarnessConfig config = new HarnessConfig(store, MapCompanionConfig.DEFAULT_MAP_URL);
			SettingsBoxes controls = new SettingsBoxes(config, store, new Pairing(store, new Gson()), () -> true);
			Set<String> actual = new HashSet<>();
			collect(controls, actual);
			Set<String> under = new HashSet<>();
			for (Method method : MapCompanionConfig.class.getDeclaredMethods())
			{
				ConfigItem item = method.getAnnotation(ConfigItem.class);
				if (item == null || method.getReturnType() != boolean.class && method.getReturnType() != Notification.class) continue;
				JCheckBox box = covering(controls, item.keyName());
				/* Hidden Slayer list and ranking preferences are owned by their own cards. */
				assertEquals(item.keyName(), !Arrays.asList("slayerHideWilderness", "preferCarried").contains(item.keyName()), box != null);
				if (box != null) under.add(box.getName());
				assertNull("opening settings cannot write " + item.keyName(), store.get(item.keyName()));
			}
			assertEquals(actual, under);
			assertEquals(9, actual.size());
			assertAllAtDefaults(controls);
		});
	}

	/** Over the box: that nobody sees anything yet, or what the group sees, with the rest in its tooltip. */
	@Test
	public void thePageSaysWhatTheGroupSees() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			HarnessStore store = new HarnessStore();
			HarnessConfig config = new HarnessConfig(store, MapCompanionConfig.DEFAULT_MAP_URL);
			Pairing pairing = new Pairing(store, new Gson());
			SettingsBoxes controls = new SettingsBoxes(config, store, pairing, () -> true);
			javax.swing.JLabel shares = (javax.swing.JLabel) named(controls, "sharing.shares");
			assertEquals("Nothing yet. Connect starts sharing with your group.", plain(shares));
			assertTrue(pairing.connect(JoinCode.parse("ABC234"), () -> true));
			controls.refresh();
			assertEquals("Your group sees your name, location, levels, quests, tasks, kills and drops.", plain(shares));
			assertTrue(shares.getToolTipText().contains("Your group sees:"));
			assertNotNull(find(controls, "hideInWilderness"));
		});
	}

	/** Each of this client's settings, named one by one so that a row that leaves one out is seen. */
	private static final List<SettingsFields.Field> CLIENT = Arrays.asList(SettingsFields.DESTINATIONS,
		SettingsFields.GROUP_ON_WORLD_MAP, SettingsFields.BOATS_ON_WORLD_MAP, SettingsFields.HINT_ARROW, SettingsFields.STEP_ON_SCREEN,
		SettingsFields.STEP_TELEPORT, SettingsFields.SHORTEST_PATH, SettingsFields.ROUTE_HERE, SettingsFields.NOTIFY_MEETUPS,
		SettingsFields.DROP_LUCK_CHAT, SettingsFields.DROP_LUCK_BOX, SettingsFields.BANK_MARKS);

	/** The sidebar's rows hold every one of this client's settings, each under one box. */
	@Test
	public void eachClientSettingIsUnderOneRow()
	{
		List<SettingsFields.Field> rowed = new ArrayList<>();
		SettingsFields.CLIENT_ROWS.forEach(rowed::addAll);
		assertEquals(new HashSet<>(CLIENT), new HashSet<>(rowed));
		assertEquals(CLIENT.size(), rowed.size());
	}

	/**
	 * One name for each of this client's settings: RuneLite's page calls each what the sidebar does,
	 * under the section the sidebar's heading is named after. The two halves of Group in RuneLite are
	 * hidden there, since one box here covers both.
	 */
	@Test
	public void eachClientSettingHasOneNameAndItsBoxesAreAlwaysShown() throws Exception
	{
		for (SettingsFields.Field field : CLIENT)
		{
			ConfigItem item = null;
			for (Method method : MapCompanionConfig.class.getDeclaredMethods())
			{
				ConfigItem candidate = method.getAnnotation(ConfigItem.class);
				if (candidate != null && candidate.keyName().equals(field.key)) item = candidate;
			}
			assertNotNull(field.key, item);
			assertEquals(field.key, field.label, item.name());
			boolean half = field == SettingsFields.DESTINATIONS || field == SettingsFields.GROUP_ON_WORLD_MAP;
			assertEquals(field.key, half, item.hidden());
			assertEquals(field.key, half ? "" : MapCompanionConfig.clientSection, item.section());
		}
		assertEquals(SettingsBoxes.CLIENT_TITLE, MapCompanionConfig.class.getField("clientSection")
			.getAnnotation(net.runelite.client.config.ConfigSection.class).name());
		SwingUtilities.invokeAndWait(() ->
		{
			HarnessStore store = new HarnessStore();
			SettingsBoxes controls = new SettingsBoxes(new HarnessConfig(store, MapCompanionConfig.DEFAULT_MAP_URL), store, new Pairing(store, new Gson()), () -> true);
			assertTrue("always open", find(controls, "showDestination").getParent().isVisible());
			assertNull("no fold to open", buttonWithText(controls, "▸ " + SettingsBoxes.CLIENT_TITLE));
			assertTrue(SidebarWords.words(controls).contains(SettingsBoxes.CLIENT_TITLE));
		});
	}

	/**
	 * A row over several settings says each one's line. It said the first's alone, so the tooltip of
	 * Boats and Route here ended "Nothing leaves this computer", which is true of the boats only.
	 */
	@Test
	public void eachBoxsTooltipNamesEveryFieldItIsOver() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			HarnessStore store = new HarnessStore();
			HarnessConfig config = new HarnessConfig(store, MapCompanionConfig.DEFAULT_MAP_URL);
			SettingsBoxes controls = new SettingsBoxes(config, store, new Pairing(store, new Gson()), () -> true);
			for (List<SettingsFields.Field> row : SettingsFields.CLIENT_ROWS)
			{
				String tip = find(controls, row.get(0).key).getToolTipText();
				for (SettingsFields.Field field : row)
				{
					assertTrue(field.key + " in its row's tooltip", tip.contains(field.detail));
				}
			}
			String boats = find(controls, "showBoatsOnWorldMap").getToolTipText();
			assertTrue(boats, boats.contains("Nothing leaves this computer.<br><b>Route here on the world map</b>:")
				&& boats.contains("A press sends that spot and where you stand, as Route does."));
		});
	}

	private static String plain(javax.swing.JLabel label)
	{
		return label.isVisible() ? label.getText().replaceAll("<[^>]+>", "").trim() : "";
	}

	/**
	 * This client's settings were eleven boxes in a row, in no order, under a fold named "In RuneLite"
	 * that did not say how it differed from the sharing above it. They are eight rows in three groups
	 * under "In your game", a heading that already says they change only the game. A row over several
	 * settings is on while all of them are and writes them all on a press; partly on, it draws a
	 * dash, so nothing changes for anyone until they press. A press then turns the
	 * row on, since it only draws here, but for Group in RuneLite: this asserted the same of it, and
	 * either half of it holds a connection open, so a press closes it. Shortest Path's row is drawn
	 * only with that plugin installed.
	 */
	@Test
	public void aRowOfThisClientsSettingsWritesAllOfThemAndSaysWhenOnlyPartIsOn() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			HarnessStore store = new HarnessStore();
			HarnessConfig config = new HarnessConfig(store, MapCompanionConfig.DEFAULT_MAP_URL);
			boolean[] installed = {false};
			SettingsBoxes controls = new SettingsBoxes(config, store, new Pairing(store, new Gson()), () -> installed[0]);
			JCheckBox group = find(controls, "showDestination");
			assertNull("no box of its own for a setting under a row", find(controls, "showGroupOnWorldMap"));
			assertFalse(group.isSelected());

			store.set("showDestination", "true");
			controls.refresh();
			assertFalse("partly on is not on", group.isSelected());
			assertEquals("and says so with the dash", "indeterminate", group.getClientProperty("JButton.selectedState"));

			group.doClick();
			assertFalse("a press closes the connection", config.showDestination() || config.showGroupOnWorldMap());
			assertFalse(group.isSelected());
			assertNull(group.getClientProperty("JButton.selectedState"));
			group.doClick();
			assertTrue("and opens it from an empty box", config.showDestination() && config.showGroupOnWorldMap());
			assertTrue(group.isSelected());

			JCheckBox step = find(controls, "showStepOnScreen");
			assertTrue(step.isSelected());
			step.doClick();
			assertFalse(config.showStepOnScreen());
			assertFalse("the step's teleport outlined goes with its box", config.outlineStepTeleport());
			assertFalse("and a run's in the bank", config.markFarmRunInBank());
			config.set("markFarmRunInBank", true);
			controls.refresh();
			assertEquals("indeterminate", step.getClientProperty("JButton.selectedState"));
			step.doClick();
			assertTrue("a row that only draws here turns on from its dash", config.showStepOnScreen() && config.outlineStepTeleport());

			JCheckBox paths = find(controls, MapCompanionConfig.KEY_SHORTEST_PATH);
			assertFalse("no row for a plugin that is not installed", paths.isVisible());
			installed[0] = true;
			controls.refresh();
			assertTrue(paths.isVisible());

			java.util.List<String> words = SidebarWords.words(controls);
			assertFalse("one plain list, with no headings over its rows", words.contains("With your group") || words.contains("Following a route") || words.contains("Extras"));
			assertFalse("the heading says it; no line under it repeats it",
				words.contains("Only what you see on your own screen. Nothing here shares anything about you."));
		});
	}

	/** A box saves its settings without a dialog, and never stands in for Connect. */
	@Test
	public void everySidebarChoiceSavesWithoutADialogButCannotApproveTheServer() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			HarnessStore store = new HarnessStore();
			HarnessConfig config = new HarnessConfig(store, MapCompanionConfig.DEFAULT_MAP_URL);
			Pairing pairing = new Pairing(store, new Gson());
			pairing.join(JoinCode.parse("ABC234-K7PQ2M3X"), pairing.serverUrl());
			SettingsBoxes controls = new SettingsBoxes(config, store, pairing, () -> true);
			Set<String> boxes = new HashSet<>();
			collect(controls, boxes);
			for (String key : boxes)
			{
				JCheckBox box = find(controls, key);
				boolean flipped = !box.isSelected();
				box.doClick();
				controls.refresh();
				assertEquals(key, flipped, box.isSelected());
				assertEquals(Boolean.toString(flipped), store.get(key));
				assertFalse("choosing is not permission to connect", pairing.hasServerConsent());
			}
			assertNull(store.get(Pairing.KEY_SERVER_CONSENT));
		});
	}

	/**
	 * The meetup box writes a RuneLite notification setting as one, through the store that knows how
	 * (see {@link NotificationChoice}), and never as the word a plain box writes, which RuneLite reads
	 * as on with its own defaults: held while the game is focused, and so heard by nobody playing.
	 */
	@Test
	public void theMeetupBoxIsWrittenAsANotification() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			HarnessStore held = new HarnessStore();
			HarnessConfig config = new HarnessConfig(held, MapCompanionConfig.DEFAULT_MAP_URL);
			java.util.List<String> chosen = new java.util.ArrayList<>();
			ConfigStore store = new ConfigStore()
			{
				@Override
				public String get(String key)
				{
					return held.get(key);
				}

				@Override
				public void set(String key, String value)
				{
					fail("never the word a plain box writes: " + key);
				}

				@Override
				public void unset(String key)
				{
					held.unset(key);
				}

				@Override
				public void chooseNotification(String key, boolean on)
				{
					chosen.add(key + "=" + on);
					config.set(key, on);
				}
			};
			SettingsBoxes controls = new SettingsBoxes(config, store, new Pairing(store, new Gson()), () -> true);
			JCheckBox box = find(controls, "notifyMeetups");
			assertFalse(box.isSelected());
			box.doClick();
			assertEquals(java.util.Collections.singletonList("notifyMeetups=true"), chosen);
			assertTrue(box.isSelected());
			assertTrue(config.notifyMeetups().isEnabled());
			box.doClick();
			assertFalse(box.isSelected());
			assertEquals(java.util.Arrays.asList("notifyMeetups=true", "notifyMeetups=false"), chosen);
		});
	}

	private static void collect(Container parent, Set<String> keys)
	{
		for (Component child : parent.getComponents())
		{
			if (child instanceof JCheckBox)
			{
				String key = child.getName();
				assertTrue("one checkbox per setting", keys.add(key));
				assertEquals(key, isConfigKey(key) && defaultOf(key), ((JCheckBox) child).isSelected());
			}
			else if (child instanceof Container) collect((Container) child, keys);
		}
	}

	private static Component named(Container parent, String name)
	{
		for (Component child : parent.getComponents())
		{
			if (name.equals(child.getName())) return child;
			if (child instanceof Container)
			{
				Component found = named((Container) child, name);
				if (found != null) return found;
			}
		}
		return null;
	}

	private static JButton buttonWithText(Container parent, String text)
	{
		for (Component child : parent.getComponents())
		{
			if (child instanceof JButton && text.equals(((JButton) child).getText())) return (JButton) child;
			if (child instanceof Container)
			{
				JButton found = buttonWithText((Container) child, text);
				if (found != null) return found;
			}
		}
		return null;
	}

	/** Every choice as a fresh install has it: data choices off, the client's own as they ship. */
	private static void assertAllAtDefaults(Container parent)
	{
		for (Component child : parent.getComponents())
		{
			if (child instanceof JCheckBox)
			{
				String key = child.getName();
				assertEquals(key, key != null && isConfigKey(key) && defaultOf(key), ((JCheckBox) child).isSelected());
			}
			else if (child instanceof Container) assertAllAtDefaults((Container) child);
		}
	}

	private static boolean isConfigKey(String key)
	{
		for (Method method : MapCompanionConfig.class.getDeclaredMethods())
		{
			ConfigItem item = method.getAnnotation(ConfigItem.class);
			if (item != null && item.keyName().equals(key)) return true;
		}
		return false;
	}

	/** What an untouched install reads for a boolean choice, or for a notification's enabled flag. */
	private static boolean defaultOf(String key)
	{
		HarnessConfig fresh = new HarnessConfig(new HarnessStore(), MapCompanionConfig.DEFAULT_MAP_URL);
		for (Method method : MapCompanionConfig.class.getDeclaredMethods())
		{
			ConfigItem item = method.getAnnotation(ConfigItem.class);
			if (item == null || !item.keyName().equals(key)) continue;
			try
			{
				Object value = method.invoke(fresh);
				return value instanceof Notification ? ((Notification) value).isEnabled() : (Boolean) value;
			}
			catch (ReflectiveOperationException e)
			{
				throw new AssertionError(e);
			}
		}
		throw new AssertionError("no setting " + key);
	}

	/** The box a setting is under: its own, or its row's, which writes it with the settings it answers with. */
	private static JCheckBox covering(Container parent, String key)
	{
		for (java.util.List<SettingsFields.Field> row : SettingsFields.CLIENT_ROWS)
		{
			for (SettingsFields.Field field : row)
			{
				if (field.key.equals(key)) return find(parent, row.get(0).key);
			}
		}
		return find(parent, key);
	}

	private static JCheckBox find(Container parent, String key)
	{
		for (Component child : parent.getComponents())
		{
			if (child instanceof JCheckBox && key.equals(child.getName())) return (JCheckBox) child;
			if (child instanceof Container)
			{
				JCheckBox found = find((Container) child, key);
				if (found != null) return found;
			}
		}
		return null;
	}
}
