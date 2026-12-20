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

import java.awt.*;
import java.awt.event.*;
import java.awt.image.*;
import java.util.*;
import java.util.List;
import javax.annotation.*;
import javax.swing.*;
import javax.swing.border.*;
import net.runelite.client.ui.*;
import net.runelite.client.ui.components.*;
import net.runelite.client.util.*;
import static com.pbolduc.mapcompanion.DropLuckView.*;
import static com.pbolduc.mapcompanion.DropOdds.*;
import static com.pbolduc.mapcompanion.LootLog.*;
import static com.pbolduc.mapcompanion.MapCompanionPanel.*;
import static javax.swing.SwingConstants.*;
import static net.runelite.client.ui.ColorScheme.*;

/**
 * Drop luck in the sidebar: one monster's card, or the list of every monster tracked.
 *
 * <p>Every word comes from {@link DropLuckView}; this class decides only where it goes. It is
 * rebuilt when what it shows changes — never on the once-a-second refresh alone — because a rebuild
 * under the cursor takes away the row being clicked and the text being typed into the search.
 *
 * <p>Two views, swapped in place, the way RuneLite's own loot tracker and hiscores panels swap
 * theirs: the card, with "All monsters ›" in its corner, and the list, with "Close" in its. A
 * monster opened from the list stays open until the reader closes it. If they were killing
 * something when they opened it, a "Now killing" bar takes them back — nothing jumps on its own.
 */
final class DropLuckPanel extends JPanel
{
	/** The sidebar's column inside the companion panel's ten-pixel insets. */
	private static final int WIDTH = PluginPanel.PANEL_WIDTH - 20, TEXT_WIDTH = WIDTH - 16;
	/** A drop row's 2px edge and its 4px and 2px insets, which its words are wrapped inside of. */
	private static final int ROW_EDGES = 8;
	/** A 32px picture as {@link Picture} lays it out, two wider than tall. */
	private static final int ROW_PICTURE = 34;
	/** Between a row's picture, words and count, and the Now killing bar's words and Back. */
	private static final int ROW_GAP = 6;
	/**
	 * A card's table folds to its first eight rows past ten, as the map's does, because the answer is
	 * under the rows: Barrows' 24 pieces put the verdict two screens below the row it is about. Past
	 * ten, since a fold hiding one or two rows costs a press for a row.
	 */
	private static final int FOLD_PAST = 10, CLOSED_ROWS = 8;

	/** The section's name, as the sidebar heads its others. */
	static final String HEADING = "Drop luck";

	static final Color LUCKY = new Color(0x4ade80), DRY = new Color(0xf59e0b),
		VERY_DRY = new Color(0xf87171), NORMAL = new Color(0xa1a1aa);
	private static final Color TRACK_MIDDLE = new Color(0x71717a);

	/**
	 * Where an item's picture comes from: the game's own sprite through {@link ItemManager}, which
	 * caches them, or — for the renderer that photographs this panel — the same sprites from files.
	 */
	interface Pictures
	{
		/** The picture, possibly still loading; {@code loaded} runs when it is ready. Null for none. */
		@Nullable
		BufferedImage image(int itemId, Runnable loaded);

		/** Whether the monster has an icon of its own, which {@link #monster} puts beside its name. */
		default boolean hasMonster(String npc)
		{
			return false;
		}

		/** Give {@code label} the monster's icon, now or once the game's sprite has loaded. */
		default void monster(String npc, JLabel label)
		{
		}
	}

	/** A monster's icon is the game's boss icon, 25px; its name sits this much right of the icon's edge. */
	static final int MONSTER_ICON = 25;
	private static final int MONSTER_GAP = 5;
	/** Swing adds a pixel to the width of an HTML label with an icon. */
	private static final int ICON_SPACE = MONSTER_ICON + MONSTER_GAP + 1;

	/**
	 * A monster's name, with its icon to the left where it has one. The icon's room is held from the
	 * start, so a sprite still loading does not move the name or the rows under it when it arrives.
	 */
	private JLabel monsterName(String npc, int width, boolean large)
	{
		boolean icon = pictures != null && pictures.hasMonster(npc);
		var name = wrapped(npc, Color.WHITE, width - (icon ? ICON_SPACE : 0));
		if (large)
		{
			regular(name);
		}
		if (icon)
		{
			name.setIcon(new ImageIcon(new BufferedImage(MONSTER_ICON, MONSTER_ICON, BufferedImage.TYPE_INT_ARGB)));
			name.setIconTextGap(MONSTER_GAP);
			pictures.monster(npc, name);
		}
		return name;
	}

