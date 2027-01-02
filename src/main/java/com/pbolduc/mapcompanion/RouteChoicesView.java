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

import com.pbolduc.mapcompanion.DestinationRoute.View;
import com.pbolduc.mapcompanion.RelayResponse.*;
import java.awt.*;
import java.util.function.*;
import javax.annotation.*;
import javax.swing.*;
import javax.swing.border.*;
import lombok.*;
import static com.pbolduc.mapcompanion.MapCompanionPanel.*;
import static com.pbolduc.mapcompanion.RouteStepsView.*;

/**
 * The short list and the full ranking occupy the same space above the steps. Once the first step is
 * done the trip is chosen, so only the link is left there, and it opens the full ranking.
 * Folding and looking at a lock are local to this panel. Neither can reach
 * the route selection, the walking line or the map's request budget.
 */
@RequiredArgsConstructor
final class RouteChoicesView
{
	// Use four pixels of padding on each side of a route card to leave space for both pictures.
	private static final int WIDTH = CARD_WIDTH + 8;

	static EmptyBorder insets(int top)
	{
		return new EmptyBorder(top, 4, 7, 4);
	}

	// The game font has no padlock. Draw it at label size.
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

	private static final Color CHOSEN = new Color(0x453521), INSPECTING = new Color(0x283842),
		LINK = new Color(0x80cfff), INK = SUBTLE;
	private final JPanel panel;
	private final IntConsumer choose;
	@Nullable
	private final GameSprites sprites;
	private final BiConsumer<View, String> directions;
	private final Consumer<Boolean> prefer;
	@Nullable
	private String destination, peek;
	private boolean expanded;
	/** Past the first step, as last shown: getting there folds the list once, and a press opens it again. */
	private boolean underway;

	static boolean ranked(View view)
	{
		var rows = view.comparison.all;
		return rows.stream().anyMatch(w -> w.rank != null)
			&& (rows.size() > 1 || rows.get(0).blocked);
	}

	void show(View view)
	{
		var list = view.comparison;
		if (!view.key.equals(destination))
		{
			destination = view.key;
			expanded = false;
			peek = null;
		}
		if (view.step > 0 && !underway)
		{
			expanded = false;
			peek = null;
		}
		underway = view.step > 0;
		var open = expanded || !underway;
		panel.removeAll();
		if (list.all.size() > 1)
		{
			long count = list.all.stream().filter(w -> !w.viaHouse && w.rank != null).count();
			String title = expanded ? phrase("choices.fewer")
				: count > 1 ? String.format(phrase("choices.compare"), count) : phrase("choices.more");
			var fold = small(new JButton(title + (expanded ? " ▴" : " ▾")));
			fold.setName("routes.compare");
			pad(fold, 3, 1, 3, 1);
			fold.setContentAreaFilled(false);
			fold.setForeground(LINK);
			fold.setCursor(HAND);
			onClick(fold, () ->
			{
				expanded = !expanded;
				// Somebody still choosing opens the list for the faster way, so it says what it needs at once.
				peek = expanded && !underway && TravelTime.tells(list.saving) ? list.shortcut.id : null;
				show(view);
			});
			JCheckBox carried = null;
			if (open && list.canPrefer)
			{
				carried = tag("routes.prefer", small(new JCheckBox(phrase("choices.carry"), list.prefer)));
				carried.setForeground(INK);
				carried.setOpaque(false);
				pad(carried, 0, 0, 0, 0);
				carried.setIconTextGap(2);
				hint(carried, phrase("choices.carryTip"));
				carried.addActionListener(e -> prefer.accept(((JCheckBox) e.getSource()).isSelected()));
			}
			panel.add(left(capped(bar(2, SURFACE, fold, null, carried))));
		}
		if (open)
		{
			var rows = expanded ? list.all : list.shortList(view.way());
			rows.forEach(way -> panel.add(row(view, way)));
		}
		relayout(panel);
	}

