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

import com.google.inject.Inject;
import com.pbolduc.mapcompanion.RelayResponse.*;
import java.awt.*;
import java.net.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import lombok.*;
import lombok.experimental.*;
import net.runelite.api.coords.*;
import net.runelite.api.gameval.*;
import net.runelite.client.callback.*;
import net.runelite.client.util.*;
import static com.pbolduc.mapcompanion.MapCompanionPanel.*;
import static net.runelite.client.ui.ColorScheme.*;

/**
 * The website's ranked places in the sidebar, with one local remaining count.
 * No score or task table lives here. Fold state survives ticks, and an unchanged list keeps
 * its buttons under the pointer. Every route is an explicit press through the shared gate.
 */
@FieldDefaults(level = AccessLevel.PRIVATE)
final class SlayerPanel extends JPanel
{
	private static final int WIDTH = CARD_TEXT_WIDTH;
	private static final Color MUTED = SUBTLE, GOLD = new Color(237, 189, 100);
	static final String NO_TASK = "No Slayer task", GET_ONE = Words.of("slayer.getOne"),
		NEXT_TASK = Words.of("slayer.nextTask"), NONE_OPEN = Words.of("slayer.noneOpen");
	final SlayerState state;
	final ConfigStore settings;
	final RoutePress routes;
	final DestinationState destinations;
	final DestinationMarker marker;
	final ClientThread clientThread;
	final GameSprites sprites;
	final JLabel task = line("", Color.WHITE), status = line("", MUTED);
	final JPanel body = column();
	final List<JButton> routeButtons = new ArrayList<>(), pinButtons = new ArrayList<>();
	final List<JLabel> routeMessages = new ArrayList<>();
	SlayerOptions shown;
	/* Whether the places drawn are the ones a new choice hid, waiting for the map to rank again. */
	boolean shownWaiting;
	/* Dim the old list as a whole, including skill pictures that may arrive after the choice.
	 * Repaint through this panel even for a single incoming icon. The controls stay at full
	 * contrast, in the same place, for a second change before the answer comes back. */
	final JPanel results = MapCompanionPanel.column(new JPanel()
	{
		@Override
		protected boolean isPaintingOrigin()
		{
			return shownWaiting;
		}

		@Override
		protected void paintChildren(Graphics g)
		{
			super.paintChildren(g);
			if (shownWaiting)
			{
				var shade = (Graphics2D) g.create();
				shade.setComposite(AlphaComposite.SrcOver.derive(0.38f));
				shade.setColor(getBackground());
				shade.fillRect(0, 0, getWidth(), getHeight());
				shade.dispose();
			}
		}
	}, SURFACE);
	/* The choice the picker and the Wilderness box were drawn with: the state's, not the drawn list's. */
	String shownOrder;
	boolean shownHide;
	String shownTask;
	boolean expanded;
	/* The place open to its facts and buttons, by id; null opens Best for you, or the first with none. */
	String open;
	boolean kindsOpen, connected;
	/** Whether a character is logged in, as of the last refresh: Route asks the map as one, and Pin does not. */
	boolean loggedIn = true;

	@Inject
	SlayerPanel(SlayerState state, ConfigStore settings, RoutePress routes,
				DestinationState destinations, DestinationMarker marker, ClientThread clientThread, GameSprites sprites)
	{
		this.state = state;
		this.settings = settings;
		this.routes = routes;
		this.destinations = destinations;
		this.marker = marker;
		this.clientThread = clientThread;
		this.sprites = sprites;
		var card = taskCard(this, "slayer", new JLabel("Slayer"), sprites, "Slayer", settings);
		/* The task and its count stay on a folded card: they are what a glance at it is for. */
		add(task, 1);
		stack(card, status, body);
	}

	void refresh(boolean ready)
	{
		refresh(ready, loggedIn);
	}

