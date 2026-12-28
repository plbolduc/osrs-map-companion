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

import java.util.*;
import java.util.function.*;
import lombok.experimental.*;
import static com.pbolduc.mapcompanion.MapCompanionPanel.*;

/**
 * What a group sees of a player, and when: everything {@link SnapshotBuilder} builds, from the press of
 * Connect until they leave.
 *
 * <p>There is no choice per field. A group is people the player invited or who invited them, and the line
 * over Connect says what it sees, its tooltip the rest ({@link #tip}). Settings has the one thing that can
 * be kept back, where the player is in the Wilderness and on PvP worlds.
 *
 * <p><b>Versions before 1.13.0 had a choice per field,</b> and an update must not share more than the
 * player had. So their Connect stands only for a player who shared all of it ({@link #settle}). For
 * anyone else the map is one they have not connected to yet: nothing is sent, and their group waits
 * under Connect, with the line that says what it sees.
 */
@UtilityClass
class Sharing
{
	/** The choices older versions stored, by setting key, and the switches over them. Read by {@link #settle} alone. */
	final List<String> OLD_CHOICES = Resources.lines("/old-sharing.txt"),
		OLD_SWITCHES = List.of("shareMapPresence", "shareProgressAndTravel", "shareTasksAndTimers", "shareLootAndMilestones");

	private final String[][] SEES = {{"Where you are", phrase("sharing.where")},
		{"Your account", phrase("sharing.account")}, {"Loot and milestones", phrase("sharing.loot")}};

	/**
	 * At a start, and when RuneLite changes profile: keep the Connect an older version stored for a
	 * player who shared everything it could, under their character's name.
	 *
	 * <p>One field off, one never written, another name typed, or a switch turned off while the plugin
	 * was, and it is not kept. A list that cannot be read keeps none.
	 */
	void settle(Pairing pairing, ConfigStore store)
	{
		var name = Words.trim(store.get("nickname"));
		if (!OLD_CHOICES.isEmpty() && OLD_CHOICES.stream().allMatch(store::on)
			&& OLD_SWITCHES.stream().allMatch(key -> store.get(key) == null || store.on(key))
			&& (name.isEmpty() || name.equals(SnapshotBuilder.NO_NICKNAME)))
		{
			pairing.keepApprovals();
		}
	}

	/** Connect. The one that approves its map turns Group in RuneLite on, which receives what the group shares. */
	boolean connect(Pairing pairing, JoinCode joined, BooleanSupplier notice, ConfigStore store)
	{
		boolean[] first = {false};
		boolean connected = pairing.connect(joined, () -> first[0] = notice.getAsBoolean());
		if (connected && first[0])
		{
			SettingsFields.CLIENT_ROWS.get(0).forEach(field -> store.set(field.key, "true"));
		}
		return connected;
	}

	/** Over the line that says what a group sees: each part, how long news is kept, and the connection. */
	String tip(String server)
	{
		var tip = new StringBuilder("Your group sees:");
		for (var part : SEES)
		{
			tip.append("<br><b>").append(part[0]).append("</b>: ").append(escape(part[1]));
		}
		return htmlBox(260, tip.append("<br><br>").append(escape(phrase("connect.hide"))).append(" ")
			.append(escape(MapCompanionConfig.FEED_KEPT)).append("<br><br>")
			.append(escape(phrase("connect.stream", server))).toString());
	}
}
