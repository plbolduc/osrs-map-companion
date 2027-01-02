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

import lombok.experimental.*;
import static com.pbolduc.mapcompanion.MapCompanionPanel.*;

/**
 * What a group sees of a player, and when: everything {@link SnapshotBuilder} builds, from the press of
 * Connect until they leave.
 *
 * <p>There is no choice per field. A group is people the player invited or who invited them, and the line
 * over Connect says that it sees them, its tooltip the rest ({@link #tip}). Settings has the one thing that can
 * be kept back, where the player is in the Wilderness and on PvP worlds.
 *
 * <p><b>Versions before 1.13.0 had a choice per field,</b> and an update must not share more than the
 * player had. So a Connect pressed in one does not count ({@link Pairing#approvedMap}): nothing is sent,
 * and their group waits under Connect, with the line that says what it sees.
 */
@UtilityClass
class Sharing
{
	private final String[][] SEES = {{"Where you are", phrase("sharing.where")},
		{"Your account", phrase("sharing.account")}, {"Loot and milestones", phrase("sharing.loot")}};

	/** Over the line that says a group sees the player: each part, how long news is kept, and the connection. */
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