	/** The same, knowing whether a character is logged in: with none, Route waits for one and Pin stays. */
	void refresh(boolean ready, boolean loggedIn)
	{
		connected = ready;
		this.loggedIn = loggedIn;
		setVisible(ready && settings.on("shareSlayer"));
		if (!isVisible())
		{
			return;
		}
		var view = state.view(nowMs());
		/* Through a hop's unsettled window, the last settled reading rather than the "no task" sent. */
		var reading = view.shown;
		/*
		 * A choice just made keeps the old places on the card, greyed, until the map has ranked them
		 * again: the picker stays under the pointer, and the card never empties itself on a slow map.
		 */
		var waiting = view.options == null && view.previous != null;
		var places = waiting ? view.previous : view.options;
		/*
		 * "No Slayer task" only once the game has said so. Before it settles, or for a task this
		 * client cannot name, the card claims nothing: a player with a task is never told to get one.
		 */
		String title = reading.task == null ? reading.settled ? NO_TASK : null
					   : reading.task + (reading.remaining == null ? "" : reading.remaining == 0 ? " · Complete" : " · " + reading.remaining + " left");
		showLine(task, title, WIDTH);
		/*
		 * Nothing left to kill: the card folds to its row and the step that changes it until the next
		 * task is read, since a place and its Route are no use to a finished task.
		 */
		var finished = reading.task != null && reading.remaining != null && reading.remaining == 0;
		String message = reading.task == null ? reading.settled ? GET_ONE : Words.of("slayer.settling")
						 : finished ? NEXT_TASK
						 : waiting ? expanded ? reading.area : rankingAgain(view.previous, view.order, view.hideWilderness)
						 : view.options == null ? Words.of("slayer.waiting") : view.stale ? Words.of("slayer.stale") : reading.area;
		showLine(status, message, WIDTH);
		if (!Objects.equals(shownTask, reading.task))
		{
			expanded = false;
			kindsOpen = false;
			open = null;
			shownTask = reading.task;
		}
		if (shown != places || shownWaiting != waiting || !Objects.equals(shownOrder, view.order) || shownHide != view.hideWilderness)
		{
			shown = places;
			shownWaiting = waiting;
			shownOrder = view.order;
			shownHide = view.hideWilderness;
			render();
		}
		visible(!finished, body);
		var now = nowMs();
		for (var button : routeButtons)
		{
			var said = routes.said(button.getName());
			button.setEnabled(ready && loggedIn && !view.stale && !waiting && routes.ready());
			button.setText(said != null && said.planning ? "Planning…" : "Route");
			MapWait.tip(button, loggedIn ? Words.of("slayer.routeTip") : RoutePress.LOG_IN, routes.waitMs(now));
		}
		pinButtons.forEach(button -> button.setEnabled(ready && !view.stale && !waiting));
		for (var label : routeMessages)
		{
			var said = routes.said(label.getName());
			var text = said == null || said.planning || said.message == null ? null : routes.words(said, now);
			showLine(label, text, WIDTH);
			/* Pink, so a Route that did not happen does not read as the card's next note. */
			tone(label, text != null);
		}
	}

