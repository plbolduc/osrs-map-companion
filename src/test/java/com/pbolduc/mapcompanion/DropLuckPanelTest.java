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
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.event.HierarchyEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import net.runelite.client.events.ServerNpcLoot;
import net.runelite.client.game.ItemStack;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.components.IconTextField;
import org.junit.Test;

/**
 * The sidebar by its words: which monster it opens on, how it navigates, and that it says what
 * {@link DropLuckView} decided. Laid out without pictures — the panel takes a null item manager.
 */
public class DropLuckPanelTest
{
	private final HarnessGame game = new HarnessGame();
	private final HarnessStore store = new HarnessStore();
	private long now = System.currentTimeMillis();
	private final LootLog log = new LootLog(game.client(), store, new Gson(), LootLog.NotableItems.NONE);
	private final DropLuckPanel panel = new DropLuckPanel(log, null, store);
	/* Made up: only its name matters here. */
	private static final int CLAW = 90_001;

	public DropLuckPanelTest()
	{
		game.nameItem(4151, "Abyssal whip");
		game.nameItem(995, "Coins");
		game.nameItem(CLAW, "Burning claw");
		log.clock(() -> now);
	}

	private void kill(String npc, int item)
	{
		log.record(new ServerNpcLoot(game.npc(npc), Arrays.asList(new ItemStack(item, 1))), null);
	}

	private String words()
	{
		return String.join(" | ", SidebarWords.words(panel));
	}

	@Test
	public void nothingKilledDrawsNothing()
	{
		panel.refresh();
		assertFalse(panel.hasContent());
		assertTrue(SidebarWords.words(panel).isEmpty());
	}

	/**
	 * The answer opens under the row it is about, before the next drop, since 26 December 2026. It was
	 * under every row and a hairline, so on Nex it was the last thing in the sidebar, and pressing
	 * another drop changed words that were out of sight.
	 */
	@Test
	public void killingSomethingOpensItsCardWithTheVerdictFirst()
	{
		kill("Tormented Demon", CLAW);
		kill("Tormented Demon", 995);
		panel.refresh();
		String words = words();
		assertTrue(words, words.contains("Tormented Demon"));
		assertTrue(words, words.contains("Killing now · 2 recorded kills"));
		assertTrue(words, words.contains("All monsters ›"));
		/*
		 * The card opens on "Any unique", the claw and the synapse its page lists as uniques added up,
		 * the longbow its page files under "Other" apart. The detail leads with its verdict, has no Pin
		 * (the pin is a drop's name, and no item is called "Any unique"), says each fact once on its own
		 * line, and does not name the row again. This was an abyssal demon's card until Any unique was
		 * kept to the uniques a page lists; its page lists none, and it opens on the whip.
		 */
		assertTrue(words, words.contains("Any unique | 1 in 250 | 1 | Very lucky | Lucky overall, fine right now. | Had"
			+ " | 1 (usual under 0.1) | Since last drop | 1 kill"));
		assertEquals(words, 1, words.split("Burning claw", -1).length - 1);
		assertTrue(words, words.contains("1 kill | >99% of players would still be waiting too"));
		assertTrue("then the other drops: " + words, words.contains("Next 100 kills | 33% chance | Magic longbow (u) | 1 in 255"));
		assertFalse(words, words.contains("Pin"));
		/* The claw's own answer keeps its Pin, and opens under the claw, with none left under Any unique. */
		assertTrue(words, SidebarWords.press(panel, "Burning claw"));
		assertTrue(words(), words().contains("Any unique | 1 in 250 | 1 | Very lucky | Magic longbow (u)"));
		assertTrue(words(), words().matches(
			".*Burning claw \\| 1 in \\d+ \\| 1 \\| Very lucky \\| Lucky overall, fine right now\\. \\| Pin \\| Had \\| 1 \\(usual under 0\\.1\\).*"));
		assertEquals("one answer on the card", 1, words().split("Next 100 kills", -1).length - 1);
	}

	/**
	 * The last answer closes as the next one opens, so a row pressed under it moves up by its height.
	 * With that answer already scrolled past, the row and what it had to say would arrive off the top of
	 * the sidebar; the press brings them into view. A row whose answer is in view stays where it is.
	 */
	@Test
	public void aDropPressedDownTheCardKeepsItsAnswerInView() throws Exception
	{
		for (int i = 0; i < 120; i++)
		{
			log.recordEvent("Barrows", new ArrayList<>(), null, true);
		}
		var pane = new javax.swing.JScrollPane[1];
		int[] scrolled = new int[1];
		SwingUtilities.invokeAndWait(() ->
		{
			panel.refresh();
			pane[0] = new javax.swing.JScrollPane(panel);
			pane[0].setSize(PluginPanel.PANEL_WIDTH, 260);
			layout(pane[0]);
			Component row = rowOf("Ahrim's hood");
			scrolled[0] = SwingUtilities.convertPoint(row, 0, 0, panel).y;
			pane[0].getViewport().setViewPosition(new java.awt.Point(0, scrolled[0]));
			assertTrue(SidebarWords.press(panel, "Ahrim's hood"));
			layout(pane[0]);
		});
		SwingUtilities.invokeAndWait(() ->
		{
			var view = pane[0].getViewport().getViewRect();
			for (String text : new String[] {"Ahrim's hood", "Next 100 chests"})
			{
				Component line = rowOf(text);
				int top = SwingUtilities.convertPoint(line, 0, 0, panel).y;
				assertTrue(text + " at " + top + " in " + view, top >= view.y && top + line.getHeight() <= view.y + view.height);
			}
			assertTrue("the view followed the row up", view.y < scrolled[0]);
			scrolled[0] = view.y;
			assertTrue(SidebarWords.press(panel, "Ahrim's hood"));
			layout(pane[0]);
		});
		SwingUtilities.invokeAndWait(() -> assertEquals(scrolled[0], pane[0].getViewport().getViewPosition().y));
	}

