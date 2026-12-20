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
import javax.swing.*;
import javax.swing.border.*;
import static com.pbolduc.mapcompanion.MapCompanionPanel.*;
import static com.pbolduc.mapcompanion.SharingFields.*;
import static net.runelite.client.ui.ColorScheme.*;

/**
 * The step after a first Connect: what the map uses, ticked, and one press to share it.
 *
 * <p>Every sharing setting still starts off. What this adds is the press: on the first Connect to a
 * map, a new player is shown the three sharing switches Settings has and the group drawn in their
 * game, all ticked, so one press leaves everything the plugin does working. A switch is all of its
 * fields or none, as it is in Settings; every field and the one stream they open are named in
 * <i>What each one sends</i>, one tap below the rows. Pressing <i>Share what's ticked</i> writes those
 * fields exactly as the switches in Settings write them, and the character name with them, which
 * the words over the rows say. Until then nothing is stored: ticking and unticking change this step
 * and nothing else, and <i>Not now</i> leaves every setting as it was.
 *
 * <p><b>Who sees it.</b> Only the first Connect to a map — the one that approves it, asking nothing
 * of osrs-map.com and a question of any other — and only while every choice it offers is still off.
 * A player who connected before this version approved their server already, so an update never
 * shows them the step, and one who chose anything in Settings first keeps their own choices.
 * RuneLite writes every default into the profile when a plugin loads, so "never set" cannot be read
 * back; "still at its default" is the only test that holds on a real client. The step is never
 * remembered: a closed client simply does not offer it again, and Settings holds every choice.
 *
 * <p><b>What it may share.</b> {@link #KEYS} is a list written out in recommended-sharing.txt rather
 * than read from the groups, so a field added to a group later joins the press only when somebody
 * adds it there, in the same commit as its line in the disclosure documents. Meetup notifications
 * are not offered: a sound or a pop-up is the player's to ask for.
 */
final class RecommendedSharing extends JPanel
{
	/**
	 * What one press shares: the three switches' fields, the character name, and the client's drawing,
	 * from recommended-sharing.txt. A table the press cannot read is empty, and shares nothing.
	 */
	static final List<String> KEYS = Collections.unmodifiableList(Resources.lines("/recommended-sharing.txt"));

	/**
	 * Two short sentences over the rows: who sees what is ticked, the one fact a player weighs before
	 * sharing, and where to change it afterwards. The press under them says what one press does.
	 */
	static final String INTRO = Words.of("share.intro");

	/**
	 * The connection the drawing choice keeps, under it in the words the other rows use for what they
	 * cost, as the loot row says "kept two weeks". The line over the press names the map and when, so
	 * the server is said once on the card; the fold says all the connection carries.
	 */
	static final String STREAM_SHORT = "keeps a connection to the map";

	/**
	 * The same connection in full, in the fold under the rows: what it brings and all it carries, the
	 * member key included, in words a player knows rather than "receive stream" and "member id".
	 */
	static String stream(String server)
	{
		return Words.of("share.streamLead") + " " + server + Words.of("share.stream");
	}

	static final String DESTINATIONS_DETAIL = Words.of("share.destinationsDetail"),
		GROUP_DETAIL = Words.of("share.groupDetail");

	private static final int TEXT = CARD_TEXT_WIDTH, INDENT = 20;
	private static final Color BACK = SURFACE;

	private final MapCompanionConfig config;
	private final ConfigStore store;
	private final Runnable closed;
	/** Each row's box, in the order drawn, and the fields a tick of it writes. */
	private final Map<JCheckBox, List<Field>> rows = new LinkedHashMap<>();
	private final List<Group> groups = new ArrayList<>();
	private final JLabel where = tag("recommended.where", label(SUBTLE));
	/** The connection under the drawing choices, and in full in the fold under its own heading. */
	private final JLabel opens = indented(label(SUBTLE)), connection = heading("The connection"),
		streamLine = detailLine("recommended.stream", "");