	private void render()
	{
		body.removeAll();
		results.removeAll();
		routeButtons.clear();
		pinButtons.clear();
		routeMessages.clear();
		if (shown != null)
		{
			body.add(results);
			if (shown.note != null)
			{
				results.add(line(shown.note, MUTED));
			}
			int count = 1;
			for (int i = 0; i < shown.rows.size(); i++)
				if (shown.rows.get(i).bestForYou)
				{
					count = i + 1;
					break;
				}
			/* Best for you is the first place not asking for something unmet; with none, say why the list stops. */
			if (!shown.rows.isEmpty() && shown.rows.stream().noneMatch(row -> row.bestForYou))
			{
				results.add(line(NONE_OPEN, MUTED));
			}
			int visible = expanded ? shown.rows.size() : Math.min(count, shown.rows.size());
			/*
			 * One place open at a time, Best for you to begin with: its facts, what it asks and its two
			 * buttons. The others are a name and their labels, and a press opens one in its place, so
			 * six places are a list to read down and not twelve buttons alike.
			 */
			String chosen = open;
			if (shown.rows.subList(0, visible).stream().noneMatch(row -> row.id.equals(chosen)))
			{
				open = visible == 0 ? null : shown.rows.get(count - 1).id;
			}
			for (int i = 0; i < visible; i++)
			{
				spot(shown.rows.get(i));
			}
			/*
			 * Under a hairline of their own: what the list leaves out, the task's notes, the fold and the
			 * options it opens are about the whole list, not its last place.
			 */
			results.add(rule());
			if (shown.hiddenWilderness > 0)
			{
				results.add(line(Words.count(shown.hiddenWilderness, "Wilderness place") + " hidden", MUTED));
			}
			shown.notes.forEach(note -> results.add(line(note, MUTED)));
			var more = linkButton(expanded ? "▾ Show less" : "▸ " + (shown.rows.size() > visible ? "All " + shown.rows.size() + " places & options" : "Options & what counts"));
			more.setName("slayer.expand");
			onClick(more, () -> { expanded = !expanded; render(); refresh(connected); });
			body.add(more);
			if (expanded)
			{
				var order = new JComboBox<String>(new String[] {"Best spot", "Best for one target"});
				/* The closed box says what it chooses; the open list keeps the choices' own names. */
				var names = order.getRenderer();
				order.setRenderer((list, value, index, selected, focused) -> names.getListCellRendererComponent(list,
					index < 0 && value != null ? "Order: " + value : value, index, selected, focused));
				order.setSelectedIndex("single".equals(shownOrder) ? 1 : 0);
				small(order);
				order.setPreferredSize(new Dimension(WIDTH, order.getPreferredSize().height));
				order.setName("slayer.order");
				hint(order, Words.of("slayer.orderTip"));
				order.addActionListener(e -> choose(order.getSelectedIndex() == 1 ? "single" : "best", shownHide));
				body.add(left(order));
				var wilderness = tag("slayer.hideWilderness", new JCheckBox("Hide Wilderness", shownHide));
				wilderness.setOpaque(false);
				small(wilderness);
				onClick(wilderness, () -> choose(shownOrder, wilderness.isSelected()));
				body.add(wilderness);
				if (shownWaiting)
				{
					body.add(line(rankingAgain(shown, shownOrder, shownHide), GOLD));
				}
				body.add(rule());
				var kinds = linkButton((kindsOpen ? "▾ " : "▸ ") + shown.kinds.size() + (shown.kinds.size() == 1 ? " kind counts" : " kinds count"));
				kinds.setName("slayer.kinds");
				onClick(kinds, () -> { kindsOpen = !kindsOpen; render(); refresh(connected); });
				body.add(kinds);
				if (kindsOpen)
				{
					for (var kind : shown.kinds)
					{
						body.add(line(kind.name, Color.WHITE));
						if (kind.facts != null)
						{
							body.add(line(kind.facts, MUTED));
						}
						if (kind.best != null)
						{
							body.add(line("Best at " + kind.best, MUTED));
						}
					}
					if (!shown.bosses.isEmpty())
					{
						body.add(line("Boss versions", GOLD));
					}
					for (var boss : shown.bosses)
					{
						body.add(line(boss.name + (boss.where == null ? "" : " · " + boss.where), Color.WHITE));
						if (boss.entrance != null)
						{
							actions(body, "slayer:boss:" + boss.name, null, boss.entrance, boss.name);
						}
					}
				}
				if (shown.rate != null)
				{
					body.add(line("Wiki XP/h: " + shown.rate, MUTED));
				}
			}
			var wiki = linkButton("OSRS Wiki ↗");
			hint(wiki, Words.of("slayer.wikiTip"));
			onClick(wiki, () -> LinkBrowser.browse(wikiUrl(shown.page)));
			/*
			 * The source on every card, the licence with the open list, where the website's Slayer block
			 * has it too: the closed card ends on its last useful row, and the terms are one press away.
			 * They share the card's last line, the source on the left and its terms on the right.
			 */
			JButton license = null;
			if (expanded)
			{
				license = linkButton("CC BY-NC-SA 3.0 ↗");
				small(license);
				hint(license, Words.of("slayer.licenceTip"));
				onClick(license, () -> LinkBrowser.browse("https://creativecommons.org/licenses/by-nc-sa/3.0/"));
			}
			var source = bar(0, null, wiki, null, license);
			source.setOpaque(false);
			body.add(left(capped(source)));
		}
		relayout(body);
	}

