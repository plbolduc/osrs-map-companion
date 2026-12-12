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
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import javax.annotation.Nullable;
import javax.swing.*;
import javax.swing.border.*;
import net.runelite.client.ui.ColorScheme;
import com.pbolduc.mapcompanion.DestinationRoute.View;
import com.pbolduc.mapcompanion.RelayResponse.RouteOption;
import com.pbolduc.mapcompanion.RelayResponse.RouteSummary;
import com.pbolduc.mapcompanion.RelayResponse.RouteStep;
import com.pbolduc.mapcompanion.RelayResponse.RoutePreview;
import static com.pbolduc.mapcompanion.MapCompanionPanel.*;
import static net.runelite.client.ui.ColorScheme.DARKER_GRAY_COLOR;

/**
 * The short list and the full ranking occupy the same space above the steps.
 * Folding and looking at a lock are local to this panel. Neither can reach
 * the route selection, the walking line or the map's request budget.
 */
final class RouteChoicesView
{
	// Use four pixels of padding on each side of a route card to leave space for both pictures.
	private static final int WIDTH = CARD_TEXT_WIDTH + 8;

	static EmptyBorder insets(int top)
	{
		return new EmptyBorder(top, 4, 7, 4);
	}

	// The game font has no padlock. Draw it at label size, with space for the disclosure arrow.
	private static final Icon LOCK = new Icon()
	{
		@Override
		public int getIconWidth()
		{
			return 10;
		}

		@Override
		public int getIconHeight()
		{
			return 12;
		}

		@Override
		public void paintIcon(Component c, Graphics g, int x, int y)
		{
			g.setColor(c.getForeground());
			g.drawRoundRect(x + 1, y + 5, 8, 6, 2, 2);
			g.drawArc(x + 3, y + 1, 4, 6, 0, 180);
			g.drawLine(x + 3, y + 4, x + 3, y + 5);
			g.drawLine(x + 7, y + 4, x + 7, y + 5);
			g.drawLine(x + 5, y + 7, x + 5, y + 8);
		}
	};

	private static final Color CHOSEN = new Color(0x453521);
	private static final Color INSPECTING = new Color(0x283842);
	private static final Color LINK = new Color(0x80cfff);
	private static final Color INK = ColorScheme.LIGHT_GRAY_COLOR;
	private final JPanel panel;
	private final IntConsumer choose;
	@Nullable
	private final GameSprites sprites;
	private final BiConsumer<View, String> directions;
	private final Consumer<Boolean> prefer;
	@Nullable
	private String destination;
	@Nullable
	private String peek;
	private boolean expanded;

	RouteChoicesView(JPanel panel, IntConsumer choose, @Nullable GameSprites sprites,
		BiConsumer<View, String> directions, Consumer<Boolean> prefer)
	{
		this.panel = panel;
		this.choose = choose;
		this.sprites = sprites;
		this.directions = directions;
		this.prefer = prefer;
	}

	static boolean ranked(View view)
	{
		List<RouteSummary> rows = view.comparison.all;
		return rows.stream().anyMatch(w -> w.rank != null)
			&& (rows.size() > 1 || rows.get(0).blocked);
	}

	void show(View view)
	{
		RouteComparison list = view.comparison;
		if (!view.key.equals(destination))
		{
			destination = view.key;
			expanded = false;
			peek = null;
		}
		panel.removeAll();
		if (list.all.size() > 1)
		{
			boolean faster = !expanded && list.saving > 0;
			long count = list.all.stream().filter(w -> !w.viaHouse && w.rank != null).count();
			String title = expanded ? Words.of("choices.fewer") : faster ? Words.of("choices.faster")
				: count > 1 ? String.format(Words.of("choices.compare"), count) : Words.of("choices.more");
			JButton fold = small(new JButton(title + (expanded ? " ▴" : " ▾")));
			if (faster)
			{
				fold.setIcon(LOCK);
				fold.setIconTextGap(2);
				fold.setToolTipText(Words.of("choices.explain"));
				fold.getAccessibleContext().setAccessibleName(Words.of("choices.explain"));
			}
			fold.setName("routes.compare");
			fold.setBorder(new EmptyBorder(3, 1, 3, 1));
			fold.setContentAreaFilled(false);
			fold.setForeground(faster ? MapPin.AMBER : LINK);
			fold.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			fold.addActionListener(e ->
			{
				expanded = !expanded;
				peek = null;
				show(view);
			});
			JCheckBox carried = null;
			if (list.canPrefer)
			{
				carried = small(new JCheckBox(Words.of("choices.carry"), list.prefer));
				carried.setName("routes.prefer");
				carried.setForeground(INK);
				carried.setOpaque(false);
				carried.setBorder(new EmptyBorder(0, 0, 0, 0));
				carried.setIconTextGap(2);
				carried.setToolTipText(Words.of("choices.carryTip"));
				carried.addActionListener(e -> prefer.accept(((JCheckBox) e.getSource()).isSelected()));
			}
			panel.add(left(capped(bar(2, DARKER_GRAY_COLOR, fold, null, carried))));
		}
		List<RouteSummary> rows = expanded ? list.all : list.shortList(view.way());
		for (RouteSummary way : rows)
		{
			panel.add(row(view, way));
		}
		panel.revalidate();
		panel.repaint();
	}

