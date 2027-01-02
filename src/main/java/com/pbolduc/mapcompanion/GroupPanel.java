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
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.List;
import java.util.function.*;
import java.util.stream.*;
import javax.annotation.*;
import javax.swing.*;
import javax.swing.border.*;
import lombok.*;
import lombok.experimental.*;
import net.runelite.api.coords.*;
import net.runelite.api.gameval.SpriteID;
import static com.pbolduc.mapcompanion.MapCompanionPanel.*;
import static com.pbolduc.mapcompanion.MeetupClient.Said;
import static com.pbolduc.mapcompanion.RelayResponse.*;
import static java.util.Locale.*;
import static net.runelite.client.ui.ColorScheme.*;

/**
 * The group in the sidebar: each friend's row, the week's meetups, and <i>Meet here</i>.
 *
 * <p><b>A friend's row</b> carries what the game's own friends list cannot say. Their disc as the
 * world map draws it, their map colour and their initials, with presence as a small dot in its corner
 * and never as words, because online and world are the game's to say; where they are, <i>near</i> a
 * landmark as the map words it, and <i>Near you</i>; their newest level or drop. <b>Route</b>,
 * beside their name, goes once to where they stand now — pressed again it reads <b>Reroute</b> and
 * asks again, and nothing follows them on its own — and <b>World map</b>, under Route, draws that
 * friend's dot on the game's world map while its group layer is off. A friend who shares no position
 * shows a name and presence and nothing else.
 *
 * <p><b>Past {@link #BIG} friends</b>, as a clan's group has, those on the player's own world keep their
 * cards and everybody else takes one line, their name and world, that opens to the same card.
 *
 * <p><b>A meetup</b> says its title, with <b>Route</b> beside it, when in the player's own clock
 * with a countdown, where in words with its world, and who answered: each answer's word, then those
 * people's discs. Route plans the way and tells nobody; the <i>On my way</i> answer is the press that
 * does. The four answers are the map's own and answer for the browser this member is bound to. The
 * next meetup is drawn whole, and each after it as one line, title, day, clock and world, that opens
 * to the same card.
 *
 * <p><b>Meet here</b>, on the Meetups heading, opens a short form under the heading, above the
 * meetups: a title, a day and a time. It makes the meetup at the tile and world the player stands on
 * and copies its link. It is a link on the heading rather than a button of its own under the cards,
 * so the heading is drawn whenever the group is, with or without a meetup to head.
 *
 * <p>Every string was typed by somebody in the group and goes through
 * {@link MapCompanionPanel#setWrapped}, which escapes before Swing reads markup. The rows are
 * rebuilt only when what they say changes, because a rebuild under the pointer eats the click; the
 * form is never rebuilt, so typing in it is never interrupted.
 */
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
final class GroupPanel extends JPanel
{
	/** As many cards, and as many lines under a heading, as somebody reads down before looking for a name. */
	static final int BIG = 10;
	/*
	 * The website's presence colours, from its MemberDisc: Tailwind's emerald-500, amber-500 and
	 * zinc-400, as the map's stylesheet writes them for sRGB (#00bb7f, #f99c00, #9f9fa9). None is one of
	 * the map's eight disc colours, so a dot never takes the colour of the disc it sits on.
	 */
	private static final Color ONLINE = new Color(0, 187, 127), IDLE = new Color(249, 156, 0),
		OFFLINE = new Color(159, 159, 169);
	/** This member's own answer to a meetup, filled. */
	static final Color CHOSEN = new Color(117, 94, 52);
	/** How long before its start a meetup's countdown turns amber; see {@link #imminent}. */
	static final long IMMINENT_MS = 15 * 60_000L;
	/**
	 * A friend's or a meetup's world while this client is on it: the green the website's friends list
	 * gives the player's own world, after the game's own friends list. On any other world it keeps the
	 * line's grey.
	 */
	static final String HERE = "#34d399";
	/** A friend's button for the game's own world map; "Show on world map" does not fit beside Route. */
	/** A news line's picture: the game's 16px skill icons, and an item's sprite shrunk to match. */
	private static final int NEWS_PICTURE = 16;
	/** The picture's place while the client's cache answers, as a route step keeps it. */
	private static final ImageIcon NO_PICTURE_YET = new ImageIcon(
		new BufferedImage(NEWS_PICTURE, NEWS_PICTURE, BufferedImage.TYPE_INT_ARGB));

	/**
	 * Remove from group… for a friend's card: whether this RuneLite may, and the press itself, which
	 * are the status card's to answer because it knows who this RuneLite is in the group (ConnectCard).
	 */
	interface Remover
	{
		boolean offersRemove();

		void removeMember(String memberId, String name);
	}

	private static final Map<String, String> ANSWERS = Map.of(
		"going", "Going", "maybe", "Maybe", "no", "Can't", "on_my_way", "On my way");

	static final String REMOVE = "Remove from group…";

	@NonFinal
	@Nullable
	Remover remover;
	/** The friends opened from their line, and the headings opened past their first ten, by name. */
	Set<String> openFriends = new TreeSet<>();

	DestinationState destinations;
	GroupState group;
	RoutePress press;
	MeetupClient meetups;
	GameSprites sprites;

