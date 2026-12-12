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
import java.util.*;
import java.util.List;
import java.util.function.*;
import javax.annotation.Nullable;
import javax.swing.border.*;
import javax.swing.*;
import net.runelite.api.gameval.SpriteID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.ui.*;
import com.pbolduc.mapcompanion.StarsModel.*;
import static com.pbolduc.mapcompanion.MapCompanionPanel.*;

/**
 * One native, narrow list of landing sites, with their worlds underneath and favourites first.
 * The controls share the website's meanings; expansion stays on this screen. A star's world is
 * printed, and hopping is left to the game's own world switcher.
 *
 * <p>A press on a star is the player asking to be taken there, as picking a search result is. It
 * pins the star at once, in place of whatever was pinned: the pin, the world map's marker and the
 * arrow are this client's own and cost nothing. Then it asks the map the way, and that is one of
 * the member's routes on the map, which allows a few in a row and then one every five seconds. So
 * the way is asked for once the star has stayed the destination for {@link #DWELL_MS}, no sooner
 * than the gate every Route shares allows, and once. Pressing down the list pins each star in turn
 * and asks for the one stopped on. The question goes whichever tab is showing by then, since the
 * press was the asking; where none can be sent the star is pinned and nothing is said. A refusal
 * is said under the star and never asked again from here: Route beside Unpin is the player's retry.
 *
 * <p>A star whose tile is a guess has no tile to pin. A press picks it, and its card opens on the
 * website, which can say where it might be. A star with no time left is not a press at all.
 *
 * <p>The pinned star heads the tab, whatever the filters hide, because what is pinned is being
 * walked to. Its way is drawn under it once the map has answered, the same steps
 * Home's destination card shows, because a star hunter lives on this tab while they hop and sending
 * them to Home for the steps lost their place in the list. It is one route seen twice: the steps
 * are read from {@link DestinationRoute}, and Reroute is Home's own button. Under them are Reroute
 * and Unpin alone. Home's Pause is not copied here, since a way asked for on this tab is already
 * followed; its Follow is, only while the way has been paused somewhere else.
 *
 * <p>Every child of a vertical stack here is left-aligned and as wide as the column. BoxLayout
 * lines children up by their alignment point, so one centred child among left-aligned ones
 * shifts the whole stack right by half its width and the right-hand edge of every line is cut
 * off — which is what the first build of this tab looked like in RuneLite's own look and feel.
 */
final class StarsPanel extends JPanel
{
	private static final Color GOLD = new Color(237, 189, 100);
	/** The world switcher's stars, at their own size. */
	private static final int WORLD_STAR = 14;
	/** The pinned world's row, or a picked one's: dark enough that every tier's colour on it still clears 4.5:1. */
	static final Color PICKED = new Color(48, 42, 30);
	/**
	 * A tier in the map's own colour for it, T1 to T9: the dark ramp of the website's
	 * lib/tier-color.ts, so a T7 is one colour here and in the map's star list.
	 */
	static final Color[] TIERS = {
		new Color(0x94a3b8), new Color(0x22c55e), new Color(0x84cc16), new Color(0xeab308), new Color(0xf97316),
		new Color(0xf87171), new Color(0xf472b6), new Color(0xc084fc), new Color(0x818cf8)
	};
	/**
	 * A time left under twenty minutes, and under five, in the website's colours for them: Tailwind's
	 * amber-400 and red-400 as the map's stylesheet writes them for sRGB, #fcbb00 and #ff6568. The red
	 * is deeper than the pink the sidebar writes a refusal and the Wilderness in, so neither is taken
	 * for the other. Twenty minutes or more keeps the line's own ink, so a colour only ever says hurry.
	 */
	static final Color FADING_TONE = new Color(252, 187, 0);
	static final Color DYING_TONE = new Color(255, 101, 104);
	/** A time left with time to spare, and the rest of a card's small print. */
	private static final Color CARD_INK = new Color(184, 184, 184);
	/** The world the player is on: the Group tab's green for a meetup's. */
	static final Color HERE = new Color(0x34d399);
	private static final Color EDGE = new Color(65, 65, 65);
	private static final Color MUTED = new Color(160, 160, 160);
	/** The column inside the sidebar's 10px border, and the text width that fits it. */
	private static final int COLUMN = PluginPanel.PANEL_WIDTH - 20;
	private static final int TEXT = COLUMN - 10;
	/** A line the width of a site card's inside. */
	private static final int CARD_WIDE = COLUMN - 14;
	/** Package-private for the plugin turning off, which stops it; everything else about it is this tab's. */
	final StarsClient service;
	private final DestinationState destinations;
	private final ClientThread clientThread;
	private final DestinationMarker marker;
	private final RoutePress press;
	private final Supplier<String> mapUrl;
	private final DestinationRoute route;
	@Nullable
	private final ShortestPath shortestPath;
	@Nullable
	private final MapCompanionConfig config;
	/**
	 * Home's destination card's Follow (false) or Reroute (true) while that card offers it, else
	 * null: {@link NowCards#actButton}. The buttons under a routed star press these very buttons, as a
	 * key does, so the rules for when each is offered and pressable are written once, on Home.
	 */
	private final Function<Boolean, JButton> homeButton;
	/** The sidebar's own refresh, so a way chosen here is the way Home's card shows at once. */
	private final Runnable sidebar;
	/** The client's pictures, for the star beside a world; null draws a W there. */
	@Nullable
	private final GameSprites sprites;
	/** The way to the pinned star, kept across rebuilds of the block it sits in; see {@link #selection}. */
	private final RouteStepsView steps;
	/** How long a pressed star stays the destination before its way is asked for: longer than a press on the way down a list. */
	static final int DWELL_MS = 700;
	/** What runs the dwell: Swing's timer in the client, a list in a test. */
	SearchClient.Debouncer dwell = SearchClient.SWING;
	/** Stops the dwell still waiting, if one is. */
	private Runnable waiting = () -> { };
	/** The pin the last press made, while the way to it is still to be asked for; see {@link #ask}. */
	@Nullable
	private RelayResponse.Destination asking;
	private final JComboBox<String> tier = new JComboBox<>(new String[]{"T1+", "T2+", "T3+", "T4+", "T5+", "T6+", "T7+", "T8+", "T9+"});
	private final JToggleButton members = chip("P2P"), free = chip("F2P"), safe = chip("Safe");
	private final JToggleButton filters = toggle("⋯");
	private final JPanel more = column(), rows = column(), selection = column();
	private final JLabel levels = label(""), updated = label(""), count = label(""), status = label("");
	/**
	 * The game the list is about, in gold over it, only when it is not the main game: on a Hardcore
	 * or League world the list is a different one, and nothing else on the tab would say why.
	 */
	private final JLabel game = label("");
	private final JCheckBox wilderness = check("Wilderness", (f, on) -> f.hideWilderness = on),
		pvp = check("PvP and high-risk worlds", (f, on) -> f.hidePvpWorlds = on),
		deadman = check("Deadman worlds", (f, on) -> f.hideDeadmanWorlds = on),
		depleted = check("Depleted stars", (f, on) -> f.hideDepleted = on);
	private final Set<String> expanded = new HashSet<>();
	private boolean selected, active, updating;
	private String rendered;
	/** The feed the rows were drawn from: its stars are the ones the rows and their {@link #clocks} hold. */
	private Feed drawn;
	/* One card per site in the current feed. Several presses on the same list can hide and
	 * restore a site without rebuilding every Swing button or asking for its pictures again. */
	private final Map<String, SiteCard> cards = new HashMap<>();
	/**
	 * Route beside Unpin and the line the map's last answer left, while they are drawn: a wait counts
	 * down in them on every refresh, where rebuilding the list each second would eat a press.
	 */
	@Nullable
	private JButton starRoute;
	/**
	 * The words drawn that age by the minute, a time left, an age and a row's tooltip, each as the way
	 * to say it again as of a time since the feed. A refresh that finds nothing else changed runs
	 * these, where a rebuild for each star's turning minute would be one most seconds.
	 */
	private final List<LongConsumer> clocks = new ArrayList<>();
	@Nullable
	private JLabel starSaid;
	/** The star the way was last asked for, which is where what the map said is drawn. */
	@Nullable
	private String asked;
	/** The star pinned at the last refresh; see {@link #refresh}. */
	@Nullable
	private String wasPinned;
	/** The picked star's card, to bring its button into view. */
	@Nullable
	private JComponent pickedCard;
	private static final String STAR_ROUTE_TIP = Words.of("stars.routeTip");