	private JButton row(View view, RouteSummary way)
	{
		boolean picked = way == view.way() && !way.blocked;
		boolean opened = way.blocked && way.id.equals(peek);
		int index = view.ways.indexOf(way);
		boolean remote = index < 0 && !way.blocked;
		Color ground = picked ? CHOSEN : opened ? INSPECTING : DARKER_GRAY_COLOR;
		Color ink = picked ? MapPin.AMBER : opened ? LINK : INK;
		JButton button = new JButton();
		button.setLayout(new BorderLayout(3, 0));
		button.setName((way.viaHouse ? "routes.house." : "routes.rank.") + way.rank);
		button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		button.setBackground(ground);
		button.setContentAreaFilled(false);
		button.setOpaque(true);
		button.setBorder(new CompoundBorder(new LineBorder(picked ? MapPin.AMBER : opened ? LINK : ground),
			new EmptyBorder(2, 1, 2, 1)));

		JLabel price = word(way.tiles == null ? "" : way.tiles + "t", ink);
		// The RuneLite font gives a single arrow 19 pixels. Leave room for the menu number
		// even with the rank and cost visible. The full name stays in the tooltip and speech.
		String face = way.face == null ? way.label : way.face.replace(" → Minecart ", " > Cart ").replace(" → ", " > ");
		JLabel art = picture(way);
		JLabel rank = expanded && way.rank != null ? word(way.viaHouse ? "·" : way.rank.toString(), ink) : null;
		JPanel leading = bar(2, ground, rank, art, null);
		int width = WIDTH - button.getInsets().left - button.getInsets().right;
		int roomForName = width - leading.getPreferredSize().width - price.getPreferredSize().width - 4;
		JComponent name = name(way, face, picked ? Color.WHITE : ink, ground, roomForName);
		JPanel header = bar(2, ground, leading, name, price);
		header.setPreferredSize(new Dimension(width, header.getPreferredSize().height));
		button.add(header, BorderLayout.NORTH);

		JPanel extra = column(ground);
		extra.setBorder(new EmptyBorder(0, leading.getPreferredSize().width + 2, 0, 0));
		String note = way.blocked ? opened ? Words.of("choices.needs") : Words.of("choices.locked") : remote ? Words.of("choices.get") : "";
		Integer taken = view.canFollow() ? view.way().tiles : null;
		if (way.blocked && !opened && !expanded && view.comparison.saving > 0 && !way.viaHouse && way.tiles != null)
		{
			note += " · " + Words.of("choices.saves") + " " + view.comparison.saving + "t";
		}
		if (!note.isEmpty())
		{
			extra.add(left(word(note, remote || opened ? LINK : MapPin.AMBER)));
		}
		if (opened)
		{
			int room = width - extra.getInsets().left;
			if (way.needs == null || way.needs.isEmpty())
			{
				extra.add(left(wrapped(Words.of("steps.blocked"), INK, room)));
			}
			else
			{
				for (String need : way.needs)
				{
					extra.add(left(wrapped(need, Color.WHITE, room)));
				}
			}
			if (taken != null && way.tiles != null && !taken.equals(way.tiles))
			{
				int delta = taken - way.tiles;
				extra.add(left(wrapped(Math.abs(delta) + " tiles " + (delta > 0 ? Words.of("choices.shorter") : Words.of("choices.longer")) + " than yours", INK, room)));
			}
		}
		if (extra.getComponentCount() > 0)
		{
			button.add(extra, BorderLayout.CENTER);
		}
		String tip = RouteStepsView.wayLine(way);
		if (way.face != null && !face.equals(way.face))
		{
			tip = way.face + " · " + tip;
		}
		if (way.blocked)
		{
			tip += ". " + Words.of("steps.blockedTip");
		}
		else if (remote)
		{
			tip += ". " + Words.of("choices.getTip");
		}
		button.setToolTipText("<html>" + escape(tip));
		// A short name can give the approach and menu key. Keep the full stop for speech too.
		String spoken = way.face == null || way.label.equals(way.face) ? way.label : way.face + ", " + way.label;
		button.getAccessibleContext().setAccessibleName((spoken + " " + price.getText() + " " + note).trim());
		button.addActionListener(e ->
		{
			if (way.blocked)
			{
				peek = opened ? null : way.id;
				show(view);
			}
			else if (remote)
			{
				directions.accept(view, way.id);
			}
			else if (!picked)
			{
				choose.accept(index);
			}
		});
		Dimension size = new Dimension(WIDTH, button.getLayout().preferredLayoutSize(button).height);
		button.setPreferredSize(size);
		button.setMaximumSize(size);
		return left(button);
	}