	JPanel friends = column();
	/**
	 * Where the friends would be while nobody is logged in and no roster is held: the friends come
	 * with a character, so the tab says what it waits for, as Stars does, where it drew only the
	 * Meetups heading. Logged in with no roster yet it stays hidden, since the roster is on its way.
	 */
	JLabel logIn = feedback(), meetupsHead = sectionHead("Meetups");
	JPanel meetupCards = column();
	JButton meetHere = tag("group.meetHere", linkButton("Meet here…"));
	JLabel meetSaid = tag("group.meetSaid", feedback());
	JPanel form = column(SURFACE);
	JTextField title = tag("group.meetTitle", new JTextField());
	JComboBox<String> day = new JComboBox<>(), hour = new JComboBox<>(), minute = new JComboBox<>();
	JLabel formSaid = feedback();
	JButton make = tag("group.meetMake", smallButton("Make meetup"));
	/** Says where the meetup will be: where the player stands, or the spot picked on the world map. */
	JLabel heading = label(SUBTLE);
	@NonFinal
	@Nullable
	WorldPoint spot;
	@NonFinal
	boolean formOpen;
	/**
	 * Meet here's last word as it stood when the player last opened the form or put it away, which
	 * neither the form nor the heading says again. A refusal is news to the form it answered, not to
	 * the next one, and a meetup made closes the form once rather than each time it is opened.
	 */
	@NonFinal
	@Nullable
	Said quietMeet;
	/** The days the form offers, from today, in the player's zone. */
	List<LocalDate> days = new ArrayList<>();
	@NonFinal
	@Nullable
	String drawn;
	@NonFinal
	boolean ready;
	/** Whether a character is logged in, as of the last refresh: every press here but World map asks as one. */
	@NonFinal
	boolean loggedIn = true;
	/** The world this client is on, as the last refresh read it; zero for none. */
	@NonFinal
	int here;
	/** The answer last pressed on each meetup, by its id: the pick while that answer is on its way. */
	Map<String, String> pressed = new HashMap<>();
	/** The later meetups opened from their line, by id; sorted, so the rows' signature reads them in one order. */
	Set<String> openMeetups = new TreeSet<>();
	/**
	 * What redraws itself on every refresh between two rebuilds of the rows: a Route's tooltip while
	 * the map's wait greys it, a line counting a wait down, and whatever says a time, the age of a
	 * friend's news and a meetup's day and countdown. A rebuild each second, or each minute, would
	 * eat a press under the pointer, so the rows hand these over when they are built and they are run.
	 */
	List<LongConsumer> ticking = new ArrayList<>();

	GroupPanel(DestinationState destinations, GroupState group, RoutePress press, MeetupClient meetups,
		GameSprites sprites)
	{
		this.destinations = destinations;
		this.group = group;
		this.press = press;
		this.meetups = meetups;
		this.sprites = sprites;
		column(this, PANEL);
		setName("companionGroup");
		add(friends);
		/* Under the friends' column, which is empty whenever this shows, so it is the tab's first line. */
		logIn.setName("group.logIn");
		add(logIn);
		setWrapped(logIn, phrase("group.logIn"), TEXT_WIDTH);
		meetHere.setForeground(BRAND_ORANGE);
		meetHere.setHorizontalAlignment(JLabel.RIGHT);
		onClick(meetHere, () -> openForm(!formOpen));
		var head = tag("group.meetupsHead", bar(0, PANEL, meetupsHead, null, meetHere));
		pad(head, 4, 0, 3, 0);
		capped(head);
		add(left(head));
		/*
		 * The form opens under the link that opened it, above the meetups, and its answer is said there;
		 * each keeps a card's gap from the meetup under it.
		 */
		buildForm();
		add(form);
		add(meetSaid);
		pad(meetSaid, 4, 0, 3, 0);
		visible(false, form);
		add(meetupCards);
	}

	/** The form: a title, a day and a time, and the button that makes it. Built once. */
	private void buildForm()
	{
		frame(form, new MatteBorder(0, 0, 3, 0, PANEL), 6, 8, 6, 8);
		form.add(heading);
		title.putClientProperty("JTextField.placeholderText", "What for");
		hint(title, phrase("group.titleTip"));
		stack(form, fill(title), gap(4));
		day.setName("group.meetDay");
		hour.setName("group.meetHour");
		minute.setName("group.meetMinute");
		small(day);
		small(hour);
		small(minute);
		stack(form, fill(day), gap(4), fill(actions(hour, minute)), gap(6));
		onClick(make, this::makeMeetup);
		var cancel = smallButton("Cancel");
		onClick(cancel, () -> openForm(false));
		stack(form, fill(actions(make, cancel)), formSaid);
	}

	/** Open the form, or put it away: the player's own press, after which the form's last word is not news. */
	void openForm(boolean open)
	{
		quietMeet = meetups.said("meet");
		showForm(open);
	}

	/** The form for a spot picked on the game's world map, where the link's own form is where the player stands. */
	void meetAt(WorldPoint picked)
	{
		openForm(true);
		spot = picked;
		heading.setText(phrase("group.meetSpot"));
	}

	/** Open the form at the next five minutes past half an hour from now, or close it. */
	private void showForm(boolean open)
	{
		formOpen = open;
		spot = null;
		heading.setText(phrase("group.meetStand"));
		visible(false, formSaid);
		if (open)
		{
			fillTimes(nowMs(), ZoneId.systemDefault(), getDefault(Category.FORMAT));
			title.setText("");
		}
		visible(open, form);
		meetHere.setText(open ? "Meet here ▾" : "Meet here…");
		revalidate();
	}

	/** The choices, from today in the player's zone, with a sensible time already picked. */
	void fillTimes(long now, ZoneId zone, Locale locale)
	{
		var at = Instant.ofEpochMilli(now).atZone(zone).plusMinutes(30);
		int rounded = ((at.getMinute() + 4) / 5) * 5;
		at = at.withMinute(0).plusMinutes(rounded).withSecond(0).withNano(0);
		var today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
		days.clear();
		day.removeAllItems();
		for (int i = 0; i < 7; i++)
		{
			var date = today.plusDays(i);
			days.add(date);
			day.addItem(i == 0 ? "Today" : i == 1 ? "Tomorrow"
				: date.format(DateTimeFormatter.ofPattern("EEE d MMM", ENGLISH)));
		}
		var twelve = clockPattern(locale).startsWith("h");
		hour.removeAllItems();
		for (int h = 0; h < 24; h++)
		{
			hour.addItem(twelve ? ((h + 11) % 12 + 1) + (h < 12 ? " AM" : " PM") : String.format(ENGLISH, "%02d", h));
		}
		minute.removeAllItems();
		for (int m = 0; m < 60; m += 5)
		{
			minute.addItem(String.format(ENGLISH, ":%02d", m));
		}
		int index = (int) ChronoUnit.DAYS.between(today, at.toLocalDate());
		day.setSelectedIndex(Math.max(0, Math.min(6, index)));
		hour.setSelectedIndex(at.getHour());
		minute.setSelectedIndex(at.getMinute() / 5);
	}

