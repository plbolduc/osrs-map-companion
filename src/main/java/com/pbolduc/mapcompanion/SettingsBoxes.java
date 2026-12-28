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
import lombok.*;
import lombok.experimental.*;
import static com.pbolduc.mapcompanion.MapCompanionPanel.*;
import static com.pbolduc.mapcompanion.SettingsFields.*;
import static net.runelite.client.ui.ColorScheme.*;

/**
 * The boxes of Settings: under what a group sees, the one that keeps the player's place back in the
 * Wilderness, then what this client draws, always open.
 *
 * <p>There is no box for sharing itself: Connect shares, leaving the group stops it, and {@link Sharing}
 * says what goes. The fields and their words are {@link SettingsFields}.
 */
@FieldDefaults(level = AccessLevel.PRIVATE)
final class SettingsBoxes extends JPanel
{
	/** What this client draws and does, named as RuneLite's list names it. */
	static final String CLIENT_TITLE = "In your game";
	private static final String STATE = "JButton.selectedState";
	final MapCompanionConfig config;
	final ConfigStore store;
	final Pairing pairing;
	final List<Runnable> updates = new ArrayList<>();

	/** What the group sees, or that nobody sees anything before Connect. */
	final JLabel shares = tag("sharing.shares", label(SUBTLE));

	/** Whether Shortest Path is installed: its box is drawn only then. */
	final BooleanSupplier paths;
	JCheckBox pathsBox;

	SettingsBoxes(MapCompanionConfig config, ConfigStore store, Pairing pairing, BooleanSupplier paths)
	{
		this.config = config;
		this.store = store;
		this.pairing = pairing;
		this.paths = paths;
		MapCompanionPanel.column(this, PANEL);

		pad(shares, 0, 0, 4, 0);
		var hide = List.of(HIDE_IN_WILDERNESS);
		stack(this, shares, choice(hide, SettingsFields.row(hide)[2]));

		var client = column();
		for (var row : CLIENT_ROWS)
		{
			var said = SettingsFields.row(row);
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
	 * with a dash, and a press turns the row on, since a row only draws here. Group in RuneLite is the
	 * exception: either half keeps a connection open, so a press of its dash closes it.
	 */
	private JCheckBox choice(List<Field> row, String words)
	{
		var box = tag(row.get(0).key, new JCheckBox(htmlBox(150, words)));
		box.setBackground(PANEL);
		small(box);
		hint(box, row.size() == 1 ? row.get(0).detail : tip("This turns on or off:", row));
		/* A checkbox chooses data; only Connect may approve a server or start requests. */
		onClick(box, () ->
		{
			var on = row.contains(DESTINATIONS) ? turnsOn(box) : box.isSelected();
			for (var field : row)
			{
				if (field.notification)
				{
					store.chooseNotification(field.key, on);
				}
				else
				{
					store.set(field.key, Boolean.toString(on));
				}
			}
			refresh();
		});
		updates.add(() -> showSelection(box, row));
		return box;
	}

	void refresh()
	{
		updates.forEach(Runnable::run);
		setWrapped(shares, pairing.hasServerConsent() ? phrase("connect.shares") : phrase("sharing.beforeConnect"), TEXT_WIDTH);
		hint(shares, Sharing.tip(pairing.serverLabel()));
		visible(paths.getAsBoolean(), pathsBox);
	}

	/**
	 * The tooltip of a box over several settings: each one and what it does.
	 */
	static String tip(String lead, List<Field> fields)
	{
		var tip = new StringBuilder("<html>").append(lead).append("<table><tr>");
		for (int i = 0; i < fields.size(); i++)
		{
			tip.append(i % 10 == 0 ? "<td width='220' valign='top'>" : "<br>").append("<b>")
				.append(escape(fields.get(i).label)).append("</b>: ")
				.append(escape(fields.get(i).detail));
		}
		return tip.append("</table></html>").toString();
	}

	/** RuneLite-style disclosure arrows; a header controls visibility alone. */
	static JPanel fold(String title, JPanel contents)
	{
		var header = small(new JButton("▸ " + title));
		header.setHorizontalAlignment(JLabel.LEFT);
		pad(header, 5, 0, 5, 0);
		header.setContentAreaFilled(false);
		header.setForeground(SUBTLE);
		header.setMargin(new Insets(0, 0, 0, 0));
		capped(header);
		return fold(column(), header, title, contents);
	}

	static JPanel fold(JPanel panel, JButton header, String title, JPanel contents)
	{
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

	/** Whether this press of a box turns it on: only one that was empty, never one that showed the dash. */
	private static boolean turnsOn(JCheckBox box)
	{
		return box.isSelected() && box.getClientProperty(STATE) == null;
	}

	/** A partial selection shows a dash, which FlatLaf paints over a box that is off. */
	private void showSelection(JCheckBox box, List<Field> row)
	{
		var on = row.stream().filter(field -> field.on(config)).count();
		box.setSelected(on == row.size());
		box.putClientProperty(STATE, on > 0 && on < row.size() ? "indeterminate" : null);
	}
}
