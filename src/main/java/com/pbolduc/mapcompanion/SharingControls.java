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
import java.util.*;
import java.util.List;
import java.util.function.*;
import javax.swing.*;
import lombok.*;
import lombok.experimental.*;
import net.runelite.client.ui.*;
import static com.pbolduc.mapcompanion.MapCompanionPanel.*;
import static com.pbolduc.mapcompanion.SharingFields.*;
import static net.runelite.client.ui.ColorScheme.*;

/**
 * Sharing as three switches, in RuneLite's narrow sidebar: each of {@link SharingFields#TOGGLES}
 * with what it covers under it, the name the group sees, a line Settings fills with Show what's sent,
 * and what this client draws, always open. Each switch's tooltip names every field it sends, and the step after
 * Connect still lists them all before anything is shared, so Settings does not list them again.
 *
 * <p>A switch writes every field under it, on or off, and nothing else: the fields are what is
 * sent, and the switches RuneLite's list shows follow them in the plugin ({@link SharingGroups}).
 * A switch shows on only while every field under it is. One a player chose part of, in RuneLite's
 * list or before these switches, shows the dash and names what is on under it, rather than hiding
 * it, and a press turns all of it on, as a press of any switch that is off does.
 *
 * <p>The character name has no switch. It is on from the step after Connect, and a player who
 * would rather not be named asks for another here; one who hid it before keeps it hidden.
 *
 * <p>The warning is the install's, and a map other than osrs-map.com is approved by name at Connect,
 * before any request; these choices only select which fields may be sent after that approval.
 * Refresh cannot grant approval or change a preference. The fields and their words are
 * {@link SharingFields}, which the step after a first Connect reads too. The name box shows only
 * while the character name is off, because only then is it what the group sees (see
 * {@code SnapshotBuilder.nickname}).
 */
@FieldDefaults(level = AccessLevel.PRIVATE)
final class SharingControls extends JPanel
{
	/** Where a checkbox's words start, from its left edge: a line under one starts under its words. */
	static final int TEXT_INSET = 28;
	/** The column's width for a wrapped line, as the rest of the sidebar takes it. */
	private static final int TEXT = PluginPanel.PANEL_WIDTH - 30;
	/** What this client draws and does, named as RuneLite's list and the step after Connect name it. */
	static final String CLIENT_TITLE = "In your game";
	final MapCompanionConfig config;
	final ConfigStore store;
	final List<Choice> choices = new ArrayList<>();
	final List<Group> groups = new ArrayList<>();
	final JTextField nickname = tag("nickname", new JTextField());
	final JLabel nicknameLabel = new JLabel();
	/** Turns the character name off, for the box under it, or back on. */
	final JButton nameLink = tag("sharing.nameLink", linkButton(""));
	final JLabel nicknameHint = label(SUBTLE);
	String displayedNickname;

	/** Whether Shortest Path is installed: its box is drawn only then. */
	final BooleanSupplier paths;
	JCheckBox pathsBox;
	/** Under the name: where Settings puts Show what's sent, beside the choices it proves. */
	final JPanel belowSwitches = tag("sharing.belowSwitches", column());

	SharingControls(MapCompanionConfig config, ConfigStore store, BooleanSupplier paths)
	{
		this.config = config;
		this.store = store;
		this.paths = paths;
		MapCompanionPanel.column(this, PANEL);

		/* The three switches, as the step after Connect gives them. */
		for (var toggle : TOGGLES)
		{
			var group = new Group(toggle);
			groups.add(group);
			add(group.panel);
		}
		/* Whose dot it is: the character's own name, or the one typed here once the player asks for another. */
		var nameBox = tag("sharing.nameBox", column());
		pad(nameBox, 4, TEXT_INSET, 2, 0);
		add(nameBox);
		small(nicknameLabel);
		nameBox.add(nicknameLabel);
		capped(nickname);
		left(nickname);
		hint(nickname, Words.of("settings.nicknameTip"));
		nickname.addActionListener(e -> saveNickname());
		nickname.addFocusListener(new FocusAdapter()
		{
			@Override
			public void focusLost(FocusEvent event)
			{
				saveNickname();
			}
		});
		nameBox.add(nickname);
		nicknameHint.setText(Words.of("sharing.emptyHint"));
		nameBox.add(nicknameHint);
		/* In the orange and with the chevron every other pressable line here has: grey, it read as the status above it. */
		nameLink.setForeground(BRAND_ORANGE);
		onClick(nameLink, () ->
		{
			store.set(NAME.key, Boolean.toString(!config.shareName()));
			refresh();
		});
		nameBox.add(nameLink);
		pad(belowSwitches, 0, TEXT_INSET, 2, 0);
		add(belowSwitches);

		var client = column();
		for (var row : CLIENT_ROWS)
		{
			var said = SharingFields.row(row);
			var box = choice(row, said == null ? escape(row.get(0).label) : said[2]);
			client.add(box);
			if (row.contains(SHORTEST_PATH))
			{
				pathsBox = box;
			}
		}
		/*
		 * Always open, under a heading like the page's others: the local options are easier to find than a
		 * folded list. The heading says what sets them apart. These change only the game.
		 */
		var lower = column();
		pad(lower, 8, 0, 0, 0);
		stack(lower, sectionHead(CLIENT_TITLE), client);
		add(lower);
		refresh();
	}