	/** The instant the form says, in the player's zone, or -1 when nothing is picked. */
	long chosenStart(ZoneId zone)
	{
		int d = day.getSelectedIndex();
		int h = hour.getSelectedIndex();
		int m = minute.getSelectedIndex();
		if (d < 0 || d >= days.size() || h < 0 || m < 0)
		{
			return -1L;
		}
		return LocalDateTime.of(days.get(d), LocalTime.of(h, m * 5)).atZone(zone).toInstant().toEpochMilli();
	}

	private void makeMeetup()
	{
		var name = MeetupClient.cleanTitle(title.getText());
		long start = chosenStart(ZoneId.systemDefault());
		if (name.isEmpty())
		{
			refuse(formSaid, "Give the meetup a title.");
			return;
		}
		if (start <= nowMs())
		{
			refuse(formSaid, "Pick a time still to come.");
			return;
		}
		meetups.create(name, start, spot);
		say(formSaid, "Making the meetup…");
	}

	/** The form's own fields, for the panel's test. */
	JTextField title()
	{
		return title;
	}

	/** Redraw from what the map last said and what the presses since have said. Swing. */
	void refresh(boolean ready)
	{
		refresh(ready, nowMs());
	}

	/** Draws the tab again even where nothing it is drawn from has changed. */
	private void redraw()
	{
		drawn = null;
		refresh(ready);
	}

	/** The same, as of {@code now}: a confirmation is drawn only while it is news. */
	void refresh(boolean ready, long now)
	{
		refresh(ready, loggedIn, now);
	}

	/**
	 * The same, knowing whether a character is logged in. With none, Route, the answers, Meet here
	 * and Make meetup wait for one, greyed, since each asks the map as a member and a member is a
	 * character; World map draws here and stays.
	 */
	void refresh(boolean ready, boolean loggedIn, long now)
	{
		this.ready = ready;
		this.loggedIn = loggedIn;
		var asks = ready && loggedIn;
		var waited = loggedIn ? null : group.stopFinding();
		if (waited != null)
		{
			/* A Route pressed before the logout waits on a stream the logout closed: it says why it stopped. */
			press.refuse(GroupState.source(waited), RoutePress.LOG_IN);
		}
		here = group.world();
		var roster = destinations.getRoster();
		var events = destinations.getEvents();
		var destinationKey = DestinationRoute.keyOf(destinations.getDestination());
		visible(roster == null && !loggedIn, logIn);

		var meet = meetups.said("meet");
		/* Meet here's answer to a press made since the form was last opened or put away. */
		Said fresh = meet == null || meet == quietMeet || meet.sending ? null : meet;
		if (formOpen && fresh != null && fresh.confirms())
		{
			/* Made: the form has done its work, and the heading says so for a moment. */
			showForm(false);
		}
		if (formOpen && fresh != null && fresh.message != null)
		{
			refuse(formSaid, meetups.words(fresh, now));
		}
		var showMeet = !formOpen && fresh != null && fresh.shown(now);
		visible(showMeet, meetSaid);
		if (showMeet)
		{
			setWrapped(meetSaid, meetups.words(fresh, now), TEXT_WIDTH);
			tone(meetSaid, fresh.refused());
		}
		make.setEnabled(asks && meetups.ready() && (meet == null || !meet.sending));
		/* A wait the map asked for counts down on the greyed button, as Route's does; the spot is the one the form names. */
		MapWait.tip(make, !loggedIn ? MeetupClient.LOG_IN : spot == null ? phrase("group.makeTip") : phrase("group.makeSpotTip"),
			meetups.waitMs(now));
		meetHere.setEnabled(asks);
		/* Greyed for want of a character, each press says so on hover, as a Route does. */
		hint(meetHere, loggedIn ? phrase("group.meetHereTip") : MeetupClient.LOG_IN);
		if (events != null)
		{
			/* A meetup gone from the list goes from the open ones too, so the set never outgrows the list. */
			openMeetups.removeIf(id -> events.stream().noneMatch(meetup -> id.equals(meetup.id)));
		}

		var words = signature(roster, events, destinationKey, now);
		if (Objects.equals(words, drawn))
		{
			tick(now);
			return;
		}
		drawn = words;
		ticking.clear();
		friends.removeAll();
		if (roster != null)
		{
			var whole = whole(roster);
			if (roster.size() > BIG)
			{
				section("On your world", beside(roster, true), whole, destinationKey, now);
				section(here > 0 && loggedIn ? "Other worlds" : "Friends", beside(roster, false), whole, destinationKey, now);
			}
			else
			{
				roster.forEach(row -> friends.add(friend(row, destinationKey, now)));
			}
			if (roster.isEmpty())
			{
				friends.add(alone());
			}
		}
		meetupCards.removeAll();
		if (events != null)
		{
			/*
			 * The next meetup whole, with its answers; each after it one line that opens to the same
			 * card, as the website lists them, so meetups days away keep the one about to start, and
			 * its answers, on the first screen.
			 */
			for (int i = 0; i < events.size(); i++)
			{
				var meetup = events.get(i);
				var open = i == 0 || openMeetups.contains(meetup.id);
				if (i > 0)
				{
					meetupCards.add(fold(meetup, open));
				}
				if (open)
				{
					meetupCards.add(meetup(meetup, now));
				}
			}
		}
		tick(now);
		friends.revalidate();
		meetupCards.revalidate();
		relayout(this);
	}

	private void tick(long now)
	{
		ticking.forEach(redraw -> redraw.accept(now));
	}