	private final LootLog log;
	/** Null in tests, where there are no pictures to fetch; rows keep their space. */
	@Nullable
	private final Pictures pictures;
	/** Where the card's fold is kept, as the task cards keep theirs. Null: the card never folds. */
	@Nullable
	private final ConfigStore settings;
	/** The fold's key, beside the task cards' "farmRunFolded" and the rest. */
	static final String FOLDED = "dropLuckFolded";

	private enum View
	{
		CARD,
		LIST
	}

	private View view = View.CARD;
	/** Whether the card's own head row says "Drop luck"; see {@link #namesItself}. */
	private boolean namesItself;
	final JLabel total = label("", SUBTLE);
	/** The monster opened from the list; null means "the default one" — see DropLuckView. */
	@Nullable
	private String opened;
	/** The drop chosen on the card, per monster shown. */
	private final Map<String, String> chosen = new HashMap<>();
	/** The monster whose long table is unfolded, so another monster's card opens folded. */
	@Nullable
	private String allOf;
	private Sort sort = Sort.RECENT;
	/** Kept across rebuilds so typing is never interrupted; only the results under it are rebuilt. */
	private final IconTextField search = new IconTextField();
	private final JPanel results = column();
	private String drawn = "";

	DropLuckPanel(LootLog log, @Nullable Pictures pictures, @Nullable ConfigStore settings)
	{
		this.log = log;
		this.pictures = pictures;
		this.settings = settings;
		column(this, PANEL);
		search.setIcon(IconTextField.Icon.SEARCH);
		search.setBackground(SURFACE);
		search.setHoverBackgroundColor(DARKER_GRAY_HOVER_COLOR);
		searchSize(search, WIDTH);
		left(search);
		onEdit(search.getDocument(), this::redrawResults);
	}

	/**
	 * Whether this panel's first row says "Drop luck", so the sidebar's own heading over it would say
	 * it twice. The card's head row has an eyebrow on the left — "Last monster killed" — which is
	 * empty while the card is the monster being killed or one opened from the list; there the
	 * section's name takes the empty place, beside All monsters, rather than a row of its own above.
	 */
	boolean namesItself()
	{
		return namesItself;
	}

	/** Whether there is anything to show at all; the companion panel hides the section otherwise. */
	boolean hasContent()
	{
		return !log.monsters().isEmpty();
	}

	/**
	 * Called once a second on the event thread. Redraws only when the words would change.
	 *
	 * <p>The fingerprint is the view's own text, minute-rounded ages included, so "2 h ago" ticking
	 * over to "3 h ago" redraws and a second passing does not.
	 */
	void refresh()
	{
		var now = nowMs();
		var monsters = log.monsters();
		var current = log.current();
		var pin = log.pin();
		var print = new ViewKey();
		print.add(view, opened, sort, current, pin == null ? "" : pin[0] + "/" + pin[1], chosen);
		for (var monster : monsters)
		{
			print.add(monster.npc, monster.kills, ago(now - monster.lastKillMs),
				log.taskRemaining(monster.npc));
			monster.drops.forEach(drop -> print.add(drop.item, drop.obtained, drop.sinceLast));
		}
		if (print.toString().equals(drawn))
		{
			return;
		}
		drawn = print.toString();
		rebuild(monsters, current, pin, now);
	}

	private void invalidateAndRefresh()
	{
		drawn = "";
		refresh();
	}

	private void rebuild(List<Monster> monsters, @Nullable String current, @Nullable String[] pin, long now)
	{
		/*
		 * A kill while the list is open redraws it, and removing the focused search field sends the
		 * focus elsewhere — the next keystrokes went nowhere, every few seconds of a grind. The field
		 * itself is kept across rebuilds, so giving the focus back is all a redraw owes it.
		 */
		boolean typing = containsFocus(search);
		removeAll();
		try
		{
			build(monsters, current, pin, now);
		}
		finally
		{
			if (typing && view == View.LIST)
			{
				search.requestFocusInWindow();
			}
		}
	}

	private static boolean containsFocus(Component component)
	{
		if (component.isFocusOwner())
		{
			return true;
		}
		if (component instanceof Container)
		{
			for (Component child : ((Container) component).getComponents())
			{
				if (containsFocus(child))
				{
					return true;
				}
			}
		}
		return false;
	}