	RecommendedSharing(MapCompanionConfig config, ConfigStore store, Runnable closed)
	{
		this.config = config;
		this.store = store;
		this.closed = closed;
		setName("recommendedSharing");
		/* A card on the sidebar's own grey, with the gap under it that keeps it off the tabs. */
		setLayout(new BorderLayout());
		setBackground(PANEL);
		setBorder(new EmptyBorder(4, 0, 8, 0));
		setAlignmentX(Component.LEFT_ALIGNMENT);
		var card = column();
		pad(card, 7, 8, 8, 8);
		add(card, BorderLayout.CENTER);

		var title = bold(wrapped("Choose what to share", Color.WHITE, TEXT));
		stack(card, title, wrapped(INTRO, SUBTLE, TEXT), gap(6));

		/*
		 * One short row per choice, so the press is in reach without scrolling, and what each row
		 * sends one tap below them in the fold: nothing is hidden before the press.
		 */
		var details = tag("recommended.details", column());
		/* The name goes with the press, so it is said first in the fold; then the three switches, as Settings gives them. */
		stack(details, heading(NAME.label), detailLine("recommended.detail.shareName", NAME.detail));
		TOGGLES.forEach(toggle -> card.add(new Group(toggle, details).panel));
		card.add(gap(4));

		stack(card, sectionHead(SharingControls.CLIENT_TITLE), new Group(IN_GAME, details).panel);
		details.add(detailLine("recommended.detail.showDestination", DESTINATIONS_DETAIL));
		details.add(detailLine("recommended.detail.showGroupOnWorldMap", GROUP_DETAIL));
		/* Their words name the map, so offer() writes them. */
		opens.setName("recommended.opens");
		card.add(opens);
		stack(details, connection, streamLine);
		stack(card, gap(4), fold(details), gap(4));

		stack(card, where, gap(6));
		var share = tag("recommended.share", new JButton("Share what's ticked"));
		small(share);
		orange(share, true);
		hint(share, Words.of("share.shareTip"));
		onClick(share, this::share);
		card.add(fill(share, BACK));

		var skip = tag("recommended.skip", linkButton("Not now"));
		hint(skip, Words.of("share.skipTip"));
		onClick(skip, this::close);
		card.add(fill(skip, BACK));
		setVisible(false);
	}

	/**
	 * Whether a Connect that just approved its map should offer the step.
	 *
	 * <p>Every choice the step could turn on, and meetup notifications beside them, must still be
	 * off: anything else is a player who has chosen already, and their choice stands.
	 */
	static boolean offered(MapCompanionConfig config, ConfigStore store)
	{
		return all().stream().noneMatch(field -> field.on(config, store)) && !NOTIFY_MEETUPS.on(config, store);
	}

	/**
	 * Connect, and run {@code offer} only when this Connect was the one that approved its map and
	 * {@link #offered} still holds.
	 *
	 * <p>A map is approved once, which is what keeps an update from offering anything to a player who
	 * connected before it: their map is approved, so {@code notice} is never asked. For osrs-map.com
	 * the approval asks nothing, because the install warning was the question; the step is what the
	 * player is shown instead.
	 */
	static boolean connect(Pairing pairing, JoinCode joined, BooleanSupplier notice, MapCompanionConfig config, ConfigStore store,
		Runnable offer)
	{
		boolean[] shown = {false};
		boolean connected = pairing.connect(joined, () ->
		{
			shown[0] = true;
			return notice.getAsBoolean();
		});
		if (connected && shown[0] && offered(config, store))
		{
			offer.run();
		}
		return connected;
	}

	/** Every field the step names, in the order it names them. */
	static List<Field> all()
	{
		var all = new ArrayList<Field>();
		all.add(NAME);
		TOGGLES.forEach(toggle -> all.addAll(toggle.fields));
		all.addAll(IN_GAME.fields);
		return all;
	}

	/** Show the step with the recommended set ticked, naming the map the fields will go to. */
	void offer(String server)
	{
		for (var row : rows.entrySet())
		{
			var recommended = true;
			for (var field : row.getValue())
			{
				recommended &= KEYS.contains(field.key);
			}
			row.getKey().setSelected(recommended);
		}
		/* Who sees it is the intro's first sentence, so the line over the press says only where it goes. */
		setWrapped(where, "Sent to " + server + " while you're logged in.", TEXT);
		setWrapped(opens, STREAM_SHORT, TEXT - INDENT);
		setWrapped(connection, "The connection to " + server, TEXT);
		setWrapped(streamLine, stream(server), TEXT);
		groups.forEach(Group::refresh);
		setVisible(true);
		revalidate();
	}