	private void spot(SlayerSpot spot)
	{
		var blocked = "unmet".equals(spot.tier);
		var opened = spot.id.equals(open);
		var name = spot.rank + ". " + spot.name;
		results.add(rule());
		if (opened)
		{
			var title = bold(line("", blocked ? MUTED : Color.WHITE));
			title.setText(named(name, title.getFontMetrics(title.getFont())));
			results.add(title);
		}
		else
		{
			/* A closed place is its name as a link, the fold's own arrow before it: a press opens it. */
			var title = linkButton("");
			title.setText(named("▸ " + name, title.getFontMetrics(title.getFont())));
			title.setForeground(blocked ? MUTED : Color.WHITE);
			title.setBorder(BorderFactory.createEmptyBorder());
			onClick(title, () -> { open = spot.id; render(); refresh(connected); });
			results.add(title);
		}
		if (spot.bestForYou)
		{
			results.add(line("Best for you", GOLD));
		}
		if (opened && !spot.kinds.isEmpty())
		{
			results.add(line(String.join(" · ", spot.kinds), MUTED));
		}
		Box row = chips(spot.labels);
		/*
		 * A level a place asks for is a chip at the row's right: the skill's icon, the level, and a
		 * tick in green, a cross in the refusal pink or a question mark; the icon names the skill, and
		 * the tip says it in words. What a place still asks is why it is grey, so a closed one says
		 * it; what is met waits for the open one. A quest or an item has no icon, and keeps its line.
		 */
		row.add(Box.createHorizontalGlue());
		var lines = new ArrayList<JLabel>();
		for (var ask : spot.asks)
		{
			var unmet = "unmet".equals(ask.tier);
			var unknown = "unknown".equals(ask.tier);
			if (!opened && !unmet)
			{
				continue;
			}
			var words = (unmet ? "Needs " : unknown ? "Unconfirmed: " : "✓ ") + ask.text;
			if (ask.skill == null)
			{
				lines.add(line(words, unmet ? REFUSED : MUTED));
				continue;
			}
			var chip = pill(ask.text.replace(" " + ask.skill, "") + (unmet ? " ✗" : unknown ? " ?" : " ✓"),
				unmet ? REFUSED : unknown ? MUTED : PROGRESS_COMPLETE_COLOR, words);
			sprites.skill(chip, ask.skill, 14);
			stack(row, Box.createHorizontalStrut(3), chip);
		}
		if (row.getComponentCount() > 1)
		{
			results.add(left(row));
		}
		lines.forEach(results::add);
		if (opened)
		{
			actions(results, spot.id, spot.id, spot.target, spot.name);
		}
	}

	/**
	 * A place's labels as chips, so six places are compared at a glance and not by reading six
	 * sentences: one small picture each on a row, its label in full as its tip. Multi is the game's
	 * multi-combat swords and Cannon a cannon's barrels. The game has no picture of its own for a
	 * safespot or for aggression, so those borrow one: the Defence skill's shield and the Attack
	 * skill's sword. Wilderness is its word in the sidebar's pink, as a Wilderness star site is.
	 * Unknown, the wiki not saying whether a place is multi-combat or takes a cannon, has no chip: it
	 * marks nothing a player can use, and the place's other chips say what is known.
	 *
	 * <p>A chip is its word until its picture arrives, so a picture the client cannot give leaves
	 * the word and never an empty box. Then it keeps only what the picture cannot say, "in part" or
	 * "maybe"; a reason after a dot, "best with an area attack", is left to the tip.
	 */
	private Box chips(List<String> labels)
	{
		Box row = Box.createHorizontalBox();
		pad(row, 2, 0, 1, 0);
		for (var label : labels)
		{
			String word = label.split(" ")[0];
			if ("Unknown".equals(word))
			{
				continue;
			}
			var chip = pill(word, "Wilderness".equals(word) ? REFUSED : MUTED, label);
			chip.addPropertyChangeListener("icon", e -> chip.setText(label.contains(" · ") ? "" : label.substring(word.length()).trim()));
			if ("Multi".equals(word))
			{
				sprites.sprite(chip, SpriteID.OVERLAY_MULTIWAY, 14);
			}
			else if ("Cannon".equals(word))
			{
				sprites.item(chip, ItemID.TWPART3, 14);
			}
			else if ("Safespot".equals(word) || "Aggressive".equals(word))
			{
				sprites.skill(chip, "Safespot".equals(word) ? "Defence" : "Attack", 14);
			}
			stack(row, chip, Box.createHorizontalStrut(3));
		}
		return row;
	}