	private void build(List<Monster> monsters, @Nullable String current, @Nullable String[] pin, long now)
	{
		namesItself = false;
		setWrapped(total, countedText(monsters), WIDTH);
		visible(!monsters.isEmpty(), total);
		if (monsters.isEmpty())
		{
			relayout(this);
			return;
		}
		var now0 = find(monsters, current);
		Monster shown = view == View.CARD
			? (opened != null ? find(monsters, opened) : defaultMonster(monsters, current, pin))
			: null;
		if (view == View.CARD && opened != null && shown == null)
		{
			/* The opened monster left the log (forgotten, or evicted); fall back rather than show nothing. */
			opened = null;
			shown = defaultMonster(monsters, current, pin);
		}
		var bar = now0 != null && (view == View.LIST || shown == null || !shown.npc.equals(now0.npc));
		if (bar)
		{
			add(nowBar(now0));
			add(gap(6));
		}
		if (view == View.LIST)
		{
			buildList(monsters, pin, now, bar);
		}
		else if (shown != null)
		{
			buildCard(shown, now0 != null && now0.npc.equals(shown.npc), pin, now, !bar);
		}

		relayout(this);
	}

	private JComponent nowBar(Monster monster)
	{
		var back = label("Back ›", BRAND_ORANGE);
		/*
		 * Wrapped beside Back, inside the bar's 1px line and 6px insets: unwrapped, a markup label is cut
		 * without an ellipsis, and "Duke Sucellus (awakened)" would lose the word that tells its log apart.
		 */
		int width = WIDTH - 14 - ROW_GAP - widthOf(back);
		var bar = bar(ROW_GAP, new Color(0x3a2e1a), null, label("<html><body width='" + width
			+ "'>" + ("kill".equals(monster.unit) ? "Now killing " : "Latest ") + "<font color='#ffffff'>"
			+ escape(monster.npc) + "</font></body></html>",
			SUBTLE), back);
		bar.setBorder(new CompoundBorder(
			BorderFactory.createLineBorder(new Color(0x7a5410)), new EmptyBorder(3, 6, 3, 6)));
		clickable(bar, () -> open(null, null));
		return fill(bar);
	}

	private void buildCard(Monster monster, boolean isNow, @Nullable String[] pin, long now, boolean first)
	{
		var pinnedHere = pin != null && monster.npc.equalsIgnoreCase(pin[0]);
		var eyebrow = eyebrow(monster, opened != null, isNow, pinnedHere);
		/* Only as the first row: under the Now killing bar it would name the section halfway down it. */
		namesItself = first && eyebrow.isEmpty();
		var left = label(namesItself ? HEADING : eyebrow, SUBTLE);
		if (namesItself)
		{
			bold(left);
		}
		add(fill(bar(0, PANEL, left, null,
			link(opened != null ? "‹ All monsters" : "All monsters ›", () ->
		{
			view = View.LIST;
			opened = null;
			invalidateAndRefresh();
		}))));

		var card = card();
		Integer taskLeft = isNow ? log.taskRemaining(monster.npc) : null;
		var selected = selected(monster, chosen.get(monster.npc), pin);
		/*
		 * The card folds to its verdict, as the task cards over it fold to their heading, so a player
		 * not watching their luck keeps three lines of it on Home rather than a screen. Only the card
		 * Home leads with: one opened from All monsters was asked for, and opens in full.
		 */
		var foldable = settings != null && opened == null && selected != null;
		var folded = foldable && settings.on(FOLDED);
		var fold = linkButton(folded ? "▸" : "▾");
		fold.setName(FOLDED);
		hint(fold, folded ? "Show" : "Hide");
		fold.setHorizontalAlignment(RIGHT);
		onClick(fold, () ->
		{
			settings.set(FOLDED, Boolean.toString(!folded));
			invalidateAndRefresh();
		});
		/*
		 * Wrapped and not bold: RuneLite's font has no bold face, so a derived bold is drawn wider
		 * than it is measured and "Abyssal demon" lost its last letter.
		 */
		var name = monsterName(monster.npc, TEXT_WIDTH - (foldable ? widthOf(fold) + 4 : 0), true);
		if (foldable)
		{
			foldWith(name, fold);
		}
		card.add(foldable ? fill(bar(0, SURFACE, name, null, fold), SURFACE) : name);
		if (folded)
		{
			/* The verdict, then which drop it is about: the two facts the open card leads its detail with. */
			var detail = detail(monster, selected, taskLeft, log.boostedNow(monster.npc, selected.boostWhen));
			card.add(inset(4));
			card.add(regular(wrapped(detail.verdict, Color.WHITE, TEXT_WIDTH)));
			card.add(wrapped(selected.item + " · " + context(monster, isNow, taskLeft, now), SUBTLE, TEXT_WIDTH));
			add(card);
			return;
		}
		card.add(wrapped(context(monster, isNow, taskLeft, now), taskLeft != null ? BRAND_ORANGE : SUBTLE,
			TEXT_WIDTH));
		card.add(inset(6));

		if (monster.drops.isEmpty())
		{
			card.add(note(Words.of("luck.noDrops")));
			add(card);
			return;
		}
		/* "Any unique" first, and by name: it is built afresh on every call, so never the same object. */
		var rows = new ArrayList<Drop>(monster.drops);
		var any = anyUnique(monster);
		if (any != null)
		{
			rows.add(0, any);
		}
		/* The selected and pinned rows stay drawn wherever they sit, so the details are about a row on screen. */
		var shortened = rows.size() > FOLD_PAST && !monster.npc.equals(allOf);
		int hidden = 0;
		for (int i = 0; i < rows.size(); i++)
		{
			var drop = rows.get(i);
			var pinned = pinnedHere && drop.item.equalsIgnoreCase(pin[1]);
			var chosenHere = selected != null && drop.item.equals(selected.item);
			if (!shortened || i < CLOSED_ROWS || chosenHere || pinned)
			{
				card.add(dropRow(monster, drop, chosenHere, pinned));
			}
			else
			{
				hidden++;
			}
		}
		if (rows.size() > FOLD_PAST)
		{
			card.add(link(shortened ? "Show all " + monster.drops.size() + " · " + Words.count(hidden, "more drop")
				: "Show fewer", () ->
			{
				allOf = shortened ? monster.npc : null;
				invalidateAndRefresh();
			}));
		}
		if (selected != null)
		{
			card.add(inset(6));
			/* A one-pixel gap in the page's colour, between the drops and the one picked. */
			stack(card, gap(1), inset(6));
			buildDetail(card, monster, selected, pinnedHere && selected.item.equalsIgnoreCase(pin[1]), taskLeft);
		}
		add(card);
	}