	/**
	 * Everything a row says, so they are rebuilt only when that changes. Not the time: an age or a
	 * countdown is drawn again in place, through {@link #ticking}, so no minute rebuilds a card.
	 */
	private String signature(@Nullable List<RosterRow> roster, @Nullable List<Meetup> events,
		@Nullable String destinationKey, long now)
	{
		var sb = new ViewKey();
		sb.add(ready, loggedIn, press.ready(), meetups.ready(), destinationKey);
		/* No roster draws nothing and an empty one draws the card of a group of one, so they sign apart. */
		sb.add(roster == null ? "none" : Integer.toString(roster.size()));
		if (roster != null)
		{
			var whole = whole(roster);
			for (var row : roster)
			{
				/* A line says who and which world, so a crowd walking about rebuilds nothing under the pointer. */
				sb.add(row.id, row.name, row.colour, row.presence, row.world);
				if (!whole.contains(row.id))
				{
					continue;
				}
				sb.add(row.near, row.nearYou, row.routable, row.luck,
					row.news == null ? "" : row.news.title + row.news.atMs,
					group.finding(row.id, now), group.lost(row.id));
				sb.add(group.inside(row.id));
				appendSaid(sb, press.said(GroupState.source(row.id)));
			}
		}
		sb.add(openMeetups, here);
		sb.add(openFriends);
		if (events != null)
		{
			for (var meetup : events)
			{
				sb.add(meetup.id, meetup.title, meetup.startsAtMs, meetup.near, meetup.world,
					group.mine(meetup, now));
				meetup.who.forEach(face -> sb.add(face.name, face.colour, face.answer));
				appendSaid(sb, press.said(source(meetup)));
				var answer = meetups.said("answer:" + meetup.id);
				sb.add(answer == null ? "" : answer.sending + "|" + answer.message);
			}
		}
		return sb.toString();
	}

	private static void appendSaid(ViewKey sb, @Nullable RoutePress.Said said)
	{
		sb.add(said == null ? "" : said.planning + "|" + said.message + "|" + said.key);
	}

	/**
	 * A group of one: what the tab is for, said where the friends will be.
	 *
	 * <p>Most groups start this way now, because Connect makes one for a player alone. An empty tab
	 * reads as "nothing works"; this reads as "nobody yet". The button that changes that, Invite friends,
	 * is over the tabs, in view from here, so the card is the sentence alone. It comes with the map's
	 * empty roster, and goes the moment a friend's row arrives.
	 */
	static final String ALONE = phrase("group.alone");

	private JPanel alone()
	{
		var card = tag("group.alone", card(6, 6));
		card.add(wrapped(ALONE, SUBTLE, CARD_WIDTH));
		return slot(card);
	}

	void clan(ClanCard clan)
	{
		add(left(clan.leader), 0);
	}

	/** The friends on the player's world now, or the rest, in the map's order. */
	private List<RosterRow> beside(List<RosterRow> roster, boolean here)
	{
		return roster.stream().filter(row -> here == (loggedIn && onWorld(row.world) && !"offline".equals(row.presence)))
			.collect(Collectors.toList());
	}

	/** The friends drawn as cards: everybody in a group that is not big, else the first on this world and those opened. */
	private Set<String> whole(List<RosterRow> roster)
	{
		var cards = roster.size() > BIG ? beside(roster, true).stream().limit(BIG) : roster.stream();
		var whole = cards.map(row -> row.id).collect(Collectors.toSet());
		whole.addAll(openFriends);
		return whole;
	}

	/** Some of a big group under its heading: cards for those who have one, a line each for ten more, and a link to the rest. */
	private void section(String title, List<RosterRow> rows, Set<String> whole, @Nullable String destinationKey, long now)
	{
		if (rows.isEmpty())
		{
			return;
		}
		var head = sectionHead(title + " · " + rows.size());
		pad(head, 4, 0, 3, 0);
		friends.add(left(head));
		int shown = openFriends.contains(title) ? rows.size() : BIG;
		for (var row : rows.subList(0, Math.min(shown, rows.size())))
		{
			if (!whole.contains(row.id) || openFriends.contains(row.id))
			{
				friends.add(line(row));
			}
			if (whole.contains(row.id))
			{
				friends.add(friend(row, destinationKey, now));
			}
		}
		if (rows.size() > BIG)
		{
			var more = tag("group.more", linkButton(shown > BIG ? "Show fewer ▾" : "Show " + (rows.size() - BIG) + " more ▸"));
			more.setForeground(BRAND_ORANGE);
			onClick(more, () -> toggle(title));
			friends.add(left(more));
		}
	}

	private void toggle(String opened)
	{
		if (!openFriends.remove(opened))
		{
			openFriends.add(opened);
		}
		redraw();
	}

	/** One friend on one line, who and which world, that opens to their card and folds it again. */
	private JComponent line(RosterRow row)
	{
		var name = label(Color.WHITE);
		/* As it was typed: a label reads a name that starts with a tag as markup. */
		name.putClientProperty("html.disable", Boolean.TRUE);
		name.setText(row.name);
		name.setIcon(new Disc(colour(row.colour), MapPin.initials(row.name), presenceColour(loggedIn ? row.presence : null)));
		name.setIconTextGap(6);
		var line = tag("group.line." + row.id, bare(new JButton(), 2, 8, 2));
		line.setLayout(new BorderLayout(4, 0));
		line.add(name);
		line.add(label((row.world == null ? "" : "W" + row.world) + (openFriends.contains(row.id) ? "  ▾ " : "  ▸ ")), BorderLayout.EAST);
		line.getAccessibleContext().setAccessibleName(row.name);
		/* A button measures its own words, and these are its children's. */
		line.setPreferredSize(line.getLayout().preferredLayoutSize(line));
		onClick(line, () -> toggle(row.id));
		var card = column(SURFACE);
		card.add(fill(line));
		return MapCompanionPanel.slot(card, 1);
	}

	/** Who answers a friend card's right-click; set once the status card exists. */
	void remover(Remover remover)
	{
		this.remover = remover;
	}