	/**
	 * @param shortestPath and {@code config}, for the line under the steps saying Shortest Path draws
	 *     a walk; null draws no such line
	 * @param sprites the client's pictures for a step's item or spell, or null to draw words alone
	 * @param homeButton Home's Follow or Reroute while its card offers one; see {@link #homeButton}
	 * @param sidebar the sidebar's refresh
	 */
	StarsPanel(StarsClient service, DestinationState destinations, ClientThread clientThread,
		DestinationMarker marker, RoutePress press, Supplier<String> mapUrl, DestinationRoute route,
		@Nullable ShortestPath shortestPath, @Nullable MapCompanionConfig config, @Nullable GameSprites sprites,
		Function<Boolean, JButton> homeButton, Runnable sidebar)
	{
		this.press = press;
		this.mapUrl = mapUrl;
		this.service = service;
		this.destinations = destinations;
		this.clientThread = clientThread;
		this.marker = marker;
		this.route = route;
		this.shortestPath = shortestPath;
		this.config = config;
		this.homeButton = homeButton;
		this.sidebar = sidebar;
		this.sprites = sprites;
		this.steps = new RouteStepsView(way ->
		{
			route.choose(way);
			sidebar.run();
		}, sprites, (view, way) -> press.directions(view, way), prefer ->
		{
			route.preferCarried(prefer);
			sidebar.run();
		});
		setName("companionStars");
		column(this, ColorScheme.DARK_GRAY_COLOR);
		/* The pinned star first, above the filters: it is the one being walked to. */
		add(selection);
		levels.setName("stars.levels");
		count.setName("stars.count");
		status.setName("stars.status");
		game.setName("stars.game");

		/*
		 * The tier picker keeps the width its longest value needs, not the 72px the look and feel gives any
		 * box, and the three chips share the rest: at 72 the row is wider than the sidebar, and GridBag
		 * takes the difference from the chips until P2P reads "P…".
		 */
		JPanel controls = new JPanel(new GridBagLayout());
		controls.setBackground(getBackground());
		tier.setName("stars.tier");
		small(tier);
		tier.setPrototypeDisplayValue("T9+");
		tier.putClientProperty("JComponent.minimumWidth", 0);
		tier.setToolTipText("Lowest tier shown");
		GridBagConstraints c = new GridBagConstraints();
		c.fill = GridBagConstraints.BOTH;
		c.insets = new Insets(0, 0, 0, 2);
		controls.add(tier, c);
		c.weightx = 1;
		controls.add(members, c);
		controls.add(free, c);
		controls.add(safe, c);
		c.weightx = 0;
		c.insets = new Insets(0, 0, 0, 0);
		controls.add(filters, c);
		add(fill(controls));
		members.setName("stars.members");
		free.setName("stars.free");
		safe.setName("stars.safe");
		members.setToolTipText("Show members worlds");
		free.setToolTipText("Show free-to-play worlds");
		safe.setToolTipText(Words.of("stars.safeTip"));
		tip(filters, "More filters");
		filters.setName("stars.filters");

		/*
		 * The levels the list is filtered by are read once, so they sit with the filters set once
		 * rather than above the list as daily controls.
		 */
		more.setBorder(new EmptyBorder(6, 0, 0, 0));
		more.add(levels);
		more.add(gap(6));
		more.add(heading("Hide"));
		more.add(wilderness);
		more.add(pvp);
		more.add(deadman);
		more.add(depleted);
		more.setVisible(false);
		add(more);

		add(gap(6));
		game.setForeground(GOLD);
		small(game);
		game.setVisible(false);
		add(fill(game));
		count.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		regular(count);
		/* How old the list is and how much of it shows, on one line; the list's own column of times says its order. */
		updated.setName("stars.updated");
		add(fill(bar(0, getBackground(), updated, null, count)));
		add(status);
		add(gap(2));
		add(rows);
		add(gap(8));
		JLabel source = label("Data from Star Miners");
		source.setHorizontalAlignment(SwingConstants.CENTER);
		add(fill(source));

		tier.addActionListener(e -> change(() -> service.model.preferences.filters.minTier = tier.getSelectedIndex() + 1));
		members.addActionListener(e -> change(() -> {
			Filters f = service.model.preferences.filters;
			f.showMembers = members.isSelected();
			if (!f.showMembers && !f.showFreeToPlay) f.showFreeToPlay = true;
		}));
		free.addActionListener(e -> change(() -> {
			Filters f = service.model.preferences.filters;
			f.showFreeToPlay = free.isSelected();
			if (!f.showMembers && !f.showFreeToPlay) f.showMembers = true;
		}));
		safe.addActionListener(e -> change(() -> service.model.preferences.filters.safe(safe.isSelected())));
		filters.addActionListener(e ->
		{
			more.setVisible(filters.isSelected());
			revalidate();
			repaint();
		});
	}