	private JComponent dropRow(Monster monster, Drop drop, boolean selected, boolean pinned)
	{
		Color bg = selected ? DARKER_GRAY_HOVER_COLOR : SURFACE;
		var count = column(bg);
		var n = new JLabel(DropOdds.count(drop.obtained), RIGHT);
		regular(n);
		n.setForeground(drop.obtained > 0 ? Color.WHITE : SUBTLE);
		n.setAlignmentX(Component.RIGHT_ALIGNMENT);
		count.add(n);
		var luck = rowLuck(monster, drop);
		if (luck.word != null)
		{
			count.add(chip(luck));
		}
		/*
		 * The words take what the picture, the count and the row's edges leave, as fact() does. A markup
		 * label keeps the width it was wrapped at and is cut mid-letter past the room it is given, and the
		 * count is as wide as its chip, "Dry" to "Very lucky", so one width for every row fits none.
		 */
		int textWidth = TEXT_WIDTH - ROW_EDGES - ROW_PICTURE - 2 * ROW_GAP - widthOf(count);
		var words = column(bg);
		/* The pinned drop's name is orange, the sidebar's own accent: an emoji pin is not in RuneLite's font. */
		words.add(wrapped(drop.item, pinned ? BRAND_ORANGE : Color.WHITE, textWidth));
		words.add(wrapped(rowDetail(monster, drop, log.boostedNow(monster.npc, drop.boostWhen)),
			SUBTLE, textWidth));
		var row = bar(ROW_GAP, bg, ANY.equals(drop.item) ? anyPicture(monster, bg)
			: new Picture(drop.itemId, 32, drop.obtained > 0 || drop.oneIn != null, -1), words, count);
		row.setBorder(new CompoundBorder(
			new MatteBorder(0, 2, 0, 0, selected ? BRAND_ORANGE : bg),
			new EmptyBorder(3, 4, 3, 2)));
		left(capped(row));
		clickable(row, () ->
		{
			chosen.put(monster.npc, drop.item);
			invalidateAndRefresh();
		});
		return row;
	}

	/** "Any unique" is no one item: four of the drops it adds up, at half size, stand for it. */
	private JComponent anyPicture(Monster monster, Color bg)
	{
		var grid = new JPanel(new GridLayout(2, 2, 0, 0));
		grid.setBackground(bg);
		for (var drop : monster.drops)
		{
			if (grid.getComponentCount() < 4 && uniquePicture(monster, drop))
			{
				grid.add(new Picture(drop.itemId, 16, true, -1));
			}
		}
		/*
		 * Filled to four, so the pictures read across and then down as the website's grid does: a grid
		 * with rows set works out its own columns, and gave two pictures one column, one over the other.
		 */
		while (grid.getComponentCount() < 4)
		{
			var blank = new JPanel();
			blank.setBackground(bg);
			grid.add(blank);
		}
		var d = new Dimension(ROW_PICTURE, 32);
		grid.setPreferredSize(d);
		grid.setMaximumSize(d);
		return grid;
	}