	/**
	 * Remove from group… on a right-click anywhere on a friend's card, for whoever runs the group.
	 *
	 * <p>A right-click rather than a third button beside Route and World map: it is pressed once in a
	 * long while, and it cannot be undone, so it stays out of the row a player reads every minute. Asked
	 * at the click rather than when the card was drawn, because the rows are rebuilt only when what they
	 * say changes, and whether this RuneLite runs the group is not part of that.
	 */
	private void offerRemove(Component part, RosterRow row)
	{
		listenOnCard(part, true, new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent event)
			{
				show(event);
			}

			@Override
			public void mouseReleased(MouseEvent event)
			{
				show(event);
			}

			private void show(MouseEvent event)
			{
				var menu = event.isPopupTrigger() ? friendMenu(row) : null;
				if (menu != null && event.getComponent().isShowing())
				{
					menu.show(event.getComponent(), event.getX(), event.getY());
				}
			}
		});
	}

	/** A friend card's right-click menu, or null for a RuneLite the map has not said runs the group. */
	@Nullable
	JPopupMenu friendMenu(RosterRow row)
	{
		var asked = remover;
		if (asked == null || !asked.offersRemove())
		{
			return null;
		}
		var menu = new JPopupMenu();
		var remove = tag("group.remove." + row.id, new JMenuItem(REMOVE));
		onClick(remove, () -> asked.removeMember(row.id, row.name));
		menu.add(remove);
		return menu;
	}

	/** One friend: their disc and name, where they are, their buttons beside both, how their kills are going, then their news. */
	private JPanel friend(RosterRow row, @Nullable String destinationKey, long now)
	{
		var card = friendCard(row, destinationKey, now);
		offerRemove(card, row);
		return card;
	}

	private JPanel friendCard(RosterRow row, @Nullable String destinationKey, long now)
	{
		var card = tag("group.friend." + row.id, card(6, 6));
		var source = GroupState.source(row.id);
		var said = press.said(source);
		JButton route = null;
		if (row.routable)
		{
			var here = said != null && said.key != null && said.key.equals(destinationKey);
			route = routeButton("group.route." + row.id, said, group.finding(row.id, now), here,
				"Plan the way to where " + row.name + phrase("group.routeFriendTip"));
			onClick(route, () -> routeToFriend(row.id));
		}
		var positioned = row.routable || row.near != null;
		/* Beside the name and where they are, at the right. */
		int room = CARD_WIDTH - (route == null ? 0 : widthOf(route) + 4);
		var name = label(Color.WHITE);
		/*
		 * With nobody logged in the roster is the last frame the map sent, kept so the tab is not
		 * emptied, and nothing is refreshing it. The friend, their world and where they were stay;
		 * online, near you and how their kills are going are claims about now, and nobody is making them.
		 */
		var presence = loggedIn ? row.presence : null;
		name.setIcon(new Disc(colour(row.colour), MapPin.initials(row.name), presenceColour(presence)));
		name.setIconTextGap(6);
		setWrapped(name, row.name, room - name.getIcon().getIconWidth() - name.getIconTextGap());
		hint(name, loggedIn ? presenceWord(presence) : null);
		var top = column(SURFACE);
		top.add(left(name));
		var where = whereLine(row, loggedIn);
		if (where != null)
		{
			/* The world leads, so it is read in one place down the rows, and is green on the player's own. */
			var line = label(SUBTLE);
			line.setText(markup(where, onWorld(row.world) ? "W" + row.world : null, HERE, room));
			top.add(left(line));
		}
		card.add(left(route == null ? top : beside(top, route)));
		if (loggedIn && row.luck != null)
		{
			card.add(tag("group.luck." + row.id, wrapped(row.luck, SUBTLE, CARD_WIDTH)));
		}
		var event = row.news;
		if (event != null)
		{
			var news = tag("group.news." + row.id, label(SUBTLE));
			/*
			 * The news's own picture, as the website's friend rows draw it: the item a drop or reward
			 * names, else the skill a level names, else the mark a quest or a diary has. Every news
			 * line then starts in the same column.
			 */
			int progress = progressSprite(event.kind);
			var pictured = event.itemId != null || event.skill != null || progress > 0;
			ticking.add(at -> setWrapped(news, event.title + " · " + ago(at - event.atMs),
				pictured ? CARD_WIDTH - NEWS_PICTURE - 5 : CARD_WIDTH));
			news.setIconTextGap(5);
			/*
			 * The picture arrives later, and the card is measured now: a blank of its size keeps the
			 * line as tall as it will be, so the card never grows under its own slot when it lands.
			 */
			if (pictured)
			{
				news.setIcon(NO_PICTURE_YET);
			}
			if (event.itemId != null)
			{
				sprites.item(news, event.itemId, NEWS_PICTURE);
			}
			else if (event.skill != null)
			{
				sprites.skill(news, event.skill, NEWS_PICTURE);
			}
			else if (progress > 0)
			{
				sprites.sprite(news, progress, NEWS_PICTURE);
			}
			card.add(news);
		}
		if (!positioned)
		{
			return slot(card);
		}
		/* Inside an instance nothing was asked, so this is newer than any answer the press last gave. */
		var pressed = !group.inside(row.id) && said != null && said.message != null;
		String message = group.inside(row.id) ? row.name + phrase("group.inside")
			: pressed ? said.message
			: group.lost(row.id) ? row.name + phrase("group.notSharing") : null;
		if (message != null)
		{
			/* Each says why a Route did not happen. */
			var line = feedback();
			refuse(line, message);
			card.add(line);
			if (pressed)
			{
				ticking.add(at -> setWrapped(line, press.words(said, at), CARD_WIDTH));
			}
		}
		return slot(card);
	}

	/**
	 * Route to a friend: now, from their fresh dot, or once the stream that asks for it brings one.
	 * Logged out, there is no stream to bring one, so it says to log in rather than wait half a minute
	 * and then say the friend shares no position.
	 */
	void routeToFriend(String id)
	{
		if (!loggedIn)
		{
			press.refuse(GroupState.source(id), RoutePress.LOG_IN);
		}
		else
		{
			var dot = group.routeTo(id, nowMs());
			if (dot != null && !dot.instance)
			{
				press.press(GroupState.routeTarget(dot, destinations.getRoster()));
			}
		}
		redraw();
	}

	/** One meetup: what, when, where, who, then Route and the answers. */
	private JPanel meetup(Meetup meetup, long now)
	{
		var card = tag("group.meetup." + meetup.id, card(6, 6));
		var source = source(meetup);
		var said = press.said(source);
		var route = routeButton("group.meetupRoute." + meetup.id, said, false, false, phrase("meetup.routeTip"));
		onClick(route, () ->
		{
			press.press(RoutePress.Target.tile(source, new WorldPoint(meetup.x, meetup.y, meetup.plane), meetup.title,
				meetup.world, meetupStarts(meetup.startsAtMs, nowMs(), ZoneId.systemDefault(),
					getDefault(Category.FORMAT))));
			redraw();
		});
		/*
		 * Route beside the title rather than on a row of its own over the answers: a meetup was three
		 * rows of buttons, and the title's line had room for one.
		 */
		var name = label(Color.WHITE);
		setWrapped(name, meetup.title, CARD_WIDTH - widthOf(route) - 4);
		card.add(left(beside(name, route)));
		var when = label(SUBTLE);
		ticking.add(at -> setWhen(when, when(meetup.startsAtMs, at, ZoneId.systemDefault(),
			getDefault(Category.FORMAT)), meetup.startsAtMs, at, CARD_WIDTH));
		card.add(when);
		var where = meetupWhere(meetup);
		if (!where.isEmpty())
		{
			var line = label(SUBTLE);
			setLine(line, markup(where, onWorld(meetup.world) ? "W" + meetup.world : null, HERE, CARD_WIDTH));
			card.add(line);
		}
		if (!rollUp(meetup.who).isEmpty())
		{
			var who = tag("group.who." + meetup.id, new RollUp(meetup.who, CARD_WIDTH));
			stack(card, gap(3), left(who));
		}
		var mine = group.mine(meetup, now);
		var answer = meetups.said("answer:" + meetup.id);
		var sending = answer != null && answer.sending;
		/*
		 * The pick is the answer pressed while it is on its way, else the one given, and it keeps its
		 * fill while the others cannot be pressed. FlatLaf paints a disabled button in its own disabled
		 * colour whatever its background, so the pick stays enabled and ignores the press instead.
		 */
		String pick = sending ? pressed.getOrDefault(meetup.id, mine) : mine;
		var pressable = ready && loggedIn && !sending && meetups.ready();
		card.add(gap(5));
		var answers = new JPanel(new GridLayout(2, 2, 4, 4));
		answers.setBackground(SURFACE);
		for (var option : SocialWire.ANSWERS)
		{
			var button = tag("group.answer." + meetup.id + "." + option, smallButton(answerWord(option)));
			var chosen = option.equals(pick);
			if (chosen)
			{
				button.setBackground(CHOSEN);
				button.setForeground(Color.WHITE);
			}
			button.setEnabled(pressable || chosen);
			hint(button, loggedIn ? null : MeetupClient.LOG_IN);
			onClick(button, () ->
			{
				if (pressable)
				{
					answer(meetup.id, option);
				}
			});
			answers.add(button);
		}
		capped(answers);
		card.add(left(answers));
		var routed = said != null && said.message != null;
		String message = routed ? said.message : answer != null ? answer.message : null;
		if (message != null)
		{
			/* A Route or an answer that did not happen: an answer that lands says nothing, its fill does. */
			var line = feedback();
			refuse(line, message);
			card.add(line);
			/* Each wait from its own gate: a Route's is the routes' wait, an answer's the meetups'. */
			ticking.add(at -> setWrapped(line, routed ? press.words(said, at) : meetups.words(answer, at), CARD_WIDTH));
		}
		return slot(card);
	}

	private void answer(String eventId, String answer)
	{
		pressed.put(eventId, answer);
		meetups.answer(eventId, answer);
		redraw();
	}

	/**
	 * A meetup after the next, as one line: its title, day, clock and world, which opens to its card in
	 * place and reads ▾ while open. Its answers are in the card, not on the line, as on the website.
	 */
	private JButton fold(Meetup meetup, boolean open)
	{
		var line = tag("group.meetupFold." + meetup.id, linkButton(""));
		/*
		 * The world held to its dot, so a wrap never leaves it alone on a line or the dot at an end.
		 * Wrapped as a label is, since the title is whatever the group typed and a button's own text would
		 * widen the tab; the triangle in a cell of its own, so a wrapped line starts under the title.
		 * Its day is today's or tomorrow's by the clock, so it is drawn with the ages.
		 */
		ticking.add(at -> line.setText(markup(meetup.title + " · " + meetupStarts(meetup.startsAtMs, at, ZoneId.systemDefault(),
			getDefault(Category.FORMAT)) + (meetup.world == null ? "" : "\u00a0·\u00a0W" + meetup.world),
			onWorld(meetup.world) ? "W" + meetup.world : null, HERE, CARD_WIDTH + 4).replace("<body width",
			"<body><table cellpadding=0 cellspacing=0><tr><td valign=top>" + (open ? "▾" : "▸") + "\u00a0</td><td width")
			.replace("</body>", "</td></tr></table></body>")));
		hint(line, open ? "Fold this meetup to its line" : phrase("group.openMeetupTip"));
		onClick(line, () ->
		{
			if (!openMeetups.remove(meetup.id))
			{
				openMeetups.add(meetup.id);
			}
			redraw();
		});
		return line;
	}

	/** Whether this client is on that world now, so a friend's or a meetup's world is drawn green. */
	private boolean onWorld(@Nullable Integer world)
	{
		return world != null && here > 0 && world == here;
	}

	static String source(Meetup meetup)
	{
		return "meetup:" + meetup.id;
	}

	/**
	 * "W302 · near Lumbridge Castle · Near you": the world first, where every row has it in one place,
	 * then where in words. The world alone for a friend who shares one and no place, and null for a
	 * friend who shares neither. <i>Near you</i> only while {@code live}: see {@link #friendCard}.
	 */
	@Nullable
	static String whereLine(RosterRow row, boolean live)
	{
		var where = dotted(row.world == null ? null : "W" + row.world, row.near,
			live && Boolean.TRUE.equals(row.nearYou) ? "Near you" : null);
		return where.isEmpty() ? null : where;
	}

	/** The parts there are, between dots. */
	private static String dotted(@Nullable String... parts)
	{
		return Arrays.stream(parts).filter(Objects::nonNull).collect(Collectors.joining(" · "));
	}

	/** "near Lumbridge Castle · W302": where in words, and the world to be on. */
	static String meetupWhere(Meetup meetup)
	{
		return dotted(meetup.near, meetup.world == null ? null : "W" + meetup.world);
	}

	/** The roll-up's answers in the order a reader asks them, who is coming before who is not. */
	private static final List<String> ROLL_UP = Arrays.asList("going", "on_my_way", "maybe", "no", "arrived");

	/**
	 * Who answered what, in the roll-up's order and by the word it is said with, Here for those already
	 * there: only the answers somebody gave, each with its people in the map's order.
	 */
	static Map<String, List<MeetupAnswer>> rollUp(List<MeetupAnswer> who)
	{
		var answers = new LinkedHashMap<String, List<MeetupAnswer>>();
		for (var answer : ROLL_UP)
		{
			List<MeetupAnswer> people = who.stream().filter(face -> answer.equals(face.answer))
				.collect(Collectors.toList());
			if (!people.isEmpty())
			{
				answers.put("arrived".equals(answer) ? "Here" : answerWord(answer), people);
			}
		}
		return answers;
	}

	/** "Going: Rob, Dax · Maybe: Sunday (you) · Here: Cara": the roll-up in words, for a screen reader. */
	static String rollUpWords(List<MeetupAnswer> who)
	{
		return rollUp(who).entrySet().stream().map(answer -> answer.getKey() + ": " + names(answer.getValue()))
			.collect(Collectors.joining(" · "));
	}

	private static String names(List<MeetupAnswer> people)
	{
		return people.stream().map(GroupPanel::name).collect(Collectors.joining(", "));
	}

	/**
	 * A member's name for a tooltip, with any tag taken out: Swing reads a tooltip that starts with
	 * {@code <html>} as markup, and a disc's tooltip starts with whatever name the member typed.
	 */
	private static String name(MeetupAnswer face)
	{
		return MapPin.plain(face.name) + (Boolean.TRUE.equals(face.you) ? " (you)" : "");
	}

	static String answerWord(String answer)
	{
		return ANSWERS.getOrDefault(answer, answer);
	}

	/**
	 * "Today 7:42 PM · in 1h 20m": the day and the clock in the player's zone, as they would say it
	 * to the group, and how long until, as the map's own meetup card counts down. Past twelve hours
	 * the day and the clock say it alone, as the meetup line under Now does: a count of days beside
	 * the day's own name would say the day twice.
	 */
	static String when(long startsAtMs, long nowMs, ZoneId zone, Locale locale)
	{
		var at = meetupStarts(startsAtMs, nowMs, zone, locale);
		var countdown = countdown(startsAtMs, nowMs);
		return countdown == null ? at : at + " · " + countdown;
	}

	/** The countdown a when line ends with: "in 25m", "in 3h 20m", "now", "started", or null past twelve hours. */
	@Nullable
	static String countdown(long startsAtMs, long nowMs)
	{
		long minutes = Math.round((startsAtMs - nowMs) / 60_000.0);
		if (minutes <= 0)
		{
			return minutes > -60 ? "now" : "started";
		}
		if (minutes < 60)
		{
			return "in " + minutes + "m";
		}
		if (minutes < 12 * 60)
		{
			long rest = minutes % 60;
			return "in " + (minutes / 60) + "h" + (rest == 0 ? "" : " " + rest + "m");
		}
		return null;
	}

	/**
	 * Whether a meetup is about to start or under way: from a quarter of an hour before its start
	 * until its line stops saying "now". The map's meetup card turns its countdown amber inside the
	 * same window, where amber means a thing to act on, and outside it a countdown is only a time.
	 */
	static boolean imminent(long startsAtMs, long nowMs)
	{
		return startsAtMs - nowMs < IMMINENT_MS && !"started".equals(countdown(startsAtMs, nowMs));
	}

	/**
	 * A meetup's when line — the Group tab's, or the one meetup's under Now — with its countdown in the
	 * map's amber while the meetup is imminent, and the rest in the label's own colour.
	 */
	static void setWhen(JLabel label, String line, long startsAtMs, long nowMs, int width)
	{
		setLine(label, markup(line, imminent(startsAtMs, nowMs) ? countdown(startsAtMs, nowMs) : null, MapPin.AMBER_FONT, width));
	}

	/**
	 * A line wrapped as {@link MapCompanionPanel#setWrapped} wraps it, with one part in a colour of its
	 * own: where the line leads with it, as a friend's does with their world, else its last occurrence,
	 * as a meetup's world or countdown ends its line. Without the part, exactly what setWrapped would
	 * set. Every word is escaped, since some of these lines carry what somebody in the group typed.
	 */
	static String markup(String line, @Nullable String part, String colour, int width)
	{
		int at = part == null ? -1 : line.startsWith(part) ? 0 : line.lastIndexOf(part);
		String words = at < 0 ? escape(line)
			: escape(line.substring(0, at)) + "<font color='" + colour + "'>" + escape(part)
				+ "</font>" + escape(line.substring(at + part.length()));
		return htmlBox(width, words);
	}

	/** "5m ago", "2h ago": how old a friend's news is. */
	static String ago(long ms)
	{
		long minutes = Math.max(0, ms / 60_000L);
		if (minutes < 1)
		{
			return "just now";
		}
		return minutes < 60 ? minutes + "m ago" : (minutes / 60) + "h ago";
	}

	/**
	 * The game's own mark for a finished quest or diary, as the website's news line draws them: the
	 * world map's quest-start star and the diary tab's icon. Zero for any other news.
	 */
	static int progressSprite(@Nullable String kind)
	{
		return "quest".equals(kind) ? SpriteID.Mapfunction.QUEST_START
			: "diary".equals(kind) ? SpriteID.SideIcons.ACHIEVEMENT_DIARIES : 0;
	}

	static String presenceWord(@Nullable String presence)
	{
		return "online".equals(presence) ? "Online" : "idle".equals(presence) ? "Idle" : "Offline";
	}

	static Color presenceColour(@Nullable String presence)
	{
		return "online".equals(presence) ? ONLINE : "idle".equals(presence) ? IDLE : OFFLINE;
	}

	static Color colour(@Nullable String hex)
	{
		return MapPin.colour(hex, GroupMarkers.FALLBACK);
	}

	/** A line under a press, for a press on its way. */
	private void say(JLabel line, String message)
	{
		visible(true, line);
		setWrapped(line, message, CARD_WIDTH);
		tone(line, false);
	}

	/** The same line, for a press that did not happen. */
	private void refuse(JLabel line, String message)
	{
		say(line, message);
		tone(line, true);
	}

	/** A card's place in the column: the column's width, and the card's height as it is when laid out. */
	private static JPanel slot(JPanel card)
	{
		var slot = new Fitted();
		slot.setBackground(PANEL);
		pad(slot, 0, 0, 3, 0);
		slot.add(card);
		return left(slot);
	}

	private static JPanel actions(JComponent... items)
	{
		return row(SURFACE, items);
	}

	/**
	 * A card's first lines with their buttons: the words, wrapped to the room the buttons leave, and the
	 * buttons at the right, one under another at the width of the widest, held to the top.
	 */
	private static JPanel beside(JComponent words, JButton... buttons)
	{
		var stack = new JPanel(new GridLayout(buttons.length, 1, 0, 4));
		stack.setBackground(SURFACE);
		stack(stack, buttons);
		var hug = new JPanel(new BorderLayout());
		hug.setBackground(SURFACE);
		hug.add(stack, BorderLayout.NORTH);
		return capped(bar(4, SURFACE, null, words, hug));
	}

	private static JPanel fill(JComponent component)
	{
		return MapCompanionPanel.fill(component, SURFACE);
	}

	/** In the cards' grey: every gap here is inside a card or the meetup form, and both are that grey. */
	private static JPanel gap(int height)
	{
		return MapCompanionPanel.gap(height, SURFACE);
	}

	/**
	 * A friend's disc as the world map draws them — {@link MapPin}'s own, in their map colour with a
	 * black edge and their initials, so two friends of one colour are told apart by their letters — with
	 * presence as a small dot in its corner.
	 *
	 * <p>The dot sits in a halo of the card's own colour two pixels wide, as the website's does, so it
	 * reads as a dot on the disc rather than as a second disc touching it, whatever the disc's colour.
	 * It hangs a third of itself past the disc's edge, as the website's does, which keeps it off the
	 * second letter; past the edge the halo is the card's colour on the card, so the icon is no larger
	 * than the disc's own picture.
	 */
	static final class Disc implements Icon
	{
		/** The presence dot's size, and where its corner sits on the icon, across and down. */
		static final int DOT = 6, DOT_AT = 14;
		private final BufferedImage disc;
		private final Color presence;

		Disc(Color colour, String initials, Color presence)
		{
			disc = MapPin.disc(colour, initials, false);
			this.presence = presence;
		}

		@Override
		public void paintIcon(Component c, Graphics g, int x, int y)
		{
			var g2 = SidebarIcons.smooth(g);
			g2.drawImage(disc, x, y, null);
			int dx = x + DOT_AT;
			int dy = y + DOT_AT;
			g2.setColor(SURFACE);
			g2.fillOval(dx - 2, dy - 2, DOT + 4, DOT + 4);
			g2.setColor(presence);
			g2.fillOval(dx, dy, DOT, DOT);
			g2.dispose();
		}

		@Override
		public int getIconWidth()
		{
			return disc.getWidth();
		}

		@Override
		public int getIconHeight()
		{
			return disc.getHeight();
		}
	}

	/**
	 * Who answered a meetup, as the website rolls them up: each answer somebody gave, its word, then
	 * their discs with initials — Going, On my way, Maybe, Can't, then Here — so whether Rob is coming
	 * is read rather than hovered for. A new line starts where the next answer would pass the card's
	 * edge, and each disc's tooltip is its member's name.
	 *
	 * <p>Words and discs are labels placed by hand: the card's width is known, and a flow layout in a
	 * column reports one line's height however many it wraps to.
	 */
	static final class RollUp extends JPanel
	{
		/** A disc's picture, which leaves three pixels between two discs' edges. */
		private static final int STEP = 20, AFTER_WORD = 4, BETWEEN = 10, LINE = STEP + 2;

		RollUp(List<MeetupAnswer> who, int width)
		{
			super(null);
			setOpaque(false);
			int x = 0;
			int y = 0;
			for (var answer : rollUp(who).entrySet())
			{
				var word = label(SUBTLE);
				word.setText(answer.getKey());
				hint(word, answer.getKey() + ": " + names(answer.getValue()));
				var size = word.getPreferredSize();
				if (x > 0 && x + size.width + AFTER_WORD + STEP * answer.getValue().size() > width)
				{
					x = 0;
					y += LINE;
				}
				word.setBounds(x, y + (STEP - size.height) / 2, size.width, size.height);
				add(word);
				x += size.width + AFTER_WORD;
				for (var face : answer.getValue())
				{
					/* More people than one line holds carry on under it, word or no word. */
					if (x + STEP > width)
					{
						x = 0;
						y += LINE;
					}
					var disc = new JLabel(new ImageIcon(
						MapPin.disc(colour(face.colour), MapPin.initials(face.name), false)));
					hint(disc, name(face));
					disc.setBounds(x, y, STEP, STEP);
					add(disc);
					x += STEP;
				}
				x += BETWEEN;
			}
			var size = new Dimension(width, y + STEP);
			setPreferredSize(size);
			setMinimumSize(size);
			capped(this);
			getAccessibleContext().setAccessibleName(rollUpWords(who));
		}
	}

	/** Friends and meetups share the same login requirement and route cooldown. */
	private JButton routeButton(String name, @Nullable RoutePress.Said said, boolean finding, boolean here, String tip)
	{
		var planning = said != null && said.planning;
		var label = planning ? "Planning…" : finding ? "Finding…" : here ? "Reroute" : "Route";
		var route = tag(name, smallButton(label));
		route.setEnabled(ready && loggedIn && !planning && !finding && press.ready());
		var own = loggedIn ? tip : RoutePress.LOG_IN;
		hint(route, own);
		ticking.add(at -> MapWait.tip(route, own, press.waitMs(at)));
		return route;
	}
}