	/** The landing and the price must survive a long approach. First tighten the gap, then
	 * drop the second picture, then let Swing clip only the approach. Older replies have
	 * the same leg names but no second picture. Never infer an icon from a player's text. */
	private static JComponent name(RouteSummary way, String face, Color ink, Color ground, int room)
	{
		int split = face.indexOf(" > ");
		if (split < 1 || way.thenRide == null)
		{
			return word(face, ink);
		}
		String first = face.substring(0, split);
		JLabel item = word(first + " >", ink);
		JLabel ride = word(face.substring(split + 3), ink);
		ride.setIcon(new ImageIcon(RideIcons.image(way.thenRide)));
		ride.setIconTextGap(2);
		int gap = 2;
		if (item.getPreferredSize().width + ride.getPreferredSize().width + gap > room)
		{
			item.setText(first + ">");
			ride.setIconTextGap(1);
			gap = 1;
		}
		if (item.getPreferredSize().width + ride.getPreferredSize().width + gap <= room)
		{
			return bar(gap, ground, item, ride, null);
		}
		JLabel tail = word(face.substring(split), ink);
		if (tail.getPreferredSize().width + 20 > room)
		{
			return word(face, ink);
		}
		return bar(0, ground, null, word(first, ink), tail);
	}

	private static JLabel word(String text, Color ink)
	{
		JLabel word = label(ink);
		word.putClientProperty("html.disable", true);
		word.setText(text);
		return word;
	}

	/** A named approach keeps its picture when Get steps replaces a preview.
	 * A plain stop still needs the ride's picture, even if the directions start elsewhere. */
	@Nullable
	static RouteStep choicePicture(RouteSummary way)
	{
		if (way.itemId != null || way.spriteId != null || way instanceof RoutePreview)
		{
			RouteStep picture = new RouteStep();
			picture.itemId = way.itemId;
			picture.spriteId = way.spriteId;
			picture.rideIcon = way instanceof RoutePreview ? ((RoutePreview) way).rideIcon : null;
			return picture;
		}
		List<RouteStep> steps = ((RouteOption) way).steps;
		return steps.stream().filter(s -> "method".equals(s.slot) && RouteStepsView.pictured(s))
			.findFirst().orElseGet(() -> RouteStepsView.firstPictured(steps));
	}

	private JLabel picture(RouteSummary way)
	{
		JLabel icon = RouteStepsView.pictureSlot();
		if (sprites != null)
		{
			RouteStep picture = choicePicture(way);
			if (picture != null)
			{
				RouteStepsView.draw(icon, picture, sprites);
			}
			else if (way instanceof RouteOption && !((RouteOption) way).steps.isEmpty())
			{
				int kind = RouteStepsView.way(((RouteOption) way).steps.get(0));
				if (kind != 0)
				{
					sprites.sprite(icon, kind, RouteStepsView.PICTURE);
				}
			}
		}
		icon.setEnabled(!way.blocked);
		return icon;
	}
}