	/** One fact on one line: its name on the left in grey, its number on the right in white. */
	private static JComponent fact(String label, String value)
	{
		var number = regular(label(value, Color.WHITE));
		return fill(bar(6, SURFACE, null,
			wrapped(bracketsWhole(label), SUBTLE, TEXT_WIDTH - widthOf(number) - 6), number),
			SURFACE);
	}

	/**
	 * A label's bracketed part kept on one line: "Rest of this Slayer task (37 kills)" is wider than the
	 * room beside its chance, and would break inside the brackets, a count on one line and "kills)" on
	 * the next. The spaces in the brackets become non-breaking, so the brackets go down a line whole.
	 * The words stay the website's; only where they may break changes.
	 */
	static String bracketsWhole(String label)
	{
		return label.replaceAll(" (?=[^(]*\\))", String.valueOf((char) 0xa0));
	}

	private void buildDetail(JPanel card, Monster monster, Drop drop, boolean pinned, @Nullable Integer taskLeft)
	{
		var detail = detail(monster, drop, taskLeft, log.boostedNow(monster.npc, drop.boostWhen));
		/* The pin is a drop's name on the wire, and no item is called "Any unique": it has none. */
		var pinnable = !ANY.equals(drop.item);
		var pin = smallButton(pinned ? "Pinned" : "Pin");
		pin.setFocusable(false);
		if (pinned)
		{
			pin.setForeground(BRAND_ORANGE);
		}
		hint(pin, pinned ? Words.of("luck.unpinTip") : Words.of("luck.pinTip"));
		onClick(pin, () ->
		{
			if (pinned)
			{
				log.pin(null, null);
			}
			else
			{
				log.pin(monster.npc, drop.item);
			}
			invalidateAndRefresh();
		});
		/*
		 * The verdict leads, with Pin beside it. The selected row above already names the drop and wears
		 * the orange edge, so a heading naming it again under the rule was the same words twice.
		 */
		var pinAtTop = new JPanel(new BorderLayout());
		pinAtTop.setBackground(SURFACE);
		pinAtTop.add(pin, BorderLayout.NORTH);
		card.add(fill(bar(6, SURFACE, null,
			regular(wrapped(detail.verdict, Color.WHITE, TEXT_WIDTH - (pinnable ? widthOf(pin) + 6 : 0))),
			pinnable ? pinAtTop : null), SURFACE));
		card.add(inset(5));
		/* Each fact once, on its own line. Two labels, not one with a <font size>: markup leaves RuneLite's font. */
		if (detail.had != null)
		{
			stack(card, fact("Had", detail.had), inset(3));
		}
		card.add(fact(detail.sinceLabel, detail.sinceValue));
		if (detail.sinceComparison != null)
		{
			card.add(note(detail.sinceComparison));
		}
		if (detail.drierThan >= 0)
		{
			stack(card, inset(3), new Strip(detail.drierThan));
			var ends = new JPanel(new GridLayout(1, 3));
			ends.setBackground(SURFACE);
			ends.add(label("Lucky", SUBTLE));
			var typical = label("Typical", SUBTLE);
			typical.setHorizontalAlignment(CENTER);
			ends.add(typical);
			var dry = label("Dry", SUBTLE);
			dry.setHorizontalAlignment(RIGHT);
			ends.add(dry);
			card.add(fill(ends, SURFACE));
		}
		if (detail.aheadLabel != null)
		{
			stack(card, inset(5), fact(detail.aheadLabel, detail.aheadValue));
		}
	}

	private void buildList(List<Monster> monsters, @Nullable String[] pin, long now, boolean hasBack)
	{
		/* The sidebar's own heading says "Drop luck" over the list, so this row names only the list, as the website's does. */
		add(fill(bar(0, PANEL, label("Your monsters", SUBTLE),
			null, hasBack ? null : link("Close", () -> open(null, null)))));
		stack(this, gap(4), search, gap(4));
		var sorts = new JPanel(new GridLayout(1, 3));
		sorts.setBackground(PANEL);
		for (var option : Sort.values())
		{
			var button = bare(small(new JButton(option.label)), 0, 0, 0);
			button.setHorizontalAlignment(CENTER);
			var chosen = option == sort;
			button.setBorder(new CompoundBorder(new MatteBorder(0, 0, 2, 0, chosen ? BRAND_ORANGE : SURFACE),
				new EmptyBorder(3, 0, 3, 0)));
			button.setBorderPainted(true);
			button.setFocusable(false);
			button.setForeground(chosen ? Color.WHITE : SUBTLE);
			button.setRolloverEnabled(true);
			button.getModel().addChangeListener(e ->
				button.setForeground(chosen || button.getModel().isRollover() ? Color.WHITE : SUBTLE));
			onClick(button, () ->
			{
				sort = option;
				invalidateAndRefresh();
			});
			sorts.add(button);
		}
		add(fill(sorts));
		add(gap(6));
		add(results);
		fillResults(monsters, pin, now);
	}

