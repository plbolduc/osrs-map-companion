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

import net.runelite.client.config.*;

/**
 * The plugin's settings and the player's choices about sharing.
 *
 * <p>An empty pairing code opens no connection, and nothing is sent to a map before the player presses
 * Connect. A group then sees everything {@link SnapshotBuilder} builds, but for the place of a player who
 * hides it in the Wilderness.
 *
 * <p><b>Why no setting carries RuneLite's {@code warning}.</b> RuneLite asks a plugin that talks to
 * a server for a warning "either on the plugin, or on the configuration option", and this plugin's
 * is on the plugin: the Hub manifest's {@code warning=} line, which RuneLite shows when somebody
 * presses Install (`docs/plugin-hub-submission.md`). RuneLite turns a setting's warning into an
 * "Are you sure?" on every change, so the sidebar's checkboxes and RuneLite's config panel write
 * these settings the same way, with nothing in between.
 *
 * <p><b>Why RuneLite's page does not draw {@link #hideInWilderness} or Group in RuneLite's two halves.</b>
 * Each is a box in the sidebar's Settings, beside the words that say what it changes. Hidden here, not
 * undeclared, so Reset puts them back.
 *
 * <p>Receiving destinations opens the relay stream: the sidebar's <i>Group in RuneLite</i>, which
 * Connect turns on.
 */
@ConfigGroup(MapCompanionConfig.GROUP)
public interface MapCompanionConfig extends Config
{
	String GROUP = "mapcompanion";
	String DEFAULT_MAP_URL = "https://osrs-map.com";

	/**
	 * What the map keeps of a drop or a level, said in the tooltip over Connect. A group made
	 * on the map keeps two weeks of its members' notable drops and levels unless its owner turns
	 * that off, so the tooltip there says so rather than leave it to the
	 * privacy page.
	 */
	String FEED_KEPT = "Your group keeps two weeks of notable drops and levels.";

	/**
	 * Connection keys that must be recognised by configuration listeners.
	 *
	 * <p>Named constants because {@link MapCompanionPlugin} has to recognise them in a
	 * {@code ConfigChanged} event, and a string typed twice is a string that can be typed wrong
	 * once. The failure would be silent — a connection that stops resetting when the code changes.
	 *
	 * <p>{@code KEY_PAIRING_SUFFIX} is not a third address: it is the half of a RuneLite code that
	 * says <i>which browser</i> this plugin belongs to, sent as a header until the map answers that
	 * it has been claimed. {@link Pairing} owns its lifecycle.
	 */
	String KEY_PAIRING_CODE = "pairingCode";
	String KEY_RELAY_URL = "relayUrl";
	String KEY_PAIRING_SUFFIX = "pairingSuffix";
	String KEY_SHORTEST_PATH = "drawWithShortestPath";

	@ConfigSection(name = "Advanced", description = "The map server to connect to",
		position = 5, closedByDefault = true)
	String advancedSection = "advanced";

	@ConfigSection(
		name = "In your game",
		description = "What the plugin shows in RuneLite. What you share is in its sidebar, under Settings.",
		position = 4
	)
	String clientSection = "client";

	/** Internal group code, filled by Connect in the sidebar. An empty code sends nothing. */
	@ConfigItem(
		keyName = KEY_PAIRING_CODE,
		name = "Pairing code",
		description = "",
		position = 0,
		hidden = true
	)
	default String pairingCode()
	{
		return "";
	}

	/**
	 * The eight characters after the dash in the RuneLite code on the map's Companion panel. Filled in
	 * by Connect and sent as a header until the map says it has connected your dot to your browser,
	 * after which it is deleted. Nothing to type here by hand; clearing it only means the map has to
	 * ask who you are.
	 */
	@ConfigItem(
		keyName = KEY_PAIRING_SUFFIX,
		name = "Your RuneLite code's suffix",
		description = "",
		position = 1,
		hidden = true
	)
	default String pairingSuffix()
	{
		return "";
	}

	@ConfigItem(
		keyName = KEY_RELAY_URL,
		name = "Map address",
		description = "Snapshot destination. Change only for a self-hosted map.",
		position = 3,
		section = advancedSection
	)
	default String relayUrl()
	{
		return DEFAULT_MAP_URL;
	}

	/** In the Wilderness and on PvP worlds the player's place, world and death stay here; see {@link SnapshotBuilder}. */
	@ConfigItem(
		keyName = "hideInWilderness",
		name = "Hide me in the Wilderness",
		description = "",
		hidden = true
	)
	default boolean hideInWilderness()
	{
		return false;
	}

	@ConfigItem(
		keyName = "showDestination",
		name = "Destinations and meetups",
		description = "",
		hidden = true
	)
	default boolean showDestination()
	{
		return false;
	}

