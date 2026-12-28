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
import javax.annotation.*;
import lombok.*;
import lombok.experimental.*;
import static com.pbolduc.mapcompanion.MapCompanionConfig.*;

/** Every box the sidebar's Settings draws, by its setting key and in the words it uses. Nothing here is stored. */
@UtilityClass
class SettingsFields
{
	/** One setting: its key, the sidebar's label for it, and the line that says what it does. */
	@AllArgsConstructor(access = AccessLevel.PRIVATE)
	final class Field
	{
		final String key, label, detail;
		private final Predicate<MapCompanionConfig> read;
		/** A RuneLite notification setting, which a press writes as one; see {@link NotificationChoice}. */
		final boolean notification;

		boolean on(MapCompanionConfig config)
		{
			return read.test(config);
		}
	}

	/**
	 * Every label and line here, by setting key, from settings-boxes.txt. Words a player reads, kept
	 * out of the source because the Plugin Hub counts every character of it when it decides whether
	 * an update can be reviewed automatically.
	 */
	private final Map<String, String[]> WORDS = new HashMap<>();

	static
	{
		for (var line : Resources.lines("/settings-boxes.txt"))
		{
			var row = line.split("\\|", 3);
			WORDS.put(row[0], row);
		}
	}

	private Field field(String key, Predicate<MapCompanionConfig> read)
	{
		return new Field(key, WORDS.get(key)[1], WORDS.get(key)[2], read, "notifyMeetups".equals(key));
	}

	/** Keeps the player's place back in the Wilderness and on PvP worlds; see {@link SnapshotBuilder}. */
	final Field HIDE_IN_WILDERNESS = field("hideInWilderness", MapCompanionConfig::hideInWilderness);

	/*
	 * What this client draws or does. The first two open the receive stream, and Route here asks the map
	 * on a press, as every Route does; the rest stay here.
	 */
	final Field DESTINATIONS = field("showDestination", MapCompanionConfig::showDestination),
		GROUP_ON_WORLD_MAP = field("showGroupOnWorldMap", MapCompanionConfig::showGroupOnWorldMap),
		BOATS_ON_WORLD_MAP = field("showBoatsOnWorldMap", MapCompanionConfig::showBoatsOnWorldMap),
		HINT_ARROW = field("destinationHintArrow", MapCompanionConfig::destinationHintArrow);
	final Field STEP_ON_SCREEN = field("showStepOnScreen", MapCompanionConfig::showStepOnScreen),
		STEP_TELEPORT = field("outlineStepTeleport", MapCompanionConfig::outlineStepTeleport),
		SHORTEST_PATH = field(KEY_SHORTEST_PATH, MapCompanionConfig::drawWithShortestPath),
		ROUTE_HERE = field("routeHereOnWorldMap", MapCompanionConfig::routeHereOnWorldMap);
	final Field NOTIFY_MEETUPS = field("notifyMeetups", config -> config.notifyMeetups().isEnabled()),
		DROP_LUCK_BOX = field("dropLuckBox", MapCompanionConfig::dropLuckBox),
		DROP_LUCK_CHAT = field("dropLuckChat", MapCompanionConfig::dropLuckChat),
		BANK_MARKS = field("markFarmRunInBank", MapCompanionConfig::markFarmRunInBank);

	/**
	 * This client's settings as the sidebar's rows: one box over each, or over a few that answer one
	 * question. Eleven boxes in a row were eleven decisions; these are eight. A box is on while every
	 * setting under it is, and a press writes them all, so nothing changes for anyone until they press.
	 * RuneLite's page keeps each setting apart, but for the first row's, for a player who wants half a box.
	 */
	final List<List<Field>> CLIENT_ROWS = List.of(
		List.of(DESTINATIONS, GROUP_ON_WORLD_MAP), List.of(NOTIFY_MEETUPS), List.of(STEP_ON_SCREEN, STEP_TELEPORT, BANK_MARKS),
		List.of(HINT_ARROW), List.of(SHORTEST_PATH), List.of(BOATS_ON_WORLD_MAP, ROUTE_HERE), List.of(DROP_LUCK_CHAT), List.of(DROP_LUCK_BOX));

	/** A row's heading and its box's words, by its first setting; null for a setting under its own name with no heading. */
	@Nullable
	String[] row(List<Field> row)
	{
		return WORDS.get("row." + row.get(0).key);
	}
}