	private void redrawResults()
	{
		if (view != View.LIST)
		{
			return;
		}
		fillResults(log.monsters(), log.pin(), nowMs());
		relayout(results);
	}

	private void fillResults(List<Monster> monsters, @Nullable String[] pin, long now)
	{
		results.removeAll();
		var query = search.getText();
		var searching = !Words.blank(query);
		Monster pinnedMonster = pin == null ? null : find(monsters, pin[0]);
		if (!searching && pinnedMonster != null)
		{
			for (var drop : pinnedMonster.drops)
			{
				if (drop.item.equalsIgnoreCase(pin[1]))
				{
					stack(results, section("Pinned"), pinnedRow(pinnedMonster, drop), gap(4));
				}
			}
		}
		var shown = DropLuckView.list(monsters, query, sort, pin);
		results.add(section(searching ? shown.size() + " found"
			: Words.count(monsters.size(), "monster") + " tracked"));
		if (shown.isEmpty())
		{
			results.add(wrapped("Nothing tracked matches “" + query.trim() + "”.", SUBTLE, WIDTH));
		}
		shown.forEach(monster -> results.add(monsterRow(monster, pin, now)));
	}

	private JComponent pinnedRow(Monster monster, Drop drop)
	{
		var row = new JPanel(new BorderLayout(ROW_GAP, 0));
		row.setBackground(DARKER_GRAY_HOVER_COLOR);
		row.setBorder(new CompoundBorder(
			new MatteBorder(0, 2, 0, 0, BRAND_ORANGE), new EmptyBorder(3, 4, 3, 4)));
		row.add(new Picture(drop.itemId, 26, true, -1), BorderLayout.WEST);
		/* The words get what the 2px edge, the 4px insets, the picture and the chip leave, as a drop row's do. */
		int textWidth = WIDTH - 10 - 28 - ROW_GAP;
		JPanel side = null;
		if (drop.oneIn != null)
		{
			int shown = DropOdds.shown(DropOdds.within(drop.rate(), drop.sinceKills()));
			Luck luck = shown >= DropOdds.VERY ? Luck.VERY_DRY : shown >= DropOdds.NOTABLE ? Luck.DRY : Luck.NORMAL;
			/* In a column of its own, so the chip keeps its height rather than filling the row's. */
			side = column(DARKER_GRAY_HOVER_COLOR);
			side.add(chip(luck));
			textWidth -= ROW_GAP + widthOf(side);
		}
		var words = column(DARKER_GRAY_HOVER_COLOR);
		words.add(wrapped(drop.item, BRAND_ORANGE, textWidth));
		/* As the list chip's tooltip says it: a drop never had has no last one to count from. */
		words.add(wrapped(monster.npc + " · " + units(monster, drop.sinceLast)
			+ (drop.obtained > 0 ? " since last" : " without one"), SUBTLE, textWidth));
		row.add(words, BorderLayout.CENTER);
		if (side != null)
		{
			row.add(side, BorderLayout.EAST);
		}
		left(capped(row));
		clickable(row, () -> open(monster.npc, drop.item));
		return row;
	}