	private JLabel rowOf(String text)
	{
		return labels(panel, new ArrayList<>()).stream()
			.filter(label -> text.equals(label.getText().replaceAll("<[^>]+>", ""))).findFirst().orElseThrow();
	}

	/**
	 * The card folds to its verdict and the drop it is about, as the task cards over it fold, and a
	 * sidebar opened afresh keeps it folded. A monster opened from All monsters was asked for, so it
	 * opens in full whatever the fold says.
	 */
	@Test
	public void theCardFoldsToItsVerdictAndRemembersIt()
	{
		kill("Tormented Demon", CLAW);
		kill("Tormented Demon", 995);
		panel.refresh();
		assertTrue(words(), SidebarWords.press(panel, "▾"));
		String folded = words();
		assertTrue(folded, folded.contains("Tormented Demon | ▸ | Lucky overall, fine right now. | Any unique · Killing now · 2 recorded kills"));
		assertFalse(folded, folded.contains("Next 100 kills"));
		assertTrue(store.on(DropLuckPanel.FOLDED));

		DropLuckPanel reopened = new DropLuckPanel(log, null, store);
		reopened.refresh();
		assertFalse(String.join(" | ", SidebarWords.words(reopened)).contains("Next 100 kills"));

		assertTrue(SidebarWords.press(panel, "All monsters ›"));
		assertTrue(SidebarWords.press(panel, "Tormented Demon"));
		String opened = words();
		assertTrue(opened, opened.contains("Next 100 kills"));
		assertFalse(opened, opened.contains("▸"));
	}

	@Test
	public void theListOpensAPastMonsterAndTheNowBarComesBack()
	{
		now -= 3 * 60 * 60_000L;
		kill("Gargoyle", 995);
		now += 3 * 60 * 60_000L;
		kill("Abyssal demon", 995);
		panel.refresh();
		assertTrue(words(), SidebarWords.press(panel, "All monsters ›"));
		String list = words();
		assertTrue(list, list.contains("2 monsters tracked"));
		assertTrue(list, list.contains("1 kill · 3 h ago"));
		assertTrue(SidebarWords.press(panel, "Gargoyle"));
		String card = words();
		assertTrue(card, card.contains("Now killing Abyssal demon"));
		assertTrue(card, card.contains("‹ All monsters"));
		assertFalse("under the Now killing bar the card's head is not the section's first row", panel.namesItself());
		assertTrue(card, card.contains("Last killed 3 h ago · 1 recorded kill"));
		assertTrue(SidebarWords.press(panel, "Back ›"));
		assertTrue(words(), words().contains("Killing now"));
		/*
		 * Still said once, now by the card: its eyebrow is empty while it is the monster being killed,
		 * so "Drop luck" moved into that place beside All monsters and the sidebar drops its own
		 * heading over it (namesItself). Before, the sidebar said it and this card did not.
		 */
		assertTrue(words(), words().startsWith("Drop luck | All monsters ›"));
		assertTrue(panel.namesItself());
	}

	@Test
	public void pinningKeepsTheDropOnTheCardBetweenGrinds()
	{
		now -= 60 * 60_000L;
		kill("Abyssal demon", 995);
		now += 30 * 60_000L;
		kill("Gargoyle", 995);
		now += 30 * 60_000L;
		panel.refresh();
		assertTrue("not killing anything: the last monster killed", words().contains("Last monster killed"));
		assertFalse("an eyebrow with words keeps the sidebar's own heading", panel.namesItself());
		assertTrue(words(), SidebarWords.press(panel, "All monsters ›"));
		assertTrue(SidebarWords.press(panel, "Abyssal demon"));
		assertTrue(SidebarWords.press(panel, "Abyssal whip"));
		assertTrue(SidebarWords.press(panel, "Pin"));
		assertTrue(SidebarWords.press(panel, "‹ All monsters"));
		assertTrue(SidebarWords.press(panel, "Close"));
		String card = words();
		assertTrue(card, card.contains("Your pinned drop"));
		assertTrue(card, card.contains("Pinned"));
	}

	@Test
	public void searchFindsAMonsterByOneOfItsDrops() throws Exception
	{
		kill("Abyssal demon", 995);
		kill("Gargoyle", 995);
		panel.refresh();
		assertTrue(words(), SidebarWords.press(panel, "All monsters ›"));
		/* RuneLite's search field asserts it is touched on the event thread, as the sidebar does. */
		javax.swing.SwingUtilities.invokeAndWait(() -> SidebarWords.search(panel, "whip"));
		List<String> found = SidebarWords.words(panel);
		assertTrue(found.toString(), found.contains("1 found"));
		assertTrue(found.toString(), found.contains("Abyssal demon"));
		assertFalse(found.toString(), found.contains("Gargoyle"));
	}