	void selected(boolean on)
	{
		selected = on;
		service.active(active && selected);
		if (on)
		{
			/* Nothing was drawn while another tab showed, so the list is drawn at the turn to this one. */
			refresh();
		}
	}

	void active(boolean on)
	{
		active = on;
		service.active(active && selected);
	}

	private void change(Runnable change)
	{
		if (updating) return;
		change.run();
		service.changed();
		/* Save and show every choice now, including the mutually dependent world buttons.
		 * Filtering a held list requires neither another client read nor a feed check. */
		draw();
	}

	/** Draws the list again even where nothing it is drawn from has changed. */
	private void redraw()
	{
		rendered = null;
		refresh();
	}

	void refresh()
	{
		if (active && selected) service.tick();
		draw();
	}

	private void draw()
	{
		StarsModel model = service.model;
		RelayResponse.Destination destination = destinations.getDestination();
		Star pinned = null;
		for (Star star : model.feed == null ? List.<Star>of() : model.feed.rows)
		{
			if (pinned == null && pins(destination, star))
			{
				pinned = star;
			}
		}
		/* A star pinned from far down the list brings its way, at the head of the tab, into view. */
		String pinnedNow = pinned == null ? null : pinned.id;
		boolean headed = selected && pinnedNow != null && !pinnedNow.equals(wasPinned);
		wasPinned = pinnedNow;
		/*
		 * The sidebar refreshes every card each second whichever tab shows. Open on another tab, only
		 * the pin above is followed; the list is drawn by {@link #selected} at the turn back. Closed,
		 * a refresh is a press's and draws as before.
		 */
		if (active && !selected)
		{
			return;
		}
		Filters f = model.preferences.filters;
		updating = true;
		int index = Math.max(0, Math.min(8, f.minTier - 1));
		if (tier.getSelectedIndex() != index) tier.setSelectedIndex(index);
		members.setSelected(f.showMembers);
		free.setSelected(f.showFreeToPlay);
		safe.setSelected(f.safe());
		outline(members);
		outline(free);
		outline(safe);
		wilderness.setSelected(f.hideWilderness);
		pvp.setSelected(f.hidePvpWorlds);
		deadman.setSelected(f.hideDeadmanWorlds);
		depleted.setSelected(f.hideDepleted);
		updating = false;
		String gameName = gameName(model.playerGame);
		game.setText(gameName == null ? "" : gameName);
		game.setVisible(gameName != null && model.feed != null);
		setWrapped(levels, levelsLine(model.miningLevel, model.skillTotal), TEXT);
		List<Site> sites = model.sites();
		long elapsed = model.elapsed();
		int stars = 0, locations = 0;
		boolean loggedOut = !service.eligible() && service.known() && active;
		boolean empty = model.feed != null && model.feed.rows.isEmpty();
		StringBuilder signature = new StringBuilder().append(model.feed != null).append(loggedOut).append(empty).append(service.message)
			.append(model.playerGame).append(model.playerWorld);
		for (Site site : sites)
		{
			stars += site.worlds.size();
			if (!site.worlds.isEmpty()) locations++;
			signature.append(site.key).append(site.name).append(site.favorite).append(site.hiddenByFilters).append(expanded.contains(site.key));
			for (Star star : site.worlds) signature.append(star.id).append(star.tier(elapsed)).append(star.left(elapsed) > 0);
		}
		/* Nothing is counted, and no age given, until the map has answered once: there is no list yet. */
		count.setText(model.feed == null ? "" : locations + (locations == 1 ? " site · " : " sites · ") + stars + (stars == 1 ? " star" : " stars"));
		/* A list it holds says how old it is, the same when Star Miners or the last refresh failed. */
		updated.setText(model.feed == null ? "" : "Updated " + age(model.feed.snapshotAgeSeconds * 1000 + elapsed));
		/*
		 * Under that, a line only for what is wrong; a list with nothing wrong has none. The tab is a
		 * member's, so the group is there: logging in is the one thing left to do.
		 */
		String notice = loggedOut ? LOG_IN
			: model.feed == null ? service.message
			: f.safe() && !model.feed.worldsAvailable ? Words.of("stars.noWorldList")
			: service.message != null ? "Couldn't refresh, retrying" : model.feed.stale ? "Star Miners not answering" : null;
		showKeeping(status, notice, TEXT);
		/* Pink only for why there is no list: a held list, and how old it is, is not a refusal. */
		tone(status, !loggedOut && model.feed == null && service.message != null);
		/* Why the refresh failed is a hover away, so the line over the list stays short. */
		status.setToolTipText(model.feed != null && service.message != null ? service.message : null);
		signature.append(model.selected).append(destination == null ? "" : destination.name + destination.world + destination.x + destination.y);
		RoutePress.Said said = press.said(SOURCE);
		signature.append(press.ready()).append(said == null ? "" : said.planning + "|" + said.message).append(asked).append(asking == destination);
		/*
		 * The steps are drawn only under the star they lead to, and only the route of the destination
		 * being shown: for a tick after a change the two can differ, as on Home's card. The view says
		 * itself on every refresh, as Home's does, and rebuilds only when its words change.
		 */
		DestinationRoute.View way = route.view();
		boolean routed = pinned != null && way != null && way.hasRoute() && way.key.equals(DestinationRoute.keyOf(destination));
		boolean drawable = routed && way.canFollow() && config != null && shortestPath != null && config.drawWithShortestPath()
			&& shortestPath.installed() && !way.arrived();
		steps.show(routed ? way : null, routed ? RouteStepsView.shortestPathLine(way, drawable, drawable ? shortestPath.drawing() : 0) : null);
		signature.append(routed).append(routed && way.following).append(offered(routed, false)).append(offered(routed, true));
		if (model.feed == drawn && signature.toString().equals(rendered))
		{
			for (LongConsumer clock : clocks)
			{
				clock.accept(elapsed);
			}
			countDown(said);
			return;
		}
		/* A press that explicitly asked to redraw, or an incoming feed, replaces the listeners
		 * too. Equal-looking stars from different snapshots have different clocks. */
		if (rendered == null || drawn != model.feed) cards.clear();
		rendered = signature.toString();
		drawn = model.feed;
		rows.removeAll();
		selection.removeAll();
		starRoute = null;
		clocks.clear();
		starSaid = null;
		pickedCard = null;
		selection.setBorder(null);
		if (model.feed == null)
		{
			if (notice == null) rows.add(label("Loading stars…"));
			revalidate();
			repaint();
			return;
		}
		boolean favoritesHeading = false, restHeading = false;
		for (Site site : sites)
		{
			if (site.favorite && !favoritesHeading)
			{
				rows.add(heading("Favourites"));
				favoritesHeading = true;
			}
			if (!site.favorite && !restHeading && favoritesHeading)
			{
				rows.add(heading("Other stars"));
				restHeading = true;
			}
			if (!favoritesHeading && !restHeading)
			{
				rows.add(gap(6));
				restHeading = true;
			}
			SiteCard card = cards.get(site.key);
			if (card == null || !card.matches(site, elapsed, pinned))
			{
				card = new SiteCard(site, elapsed, pinned);
				cards.put(site.key, card);
			}
			else
			{
				/* Hidden cards have no running clocks. Catch up once before showing one again. */
				for (LongConsumer time : card.times) clock(time, elapsed);
				if (card.picked != null) pickedCard = card.picked;
			}
			rows.add(card.row);
			rows.add(gap(4));
		}
		/* An hour with no stars at all, or none in the player's game, is not the player's filters, and says so. */
		if (stars == 0)
		{
			/* Wrapped, because the game's sentence is longer than the column the other two fit in. */
			JLabel none = label("");
			setWrapped(none, empty ? "No stars reported right now."
				: model.noneInGame() ? noneInGame(model.playerGame) : Words.of("stars.noMatch"), TEXT);
			rows.add(none);
		}
		if (pinned != null)
		{
			pinned(pinned, elapsed, routed, routed && way.canFollow() && !way.following);
		}
		countDown(said);
		revalidate();
		repaint();
		if (headed)
		{
			SwingUtilities.invokeLater(() -> selection.scrollRectToVisible(new Rectangle(selection.getSize())));
		}
	}