	private JComponent monsterRow(Monster monster, @Nullable String[] pin, long now)
	{
		var row = column();
		row.setBorder(new CompoundBorder(
			new MatteBorder(1, 0, 0, 0, SURFACE), new EmptyBorder(5, 2, 5, 2)));
		/* Keep the count beside the name when it fits. Swing clips a word wider than
		 * the remaining space, so give the name its own line in that case. */
		var meta = label(listMeta(monster, now), SUBTLE);
		int available = WIDTH - 8 - widthOf(meta);
		var name = monsterName(monster.npc, available, false);
		if (widthOf(name) > available)
		{
			setWrapped(name, monster.npc, WIDTH - 4 - (name.getIcon() == null ? 0 : ICON_SPACE));
			stack(row, left(name), left(meta));
		}
		else
		{
			top(meta);
			row.add(fill(bar(4, PANEL, null, name, meta)));
		}
		var icons = new JPanel(new FlowLayout(FlowLayout.LEFT, 3, 3));
		icons.setBackground(PANEL);
		var standing = standing(monster, pin);
		var dry = dryNow(standing);
		JLabel chip = null;
		if (dry != Luck.NONE)
		{
			chip = chip(dry);
			chip.setText(nowWord(dry));
			hint(chip, standingNote(standing, monster));
		}
		/*
		 * The chip is about one drop, so that drop is outlined in the chip's colour and always among
		 * those drawn: a chip beside six sprites said "Dry" without saying of what. The row is one line
		 * and its flow puts what passes the column's edge on a second line the row has no height for,
		 * so the chip takes its width first and the sprites, 24px and a 3px gap each, what the row's
		 * insets and the flow's two end gaps leave: five beside "Dry now", four beside "Very dry now".
		 */
		int room = chip == null ? 6 : Math.max(1, Math.min(6, (WIDTH - 10 - widthOf(chip)) / 27));
		var drawn = new ArrayList<Drop>(monster.drops.subList(0, Math.min(room, monster.drops.size())));
		/* Any unique has no picture of its own, so its commonest piece is outlined for it, as on the map. */
		Drop marked = dry == Luck.NONE ? null : pictured(monster, standing.drop);
		if (marked != null && !drawn.contains(marked))
		{
			drawn.set(drawn.size() - 1, marked);
		}
		for (var drop : drawn)
		{
			var tile = new Picture(drop.itemId, 22, drop.obtained > 0, drop.obtained);
			hint(tile, drop.item + ": " + DropOdds.count(drop.obtained));
			if (drop == marked)
			{
				tile.outline = dry == Luck.VERY_DRY ? VERY_DRY : DRY;
			}
			icons.add(tile);
		}
		if (chip != null)
		{
			icons.add(chip);
		}
		if (monster.drops.isEmpty())
		{
			icons.add(label("No notable drops yet", SUBTLE));
		}
		row.add(fill(icons));
		capped(row);
		clickable(row, () -> open(monster.npc, null));
		return row;
	}

	/** A card's grey line of small print. */
	private static JLabel note(String text)
	{
		return wrapped(text, SUBTLE, TEXT_WIDTH);
	}

	/** Space between a card's lines, in the card's own grey. */
	private static JPanel inset(int height)
	{
		return gap(height, SURFACE);
	}

	private void open(@Nullable String npc, @Nullable String item)
	{
		view = View.CARD;
		opened = npc;
		if (item != null)
		{
			chosen.put(npc, item);
		}
		invalidateAndRefresh();
	}

	/**
	 * An item's picture, or the space for one.
	 *
	 * <p>Painted rather than set as an icon, so a drop not had yet can be drawn grey and faint — the
	 * collection log's own way of saying "not yet" — and a count can sit on the corner the way the
	 * game prints a stack. A picture still loading paints nothing and repaints when it arrives.
	 */
	private final class Picture extends JComponent
	{
		private final int size;
		private final boolean had;
		/** Drawn on the corner when positive; -1 for none. */
		private final int count;
		@Nullable
		private final BufferedImage image;
		/** A line round the tile in this colour, for the one drop a list row's chip is about. */
		@Nullable
		private Color outline;