	private JButton row(View view, RouteSummary way)
	{
		var picked = way == view.way() && !way.blocked;
		var opened = way.blocked && way.id.equals(peek);
		int index = view.ways.indexOf(way);
		var remote = index < 0 && !way.blocked;
		Color ground = picked ? CHOSEN : opened ? INSPECTING : SURFACE;
		Color ink = picked ? MapPin.AMBER : opened ? LINK : INK;
		var button = new JButton();
		button.setLayout(new BorderLayout(3, 0));
		button.setName((way.viaHouse ? "routes.house." : "routes.rank.") + way.rank);
		button.setCursor(HAND);
		button.setBackground(ground);
		button.setContentAreaFilled(false);
		button.setOpaque(true);
		frame(button, new LineBorder(picked ? MapPin.AMBER : opened ? LINK : ground), 2, 1, 2, 1);

		var price = word(way.tiles == null ? "" : TravelTime.figure(way.tiles), ink);
		// The RuneLite font gives a single arrow 19 pixels. Leave room for the menu number
		// even with the rank and cost visible. The full name stays in the tooltip and speech.
		String face = way.face == null ? way.label : way.face.replace(" → Minecart ", " > Cart ").replace(" → ", " > ");
		var art = picture(way);
		JLabel rank = expanded && way.rank != null ? word(way.viaHouse ? "·" : way.rank.toString(), ink) : null;
		var leading = bar(2, ground, rank, art, null);
		int width = WIDTH - button.getInsets().left - button.getInsets().right;
		int roomForName = width - widthOf(leading) - widthOf(price) - 4;
		JComponent name = name(way, face, picked ? Color.WHITE : ink, ground, roomForName);
		var header = bar(2, ground, leading, name, price);
		header.setPreferredSize(new Dimension(width, header.getPreferredSize().height));
		button.add(header, BorderLayout.NORTH);

		var extra = column(ground);
		pad(extra, 0, widthOf(leading) + 2, 0, 0);
		// The full list names the first thing each lock needs, "Fairytale I +1". A press gives the rest, in full.
		var named = way.blocked && expanded && !opened && way.needs != null && !way.needs.isEmpty();
		String note = named ? way.needs.get(0).split(" - ")[0] + (way.needs.size() > 1 ? " +" + (way.needs.size() - 1) : "")
			: way.blocked ? opened ? phrase("choices.needs") : phrase("choices.locked") : remote ? phrase("choices.get") : "";
		Integer taken = view.canFollow() ? view.way().tiles : null;
		if (way == view.comparison.shortcut && !opened && !expanded && TravelTime.tells(view.comparison.saving))
		{
			note += " · " + phrase("choices.saves") + " " + TravelTime.figure(view.comparison.saving);
		}
		if (!note.isEmpty())
		{
			var line = word(note, remote || opened ? LINK : MapPin.AMBER);
			if (named)
			{
				line.setIcon(LOCK);
				line.setIconTextGap(2);
			}
			extra.add(left(line));
		}
		if (opened)
		{
			int room = width - extra.getInsets().left;
			if (way.needs == null || way.needs.isEmpty())
			{
				extra.add(left(wrapped(phrase("steps.blocked"), INK, room)));
			}
			else
			{
				way.needs.forEach(need -> extra.add(left(wrapped(need, Color.WHITE, room))));
			}
			if (taken != null && way.tiles != null && !taken.equals(way.tiles))
			{
				int delta = taken - way.tiles, apart = Math.abs(delta);
				extra.add(left(wrapped(!TravelTime.tells(apart) ? phrase("choices.same") : "About " + TravelTime.figure(apart) + " "
					+ (delta > 0 ? phrase("choices.quicker") : phrase("choices.slower")) + " than yours", INK, room)));
			}
		}
		if (extra.getComponentCount() > 0)
		{
			button.add(extra, BorderLayout.CENTER);
		}
		var tip = wayLine(way) + (way.tiles == null ? "" : ", at running pace");
		if (way.face != null && !face.equals(way.face))
		{
			tip = way.face + " · " + tip;
		}
		if (way.blocked)
		{
			tip += ". " + phrase("steps.blockedTip");
		}
		else if (remote)
		{
			tip += ". " + phrase("choices.getTip");
		}
		hint(button, "<html>" + escape(tip));
		// A short name can give the approach and menu key. Keep the full stop for speech too.
		String spoken = way.face == null || way.label.equals(way.face) ? way.label : way.face + ", " + way.label;
		button.getAccessibleContext().setAccessibleName((spoken + " " + price.getText() + " " + (named ? phrase("choices.locked") + ", " : "") + note).trim());
		onClick(button, () ->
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
		var size = new Dimension(WIDTH, button.getLayout().preferredLayoutSize(button).height);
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
		var first = face.substring(0, split);
		var item = word(first + " >", ink);
		var ride = word(face.substring(split + 3), ink);
		ride.setIcon(new ImageIcon(RideIcons.image(way.thenRide)));
		ride.setIconTextGap(2);
		int gap = 2;
		if (widthOf(item) + widthOf(ride) + gap > room)
		{
			item.setText(first + ">");
			ride.setIconTextGap(1);
			gap = 1;
		}
		if (widthOf(item) + widthOf(ride) + gap <= room)
		{
			return bar(gap, ground, item, ride, null);
		}
		var tail = word(face.substring(split), ink);
		return widthOf(tail) + 20 > room
			? word(face, ink) : bar(0, ground, null, word(first, ink), tail);
	}

	private static JLabel word(String text, Color ink)
	{
		var word = label(ink);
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
			var picture = new RouteStep();
			picture.itemId = way.itemId;
			picture.spriteId = way.spriteId;
			picture.rideIcon = way instanceof RoutePreview ? ((RoutePreview) way).rideIcon : null;
			return picture;
		}
		var steps = ((RouteOption) way).steps;
		return steps.stream().filter(s -> "method".equals(s.slot) && pictured(s))
			.findFirst().orElseGet(() -> firstPictured(steps));
	}

	private JLabel picture(RouteSummary way)
	{
		var icon = pictureSlot();
		if (sprites != null)
		{
			var picture = choicePicture(way);
			if (picture != null)
			{
				draw(icon, picture, sprites);
			}
			else if (way instanceof RouteOption && !((RouteOption) way).steps.isEmpty())
			{
				int kind = way(((RouteOption) way).steps.get(0));
				if (kind != 0)
				{
					sprites.sprite(icon, kind, PICTURE);
				}
			}
		}
		icon.setEnabled(!way.blocked);
		return icon;
	}
}