	/** The pinned star's Route and its line as of now: how long the map's wait has left, in each. */
	private void countDown(@Nullable RoutePress.Said said)
	{
		long now = System.currentTimeMillis();
		if (starRoute != null)
		{
			MapWait.tip(starRoute, STAR_ROUTE_TIP, press.waitMs(now));
		}
		if (starSaid != null && said != null && said.message != null)
		{
			setWrapped(starSaid, press.words(said, now), CARD_WIDE);
		}
	}

	/** Route's question for a star, a press's and the head's alike. No note: nothing on the destination's card may age. */
	private static RoutePress.Target target(Star star)
	{
		return RoutePress.Target.tile(SOURCE, new net.runelite.api.coords.WorldPoint(star.x, star.y, star.plane), star.name, star.world, null);
	}

	/** Says one of the {@link #clocks} now, and keeps it to be said again while its row stands. */
	private void clock(LongConsumer say, long elapsed)
	{
		clocks.add(say);
		say.accept(elapsed);
	}

	/** Whether the destination is this star: its tile and its world, which a name cannot tell apart. */
	private static boolean pins(@Nullable RelayResponse.Destination destination, Star star)
	{
		return destination != null && destination.world != null && destination.world == star.world
			&& destination.x == star.x && destination.y == star.y;
	}

	/** What Home's Follow or Reroute says now, so a change to it redraws the copy under the star. */
	private String offered(boolean routed, boolean rerouting)
	{
		JButton own = routed ? homeButton.apply(rerouting) : null;
		return own == null ? "|" : "|" + own.getText() + own.isEnabled();
	}

	private final class SiteCard
	{
		private final Site site;
		private final long then;
		private final boolean open;
		@Nullable
		private final Star pin;
		@Nullable
		private final String selectedId = service.model.selected;
		@Nullable
		private final Integer world = service.model.playerWorld;
		private final JComponent row;
		@Nullable
		private final JComponent picked;
		private final List<LongConsumer> times;

		SiteCard(Site site, long elapsed, @Nullable Star pinned)
		{
			this.site = site;
			then = elapsed;
			open = expanded.contains(site.key);
			pin = pinned;
			int from = clocks.size();
			JComponent before = pickedCard;
			row = site(site, elapsed, pinned);
			picked = pickedCard == before ? null : pickedCard;
			times = new ArrayList<>(clocks.subList(from, clocks.size()));
		}