	/**
	 * The page's one filled button, or a plain one. While this step is up its own press is the filled
	 * one, and Open the map waits above it under its own name, drawn plain rather than hidden; Share or
	 * Not now closes the step and gives the orange back. So each moment has one answer to "what do I
	 * press", and a new player shares or chooses before opening a map that would show them sharing
	 * nothing. Plain is the look and feel's own button colours, as resources, so the look and feel
	 * paints it as any other button rather than in the panel's grey.
	 */
	static void orange(JButton button, boolean filled)
	{
		button.setBackground(filled ? BRAND_ORANGE : UIManager.getColor("Button.background"));
		button.setForeground(filled ? Color.WHITE : UIManager.getColor("Button.foreground"));
	}

	/** Hide the step without a word, as when the group it was offered for is left. */
	void withdraw()
	{
		setVisible(false);
	}

	private List<Field> tickedFields()
	{
		/* The name goes with the press, as the words over the rows say: a dot the group sees is somebody's. */
		var ticked = new ArrayList<Field>();
		ticked.add(NAME);
		for (var row : rows.entrySet())
		{
			if (row.getKey().isSelected())
			{
				ticked.addAll(row.getValue());
			}
		}
		return ticked;
	}

	/** Write the ticked settings that are off, the way a switch in Settings writes its fields, and nothing else. */
	private void share()
	{
		for (var field : tickedFields())
		{
			if (!field.on(config, store))
			{
				store.set(field.key, "true");
			}
		}
		close();
	}

	private void close()
	{
		setVisible(false);
		closed.run();
	}

	/** The fold under the rows: what each one sends, and the stream in full. */
	private JPanel fold(JPanel details)
	{
		var panel = column();
		var toggle = tag("recommended.detailsToggle", linkButton("▸ What each one sends"));
		pad(details, 0, 0, 4, 0);
		visible(false, details);
		onClick(toggle, () ->
		{
			visible(!details.isVisible(), details);
			toggle.setText((details.isVisible() ? "▾ " : "▸ ") + "What each one sends");
			relayout(this);
		});
		stack(panel, toggle, details);
		return panel;
	}

	/** A row's name in the fold, small and bold, over the line that says what it sends. */
	private static JLabel heading(String text)
	{
		var heading = bold(wrapped(text, Color.WHITE, TEXT));
		pad(heading, 4, 0, 0, 0);
		return heading;
	}

	private static JLabel detailLine(String name, String text)
	{
		var line = tag(name, wrapped(text, SUBTLE, TEXT));
		return line;
	}

	private static JPanel column()
	{
		return MapCompanionPanel.column(BACK);
	}

	private static <T extends JComponent> T indented(T component)
	{
		pad(component, 0, INDENT, 0, 0);
		return component;
	}

	private static JPanel gap(int height)
	{
		return MapCompanionPanel.gap(height, BACK);
	}

	/**
	 * One switch: its row, which stands for every field under it as it does in Settings, what it
	 * covers in grey under it, and in the fold the fields a press would share, named in a line. The
	 * line follows the tick, so it always says exactly what the press will send.
	 */
	private final class Group
	{
		final SharingFields.Toggle section;
		final JPanel panel = column();
		final JCheckBox master;
		final JLabel summary = label(SUBTLE);

		Group(SharingFields.Toggle section, JPanel details)
		{
			this.section = section;
			groups.add(this);
			pad(panel, 1, 0, 1, 0);
			master = tag("recommended.group." + section.id, new JCheckBox(section.title));
			master.setBackground(BACK);
			bold(master);
			hint(master, SharingControls.tip(section.fields));
			master.getAccessibleContext().setAccessibleDescription("Tick or untick every " + section.title + " field");
			onClick(master, this::refresh);
			rows.put(master, section.fields);
			stack(panel, master, indented(wrapped(section.note, SUBTLE, TEXT - INDENT)));
			summary.setName("recommended.summary." + section.id);
			stack(details, heading(section.title), summary);
			if (section.fields.containsAll(LOOT.fields))
			{
				/* In full beside the loot fields; the row itself says "kept two weeks". */
				var kept = wrapped(MapCompanionConfig.FEED_KEPT, SUBTLE, TEXT);
				pad(kept, 0, 0, 2, 0);
				kept.setName("recommended.kept");
				details.add(kept);
			}
		}

		void refresh()
		{
			setWrapped(summary, master.isSelected() ? SharingControls.labels(section.fields, " · ")
				: "Nothing from this group", TEXT);
		}
	}
}