	@ConfigItem(
		keyName = "showGroupOnWorldMap",
		name = "Group on the world map",
		description = "",
		hidden = true
	)
	default boolean showGroupOnWorldMap()
	{
		return false;
	}

	@ConfigItem(
		keyName = "showBoatsOnWorldMap",
		name = "Your boats on the world map",
		description = "Show boats at port. Local only. Works offline.",
		position = 35,
		section = clientSection
	)
	default boolean showBoatsOnWorldMap()
	{
		return true;
	}

	@ConfigItem(
		keyName = "destinationHintArrow",
		name = "Hint arrow to a destination",
		description = "Point to nearby destinations unless an arrow is already set.",
		position = 36,
		section = clientSection
	)
	default boolean destinationHintArrow()
	{
		return true;
	}

	@ConfigItem(
		keyName = KEY_SHORTEST_PATH,
		name = "Draw paths with Shortest Path",
		description = "Draw walks. Sent destinations wait for Follow or Reroute.",
		position = 37,
		section = clientSection
	)
	default boolean drawWithShortestPath()
	{
		return true;
	}

	@ConfigItem(
		keyName = "routeHereOnWorldMap",
		name = "Route here on the world map",
		description = "Below Cancel, Route here sends your tile and target to the map. Meet here opens a group form.",
		position = 38,
		section = clientSection
	)
	default boolean routeHereOnWorldMap()
	{
		return true;
	}

	@ConfigItem(
		keyName = "showStepOnScreen",
		name = "Step on screen",
		description = "Show steps outside instances. Local only.",
		position = 39,
		section = clientSection
	)
	default boolean showStepOnScreen()
	{
		return true;
	}

	@ConfigItem(
		keyName = "outlineStepTeleport",
		name = "Step's teleport outlined",
		description = "Highlight the next teleport in pack, gear or spells. Local only. You click.",
		position = 40,
		section = clientSection
	)
	default boolean outlineStepTeleport()
	{
		return true;
	}

	@ConfigItem(
		keyName = "rerouteHotkey",
		name = "Reroute key",
		description = "Uses sidebar cooldown. Unset by default. Add Ctrl, Alt or Shift to avoid chat.",
		position = 41,
		section = clientSection
	)
	default Keybind rerouteHotkey()
	{
		return Keybind.NOT_SET;
	}

	@ConfigItem(
		keyName = "followHotkey",
		name = "Follow and pause key",
		description = "Follow or pause when available. Unset by default.",
		position = 42,
		section = clientSection
	)
	default Keybind followHotkey()
	{
		return Keybind.NOT_SET;
	}

	@ConfigItem(
		keyName = "markFarmRunInBank",
		name = "Farm run teleports in the bank",
		description = "Highlight missing farm teleports in bank. Local only. Nothing moves.",
		position = 43,
		section = clientSection
	)
	default boolean markFarmRunInBank()
	{
		return true;
	}

	/**
	 * A RuneLite notification rather than a plain box, so RuneLite's panel offers how it arrives behind
	 * a cog. A "true" or "false" stored before reads as on or off; see {@link NotificationChoice} for
	 * what the sidebar's box writes.
	 */
	@ConfigItem(
		keyName = "notifyMeetups",
		name = "Meetup reminder",
		description = "Alert before a meetup, even with sidebar closed. Focus via the cog. Sidebar reminders show while focused.",
		position = 31,
		section = clientSection
	)
	default Notification notifyMeetups()
	{
		return Notification.OFF;
	}

	/** The sidebar's kept ranking choice */
	@ConfigItem(
		keyName = "preferCarried",
		name = "Prefer carried",
		description = "Rank routes missing an item lower.",
		hidden = true
	)
	default boolean preferCarried()
	{
		return false;
	}

	@ConfigItem(
		keyName = "slayerOrder",
		name = "Slayer order",
		description = "",
		hidden = true
	)
	default String slayerOrder()
	{
		return "best";
	}

	/** The sidebar's kept filter */
	@ConfigItem(
		keyName = "slayerHideWilderness",
		name = "Hide Wilderness Slayer places",
		description = "",
		hidden = true
	)
	default boolean slayerHideWilderness()
	{
		return true;
	}

	@ConfigItem(
		keyName = "dropLuckChat",
		name = "Drop luck in chat",
		description = "Show rare drop waits and odds in chat. Local only.",
		position = 33,
		section = clientSection
	)
	default boolean dropLuckChat()
	{
		return true;
	}

	@ConfigItem(
		keyName = "dropLuckBox",
		name = "Drop luck on-screen box",
		description = "Show the current drop wait over the game.",
		position = 44,
		section = clientSection
	)
	default boolean dropLuckBox()
	{
		return true;
	}
}