		boolean matches(Site next, long elapsed, @Nullable Star pinned)
		{
			if (pin != pinned || !Objects.equals(selectedId, service.model.selected)
				|| !Objects.equals(world, service.model.playerWorld) || open != expanded.contains(next.key)
				|| site.favorite != next.favorite || site.hiddenByFilters != next.hiddenByFilters
				|| !site.name.equals(next.name) || !site.worlds.equals(next.worlds))
			{
				return false;
			}
			/* Ages update in place. A tier or a press becoming unavailable changes the row itself. */
			for (Star star : site.worlds)
			{
				if (star.tier(then) != star.tier(elapsed) || (star.left(then) > 0) != (star.left(elapsed) > 0)) return false;
			}
			return true;
		}
	}

	private JComponent site(Site site, long elapsed, @Nullable Star pinned)
	{
		boolean open = expanded.contains(site.key);
		Star primary = site.worlds.isEmpty() ? null : site.worlds.get(0);
		/* The world picked here, one whose tile is a guess: the first, or any of them once they are listed. */
		Star picked = site.worlds.stream().filter(star -> star.id.equals(service.model.selected)).findFirst().orElse(null);
		JPanel box = column();
		box.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		box.setBorder(new CompoundBorder(
			new LineBorder(picked != null || site.worlds.contains(pinned) ? GOLD.darker() : EDGE),
			new EmptyBorder(4, 6, 4, 4)));
		Color ground = box.getBackground();
		JLabel name = label("");
		setWrapped(name, site.name, CARD_WIDE - 22);
		small(name);
		name.setForeground(primary == null ? MUTED : primary.wilderness ? REFUSED : Color.WHITE);
		JButton favorite = flat(site.favorite ? "★" : "☆");
		favorite.setForeground(site.favorite ? GOLD : MUTED);
		tip(favorite, (site.favorite ? "Unfavourite " : "Favourite ") + site.name);
		favorite.setName("stars.favorite." + site.key);
		favorite.setPreferredSize(new Dimension(20, 16));
		favorite.addActionListener(e -> change(() -> service.model.toggleFavorite(primary == null ? site.key.substring("favorite:".length()) : primary.favoriteKey, site.name, primary == null ? null : primary.siteKey)));
		JPanel top = bar(2, ground, null, name, hug(favorite, ground));
		JComponent head;
		if (primary == null)
		{
			JLabel idle = cell(site.hiddenByFilters ? "Hidden by filters" : "No star right now", MUTED);
			head = bar(0, ground, null, top, null);
			head.add(idle, BorderLayout.SOUTH);
		}
		else
		{
			JButton expand = null;
			if (site.worlds.size() > 1)
			{
				/* How many more worlds than the one printed beside it; the arrow is every fold's, down while open. */
				expand = flat("+" + (site.worlds.size() - 1) + (open ? " ▾" : " ▸"));
				expand.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
				expand.setName("stars.expand." + site.key);
				tip(expand, (open ? "Hide the other " : "Show the other ") + (site.worlds.size() - 1) + " at " + site.name);
				expand.addActionListener(e ->
				{
					if (!expanded.remove(site.key))
					{
						expanded.add(site.key);
					}
					else if (picked != primary)
					{
						/* Folded, the card names its first world alone, so a pick of another lets go. */
						service.model.selected = null;
					}
					redraw();
				});
			}
			/*
			 * The whole card is the press, with the favourite and the fold inside it as buttons of
			 * their own: the name alone was a target two lines tall beside two more.
			 */
			JButton pick = bare(new Whole(), 0, 0, 0);
			pick.setFocusPainted(false);
			pick.setLayout(new BorderLayout(0, 2));
			pick.setName("stars.site." + site.key);
			/*
			 * No tip: the card prints its world, its place and its time left, which is worked out
			 * from when the star was reported, and on a list read by moving down it a tip only covers
			 * the next card. A screen reader has no card to look at, so the card's name is the whole
			 * of it, with what a press does.
			 */
			clock(now -> pick.getAccessibleContext().setAccessibleName("W" + primary.world + " at " + site.name
				+ ", reported " + age(primary.ageMs + now) + (primary.precise ? Words.of("stars.pressTip") : "")), elapsed);
			pick.addActionListener(e -> select(primary));
			pick.add(top, BorderLayout.CENTER);
			pick.add(facts(primary, elapsed, ground, expand, primary.wilderness ? cell("Wilderness", REFUSED) : null), BorderLayout.SOUTH);
			head = pick;
		}
		box.add(fill(head));
		if (site.worlds.size() > 1 && open)
		{
			JPanel list = column();
			list.setBackground(box.getBackground());
			list.setBorder(new CompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, EDGE), new EmptyBorder(3, 0, 0, 0)));
			/* The worlds besides the first, which the card itself is: the fold's count is the rows it opens. */
			for (Star star : site.worlds.subList(1, site.worlds.size()))
			{
				list.add(fill(world(site, star, elapsed, box.getBackground(), star == pinned)));
			}
			box.add(gap(4, box.getBackground()));
			box.add(fill(list));
		}
		/* Only a guess is picked: a star with a tile of its own is pinned by the press, and heads the tab. */
		if (picked != null && !picked.precise)
		{
			act(box, picked);
			pickedCard = box;
		}
		return fill(box);
	}

	/** One world under its site: the card's own line for it, with its age where a card says Wilderness. */
	private JButton world(Site site, Star star, long elapsed, Color background, boolean pinned)
	{
		/* The pinned world is marked as a picked one is, since under a fold nothing else says which was pressed. */
		boolean picked = pinned || star.id.equals(service.model.selected);
		Color ground = picked ? PICKED : background;
		JButton world = new Whole();
		world.setLayout(new BorderLayout());
		JLabel aged = cell("", MUTED);
		clock(now -> aged.setText(age(star.ageMs + now)), elapsed);
		world.add(facts(star, elapsed, ground, null, aged));
		world.setName("stars.world." + star.id);
		world.setBackground(ground);
		world.setBorder(new CompoundBorder(
			picked ? new LineBorder(GOLD.darker()) : new EmptyBorder(1, 1, 1, 1),
			new EmptyBorder(2, 3, 2, 3)));
		world.setContentAreaFilled(picked);
		world.setOpaque(picked);
		world.setFocusPainted(false);
		world.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		tip(world, site.name + " · W" + star.world + (star.requiredTotal > 0 ? " · " + star.requiredTotal + "+ skill total" : "")
			+ (Boolean.FALSE.equals(star.members) ? " · Free to play" : "") + (star.pvp ? " · PvP / high-risk" : "") + (star.deadman ? " · Deadman" : ""));
		world.addActionListener(e -> select(star));
		return world;
	}

	/**
	 * A star's three facts on one line, the same wherever a star is printed: its tier in bold in the
	 * tier's own colour, its world in bold, and its time left at the far end. The tier and the world
	 * are what a list of stars is scanned for, so they are the two things set in bold; the tiers line
	 * up down the list's left edge and the times down its right. The tier is letters alone, on no
	 * ground of its own: beside the world's star, a filled block of colour on every row would be
	 * the loudest thing in the list.
	 *
	 * <p>The world is its number behind the world switcher's own star for its kind, as the game lists
	 * a world, and green while the player is on it, as the Group tab draws a meetup's: a star that
	 * needs no hop. A world of no known kind keeps a W in the star's place. Labels only, so a press
	 * anywhere on the line is a press on the row it is in.
	 *
	 * @param after the fold beside the world, or null
	 * @param between what sits between the world and the time, cut short before either is: a site's
	 *     Wilderness, a world's age, or null
	 */
	private JComponent facts(Star star, long elapsed, Color ground, @Nullable JComponent after, @Nullable JLabel between)
	{
		int level = star.tier(elapsed);
		JLabel tier = cell("T" + level, tierColour(level));
		tier.setName("star.tier");
		bold(tier);
		tier.setPreferredSize(new Dimension(15, 16));
		Integer here = service.model.playerWorld;
		Integer kind = sprites == null ? null : worldStar(star);
		JLabel world = cell((kind == null ? "W" : "") + star.world, here != null && here == star.world ? HERE : Color.WHITE);
		world.setName("star.world");
		bold(world);
		JComponent at = world;
		if (kind != null)
		{
			/* Its place is kept at the star's size, so the number does not move when the cache answers. */
			JLabel mark = new JLabel();
			mark.setName("star.kind");
			mark.setPreferredSize(new Dimension(WORLD_STAR, WORLD_STAR));
			sprites.sprite(mark, kind, WORLD_STAR);
			at = bar(3, ground, mark, world, null);
			at.setOpaque(false);
		}
		JLabel left = cell("", CARD_INK);
		left.setName("star.left");
		clock(now ->
		{
			left.setText(StarsModel.timeLeft(star.left(now)));
			left.setForeground(lifeColour(star.left(now), CARD_INK));
		}, elapsed);
		JPanel lead = bar(6, ground, tier, at, after);
		JPanel line = bar(6, ground, lead, between, left);
		line.setOpaque(false);
		lead.setOpaque(false);
		return line;
	}

	/**
	 * The world switcher's star for a star's world, or null where the map's world list did not have the
	 * world. The website's rule, lib/world-badges.ts: Deadman before PvP and high-risk before members,
	 * because the most particular kind is the one that matters, and no star rather than the free one
	 * for a world nobody has described.
	 */
	@Nullable
	static Integer worldStar(Star star)
	{
		if (star.deadman)
		{
			return SpriteID.WorldswitcherStars.DEADMAN;
		}
		if (star.pvp)
		{
			return SpriteID.WorldswitcherStars.PVP;
		}
		if (star.members == null)
		{
			return null;
		}
		return star.members ? SpriteID.WorldswitcherStars.MEMBERS : SpriteID.WorldswitcherStars.FREE;
	}

	/** A button that is the components laid out in it, and as big as they are; a button's own size is its text's. */
	private static final class Whole extends JButton
	{
		@Override
		public Dimension getPreferredSize()
		{
			return getLayout().preferredLayoutSize(this);
		}

		@Override
		public Dimension getMaximumSize()
		{
			return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
		}
	}

	/**
	 * A press on a star. One with a tile of its own and time left is pinned at once, as this client's
	 * own destination with no way yet, and the way is asked for after the dwell; pressed again while
	 * it is pinned, nothing changes, and Unpin is at the head. A guess is picked, and a second press
	 * lets it go. A star with no time left cannot be pinned.
	 */
	private void select(Star star)
	{
		if (!star.precise)
		{
			service.model.selected = star.id.equals(service.model.selected) ? null : star.id;
			redraw();
			/* A pick at the foot of the view scrolls its button into it; one already in view stays put. */
			SwingUtilities.invokeLater(() ->
			{
				if (pickedCard != null)
				{
					pickedCard.scrollRectToVisible(new Rectangle(pickedCard.getSize()));
				}
			});
			return;
		}
		if (star.left(service.model.elapsed()) <= 0 || pins(destinations.getDestination(), star))
		{
			return;
		}
		/*
		 * The place Route asks about, with no way to it and no note. The destination's card writes a
		 * note once and never again, and a tier and a time left age by the minute; the world is
		 * printed from its own field, and this tab keeps the star's line live.
		 */
		RelayResponse.Destination pin = RoutePress.destination(target(star), null, null);
		destinations.pin(pin);
		clientThread.invokeLater(marker::sync);
		service.model.selected = null;
		ask(star, pin);
		redraw();
	}

	/**
	 * Asks the way to the star a press has just pinned, once the dwell has passed and no sooner than
	 * the map's wait allows: the one question waiting, since a press ends the wait of the press
	 * before. It goes only while that pin is still the destination, so a star passed over, unpinned
	 * or replaced by a place from the map is never asked about. With the gate still shut then, by a
	 * wait named since or a question still out, nothing is sent and the same question waits again:
	 * the gate is this client's own, and looking at it asks the map nothing. Between worlds the same
	 * question is handed back and waits again, while the pin stands. Sent, it is the map's to answer
	 * and is not asked again from here.
	 */
	private void ask(Star star, RelayResponse.Destination pin)
	{
		waiting.run();
		asking = pin;
		waiting = dwell.schedule(() ->
		{
			boolean stands = destinations.getDestination() == pin;
			if (stands && !press.ready())
			{
				ask(star, pin);
				return;
			}
			asking = null;
			if (stands)
			{
				asked = star.id;
				/* Checked again when it comes back: a star pressed since has its own question waiting. */
				press.follow(target(star).pinned(pin), () ->
				{
					if (destinations.getDestination() == pin)
					{
						ask(star, pin);
					}
				});
			}
			redraw();
		}, Math.max(DWELL_MS, press.waitMs(System.currentTimeMillis())));
	}

	/** A picked guess's card: the map instead of a pin, since the website can say where the star might be. */
	private void act(JPanel box, Star star)
	{
		JButton open = button(OPEN_WEBSITE);
		open.setName("stars.open");
		open.setToolTipText(Words.of("stars.openTip"));
		open.addActionListener(e -> net.runelite.client.util.LinkBrowser.browse(mapUrl.get() + "/map?q="
			+ java.net.URLEncoder.encode(star.name, java.nio.charset.StandardCharsets.UTF_8)));
		JPanel actions = row(box.getBackground());
		actions.add(open);
		box.add(gap(5, box.getBackground()));
		box.add(fill(actions));
		JLabel note = label("");
		setWrapped(note, Words.of("stars.approximate"), CARD_WIDE);
		box.add(note);
	}

	/**
	 * Route beside Unpin, for a pinned star with no way drawn: by the star's own tile, which is the one
	 * the game draws. It reads Planning… from the press that pinned the star until its question has
	 * been answered, and is the way to ask again after a refusal.
	 */
	private JButton route(Star star, long elapsed)
	{
		RoutePress.Said said = press.said(SOURCE);
		boolean planning = asking == destinations.getDestination() || said != null && said.planning && star.id.equals(asked);
		JButton route = button(planning ? "Planning…" : "Route");
		route.setName("stars.route");
		route.setEnabled(star.left(elapsed) > 0 && !planning && (said == null || !said.planning) && press.ready());
		route.setToolTipText(STAR_ROUTE_TIP);
		starRoute = route;
		route.addActionListener(e ->
		{
			asked = star.id;
			/* The way to what is pinned: a star pressed while this is out is not replaced by its answer. */
			press.press(target(star).pinned(destinations.getDestination()));
			redraw();
		});
		return route;
	}

	/** The pinned star at the head of the tab: its live line, then its way, or Route while it has none. */
	private void pinned(Star star, long elapsed, boolean routed, boolean paused)
	{
		selection.setBorder(new CompoundBorder(
			new CompoundBorder(new EmptyBorder(0, 0, 8, 0), BorderFactory.createMatteBorder(0, 0, 1, 0, EDGE)),
			new EmptyBorder(0, 0, 8, 0)));
		selection.add(heading("Pinned destination"));
		JLabel name = label("");
		setWrapped(name, star.name, TEXT);
		name.setForeground(GOLD);
		small(name);
		selection.add(name);
		selection.add(gap(3));
		selection.add(fill(facts(star, elapsed, getBackground(), null, null)));
		selection.add(gap(6));
		JPanel actions = row(getBackground());
		if (routed)
		{
			/*
			 * The way there in a card, as Home draws it, between the star's own live line and the
			 * buttons that act on the way. On Home the view's top inset parts it from the card's name;
			 * here it opens the card, so the card's own is the smaller.
			 */
			JPanel way = card();
			way.setBorder(new EmptyBorder(2, 8, 7, 8));
			way.add(steps);
			selection.add(fill(way));
			selection.add(gap(5));
			/*
			 * A way asked for here is followed from the press, so there is nothing to start, and
			 * stopping is Home's, the box over the game's and a key's. Paused from one of those, the
			 * way back is offered here; otherwise the star has two buttons.
			 */
			if (paused)
			{
				home(actions, false, "stars.follow");
			}
			home(actions, true, "stars.reroute");
		}
		else if (star.precise)
		{
			/* Pinned with no way yet, the way there is still one press. */
			actions.add(route(star, elapsed));
		}
		actions.add(unpin());
		selection.add(fill(actions));
		/* What the map said of the way here, under the buttons, while no way is drawn. */
		RoutePress.Said said = press.said(SOURCE);
		if (!routed && said != null && said.message != null && star.id.equals(asked))
		{
			starSaid = label("");
			setWrapped(starSaid, said.message, CARD_WIDE);
			tone(starSaid, said.refused());
			selection.add(starSaid);
		}
	}

	/** Unpin, where Dismiss sits on Home's card: the same act, and the map is not told. */
	private JButton unpin()
	{
		JButton unpin = button("Unpin");
		unpin.setName("stars.unpin");
		unpin.setToolTipText("Unpin destination");
		unpin.addActionListener(e ->
		{
			destinations.dismiss();
			clientThread.invokeLater(marker::sync);
			redraw();
		});
		return unpin;
	}

	/**
	 * Home's own Follow or Reroute under the routed star, while Home's card offers it: its words, its
	 * tip and whether it can be pressed now, and a press of that very button, as a key presses it.
	 */
	private void home(JPanel actions, boolean rerouting, String name)
	{
		JButton own = homeButton.apply(rerouting);
		if (own == null)
		{
			return;
		}
		JButton here = button(own.getText());
		here.setName(name);
		here.setToolTipText(own.getToolTipText());
		here.setEnabled(own.isEnabled());
		here.addActionListener(e -> press(homeButton.apply(rerouting)));
		/* Home's tip counts a wait down each second: said again here, where a rebuild would eat a press. */
		clocks.add(at -> here.setToolTipText(homeButton.apply(rerouting) == null ? null : homeButton.apply(rerouting).getToolTipText()));
		actions.add(here);
	}

	/** Which Route button a press came from, so its answer is said beside it. */
	static final String SOURCE = "star";
	/** The tab while no character is logged in, since the list is asked for as one. */
	static final String LOG_IN = "Log in to see stars.";

	/** What the line over the list calls the player's game, or null for the main game's list. */
	static String gameName(String game)
	{
		return StarsModel.HARDCORE.equals(game) ? "Hardcore Worlds"
			: StarsModel.LEAGUE.equals(game) ? "League worlds"
			: StarsModel.NONE.equals(game) ? "Speedrunning worlds" : null;
	}

	/** The empty list when stars are up but none in the player's game. */
	static String noneInGame(String game)
	{
		String name = gameName(game);
		return StarsModel.NONE.equals(game) ? Words.of("stars.speedrunning")
			: "No star has been called on " + (name == null ? "the main game" : name) + " yet.";
	}

	/**
	 * The levels said as what they hide, since that is why they are shown: a star needs ten Mining a
	 * tier, and a total world its total. A level not read yet hides nothing.
	 */
	static String levelsLine(Integer mining, Integer total)
	{
		String tiers = mining == null ? null
			: "For Mining " + mining + ": " + (mining >= 90 ? "every tier" : mining < 10 ? "T1 needs 10" : "up to T" + mining / 10);
		if (total == null)
		{
			return tiers == null ? Words.of("stars.noLevels") : tiers;
		}
		return tiers == null ? "Worlds up to " + total + " total" : tiers + " · worlds up to " + total + " total";
	}

	/** A tier's colour on the map's ramp; a tier the feed could never send is held to the ramp's ends. */
	static Color tierColour(int tier)
	{
		return TIERS[Math.max(1, Math.min(9, tier)) - 1];
	}

	/** A time left's colour: amber under twenty minutes, red under five, grey once depleted, else the line's own ink. */
	static Color lifeColour(long remaining, Color ink)
	{
		switch (StarsModel.life(remaining))
		{
			case FADING:
				return FADING_TONE;
			case DYING:
				return DYING_TONE;
			case DEPLETED:
				return ColorScheme.MEDIUM_GRAY_COLOR;
			default:
				return ink;
		}
	}

	private static String age(long ms)
	{
		return ms < 60_000 ? "just now" : ms / 60_000 + "m ago";
	}

	/**
	 * One component the full width of the column, at its own height as laid out: the P2P and F2P
	 * stars land after the filter row is built and make it taller, and a height fixed before that
	 * would squeeze the rest of the tab, Data from Star Miners off the bottom first.
	 */
	private static JComponent fill(JComponent component)
	{
		JPanel holder = new Fitted();
		holder.setOpaque(false);
		holder.add(component, BorderLayout.CENTER);
		return left(holder);
	}


	/** A tip that is also the name a screen reader gives the control. */
	private static void tip(JComponent component, String tip)
	{
		component.setToolTipText(tip);
		component.getAccessibleContext().setAccessibleName(tip);
	}

	private static JLabel cell(String text, Color color)
	{
		JLabel cell = new JLabel(text);
		small(cell);
		cell.setForeground(color);
		return cell;
	}

	private static JLabel label(String text)
	{
		return cell(text, ColorScheme.LIGHT_GRAY_COLOR);
	}

	private static JComponent heading(String text)
	{
		JLabel label = bold(label(text));
		label.setBorder(new EmptyBorder(6, 0, 4, 0));
		return label;
	}

	/** A button that reads as its text, for a card's own controls. */
	private static JButton flat(String text)
	{
		JButton button = new JButton(text);
		small(button);
		button.setFocusPainted(false);
		button.setHorizontalAlignment(SwingConstants.LEFT);
		return bare(button, 1, 0, 1);
	}

	/** One of a star's buttons, in small type with the inset Route has always had. */
	private static JButton button(String text)
	{
		JButton button = new JButton(text);
		small(button);
		button.setMargin(new Insets(4, 4, 4, 4));
		return button;
	}

	/**
	 * The game's own world-switcher stars on the P2P and F2P chips, as the website's chips carry them:
	 * the gold star a members world shows and the silver one a free world shows. The words stay, so
	 * a chip still says what it filters with no picture loaded.
	 */
	void pictures(GameSprites sprites)
	{
		members.setIconTextGap(3);
		free.setIconTextGap(3);
		sprites.sprite(members, SpriteID.WorldswitcherStars.MEMBERS, WORLD_STAR);
		sprites.sprite(free, SpriteID.WorldswitcherStars.FREE, WORLD_STAR);
	}

	/** Where a filter chip keeps its two borders; see {@link #chip} and {@link #outline}. */
	private static final String CHIP_OFF = "stars.chipOff", CHIP_ON = "stars.chipOn";

	/**
	 * A filter chip. On, it carries the orange outline Drop luck's chosen sort has, beside the look and
	 * feel's lighter fill, which alone told P2P on from F2P off by a few shades. The outline takes the
	 * place of the border's own line and keeps its insets, so a chip is the same size on as off.
	 */
	private static JToggleButton chip(String text)
	{
		JToggleButton chip = toggle(text);
		Border off = chip.getBorder();
		Insets inside = off.getBorderInsets(chip);
		chip.putClientProperty(CHIP_OFF, off);
		chip.putClientProperty(CHIP_ON, new CompoundBorder(new LineBorder(ColorScheme.BRAND_ORANGE),
			new EmptyBorder(Math.max(0, inside.top - 1), Math.max(0, inside.left - 1),
				Math.max(0, inside.bottom - 1), Math.max(0, inside.right - 1))));
		return chip;
	}

	/** A chip's border for whether it is on, set only when that changes: the tab refreshes every second. */
	private static void outline(JToggleButton chip)
	{
		Object wanted = chip.getClientProperty(chip.isSelected() ? CHIP_ON : CHIP_OFF);
		if (chip.getBorder() != wanted)
		{
			chip.setBorder((Border) wanted);
		}
	}

	private static JToggleButton toggle(String text)
	{
		JToggleButton button = new JToggleButton(text);
		small(button);
		button.setMargin(new Insets(3, 2, 3, 2));
		return button;
	}

	/** A filter's box, which sets its own one of the filters when it is pressed. */
	private JCheckBox check(String text, BiConsumer<Filters, Boolean> set)
	{
		JCheckBox check = new JCheckBox(text);
		small(check);
		check.setBackground(ColorScheme.DARK_GRAY_COLOR);
		check.addActionListener(e -> change(() -> set.accept(service.model.preferences.filters, check.isSelected())));
		return check;
	}
}