	@Test
	public void aKillKeepsTheSearchFieldAttachedWhileUpdatingTheMatches() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			kill("Abyssal demon", 995);
			panel.refresh();
			assertTrue(SidebarWords.press(panel, "All monsters ›"));
			var field = Arrays.stream(panel.getComponents()).filter(IconTextField.class::isInstance)
				.map(IconTextField.class::cast).findFirst().orElseThrow();
			field.setText("demon");
			assertTrue(words(), words().contains("1 found"));
			/* Even a temporary removal loses keyboard focus in a displayed sidebar. */
			field.addHierarchyListener(event ->
				assertEquals(0, event.getChangeFlags() & HierarchyEvent.PARENT_CHANGED));

			kill("Tormented Demon", CLAW);
			panel.refresh();
			assertEquals("demon", field.getText());
			assertTrue(words(), words().contains("2 found"));
		});
	}

	@Test
	public void aRefreshWithNothingChangedDoesNotRebuild()
	{
		kill("Abyssal demon", 995);
		panel.refresh();
		java.awt.Component first = panel.getComponent(0);
		panel.refresh();
		assertEquals("the same component, so a click in progress is not lost", first, panel.getComponent(0));
	}

	/**
	 * Squeezed, a column takes each row down to its minimum, and a plain panel's minimum is 10px: the
	 * card's 3 to 6px gaps and the hairline over a drop's detail grew while the rows beside them were
	 * cut, as the Group and Stars tabs' gaps did. Every stack of the card, the list and a monster under
	 * the Now killing bar is squeezed in turn, and each spacer in it holds its height.
	 */
	@Test
	public void aSqueezedColumnNeverGrowsItsGaps() throws Exception
	{
		now -= 3 * 60 * 60_000L;
		kill("Gargoyle", 995);
		now += 3 * 60 * 60_000L;
		kill("Abyssal demon", 4151);
		kill("Abyssal demon", 995);
		panel.refresh();
		int checked = squeezed();
		assertTrue(words(), SidebarWords.press(panel, "All monsters ›"));
		checked += squeezed();
		assertTrue(words(), SidebarWords.press(panel, "Gargoyle"));
		checked += squeezed();
		assertTrue("the card's, the list's and the Now killing bar's spacers: " + checked, checked >= 10);
	}

	/**
	 * The strip's three ends, a count of drops never had and a monster's "No notable drops yet" were in
	 * RuneLite's MEDIUM_GRAY, about 2:1 on what they sit on. Each reads at 4.5:1 or better now.
	 */
	@Test
	public void theQuietWordsCanBeRead() throws Exception
	{
		now -= 3 * 60 * 60_000L;
		kill("Chicken", 995);
		now += 3 * 60 * 60_000L;
		kill("Abyssal demon", 4151);
		kill("Abyssal demon", 995);
		panel.refresh();
		List<JLabel> quiet = labels(panel, Arrays.asList("Lucky", "Typical", "Dry", "0"), new ArrayList<>());
		assertTrue(words(), quiet.size() >= 5);
		assertTrue(words(), SidebarWords.press(panel, "All monsters ›"));
		List<JLabel> empty = labels(panel, Arrays.asList("No notable drops yet"), new ArrayList<>());
		assertEquals(words(), 1, empty.size());
		quiet.addAll(empty);
		for (JLabel label : quiet)
		{
			double ratio = contrast(label.getForeground(), background(label));
			assertTrue("\"" + label.getText() + "\" reads at " + String.format("%.2f", ratio) + ":1", ratio >= 4.5);
		}
	}

	/**
	 * The list chip says it is about the wait, as the website's does, and stays on its row in the real
	 * column: the gorilla's six drops filled the line, and the row's flow put a chip that passed the
	 * edge on a second line the row had no height for, so it was laid out and never seen.
	 */
	@Test
	public void theListsDryChipSaysNowAndStaysOnItsRow() throws Exception
	{
		for (int i = 0; i < 3000; i++)
		{
			kill("Demonic gorilla", 995);
		}
		panel.refresh();
		assertTrue(words(), SidebarWords.press(panel, "All monsters ›"));
		List<JLabel> chips = labels(panel, Arrays.asList("Dry now", "Very dry now"), new ArrayList<>());
		assertEquals(words(), 1, chips.size());
		JLabel chip = chips.get(0);
		SwingUtilities.invokeAndWait(() ->
		{
			panel.setSize(PluginPanel.PANEL_WIDTH - 20, 2000);
			layout(panel);
		});
		Container row = chip.getParent();
		assertTrue("the chip at " + chip.getBounds() + " in a row of " + row.getSize(),
			chip.getX() + chip.getWidth() <= row.getWidth() && chip.getY() + chip.getHeight() <= row.getHeight());
	}

	/**
	 * Barrows' 24 pieces and Any unique are two screens of rows. Past ten rows the card shows the first
	 * eight, the selected and the pinned, then a Show all row held open for that monster, as the map's
	 * card does. The answer is under its row, over Show all, where it was under Show all until 26
	 * December 2026; a selected row from past the eighth takes its answer with it.
	 */
	@Test
	public void aLongTableFoldsAndTheAnswerStaysUnderItsRow()
	{
		for (int i = 0; i < 120; i++)
		{
			log.recordEvent("Barrows", new ArrayList<>(), null, true);
		}
		panel.refresh();
		String words = words();
		assertTrue(words, words.contains("Next 100 chests"));
		assertFalse("the ninth row, the eighth piece, waits behind Show all: " + words, words.contains("Dharok's platelegs"));
		assertTrue(words, words.indexOf("Next 100 chests") < words.indexOf("Ahrim's hood"));
		assertTrue(words, words.endsWith("Show all 24 · 17 more drops"));
		assertTrue(words, SidebarWords.press(panel, "Show all 24 · 17 more drops"));
		assertTrue(words(), words().contains("Verac's plateskirt"));
		assertTrue(words(), SidebarWords.press(panel, "Show fewer"));
		assertFalse(words(), words().contains("Verac's plateskirt"));
		assertTrue("the pinned piece stays drawn wherever it sits", SidebarWords.press(panel, "Show all 24 · 17 more drops")
			&& SidebarWords.press(panel, "Verac's plateskirt") && SidebarWords.press(panel, "Pin")
			&& SidebarWords.press(panel, "Show fewer"));
		assertTrue(words(), words().contains("Verac's plateskirt") && words().contains("16 more drops"));
		assertTrue(words(), words().indexOf("Verac's plateskirt") < words().indexOf("Pinned")
			&& words().indexOf("Next 100 chests") < words().indexOf("16 more drops"));
	}

	/**
	 * Three thousand gorillas with nothing: the chip speaks for Any unique, which has no sprite of its
	 * own, so the commonest piece it adds up, the zenyte shard, wears the outline, as on the map.
	 */
	@Test
	public void aChipForAnyUniqueOutlinesItsCommonestPiece() throws Exception
	{
		for (int i = 0; i < 3000; i++)
		{
			kill("Demonic gorilla", 995);
		}
		panel.refresh();
		assertTrue(words(), SidebarWords.press(panel, "All monsters ›"));
		assertEquals(Arrays.asList("Zenyte shard: 0"), tiles(panel, true, new ArrayList<>()));
	}

	/** The tooltips of a list's pictures in order, every one or the outlined alone. The pinned row's has none. */
	private static List<String> tiles(Container parent, boolean outlined, List<String> found) throws ReflectiveOperationException
	{
		for (Component child : parent.getComponents())
		{
			if (child.getClass().getSimpleName().equals("Picture") && ((javax.swing.JComponent) child).getToolTipText() != null)
			{
				java.lang.reflect.Field outline = child.getClass().getDeclaredField("outline");
				outline.setAccessible(true);
				if (!outlined || outline.get(child) != null)
				{
					found.add(((javax.swing.JComponent) child).getToolTipText());
				}
			}
			if (child instanceof Container)
			{
				tiles((Container) child, outlined, found);
			}
		}
		return found;
	}

	/** All monsters, as this log fills it. */
	private DropLuckPanel list(LootLog history)
	{
		DropLuckPanel list = new DropLuckPanel(history, null, store);
		list.refresh();
		assertTrue(SidebarWords.press(list, "All monsters ›"));
		return list;
	}

	/** The list of a raider with fifteen uniques from the Chambers, the last a scroll at this raid, and a reward pinned or none. */
	private DropLuckPanel raider(int raids, int last, String pinned)
	{
		store.set(LootLog.STORE_KEY, saved(RaidOdds.XERIC, raids, "", new Object[] {DropLuckView.ANY, 15, last},
			new Object[] {"Arcane prayer scroll", 4, last}, new Object[] {"Dexterous prayer scroll", 3, 90},
			new Object[] {"Ancestral hat", 1, 24}, new Object[] {"Ancestral robe bottom", 2, 64},
			new Object[] {"Ancestral robe top", 2, 102}, new Object[] {"Dragon hunter crossbow", 0, 0},
			new Object[] {"Twisted buckler", 0, 0}, new Object[] {"Dinh's bulwark", 0, 0}, new Object[] {"Dragon claws", 1, 51},
			new Object[] {"Elder maul", 1, 38}, new Object[] {"Kodai insignia", 1, 26}, new Object[] {"Twisted bow", 0, 0}));
		LootLog history = new LootLog(game.client(), store, new Gson(), LootLog.NotableItems.NONE);
		history.onTick(1, 0, 0);
		if (pinned != null)
		{
			history.pin(RaidOdds.XERIC, pinned);
		}
		return list(history);
	}

	/**
	 * A raid's own Any unique counts every unique, so on one item's picture its 15 read as fifteen of
	 * that item. The list draws the raid's rewards, each with its own count, and a dry Any unique
	 * outlines the commonest of them. The map's CompanionTaskPanel.test.tsx pins the same raider.
	 */
	@Test
	public void aRaidsRowDrawsItsRewardsAndNotItsAnyUnique() throws Exception
	{
		DropLuckPanel dry = raider(124, 104, null);
		assertTrue(String.join(" | ", SidebarWords.words(dry)).contains("Dry now"));
		assertEquals("five beside the chip", Arrays.asList("Arcane prayer scroll: 4", "Dexterous prayer scroll: 3",
			"Ancestral hat: 1", "Ancestral robe bottom: 2", "Ancestral robe top: 2"), tiles(dry, false, new ArrayList<>()));
		assertEquals(Arrays.asList("Arcane prayer scroll: 4"), tiles(dry, true, new ArrayList<>()));

		DropLuckPanel usual = raider(124, 122, null);
		assertFalse(String.join(" | ", SidebarWords.words(usual)).contains("Dry now"));
		assertEquals("six without one", Arrays.asList("Arcane prayer scroll: 4", "Dexterous prayer scroll: 3",
			"Ancestral hat: 1", "Ancestral robe bottom: 2", "Ancestral robe top: 2", "Dragon hunter crossbow: 0"),
			tiles(usual, false, new ArrayList<>()));
	}

	/**
	 * The drop a row's chip is about is always among its pictures, in the last place where it sits past
	 * them: a pinned crossbow, the raid's sixth reward, beside a chip that leaves room for five.
	 */
	@Test
	public void theDropAChipIsAboutTakesTheLastPlaceWhereItSitsPastThem() throws Exception
	{
		DropLuckPanel pinned = raider(300, 104, "Dragon hunter crossbow");
		assertEquals(Arrays.asList("Arcane prayer scroll: 4", "Dexterous prayer scroll: 3", "Ancestral hat: 1",
			"Ancestral robe bottom: 2", "Dragon hunter crossbow: 0"), tiles(pinned, false, new ArrayList<>()));
		assertEquals(Arrays.asList("Dragon hunter crossbow: 0"), tiles(pinned, true, new ArrayList<>()));
	}

	/**
	 * A raid with no row but Any unique has no reward to draw in its place, so the count is said in
	 * words, beside a chip with nothing to outline. No raid on file is like this one.
	 */
	@Test
	public void aRaidWithNothingButAnyUniqueSaysItsCount() throws Exception
	{
		LootLog.Drop any = new LootLog.Drop(DropLuckView.ANY, 4151, 3, 20, 100, 0, 0, 10.0, null, null, 0, 0, 0, 0, 1, false, null);
		LootLog.Monster raid = new LootLog.Monster(RaidOdds.XERIC, 100, 0, Collections.singletonList(any), false, "raid", 0, null);
		DropLuckPanel alone = list(new LootLog(game.client(), store, new Gson(), LootLog.NotableItems.NONE)
		{
			@Override
			public synchronized List<Monster> monsters()
			{
				return Collections.singletonList(raid);
			}
		});
		String words = String.join(" | ", SidebarWords.words(alone));
		assertTrue(words, words.contains("100 raids | Any unique: 3 | Dry now"));
		assertEquals(Collections.emptyList(), tiles(alone, false, new ArrayList<>()));
	}

	/**
	 * The strip is the website's LuckStrip (osrs-stars-map's DropLuckSection.tsx), colours and stops:
	 * #4ade80 at 0, #71717a from 35 to 65%, #f59e0b at 85% and #f87171 at the end. It went from the
	 * grey straight to the red, so a wait in the Dry band sat on grey-pink beside an amber chip.
	 */
	@Test
	public void theStripRunsThroughTheDryChipsAmber()
	{
		/* The card's text width; the dot at a quarter, clear of every point read. */
		DropLuckPanel.Strip strip = new DropLuckPanel.Strip(0.25);
		strip.setSize(189, 16);
		BufferedImage drawn = new BufferedImage(strip.getWidth(), strip.getHeight(), BufferedImage.TYPE_INT_RGB);
		Graphics2D g = drawn.createGraphics();
		strip.paint(g);
		g.dispose();
		/* The track runs from x 4 for the strip's width less 8, at y 5 to 10. */
		int w = strip.getWidth() - 8;
		assertNear("lucky", 0x4ade80, drawn.getRGB(4, 8));
		assertNear("typical", 0x71717a, drawn.getRGB(4 + (int) (w * 0.4), 8));
		assertNear("dry", 0xf59e0b, drawn.getRGB(4 + (int) (w * 0.85), 8));
		assertNear("very dry", 0xf87171, drawn.getRGB(4 + w - 1, 8));
	}

	/**
	 * Every line laid out at the sidebar's real column, 205px, is given at least the width it asks for.
	 * A markup label keeps the width it was wrapped at and is cut mid-letter past what it is given, so a
	 * row's words wrapped at one width for every chip lost their ends beside "Very lucky"; the Now
	 * killing bar cut a long name, and the list cut one with an ellipsis. Each is here: Any unique's
	 * Very lucky row, a monster whose name is longer than the bar and the list leave, and the pinned row.
	 */
	@Test
	public void everyLineFitsTheRealColumn() throws Exception
	{
		now -= 3 * 60 * 60_000L;
		kill("Abyssal demon", 4151);
		kill("Abyssal demon", 995);
		panel.refresh();
		assertTrue(words(), words().contains("Very lucky"));
		assertFits("the card");
		assertTrue(words(), SidebarWords.press(panel, "Abyssal head"));
		assertTrue(words(), SidebarWords.press(panel, "Pin"));
		now += 3 * 60 * 60_000L;
		kill("Thermonuclear smoke devil", 995);
		assertTrue(words(), SidebarWords.press(panel, "All monsters ›"));
		String list = words();
		assertTrue(list, list.contains("Now killing Thermonuclear smoke devil"));
		assertTrue(list, list.contains("Pinned"));
		assertFits("the list");
	}

	/**
	 * Pinned before it ever dropped, the drop has no last one: the row says so as the list chip's
	 * tooltip does, where it said "1 kill since last".
	 */
	@Test
	public void aPinnedDropNeverHadIsCountedWithoutOne()
	{
		kill("Abyssal demon", 995);
		panel.refresh();
		assertTrue(words(), SidebarWords.press(panel, "Abyssal head"));
		assertTrue(words(), SidebarWords.press(panel, "Pin"));
		assertTrue(words(), SidebarWords.press(panel, "All monsters ›"));
		String list = words();
		assertTrue(list, list.contains("Pinned | Abyssal head | Abyssal demon · 1 kill without one"));
		assertFalse(list, list.contains("since last"));
	}

	/** One monster's saved counts, every row watched from the first kill: {item, how many, the kill the last came with}. */
	private String saved(String npc, int kills, String collection, Object[]... rows)
	{
		var obtained = new StringBuilder();
		var last = new StringBuilder();
		var since = new StringBuilder();
		for (Object[] row : rows)
		{
			obtained.append(obtained.length() == 0 ? "" : ",").append('"').append(row[0]).append("\":").append(row[1]);
			since.append(since.length() == 0 ? "" : ",").append('"').append(row[0]).append("\":0");
			if ((int) row[1] > 0)
			{
				last.append(last.length() == 0 ? "" : ",").append('"').append(row[0]).append("\":").append(row[2]);
			}
		}
		return "{\"" + npc + "\":{\"kills\":" + kills + ",\"lastKillMs\":" + now + ",\"collection\":[" + collection + "],\"obtained\":{" + obtained
			+ "},\"killsAtLast\":{" + last + "},\"trackedSince\":{" + since + "}}}";
	}

	/**
	 * A count most players would have wears no chip. Each did, "Normal" on a grey plate, and five of
	 * them down a card hid the one that said Dry. The verdict under the rows still says "About normal".
	 */
	@Test
	public void aUsualCountWearsNoChipSoADryOneStandsOut()
	{
		store.set(LootLog.STORE_KEY, saved("Cerberus", 1460, "", new Object[] {"Eternal crystal", 3, 1200},
			new Object[] {"Pegasian crystal", 3, 900}, new Object[] {"Primordial crystal", 1, 400},
			new Object[] {"Smouldering stone", 2, 1000}, new Object[] {"Jar of Souls", 0, 0}));
		log.onTick(1, 0, 0);
		panel.refresh();
		String words = words();
		assertTrue(words, words.contains("Eternal crystal | 1 in 520 | 3 | Pegasian crystal | 1 in 520 | 3 | Primordial crystal | 1 in 520 | 1 | Dry | Smouldering stone"));
		assertFalse(words, words.contains("Normal"));
		assertTrue(words, words.contains("About normal overall"));
	}

	/** The chips under All monsters for a demon's saved log with this drop pinned: the pinned row's, then its monster's. */
	private List<String> listChips(int kills, String pinned)
	{
		store.set(LootLog.STORE_KEY, saved("Abyssal demon", kills, "\"Ensouled demon head\"", new Object[] {"Abyssal whip", 0, 0},
			new Object[] {"Ensouled demon head", 1, 100}));
		LootLog history = new LootLog(game.client(), store, new Gson(), LootLog.NotableItems.NONE);
		history.onTick(1, 0, 0);
		history.pin("Abyssal demon", pinned);
		DropLuckPanel list = new DropLuckPanel(history, null, store);
		list.refresh();
		assertTrue(SidebarWords.press(list, "All monsters ›"));
		String words = String.join(" | ", SidebarWords.words(list));
		assertTrue(words, words.contains("Pinned | " + pinned + " | Abyssal demon · "));
		List<String> chips = new ArrayList<>();
		labels(list, Arrays.asList("Lucky", "Normal", "Dry", "Very dry", "Dry now", "Very dry now"), new ArrayList<>())
			.forEach(chip -> chips.add(chip.getText()));
		return chips;
	}

	/**
	 * The pinned row and its monster's row are one wait, so they say it in the same words. The pinned
	 * row said "Dry" where the other said "Dry now", which on the card is a word about overall luck,
	 * and "Normal" where the other says nothing. A pinned drop with no odds has no wait to judge, and
	 * the chip of its monster's row, about another drop, is not said of it.
	 */
	@Test
	public void thePinnedRowSaysDryNowInTheWordsOfItsMonstersRow()
	{
		assertEquals("drier than 86%", Arrays.asList("Dry now", "Dry now"), listChips(1024, "Abyssal whip"));
		assertEquals("drier than 92%", Arrays.asList("Very dry now", "Very dry now"), listChips(1300, "Abyssal whip"));
		assertEquals("drier than 62%", Collections.emptyList(), listChips(500, "Abyssal whip"));
		assertEquals("the whip's wait, on its monster's row alone", Arrays.asList("Very dry now"), listChips(1300, "Ensouled demon head"));
	}

	/**
	 * The list's first row names the list alone. The sidebar heads the section "Drop luck" over the
	 * list, as it does over every card whose first row does not say it (namesItself), and the row said
	 * "Drop luck · your monsters" under it, the section's name twice.
	 */
	@Test
	public void theListSaysDropLuckOnce()
	{
		kill("Abyssal demon", 995);
		panel.refresh();
		assertTrue(words(), SidebarWords.press(panel, "All monsters ›"));
		assertFalse(panel.namesItself());
		String list = words();
		/* The Now killing bar already returns to the card. Only a list without that bar needs Close. */
		assertTrue(list, list.contains("Back › | Your monsters"));
		assertFalse(list, list.contains("Close"));
		assertFalse(list, list.contains("Drop luck"));
	}

	/**
	 * Any unique's picture is four of its drops at half size, across and then down. With two uniques,
	 * the Tormented demon's claw and synapse, a grid with its rows set gave them one column, one over
	 * the other. This was the Crazy archaeologist's two shards until Any unique was kept to the uniques
	 * a page lists; its page files them under "Pre-roll".
	 */
	@Test
	public void anyUniquesTwoPicturesSitSideBySide() throws Exception
	{
		kill("Tormented Demon", 995);
		panel.refresh();
		assertTrue(words(), words().contains("Any unique"));
		SwingUtilities.invokeAndWait(() ->
		{
			panel.setSize(PluginPanel.PANEL_WIDTH - 20, panel.getPreferredSize().height);
			layout(panel);
		});
		Container grid = gridOf(panel);
		assertTrue("Any unique's picture", grid != null);
		assertEquals(4, grid.getComponentCount());
		Component first = grid.getComponent(0);
		Component second = grid.getComponent(1);
		assertEquals("the two pictures on one line", first.getY(), second.getY());
		assertTrue("the second right of the first", second.getX() > first.getX());
	}

	/** The words stay the website's, but a bracket goes down a line whole. */
	@Test
	public void aFactsBracketsWrapWhole()
	{
		assertEquals("Rest of this Slayer task (37\u00a0kills)", DropLuckPanel.bracketsWhole("Rest of this Slayer task (37 kills)"));
		assertEquals("Next 100 kills", DropLuckPanel.bracketsWhole("Next 100 kills"));
	}

	/** A four-digit chest count and its age must leave room for the name beside the boss icon. */
	@Test
	public void anOldBarrowsLogFitsWithItsIcon() throws Exception
	{
		now -= 120L * 86_400_000;
		for (int i = 0; i < 1_234; i++)
		{
			log.recordEvent("Barrows", Arrays.asList(new ItemStack(995, 1)), null, true);
		}
		DropLuckPanel.Pictures icons = new DropLuckPanel.Pictures()
		{
			@Override
			public BufferedImage image(int itemId, Runnable loaded)
			{
				return null;
			}

			@Override
			public boolean hasMonster(String npc)
			{
				return true;
			}
		};
		var history = new DropLuckPanel(log, icons, store);
		history.refresh();
		assertTrue(SidebarWords.press(history, "All monsters ›"));
		assertTrue(SidebarWords.words(history).contains("Barrows"));
		assertFits("a four-month-old chest count", history);
	}

	private void assertFits(String what) throws Exception
	{
		assertFits(what, panel);
	}

	private static void assertFits(String what, DropLuckPanel panel) throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			panel.refresh();
			panel.setSize(PluginPanel.PANEL_WIDTH - 20, panel.getPreferredSize().height);
			layout(panel);
			for (JLabel label : labels(panel, new ArrayList<>()))
			{
				assertTrue(what + ": \"" + label.getText() + "\" asks for " + label.getPreferredSize().width + "px and is given "
					+ label.getWidth(), label.getWidth() >= label.getPreferredSize().width);
			}
		});
	}

	/** Every label showing. */
	private static List<JLabel> labels(Container parent, List<JLabel> found)
	{
		for (Component child : parent.getComponents())
		{
			if (!child.isVisible())
			{
				continue;
			}
			if (child instanceof JLabel)
			{
				found.add((JLabel) child);
			}
			else if (child instanceof Container)
			{
				labels((Container) child, found);
			}
		}
		return found;
	}

	/** The first panel laid out as a grid of pictures: Any unique's. */
	private static Container gridOf(Container parent)
	{
		for (Component child : parent.getComponents())
		{
			if (child instanceof JPanel && ((JPanel) child).getLayout() instanceof java.awt.GridLayout
				&& ((JPanel) child).getComponentCount() > 0 && !(((JPanel) child).getComponent(0) instanceof JPanel))
			{
				return (Container) child;
			}
			if (child instanceof Container)
			{
				Container found = gridOf((Container) child);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
	}

	/** Each stack holding a spacer, squeezed 4px under its height and laid out; how many spacers held. */
	private int squeezed() throws Exception
	{
		int[] checked = {0};
		SwingUtilities.invokeAndWait(() ->
		{
			for (Container column : columns(panel, new ArrayList<>()))
			{
				column.setSize(PluginPanel.PANEL_WIDTH - 20, column.getPreferredSize().height - 4);
				layout(column);
				for (Component child : column.getComponents())
				{
					if (spacer(child))
					{
						checked[0]++;
						assertTrue("a " + child.getPreferredSize().height + "px gap drawn " + child.getHeight() + "px tall",
							child.getHeight() <= child.getPreferredSize().height);
					}
				}
			}
		});
		return checked[0];
	}

	/** Every stack in the panel that holds a spacer of its own, the panel included. */
	private static List<Container> columns(Container parent, List<Container> found)
	{
		boolean holds = false;
		for (Component child : parent.getComponents())
		{
			if (spacer(child))
			{
				holds = true;
			}
			else if (child instanceof Container)
			{
				columns((Container) child, found);
			}
		}
		if (holds)
		{
			found.add(parent);
		}
		return found;
	}

	/** The spacers: empty panels one pixel wide, which is how a gap and the hairline are made. */
	private static boolean spacer(Component component)
	{
		return component instanceof JPanel && ((JPanel) component).getComponentCount() == 0
			&& component.getPreferredSize().width == 1;
	}

	private static void layout(Container parent)
	{
		parent.doLayout();
		for (Component child : parent.getComponents())
		{
			if (child instanceof Container)
			{
				layout((Container) child);
			}
		}
	}

	/** Every label shown whose words are one of {@code texts}. */
	private static List<JLabel> labels(Container parent, List<String> texts, List<JLabel> found)
	{
		for (Component child : parent.getComponents())
		{
			if (child instanceof JLabel && texts.contains(((JLabel) child).getText()))
			{
				found.add((JLabel) child);
			}
			else if (child instanceof Container)
			{
				labels((Container) child, texts, found);
			}
		}
		return found;
	}

	/** What a label is drawn over: its own colour if it paints one, else the first panel under it that does. */
	private static Color background(Component component)
	{
		for (Component at = component; at != null; at = at.getParent())
		{
			if (at.isOpaque() && at.getBackground() != null)
			{
				return at.getBackground();
			}
		}
		throw new AssertionError("nothing is painted under " + component);
	}

	/** WCAG's contrast ratio. */
	private static double contrast(Color a, Color b)
	{
		double x = luminance(a);
		double y = luminance(b);
		return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
	}

	private static double luminance(Color c)
	{
		double[] rgb = {c.getRed() / 255.0, c.getGreen() / 255.0, c.getBlue() / 255.0};
		for (int i = 0; i < 3; i++)
		{
			rgb[i] = rgb[i] <= 0.03928 ? rgb[i] / 12.92 : Math.pow((rgb[i] + 0.055) / 1.055, 2.4);
		}
		return 0.2126 * rgb[0] + 0.7152 * rgb[1] + 0.0722 * rgb[2];
	}

	/** A pixel within a few levels of {@code expected}: one read beside a stop is a step into the next band. */
	private static void assertNear(String what, int expected, int rgb)
	{
		Color want = new Color(expected);
		Color seen = new Color(rgb);
		assertTrue(what + ": " + seen + " where " + want + " was expected", Math.abs(seen.getRed() - want.getRed()) <= 6
			&& Math.abs(seen.getGreen() - want.getGreen()) <= 6 && Math.abs(seen.getBlue() - want.getBlue()) <= 6);
	}

	@Test
	public void theHistoryTotalNamesTheUnitUntilDifferentSourcesAreMixed()
	{
		log.recordEvent("Barrows", Arrays.asList(new ItemStack(995, 1)), null, true);
		panel.refresh();
		assertTrue(panel.total.getText(), panel.total.getText().contains("1 chest counted"));
		kill("Abyssal demon", 995);
		panel.refresh();
		assertTrue(panel.total.getText(), panel.total.getText().contains("2 attempts across 2 sources"));
	}

	/**
	 * "212 kills counted" under a card said "212 recorded kills" from the top of the same card again,
	 * and under a Barrows card it counted monsters that were not on it. It is under All monsters alone.
	 */
	@Test
	public void theHistoryTotalIsUnderAllMonstersAlone()
	{
		panel.refresh();
		assertFalse("nothing counted", panel.total.isVisible());
		kill("Abyssal demon", 995);
		panel.refresh();
		assertFalse("on a card", panel.total.isVisible());
		assertTrue(SidebarWords.press(panel, "All monsters ›"));
		assertTrue("under the list", panel.total.isVisible());
		assertTrue(SidebarWords.press(panel, "Abyssal demon"));
		assertFalse("on a card opened from the list", panel.total.isVisible());
	}

	@Test
	public void theBoxUsesThePinnedRowAndExpiresWithTheCard()
	{
		kill("Abyssal demon", 995);
		log.pin("Abyssal demon", "Abyssal whip");
		DropLuckInfoBox.Glance glance = log.glance();
		assertTrue(glance.tooltip, glance.tooltip.contains("Abyssal whip"));
		DropLuckInfoBox box = new DropLuckInfoBox(new BufferedImage(20, 20, BufferedImage.TYPE_INT_ARGB),
			new MapCompanionPlugin(), glance);
		assertEquals("1", box.getText());
		assertEquals(glance.color, box.getTextColor());
		assertEquals(glance.tooltip, box.getTooltip());
		now += LootLog.CURRENT_MS + 1;
		assertTrue(log.glance() == null);
	}

	@Test
	public void aRaidNamesTheActivityAndPicturesAUniqueInTheBox()
	{
		log.recordRaid(RaidOdds.XERIC, Arrays.asList(new ItemStack(995, 1)),
			item -> RaidOdds.xeric(item, false, 60_000, 30_000));
		panel.refresh();
		assertTrue(words(), words().contains("Last completed just now · 1 recorded raid"));
		var raid = log.monsters().get(0);
		var lead = DropLuckView.selected(raid, null, null);
		assertEquals("Any unique", lead.item);
		assertEquals("Arcane prayer scroll", DropLuckView.pictured(raid, lead).item);
		assertTrue(SidebarWords.press(panel, "All monsters ›"));
		assertTrue(words(), words().contains("Latest Chambers of Xeric"));
		now += LootLog.CURRENT_MS + 1;
		panel.refresh();
		assertTrue(SidebarWords.press(panel, "Close"));
		assertFalse(words(), words().contains("Last monster killed"));
	}

	@Test
	public void aBigSearchCountsFiveSearchesOnTheCard()
	{
		log.recordSearches(RewardReaders.TEMPOROSS, Arrays.asList(new ItemStack(995, 1)), 5);
		panel.refresh();
		assertTrue(words(), words().contains("Last searched just now · 5 recorded searches"));
		assertTrue(words(), words().contains("Next 100 searches"));
		assertTrue(panel.total.getText(), panel.total.getText().contains("5 searches counted"));
	}
}