	/** A chip: a few words or a picture on the lighter grey, with what it means as its tip. */
	private static JLabel pill(String text, Color ink, String tip)
	{
		var chip = label(ink);
		chip.setText(text);
		hint(chip, tip);
		chip.setOpaque(true);
		chip.setBackground(PANEL);
		pad(chip, 1, 3, 1, 3);
		return chip;
	}

	/**
	 * A place's name as {@code metrics} draws it: on one line where it fits the card, and otherwise
	 * broken before its last two words. Left to wrap where it ran out, "Morytania Spider Cave eastern
	 * room" broke before "room" and its neighbour before "eastern room"; each now breaks before what
	 * tells it from the others.
	 */
	static String named(String name, FontMetrics metrics)
	{
		int cut = name.lastIndexOf(' ', name.lastIndexOf(' ') - 1);
		if (cut < 0 || metrics.stringWidth(name) < WIDTH)
		{
			return html(name, WIDTH);
		}
		return "<html><body width='" + WIDTH + "'>" + escape(name.substring(0, cut))
			+ "<br>" + escape(name.substring(cut + 1)) + "</body></html>";
	}

	/** A hairline between two places, and between the places, the options and the sources. */
	private static JLabel rule()
	{
		return capped(ruled(new JLabel(), 6, 4));
	}

	private void actions(JPanel parent, String source, String id, RouteTile tile, String name)
	{
		/*
		 * Route and Pin side by side, as on a friend's card: they act, so they are buttons. Pin does
		 * what Stars' Pin destination does, Home's card, the arrow and the world map's pin, and says
		 * so: a friend's World map draws only that friend's dot, and one name for both would mislead.
		 */
		var actions = new JPanel(new GridLayout(1, 0, 4, 0));
		actions.setOpaque(false);
		pad(actions, 3, 0, 1, 0);
		var route = tag(source, smallButton("Route"));
		var at = new WorldPoint(tile.x, tile.y, tile.plane);
		onClick(route, () -> { routes.press(id == null ? RoutePress.Target.tile(source, at, name, null, null) : RoutePress.Target.place(source, id, name, at, null)); refresh(connected); });
		routeButtons.add(route);
		actions.add(route);
		var pin = smallButton("Pin");
		hint(pin, Words.of("slayer.pinTip"));
		pin.setName(source + ".map");
		onClick(pin, () ->
		{
			var next = new Destination();
			next.x = tile.x; next.y = tile.y; next.plane = tile.plane; next.name = name;
			destinations.pin(next); clientThread.invokeLater(marker::sync);
		});
		pinButtons.add(pin);
		actions.add(pin);
		capped(actions);
		parent.add(left(actions));
		var feedback = tag(source, line("", MUTED));
		visible(false, feedback);
		parent.add(feedback);
		routeMessages.add(feedback);
	}

	private void choose(String order, boolean hide)
	{
		state.choices(order, hide);
		settings.set("slayerOrder", order);
		settings.set("slayerHideWilderness", Boolean.toString(hide));
		refresh(connected);
	}

	/**
	 * What the card says while the places a choice hid wait for their replacement: the choice in the
	 * picker's own words, and, where the old places already fit it, simply that the map is awaited.
	 */
	static String rankingAgain(SlayerOptions previous, String order, boolean hide)
	{
		if (!Objects.equals(previous.order, order))
		{
			return "single".equals(order) ? Words.of("slayer.rankingSingle") : Words.of("slayer.rankingBest");
		}
		if (previous.hideWilderness != hide)
		{
			return hide ? Words.of("slayer.rankingSafe") : Words.of("slayer.rankingAll");
		}
		return Words.of("slayer.waiting");
	}

	static String wikiUrl(String page)
	{
		try
		{
			return new URI("https", "oldschool.runescape.wiki", "/w/" + (page == null ? "Slayer_training" : page.replace(' ', '_')), null).toASCIIString();
		}
		catch (URISyntaxException invalid)
		{
			return "https://oldschool.runescape.wiki/w/Slayer_training";
		}
	}

	private static JLabel line(String text, Color color)
	{
		return wrapped(text, color, WIDTH);
	}
	private static JPanel column()
	{
		var panel = new JPanel();
		panel.setOpaque(false);
		panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
		return left(panel);
	}
}
