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
import java.awt.*;
import java.awt.event.*;
import java.time.*;
import java.time.chrono.IsoChronology;
import java.time.format.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Consumer;
import javax.annotation.*;
import javax.swing.*;
import javax.swing.Timer;
import javax.swing.border.*;
import javax.swing.event.*;
import javax.swing.text.Document;
import lombok.*;
import lombok.experimental.*;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.callback.*;
import net.runelite.client.ui.*;
import static java.awt.BorderLayout.*;
import static javax.swing.BorderFactory.*;
import static net.runelite.client.ui.ColorScheme.*;

/**
 * The sidebar, kept deliberately small.
 *
 * <p>The server supplies ranked Slayer places and routes using the website's own functions.
 * This panel presents those answers and local progress; it owns no second ranking or travel
 * table that could drift from the map. Pairing and Settings stay in the same sidebar.
 *
 * <p>Status and the one orange button come first, then three tabs ({@link CompanionViews}): Home
 * holds the search, farm runs, Slayer, what is happening now and Drop luck; Group the friends, the
 * meetups and the group's own buttons; Stars the star list. Settings is a page behind the gear on the
 * status card ({@link SidebarPages}): what is shared, what shows in the game, then the ways out.
 *
 * <p>This class is the frame around them: it builds each part, lays out the tabs and the pages, and
 * owns the one refresh that asks every part to redraw, in the order some of them depend on. The
 * status card, the orange button and the join field are {@link ConnectCard}, the cards under Now
 * are {@link NowCards}, and Settings is {@link SettingsPage}.
 */
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class MapCompanionPanel extends PluginPanel
{
	/**
	 * The sidebar is 225 wide and this panel insets ten either side. Labels are told that width
	 * explicitly because a JLabel does not wrap on its own — without it a long place name is not
	 * shortened, it is simply cut off mid-word.
	 */
	static final int COLUMN_WIDTH = PluginPanel.PANEL_WIDTH - 20, TEXT_WIDTH = COLUMN_WIDTH - 10;

	/** The same, inside a card, which takes eight pixels a side for its own inset. */
	static final int CARD_WIDTH = TEXT_WIDTH - 16;

	/** Shared palette for the page, the cards on it and secondary text. */
	static final Color PANEL = DARK_GRAY_COLOR, SURFACE = DARKER_GRAY_COLOR, SUBTLE = LIGHT_GRAY_COLOR;
	static final Cursor HAND = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR);

	/**
	 * The sidebar's one pink, for what did not happen or cannot be done: a press refused, said under
	 * the button that made it; a requirement not met; a group the map refuses, on the status card;
	 * a star site in the Wilderness. The map's own panel draws its refusals in rose and its progress
	 * and confirmations in ordinary ink, and so does this, so a glance after a press says whether it
	 * worked. The death card is not a refusal and keeps the card's ink.
	 */
	static final Color REFUSED = new Color(239, 150, 150);

	MapCompanionConfig config;
	MapCompanionPlugin plugin;
	DestinationState destinationState;
	LootLog lootLog;
	Pairing pairing;

	/** What is happening now: the destination, a meetup, a death and a clue. See {@link NowCards}. */
	NowCards nowCards;
	/**
	 * What there is to start, under what is happening: the farm run, Slayer and port tasks. Each card
	 * hides while it has nothing to offer, and the heading goes with the last of them.
	 */
	JPanel tasks = column();
	/**
	 * Every button that opens the browser says so. "Show on map" opened the website here and drew on
	 * the game's world map on a friend's card, one label for two maps; the game's map is "World map".
	 */
	static final String OPEN_WEBSITE = "Open website";
	JComponent searchGap;
	FarmRunPanel farmRunPanel;
	SlayerPanel slayerPanel;
	PortTasksPanel portTasksPanel;
	/** The map's search, at the top of Home while paired. */
	SearchPanel searchPanel;
	/** Each friend's row, the week's meetups and Meet here: the Group tab. */
	GroupPanel groupPanel;
	ClanCard clanCard;
	FriendCard friendCard;

	/* Drop luck: one monster's card, or every monster tracked. See {@link DropLuckPanel}. */
	JPanel drySection = column();
	DropLuckPanel dropLuck;
	JLabel dropLuckPaused = wrapped(LootLog.PAUSED, SUBTLE, TEXT_WIDTH);
	/** Drop luck's heading, given up while the card's own first row says it (see DropLuckPanel.namesItself). */
	JLabel dryHeading = sectionHead(DropLuckPanel.HEADING);
	JPanel dryHeadingGap = gap(3);
	/** Under Tasks while no clue is held: one that is has its card in Now, over them. */
	final JPanel clueNone = new JPanel();
	/** What the section says before the first kill, so a player finds it on Home. */
	final JPanel dryNone = card();

	/** The status card, the orange button, the list of ways into a group and the group's buttons. See {@link ConnectCard}. */
	ConnectCard connectCard;
	CompanionViews views;
	/**
	 * Space under the connect card before a group. It ends on the list then, with nothing under it, and
	 * the next thing on Home, Drop luck's heading for most, would sit 2px under them; in a
	 * group it ends on the orange button's own 10px, and the group's row follows.
	 */
	JPanel connectFoot = gap(8);
	/** Invite friends and Join or switch ▾, between the orange button and the tabs. */
	JPanel groupRow = column();
	SidebarPages pages;
	StarsPanel starsPanel;
	/** Route, pressed anywhere in the sidebar; read here only to bring Home forward for its answer. */
	RoutePress routePress;

	/** What the group sees, what shows in the game, Leave group and Forget kill log. See {@link SettingsPage}. */
	SettingsPage settingsPage;

	/**
	 * Ticks only while the sidebar is open.
	 *
	 * <p>Started from {@link #onActivate} and stopped from {@link #onDeactivate} rather than run
	 * from the constructor forever. A Swing timer holds a strong reference to its listener, so the
	 * constructor version kept this panel and everything it points at alive after the plugin was
	 * turned off, and went on recomputing a status line nobody could see.
	 */
	Timer timer = new Timer(1000, e -> refresh());

	@Inject
	private MapCompanionPanel(
		MapCompanionConfig config,
		MapCompanionPlugin plugin,
		DestinationState destinationState,
		LootLog lootLog,
		DeathWatcher deathWatcher,
		SettingsPage.Actions actions,
		ClientThread clientThread,
		ConfigStore settings,
		MemberIdentity identity,
		Pairing pairing,
		DestinationMarker destinationMarker,
		RelayClient relay,
		DirectiveStream directiveStream,
		StarsClient starsClient,
		DestinationRoute destinationRoute,
		ShortestPath shortestPath,
		SearchClient searchClient,
		RoutePress routePress,
		ClueReader clueReader,
		GroupState groupState,
		MeetupClient meetupClient,
		GameSprites sprites,
		FarmRunPanel farmRunPanel,
		FarmRunRoute farmRunRoute,
		SlayerPanel slayerPanel,
		PortTasksPanel portTasksPanel,
		ConnectClient connectClient,
		ClanWatch clanWatch)
	{
		this.config = config;
		this.plugin = plugin;
		this.destinationState = destinationState;
		this.lootLog = lootLog;
		this.pairing = pairing;
		this.farmRunPanel = farmRunPanel;
		this.slayerPanel = slayerPanel;
		this.portTasksPanel = portTasksPanel;
		this.routePress = routePress;
		searchPanel = new SearchPanel(searchClient, routePress, sprites);
		connectCard = new ConnectCard(this, config, plugin, identity, pairing, relay, directiveStream, connectClient,
			this::refresh, this::openSettings, this::mapUrl);
		groupPanel = new GroupPanel(destinationState, groupState, routePress, meetupClient, sprites);
		groupPanel.remover(connectCard);
		clanCard = new ClanCard(connectCard, connectClient, clanWatch, destinationState, pairing, identity, groupState::world,
			clientThread::invokeLater, this::refresh);
		connectCard.player = clanWatch::getPlayer;
		friendCard = new FriendCard(connectCard, connectClient, clanWatch, pairing, identity, groupState::world, this::refresh);
		connectCard.ways.add(clanCard.line, 0);
		connectCard.ways.add(friendCard.line);
		connectCard.add(left(friendCard.door), 0);
		groupPanel.clan(clanCard);
		nowCards = new NowCards(config, destinationState, deathWatcher, destinationMarker, destinationRoute,
			shortestPath, routePress, clueReader, farmRunRoute, sprites, this::refresh, this::mapUrl);
		nowCards.world(groupState::world);
		dropLuck = new DropLuckPanel(lootLog, sprites, settings);
		starsPanel = new StarsPanel(starsClient, destinationState, clientThread, destinationMarker, routePress, this::mapUrl,
			destinationRoute, shortestPath, config, sprites,
			rerouting -> nowCards.actButton(rerouting ? Act.REROUTE : Act.FOLLOW), this::refresh);
		this.starsPanel.pictures(sprites);

		setLayout(new BorderLayout());
		pad(this, 10, 10, 10, 10);

		/*
		 * No title. RuneLite's sidebar button already names the plugin, and the row it took is the
		 * one the status card now starts on.
		 */
		var body = tag("companionDaily", column());

		stack(body, connectCard, connectFoot);
		/*
		 * The group's buttons, over the tabs. An invite is wanted from any tab, and at the foot of the
		 * Group tab every friend and every meetup put Invite friends a card further down.
		 */
		stack(groupRow, gap(4), left(connectCard.groupActions), gap(4));
		body.add(groupRow);
		var overview = tag("companionHome", column());
		/* First, because "where is it and how do I get there" is the question the map answers best. */
		overview.add(searchPanel);
		searchGap = gap(8);
		overview.add(searchGap);

		overview.add(nowCards);

		/*
		 * Under Now, as the last polish pass placed them: what is happening comes before what to start.
		 * Each card in a slot of its own, as Now's are, so three cards do not read as one dark block
		 * with two Start runs in it.
		 */
		var clueHeading = new JLabel("Clue scroll");
		taskCard(clueNone, "clue", clueHeading, sprites, null, settings)
			.add(wrapped(phrase("now.clueNone"), SUBTLE, CARD_WIDTH));
		sprites.item(clueHeading, ItemID.TRAIL_CLUE_HARD_MAP001, 16);
		stack(tasks, sectionHead("Tasks"), gap(3), slot(farmRunPanel, 8), slot(slayerPanel, 8),
			slot(clueNone, 8), slot(portTasksPanel, 8), gap(2));
		overview.add(tasks);

		/* Drop luck works with no pairing code set, so it sits above everything the group needs. */
		dryNone.add(wrapped(phrase("luck.none"), SUBTLE, CARD_WIDTH));
		stack(drySection, dryHeading, dryHeadingGap, dropLuckPaused, dryNone, dropLuck, dropLuck.total, gap(10));
		overview.add(drySection);

		var group = tag("companionGroupView", column());
		group.add(groupPanel);
		views = new CompanionViews(overview, group, starsPanel, starsPanel::selected);
		body.add(views);

		settingsPage = new SettingsPage(actions, connectCard,
			this::refresh, this::openSettings, this::mapUrl, shortestPath::installed);
		pages = new SidebarPages(body, settingsPage);

		add(pages, NORTH);

		refresh();
	}

	/**
	 * A second's refresh is enough for a status line, and only while somebody is looking at it.
	 *
	 * <p>The plugin does its own work on game ticks; this only reads what that published, so it can
	 * afford to be lazy, and to stop entirely when the sidebar is closed.
	 */
	@Override
	public void onActivate()
	{
		starsPanel.active(true);
		refresh();
		timer.start();
	}

	@Override
	public void onDeactivate()
	{
		starsPanel.active(false);
		timer.stop();
	}

	/**
	 * The plugin shutting down. The timer stops here in case the sidebar was never opened or closed.
	 * The search is forgotten because it keeps a timer of its own, for the pause after typing or the
	 * wait the map asked for, and that one would still fire and ask the map as this member with the
	 * plugin off. The star list's call is cancelled for the same reason: closing the sidebar leaves it
	 * to land, and this is not that. EDT, which is where the search's and the list's state live.
	 */
	void stopRefreshing()
	{
		onDeactivate();
		starsPanel.service.stop();
		searchPanel.search.clear();
		friendCard.stop();
	}

	/**
	 * Pin a child to the left edge of the vertical stack.
	 *
	 * <p>A BoxLayout aligns its children by their own alignmentX, and JComponent's default is 0.5 —
	 * centred. Every row here is a left-edge row, so saying so once per child is what keeps the
	 * title, the status line and the buttons on the same margin instead of each finding its own.
	 */
	static <T extends JComponent> T left(T component)
	{
		component.setAlignmentX(Component.LEFT_ALIGNMENT);
		return component;
	}

	/** A gap on the sidebar's own grey, the one most of them are on. */
	static JPanel gap(int height)
	{
		return gap(height, PANEL);
	}

	static JPanel gap(int height, Color bg)
	{
		var spacer = new JPanel();
		spacer.setBackground(bg);
		spacer.setPreferredSize(new Dimension(1, height));
		/* A plain panel's FlowLayout asks for 10px at least, and a squeezed column grows a gap to that. */
		spacer.setMinimumSize(new Dimension(0, height));
		return left(capped(spacer));
	}

	/** A vertical stack on the sidebar's own grey, the one most of them are on. */
	static JPanel column()
	{
		return column(PANEL);
	}

	/** A vertical stack whose children keep the left margin — see {@link #left}. */
	static JPanel column(Color bg)
	{
		return column(new JPanel(), bg);
	}

	/** Makes {@code panel} one of those columns: every sidebar page and card starts as one. */
	static <T extends JPanel> T column(T panel, Color bg)
	{
		panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
		panel.setBackground(bg);
		return left(panel);
	}

	static JPanel clearColumn()
	{
		var content = column(SURFACE);
		content.setOpaque(false);
		return content;
	}

	/**
	 * A block of the darker grey RuneLite's own panels group things with — the loot tracker's
	 * boxes, the XP tracker's — so a fact and the action that belongs to it read as one thing.
	 */
	static JPanel card()
	{
		return card(7, 7);
	}

	static JPanel card(int top, int bottom)
	{
		var card = column(SURFACE);
		pad(card, top, 8, bottom, 8);
		return card;
	}

	/**
	 * A card with the three pixels under it that separate it from the next, in one piece, so that
	 * hiding a card hides its gap too — a gap left behind by a hidden card is a hole in the column.
	 */
	static JComponent slot(JPanel card)
	{
		return slot(card, 3);
	}

	/** The same with {@code under} pixels beneath it: the task cards are long, and stand further apart. */
	static JComponent slot(JPanel card, int under)
	{
		var slot = bar(0, PANEL, null, card, null);
		pad(slot, 0, 0, under, 0);
		return left(slot);
	}

	/** Buttons side by side, sharing the width equally — however many of them are showing. */
	static JPanel row(Color bg, JComponent... items)
	{
		var row = new JPanel(new GridLayout(1, 0, 4, 0));
		row.setBackground(bg);
		stack(row, items);
		return row;
	}

	/**
	 * A strip of up to three parts as BorderLayout lays them: west and east at their own widths, the centre
	 * taking what is left. A part may be null. They are added west, centre, east, the order every strip
	 * built by hand added them in, so the children keep the order the tests read their words in.
	 */
	static JPanel bar(int gap, Color bg, @Nullable Component west, @Nullable Component center, @Nullable Component east)
	{
		var bar = new JPanel(new BorderLayout(gap, 0));
		bar.setBackground(bg);
		Component[] parts = {west, center, east};
		String[] places = {WEST, CENTER, EAST};
		for (int i = 0; i < 3; i++)
		{
			if (parts[i] != null)
			{
				bar.add(parts[i], places[i]);
			}
		}
		return bar;
	}

	/** No taller than it asks to be: a vertical BoxLayout stretches any child whose maximum allows it. */
	static <T extends JComponent> T capped(T component)
	{
		component.setMaximumSize(new Dimension(Integer.MAX_VALUE, component.getPreferredSize().height));
		return component;
	}

	/** One component the full width of the column, at its own height. */
	static JPanel fill(JComponent component, Color bg)
	{
		var holder = new JPanel(new GridLayout(1, 1));
		holder.setBackground(bg);
		holder.add(component);
		return left(capped(holder));
	}

	/**
	 * A holder at the column's width and its content's height as laid out, not as built. A maximum
	 * fixed when it was built falls short once anything in it grows, a picture that lands late or a
	 * line that wraps, and BoxLayout cuts a child to its maximum and squeezes the column under it.
	 */
	static final class Fitted extends JPanel
	{
		Fitted()
		{
			super(new BorderLayout());
		}

		@Override
		public Dimension getMaximumSize()
		{
			return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
		}
	}

	/** One component at its own width, on the left. */
	static JPanel hug(JComponent component, Color bg)
	{
		return left(capped(bar(0, bg, component, null, null)));
	}

	/**
	 * RuneLite's three faces, each at the one size its pixels were drawn for, as RuneLite's own panels
	 * use them: the small face for the sidebar's words, the regular one where a line stands a step
	 * above them, and the bold one for a heading. Never one of them derived to another size: a glyph is
	 * a grid of whole pixels, and at 11 or 12 the grid is squeezed unevenly, so letters come out at
	 * different widths and "T7 352" runs together.
	 */
	static <T extends Component> T small(T component)
	{
		component.setFont(FontManager.getRunescapeSmallFont());
		return component;
	}

	static <T extends Component> T regular(T component)
	{
		component.setFont(FontManager.getRunescapeFont());
		return component;
	}

	static <T extends Component> T bold(T component)
	{
		component.setFont(FontManager.getRunescapeBoldFont());
		return component;
	}

	/** The line below a card's buttons, hidden until there is feedback for the player. */
	static JLabel feedback()
	{
		var line = label(SUBTLE);
		pad(line, 4, 0, 0, 0);
		visible(false, line);
		return line;
	}

	/** A line in the small face and one ink, its words set later: the shape most of the sidebar's labels start from. */
	static JLabel label(Color colour)
	{
		return label("", colour);
	}

	static JLabel label(String text)
	{
		return label(text, SUBTLE);
	}

	static JLabel label(String text, Color colour)
	{
		var label = small(new JLabel(text));
		label.setForeground(colour);
		return label;
	}

	/** The same with its words, wrapped at {@code width}: see {@link #setWrapped}. */
	static JLabel wrapped(String text, Color colour, int width)
	{
		var label = label(colour);
		setWrapped(label, text, width);
		return label;
	}

	/**
	 * A card under Tasks: the farm run's, Slayer's or the port tasks', each a darker column under a white
	 * heading in bold with its skill's icon, so they read as one kind of thing. A clue has no skill, and
	 * its card draws the scroll. Returns the column
	 * under the heading, which the card fills.
	 *
	 * <p>The heading folds the card: pressed, or its arrow, everything in that column hides until it is
	 * pressed again, so a player on a Slayer task can put the farm run and the port tasks away. The
	 * choice is kept under the card's name, for the next time the sidebar opens. The heading is the
	 * card's own label, since the farm run card's words follow the run it holds.
	 */
	static JPanel taskCard(JPanel card, String name, JLabel heading, GameSprites sprites, @Nullable String skill, ConfigStore settings)
	{
		column(card, SURFACE);
		/* Each card's inset; the gap between cards is the Tasks column's to draw. */
		pad(card, 8, 8, 8, 8);
		card.setName(name);
		heading.setForeground(Color.WHITE);
		bold(heading);
		sprites.skill(heading, skill, 16);
		var content = clearColumn();
		var key = name + "Folded";
		var fold = foldButton(key);
		Runnable draw = () ->
		{
			boolean folded = settings.on(key);
			visible(!folded, content);
			showFold(fold, folded);
		};
		onClick(fold, () ->
		{
			settings.set(key, Boolean.toString(!settings.on(key)));
			draw.run();
		});
		foldWith(heading, fold);
		draw.run();
		stack(card, left(capped(bar(0, SURFACE, null, heading, fold))), content);
		return content;
	}

	/** A hairline over a row, with {@code above} clear pixels over the line and {@code below} under it. */
	static <T extends JComponent> T ruled(T row, int above, int below)
	{
		row.setBorder(createCompoundBorder(createEmptyBorder(above, 0, 0, 0),
			createCompoundBorder(createMatteBorder(1, 0, 0, 0, MEDIUM_GRAY_COLOR),
				createEmptyBorder(below, 0, 0, 0))));
		return row;
	}

	/** A section's name: bold and grey, as RuneLite's own settings name a section. */
	static JLabel sectionHead(String text)
	{
		var heading = bold(new JLabel(text));
		heading.setForeground(SUBTLE);
		return heading;
	}

	/** A button in the small face, for the actions that sit inside a card or beside a field. */
	static JButton smallButton(String text)
	{
		var button = small(new JButton(text));
		button.setMargin(new Insets(1, 6, 1, 6));
		return button;
	}

	/** A button that reads as a line of text, for a fold's own opener. */
	static JButton foldButton(String name)
	{
		var fold = tag(name, linkButton(""));
		// Keep the arrow at the edge even when the look and feel sets a minimum width.
		fold.setHorizontalAlignment(JLabel.RIGHT);
		return fold;
	}

	static void showFold(JButton fold, boolean folded)
	{
		fold.setText(folded ? "▸" : "▾");
		hint(fold, folded ? "Show" : "Hide");
	}

	static JButton linkButton(String text)
	{
		var button = small(new JButton(text));
		button.setForeground(SUBTLE);
		button.setHorizontalAlignment(JLabel.LEFT);
		return bare(button, 3, 0, 3);
	}

	/** A button drawn as only its text or icon, with the hand that says it is one, inset as given. */
	static <T extends AbstractButton> T bare(T button, int top, int left, int bottom)
	{
		button.setBorderPainted(false);
		button.setContentAreaFilled(false);
		pad(button, top, left, bottom, 0);
		button.setCursor(HAND);
		return button;
	}

	/**
	 * When a meetup is, the way somebody would say it: "Meetup in 45m", "Meetup in 3h 20m", "Meetup
	 * tomorrow 6:42 AM", then the world when the map named one, " · W444".
	 *
	 * <p>It said "Meetup in 1560m", which nobody reads as a time. Under twelve hours this is the
	 * countdown the map's own meetup card prints. Past that a countdown is the wrong answer: what a
	 * player needs is the day and the clock in their own zone, which is also what they will say to
	 * the rest of the group. The day is a weekday within the week and a date past it, as the map's
	 * feed names its days, because a weekday that could mean either of two weeks is a guess.
	 *
	 * <p>The clock counts twelve hours or twenty-four as the reader's locale does, but is written
	 * from a plain pattern rather than the locale's own: Java's English one now puts a narrow
	 * no-break space before "AM", and the sidebar's font has no glyph for it.
	 */
	static String meetupWhen(long startsAtMs, long nowMs, ZoneId zone, Locale locale, @Nullable Integer world)
	{
		/* GroupPanel's countdown, which a meetup card's when line ends with; one already started is now here too. */
		var countdown = GroupPanel.countdown(startsAtMs, nowMs);
		var when = "Meetup " + (countdown == null ? startsOn(startsAtMs, nowMs, zone, locale, "today", "tomorrow", "EEE")
			: "started".equals(countdown) ? "now" : countdown);
		return world == null ? when : when + " · W" + world;
	}

	/** "h:mm a" where the locale's own short time counts twelve hours, "HH:mm" where it counts twenty-four. */
	static String clockPattern(Locale locale)
	{
		var localized = DateTimeFormatterBuilder.getLocalizedDateTimePattern(
							   null, FormatStyle.SHORT, IsoChronology.INSTANCE, locale);
		return localized.contains("h") || localized.contains("K") ? "h:mm a" : "HH:mm";
	}

	/**
	 * "Today 7:52 PM": a meetup's day and clock in the player's zone, as the Group tab's line begins.
	 *
	 * <p>The note a Route press writes under the destination's name is written once and never
	 * redrawn, so it carries no countdown: a day and a clock stay true however long the card is up.
	 */
	static String meetupStarts(long startsAtMs, long nowMs, ZoneId zone, Locale locale)
	{
		return startsOn(startsAtMs, nowMs, zone, locale, "Today", "Tomorrow", "EEEE");
	}

	/**
	 * The day and the clock both of those say, in the words each gives today, tomorrow and a weekday
	 * within the week; a date past it. A meetup already begun has a date, as it is no day to come.
	 */
	private static String startsOn(long startsAtMs, long nowMs, ZoneId zone, Locale locale, String today,
		String tomorrow, String weekday)
	{
		var at = Instant.ofEpochMilli(startsAtMs).atZone(zone);
		long days = ChronoUnit.DAYS.between(Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate(), at.toLocalDate());
		String day = days == 0 ? today
			: days == 1 ? tomorrow
			: at.format(DateTimeFormatter.ofPattern(days > 1 && days < 7 ? weekday : "d MMM", Locale.ENGLISH));
		return day + " " + at.format(DateTimeFormatter.ofPattern(clockPattern(locale), Locale.ENGLISH));
	}

	private void refresh()
	{
		SwingUtilities.invokeLater(this::refreshNow);
	}

	/**
	 * Every card as of now: what each says, which buttons it offers and which can be pressed. EDT.
	 * Queued by {@link #refresh} once a second while the sidebar is open, and run outright by
	 * {@link #act}, which presses those buttons while it may be closed.
	 */
	private void refreshNow()
	{
		var health = plugin.getHealth();
		var code = Pairing.codeIn(config);
		var paired = !code.isEmpty();
		var ready = paired && pairing.hasServerConsent();

		connectCard.refreshStatus(health, code, paired, ready);
		/*
		 * At the login screen the status card says Logged out, the one true thing to say, and the
		 * presses that ask the map as a member wait for a character, greyed, rather than each
		 * answering a press with a fix for a connection nothing is wrong with. What acts here or as
		 * the player stays: Follow, Pause, Dismiss, End run, World map, Pin, Open the map, Join or
		 * switch ▾ and Rename group….
		 */
		boolean loggedIn = plugin.loggedIn();

		/*
		 * The search is the map's, asked as a member, and a member is a character: a box that could
		 * only say "connect" or "log in" is not shown.
		 */
		var searching = ready && loggedIn;
		visible(searching, searchPanel, searchGap);
		farmRunPanel.refresh(ready, loggedIn);
		slayerPanel.refresh(ready, loggedIn);
		portTasksPanel.refresh(ready, loggedIn);
		visible(searching && !nowCards.holdsClue(), clueNone);
		/* Each card decides its own visibility; its slot follows, so a hidden card leaves no gap. */
		var anyTask = false;
		for (JComponent card : new JComponent[] {farmRunPanel, slayerPanel, clueNone, portTasksPanel})
		{
			card.getParent().setVisible(card.isVisible());
			anyTask |= card.isVisible();
		}
		visible(anyTask, tasks);
		if (searching)
		{
			searchPanel.refresh();
		}

		nowCards.refresh(paired, ready, loggedIn);
		/* After Now: under a routed star, Stars offers the destination card's own buttons as they stand. */
		starsPanel.refresh();

		/* Redraws only when its words change, so a click or a search is never painted over. */
		var paused = lootLog.paused();
		dropLuck.refresh();
		var issue = lootLog.warning();
		setWrapped(dropLuckPaused, issue == null ? LootLog.PAUSED : issue, TEXT_WIDTH);
		visible(paused || issue != null, dropLuckPaused);
		var headed = !paused && dropLuck.namesItself();
		visible(!headed, dryHeading, dryHeadingGap);
		visible(ready && loggedIn && !dropLuckPaused.isVisible() && !dropLuck.hasContent(), dryNone);
		visible(dropLuckPaused.isVisible() || dryNone.isVisible() || dropLuck.hasContent(), drySection);

		/*
		 * The group. In one: its invite beside the button that opens the list of the others and the ways
		 * into more, over the tabs. In none: that list outright, under Connect.
		 */
		var known = pairing.knownCodes();
		/*
		 * The tabs are a member's: before a group is joined, Home is the whole page.
		 */
		views.tabsShown(ready);
		/* A friend's or a meetup's way, landed while Group still shows: Home, once, with the card in view. */
		if (views.showAnswer(routePress.last()))
		{
			SwingUtilities.invokeLater(this::showNow);
		}
		var roster = destinationState.getRoster();
		views.groupCount(ready && roster != null ? roster.size() : 0);
		visible(ready, groupPanel);
		if (ready)
		{
			groupPanel.refresh(true, loggedIn, nowMs());
		}
		connectCard.refreshButtons(paired, ready, loggedIn, known, nowMs());
		clanCard.refresh(ready, connectCard.offersRemove(), connectCard.refused);
		friendCard.refresh();
		visible(!paired, connectFoot);
		/* With the tabs: before a group there are none. */
		visible(ready, groupRow);

		settingsPage.refresh(paired);
		/*
		 * The cards above hide and show their parts, and hiding one marks the layout stale without
		 * asking for a new one. So it is asked for here, once for all of them, and only when
		 * something was marked: a second in which nothing changed lays out and paints nothing.
		 */
		if (!isValid())
		{
			relayout(this);
		}
	}

	/**
	 * Now's top in view, where the destination's card is, after the tab has turned to Home: as much of
	 * it as the sidebar shows at once. Asked after the turn's own layout, which is queued before it. A
	 * taller rectangle would be lined up by its foot when the column had been scrolled past it, and the
	 * card at its head would stay out of sight.
	 */
	private void showNow()
	{
		var viewport = (JViewport) SwingUtilities.getAncestorOfClass(JViewport.class, nowCards);
		int height = viewport == null ? nowCards.getHeight() : Math.min(nowCards.getHeight(), viewport.getExtentSize().height);
		nowCards.scrollRectToVisible(new Rectangle(0, 0, nowCards.getWidth(), height));
	}

	/**
	 * Meet here from the game's world map: the Group tab, with its form open for that spot. Only
	 * once the map has said yes: before that the tabs and the Group view are hidden, and selecting it
	 * hid Home too, leaving the column empty until Connect.
	 */
	void meetAt(net.runelite.api.coords.WorldPoint spot)
	{
		openSettings(false);
		if (pairing.hasServerConsent())
		{
			views.select(CompanionViews.View.GROUP);
			groupPanel.meetAt(spot);
		}
	}

	/** What a route key or the step box's menu presses: Follow or Pause, Reroute, and Dismiss or End run. */
	enum Act
	{
		FOLLOW, REROUTE, END
	}

	/**
	 * A press from the game, a key's or the box's menu's, taken as the card it acts on would take a
	 * click: a run's own buttons while a run is shown and no other route is followed, otherwise the
	 * destination's. It presses that very button, so it obeys every rule the button does — Reroute
	 * inside its wait is disabled, and says so in the chat box while the sidebar is not showing, and
	 * Follow is offered only where the card offers it. EDT.
	 */
	void act(Act act)
	{
		/*
		 * The cards are redrawn by a timer that stops with the sidebar closed or behind another
		 * plugin's panel, and a key is pressed in the game, where it usually is. Without this the press
		 * would meet the buttons as they stood then: none for a destination that came since, and a
		 * Reroute still greyed by a wait long over.
		 */
		refreshNow();
		var button = farmRunPanel.actButton(act);
		if (button == null)
		{
			button = portTasksPanel.actButton(act);
		}
		if (button == null)
		{
			button = nowCards.actButton(act);
		}
		long wait = routePress.waitMs(nowMs());
		if (!press(button) && act == Act.REROUTE && button != null && wait > 0L && !isShowing())
		{
			/*
			 * Greyed by the wait every Route shares, and the countdown is on a button in a sidebar
			 * that is shut: the press is answered where it was made, as Route here's is, with the
			 * seconds left as it is said. Nothing is said while a reroute plans, which holds no
			 * wait, or with nothing to reroute.
			 */
			plugin.say("Reroute: ", MapWait.tryAgain(MapWait.ASKED, wait));
		}
	}

	/**
	 * A question before a press that cannot be taken back: a warning whose first button names the act, with
	 * Cancel beside it as the default. True only when the act was chosen.
	 */
	static boolean confirm(Component parent, Object message, String title, String yes)
	{
		return JOptionPane.showOptionDialog(parent, message, title, JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE,
			null, new Object[]{yes, "Cancel"}, "Cancel") == JOptionPane.OK_OPTION;
	}

	/** Run {@code edited} on every change to a field's words, whether typed, deleted or pasted. */
	static void onEdit(Document document, Runnable edited)
	{
		document.addDocumentListener(new DocumentListener()
		{
			@Override
			public void insertUpdate(DocumentEvent e)
			{
				edited.run();
			}

			@Override
			public void removeUpdate(DocumentEvent e)
			{
				edited.run();
			}

			@Override
			public void changedUpdate(DocumentEvent e)
			{
				edited.run();
			}
		});
	}

	/** Click a button only as a player could: one in its row and enabled. True when it was pressed. */
	static boolean press(@Nullable JButton button)
	{
		if (button == null || !button.isEnabled())
		{
			return false;
		}
		button.doClick();
		return true;
	}

	/** Compare against the buttons Swing actually holds. An unchanged row keeps its keyboard focus. */
	static void syncRow(JPanel row, JButton... choices)
	{
		var buttons = Arrays.stream(choices).filter(Objects::nonNull).toArray(JButton[]::new);
		if (!Arrays.equals(buttons, row.getComponents()))
		{
			row.removeAll();
			stack(row, buttons);
			capped(row);
			relayout(row);
		}
	}

	/**
	 * Set a label's text so that it wraps, and only when it changed.
	 *
	 * <p>Wrapping a JLabel means handing it HTML, which means the text has to be escaped first.
	 * Destination names, notes and meetup titles arrive over the network from whoever holds the
	 * pairing code, and Swing's HTML renderer is a real one: an unescaped image tag in a meetup
	 * title would have the client fetch a remote address on sight. Escaping is what keeps this a
	 * label rather than a document.
	 *
	 * <p>The equality check is not for speed. Re-setting identical text still fires a property
	 * change and a repaint, once a second, for as long as the sidebar is open.
	 *
	 * <p>The width is an HTML attribute rather than the CSS {@code style='width:195px'} that this
	 * idiom is usually written with, because the CSS form does not actually constrain the label.
	 * Measured on the sharing line: styled, it asks for 253 pixels inside a 205-pixel column and
	 * the last word is cut off; as an attribute it asks for exactly 195 and fits. It wraps either
	 * way, which is what makes the difference easy to miss — the text is not obviously broken, just
	 * quietly missing its right-hand edge.
	 */
	static void setWrapped(JLabel label, String text, int width)
	{
		setLine(label, html(text, width));
	}

	static void setLine(JLabel label, String html)
	{
		if (!html.equals(label.getText()))
		{
			label.setText(html);
		}
	}

	/** The markup that wraps {@code text} at {@code width}, escaped: a button's words wrap by it too. */
	static String html(@Nullable String text, int width)
	{
		return htmlBox(width, escape(text));
	}

	/** Only for trusted markup. Escape all player and map text before inserting it. */
	static String htmlBox(int width, String markup)
	{
		return "<html><body width='" + width + "'>" + markup + "</body></html>";
	}

	/**
	 * A wrapped line shown only while it has words, and given none while hidden. Two shapes, because the
	 * lines differ in what a hidden one keeps: this empties it, and {@link #showKeeping} leaves the words
	 * it last showed.
	 */
	static void showLine(JLabel label, @Nullable String text, int width)
	{
		visible(text != null, label);
		setWrapped(label, text, width);
	}

	/** The same for a line whose hidden words stay as they were: see {@link #showLine}. */
	static void showKeeping(JLabel label, @Nullable String text, int width)
	{
		visible(text != null, label);
		if (text != null)
		{
			setWrapped(label, text, width);
		}
	}

	/**
	 * The ink of a line a press left under its button: {@link #REFUSED} while it says the press did
	 * not happen, and the line's grey for a press on its way, a wait being kept, or one that worked.
	 */
	static void tone(JLabel line, boolean refused)
	{
		line.setForeground(refused ? REFUSED : SUBTLE);
	}

	/** Null-safe: names and titles arrive from the map, and Gson leaves an absent field null. */
	static String escape(@Nullable String text)
	{
		if (text == null)
		{
			return "";
		}
		return text
			   .replace("&", "&amp;")
			   .replace("<", "&lt;")
			   .replace(">", "&gt;");
	}

	private String mapUrl()
	{
		var server = pairing.serverUrl();
		return server == null ? MapCompanionConfig.DEFAULT_MAP_URL : server;
	}

	/** Settings in place of the daily page, or the daily page back, for a part whose press turns the page. */
	private void openSettings(boolean open)
	{
		pages.open(open);
	}

	/** Buttons and checkboxes run their action on Swing's event thread. */
	static void onClick(AbstractButton button, Runnable action)
	{
		button.addActionListener(e -> action.run());
	}

	/** A popup can start on any child. Ordinary card clicks leave buttons to their own actions. */
	static void listenOnCard(Component part, boolean includeButtons, MouseAdapter listener)
	{
		if (!includeButtons && part instanceof JButton)
		{
			return;
		}
		part.addMouseListener(listener);
		if (part instanceof Container)
		{
			for (var child : ((Container) part).getComponents())
			{
				listenOnCard(child, includeButtons, listener);
			}
		}
	}

	static void frame(JComponent component, Border edge, int top, int left, int bottom, int right)
	{
		component.setBorder(createCompoundBorder(edge, createEmptyBorder(top, left, bottom, right)));
	}

	static void pad(JComponent component, int top, int left, int bottom, int right)
	{
		component.setBorder(new EmptyBorder(top, left, bottom, right));
	}

	/** Add the children to an existing box in display order. */
	static void stack(JComponent box, Component... children)
	{
		for (var child : children)
		{
			box.add(child);
		}
	}

	/** UI phrases have literal keys. Only the bundled text is a format string. */
	static String phrase(String key, Object... values)
	{
		return Words.format(key, values);
	}

	static void hint(JComponent component, @Nullable String text)
	{
		component.setToolTipText(text);
	}

	/** Run after adding, removing or resizing children. */
	/** Draw a list again only when what it shows changed, so that nothing moves under the cursor. */
	static <T> void redraw(JPanel list, Collection<T> now, Consumer<T> draw)
	{
		var drawn = new ArrayList<>(now);
		if (!drawn.equals(list.getClientProperty("drawn")))
		{
			list.putClientProperty("drawn", drawn);
			list.removeAll();
			drawn.forEach(draw);
			relayout(list);
		}
	}

	static void relayout(JComponent view)
	{
		view.revalidate();
		view.repaint();
	}

	/** Scroll the view into sight, once the layout already asked for is done. One in sight stays put. */
	static void reveal(JComponent view)
	{
		SwingUtilities.invokeLater(() -> view.scrollRectToVisible(new Rectangle(view.getSize())));
	}

	static JComponent fill(JComponent component)
	{
		return fill(component, PANEL);
	}

	/** Keep the component's stable name next to its creation. */
	static <T extends JComponent> T tag(String name, T component)
	{
		component.setName(name);
		return component;
	}

	static void fixed(JComponent view, int width, int height)
	{
		var size = new Dimension(width, height);
		view.setPreferredSize(size);
		view.setMinimumSize(size);
		view.setMaximumSize(size);
	}

	static void searchSize(JComponent field, int width)
	{
		field.setPreferredSize(new Dimension(width, 28));
		field.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
	}

	static void visible(boolean show, Component... views)
	{
		for (var view : views)
		{
			view.setVisible(show);
		}
	}

	/** A title and its arrow both toggle the same card. */
	static void foldWith(JLabel title, JButton fold)
	{
		title.setCursor(HAND);
		title.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				fold.doClick(0);
			}
		});
	}

	static void top(JLabel label)
	{
		label.setVerticalAlignment(JLabel.TOP);
	}

	static long nowMs()
	{
		return MapWait.nowMs();
	}

	static int widthOf(Component view)
	{
		return view.getPreferredSize().width;
	}
}