		Picture(int itemId, int size, boolean had, int count)
		{
			this.size = size;
			this.had = had;
			this.count = count;
			image = pictures == null || itemId <= 0 ? null : pictures.image(itemId, this::repaint);
			fixed(this, size + 2, size);
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			if (outline != null)
			{
				g.setColor(outline);
				g.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
			}
			if (image == null)
			{
				return;
			}
			var g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
			var drawn = image;
			if (!had)
			{
				/*
				 * Greyed on every paint rather than once: a sprite still loading has its final size
				 * and blank pixels, so a cached grey copy of it would stay blank. It is 36 by 32.
				 */
				g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.35f));
				drawn = ImageUtil.grayscaleImage(image);
			}
			double scale = Math.min((double) size / image.getHeight(), (double) (size + 2) / image.getWidth());
			int w = (int) Math.round(image.getWidth() * scale);
			int h = (int) Math.round(image.getHeight() * scale);
			g2.drawImage(drawn, (getWidth() - w) / 2, (getHeight() - h) / 2, w, h, null);
			if (count > 0)
			{
				g2.setComposite(AlphaComposite.SrcOver);
				g2.setFont(FontManager.getRunescapeSmallFont());
				var text = count > 999 ? "999+" : Integer.toString(count);
				int x = getWidth() - g2.getFontMetrics().stringWidth(text) - 1;
				int y = getHeight() - 1;
				g2.setColor(Color.BLACK);
				g2.drawString(text, x + 1, y + 1);
				g2.setColor(Color.YELLOW);
				g2.drawString(text, x, y);
			}
			g2.dispose();
		}
	}

	/**
	 * Where a wait sits among players, from lucky to dry.
	 *
	 * <p>Not a progress bar: it does not fill towards a guaranteed drop, because there is none. The
	 * dot moves right as a wait grows past what most players see and jumps back left when the drop
	 * lands. The middle tick is the median player.
	 */
	static final class Strip extends JComponent
	{
		/**
		 * The website's LuckStrip, colours and stops: grey through the typical middle, Dry's amber inside
		 * the Dry band and Very dry's red at the end, so a wait sits on the colour its verdict's chip has.
		 */
		private static final float[] STOPS = {0f, 0.35f, 0.65f, 0.85f, 1f};
		private static final Color[] BANDS = {LUCKY, TRACK_MIDDLE, TRACK_MIDDLE, DRY, VERY_DRY};
		private final double at;

		Strip(double at)
		{
			this.at = Math.max(0.01, Math.min(0.99, at));
			var d = new Dimension(TEXT_WIDTH, 16);
			setPreferredSize(d);
			capped(this);
			setAlignmentX(Component.LEFT_ALIGNMENT);
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			var g2 = SidebarIcons.smooth(g);
			int w = getWidth() - 8;
			int x0 = 4;
			int y = 5;
			int half = w / 2;
			/* A gradient needs two distinct points, which a strip squeezed to nothing would not give it. */
			g2.setPaint(new LinearGradientPaint(x0, 0, x0 + Math.max(1, w), 0, STOPS, BANDS));
			g2.fillRect(x0, y, w, 6);
			g2.setColor(new Color(0x9ca3af));
			g2.fillRect(x0 + half, y - 3, 1, 12);
			int cx = x0 + (int) Math.round(w * at);
			g2.setColor(SURFACE);
			g2.fillOval(cx - 7, y - 4, 14, 14);
			g2.setColor(Color.WHITE);
			g2.fillOval(cx - 5, y - 2, 10, 10);
			g2.dispose();
		}
	}

	private static JLabel chip(Luck luck)
	{
		var chip = new JLabel(luck.word == null ? "" : luck.word);
		chip.setOpaque(true);
		small(chip);
		pad(chip, 0, 4, 0, 4);
		Color bg = luck.lucky() ? LUCKY : luck == Luck.VERY_DRY ? VERY_DRY : luck.dry() ? DRY : NORMAL;
		chip.setBackground(bg);
		chip.setForeground(new Color(0x18181b));
		/* Against a column's right edge where it sits in one; a flow of pictures ignores it. */
		chip.setAlignmentX(Component.RIGHT_ALIGNMENT);
		return chip;
	}

	private void clickable(JComponent component, Runnable action)
	{
		component.setCursor(HAND);
		/* Clicked rather than released: a press dragged off the row and let go elsewhere is not a choice. */
		var press = new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				action.run();
			}
		};
		addMouse(component, press);
	}

	/** Children too: a click on a row's words is a click on the row. Buttons keep their own. */
	private static void addMouse(Component component, MouseAdapter listener)
	{
		if (component instanceof JButton)
		{
			return;
		}
		component.addMouseListener(listener);
		if (component instanceof Container)
		{
			for (Component child : ((Container) component).getComponents())
			{
				addMouse(child, listener);
			}
		}
	}

	private JComponent link(String text, Runnable action)
	{
		var link = label(text, BRAND_ORANGE);
		clickable(link, action);
		return link;
	}

	private static JLabel section(String text)
	{
		var label = label(text, SUBTLE);
		pad(label, 4, 0, 2, 0);
		return label;
	}

	private static JLabel label(String text, Color color)
	{
		var label = small(new JLabel(text));
		label.setForeground(color);
		return label;
	}

	private static JPanel card()
	{
		var card = column(SURFACE);
		pad(card, 7, 8, 8, 8);
		return card;
	}

	/** Counts in their own units, or attempts if the list spans different activities. */
	static String countedText(List<Monster> monsters)
	{
		if (monsters.isEmpty())
		{
			return "";
		}
		var first = monsters.get(0);
		long total = attempts(monsters);
		boolean mixed = monsters.stream().anyMatch(m -> !first.unit.equals(m.unit));
		String count = mixed ? DropOdds.count(total) + " attempts" : units(first, total);
		if (monsters.size() == 1)
		{
			return count + " counted";
		}
		return count + " across " + DropOdds.count(monsters.size()) + " sources";
	}
}