	/**
	 * A box over one of this client's settings or a row of them, named after the first, whose words
	 * are markup of this plugin's own. A press writes every setting under it; partly on, it is off
	 * with the dash a partly shared switch has, so a press turns the row on.
	 */
	private JCheckBox choice(List<Field> row, String words)
	{
		var box = tag(row.get(0).key, new JCheckBox("<html><body width='150'>" + words + "</body></html>"));
		box.setBackground(PANEL);
		small(box);
		hint(box, row.get(0).detail);
		/* A checkbox chooses data; only Connect may approve a server or start requests. */
		onClick(box, () ->
		{
			for (var field : row)
			{
				if (field.notification)
				{
					store.chooseNotification(field.key, box.isSelected());
				}
				else
				{
					store.set(field.key, Boolean.toString(box.isSelected()));
				}
			}
			refresh();
		});
		choices.add(new Choice(box, () ->
		{
			int on = 0;
			for (var field : row)
			{
				on += field.on(config, store) ? 1 : 0;
			}
			box.putClientProperty("JButton.selectedState", on > 0 && on < row.size() ? "indeterminate" : null);
			return on == row.size();
		}));
		return box;
	}

	void refresh()
	{
		choices.forEach(choice -> choice.box.setSelected(choice.read.getAsBoolean()));
		groups.forEach(Group::refresh);
		visible(paths.getAsBoolean(), pathsBox);
		var alias = SnapshotBuilder.alias(config);
		if (!alias.equals(displayedNickname))
		{
			displayedNickname = alias;
			nickname.setText(alias);
		}
		var ownName = !config.shareName();
		nicknameLabel.setText(ownName ? "Name to show instead" : "Shown as your character name");
		nameLink.setText(ownName ? "Use my character name ›" : "Use another name ›");
		visible(ownName, nickname, nicknameHint);
	}

	private void saveNickname()
	{
		var requested = nickname.getText().trim();
		if (!requested.equals(SnapshotBuilder.alias(config)))
		{
			store.set("nickname", requested);
		}
	}

	/** Under the switches and the name: the press that prints what actually goes. */
	void addBelowSwitches(JComponent component)
	{
		belowSwitches.add(component);
	}

	/**
	 * A partly shared switch in the fewer words: what is off after {@code allBut}, or what is on
	 * after {@code only}. A player who shared everything but where they died reads that one name.
	 */
	static String partly(List<Field> fields, List<Field> on, String allBut, String only)
	{
		var off = new ArrayList<Field>(fields);
		off.removeAll(on);
		return off.size() < on.size() ? allBut + labels(off, ", ") : only + labels(on, ", ");
	}

	static String labels(List<Field> fields, String between)
	{
		var labels = new ArrayList<String>();
		fields.forEach(field -> labels.add(field.label));
		return String.join(between, labels);
	}

	/**
	 * A switch's tooltip: every field under it and what that field sends, nine to a column so the
	 * eighteen under one switch still fit a small client's window.
	 */
	static String tip(List<Field> fields)
	{
		var tip = new StringBuilder("<html>On shares all of these, and off stops them:<table><tr>");
		for (int i = 0; i < fields.size(); i++)
		{
			tip.append(i % 9 == 0 ? "<td width='220' valign='top'>" : "<br>").append("<b>")
				.append(escape(fields.get(i).label)).append("</b>: ")
				.append(escape(fields.get(i).detail));
		}
		return tip.append("</table></html>").toString();
	}

	/** RuneLite-style disclosure arrows; a header controls visibility alone. */
	static JPanel fold(String title, JPanel contents)
	{
		var panel = column();
		var header = new JButton("▸ " + title);
		small(header);
		header.setHorizontalAlignment(JLabel.LEFT);
		pad(header, 5, 0, 5, 0);
		header.setContentAreaFilled(false);
		header.setForeground(SUBTLE);
		header.setMargin(new Insets(0, 0, 0, 0));
		capped(header);
		visible(false, contents);
		onClick(header, () ->
		{
			visible(!contents.isVisible(), contents);
			header.setText((contents.isVisible() ? "▾ " : "▸ ") + title);
			relayout(panel);
		});
		stack(panel, header, contents);
		return panel;
	}

	@AllArgsConstructor
	private static final class Choice
	{
		final JCheckBox box;
		final BooleanSupplier read;
	}

	/**
	 * One of the three switches, and under it what it covers or, while only part of it is on, which
	 * fields are. FlatLaf paints the dash; the box itself is off, so a press turns all of it on.
	 */
	private final class Group
	{
		final Toggle section;
		final JPanel panel = column();
		final JCheckBox box;
		final JLabel partly = label(SUBTLE);

		Group(Toggle section)
		{
			this.section = section;
			panel.setName("sharingGroup." + section.id);
			pad(panel, 2, 0, 2, 0);
			box = tag("share." + section.id, new JCheckBox(section.title));
			box.setBackground(PANEL);
			bold(box);
			hint(box, tip(section.fields));
			box.getAccessibleContext().setAccessibleDescription("Share or stop sharing every " + section.title + " field");
			onClick(box, () ->
			{
				SharingGroups.choose(section.fields, box.isSelected(), config, store);
				SharingControls.this.refresh();
			});
			panel.add(box);
			partly.setName("sharingPartly." + section.id);
			pad(partly, 0, TEXT_INSET, 2, 0);
			panel.add(partly);
		}

		void refresh()
		{
			var on = SharingGroups.shared(section.fields, config, store);
			var whole = on.size() == section.fields.size();
			var part = !on.isEmpty() && !whole;
			box.setSelected(whole);
			box.putClientProperty("JButton.selectedState", part ? "indeterminate" : null);
			showKeeping(partly, part ? partly(section.fields, on, "Not shared: ", "Partly shared: ") : section.note, TEXT - TEXT_INSET);
		}
	}
}
