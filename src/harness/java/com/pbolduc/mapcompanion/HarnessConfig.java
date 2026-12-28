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

import net.runelite.client.config.Notification;

/**
 * The plugin's settings, as a real object rather than as RuneLite's dynamic proxy.
 *
 * <p>Every method on {@link MapCompanionConfig} has a default, so this class is the interface's own
 * answers over what {@link HarnessStore} holds, as RuneLite's proxy reads its own store. A setting the
 * story has not touched answers exactly what a fresh install answers — {@code
 * MapCompanionConfig.super} rather than a second copy of the defaults, so this cannot drift from
 * the settings panel. The map address alone is whatever the harness was pointed at.
 */
final class HarnessConfig implements MapCompanionConfig
{
	private final HarnessStore store;
	private final String mapUrl;

	HarnessConfig(HarnessStore store, String mapUrl)
	{
		this.store = store;
		this.mapUrl = mapUrl;
	}

	/**
	 * Choose one category explicitly, the way a press in the sidebar does, without the event a write to
	 * the store raises.
	 */
	void set(String key, boolean value)
	{
		store.put(key, Boolean.toString(value));
	}

	/** The store this config reads, for a test that writes it as the plugin does. */
	HarnessStore store()
	{
		return store;
	}

	private boolean on(String key, boolean fallback)
	{
		String held = store.get(key);
		return held == null ? fallback : Boolean.parseBoolean(held);
	}

	@Override
	public boolean preferCarried()
	{
		return on("preferCarried", MapCompanionConfig.super.preferCarried());
	}

	@Override
	public String slayerOrder()
	{
		String value = store.get("slayerOrder");
		return "single".equals(value) ? "single" : "best";
	}

	@Override
	public boolean slayerHideWilderness()
	{
		return on("slayerHideWilderness", MapCompanionConfig.super.slayerHideWilderness());
	}

	@Override
	public String pairingCode()
	{
		String held = store.get(MapCompanionConfig.KEY_PAIRING_CODE);
		return held == null ? "" : held;
	}

	@Override
	public String pairingSuffix()
	{
		String held = store.get(MapCompanionConfig.KEY_PAIRING_SUFFIX);
		return held == null ? "" : held;
	}

	@Override
	public String relayUrl()
	{
		return mapUrl;
	}

	@Override
	public boolean hideInWilderness()
	{
		return on("hideInWilderness", MapCompanionConfig.super.hideInWilderness());
	}

	@Override
	public boolean showDestination()
	{
		return on("showDestination", MapCompanionConfig.super.showDestination());
	}

	/** A notification setting toggled here is on or off with the rest as it ships, as a stored "true" reads. */
	@Override
	public Notification notifyMeetups()
	{
		Notification shipped = MapCompanionConfig.super.notifyMeetups();
		return shipped.withEnabled(on("notifyMeetups", shipped.isEnabled()));
	}

	@Override
	public boolean dropLuckChat()
	{
		return on("dropLuckChat", MapCompanionConfig.super.dropLuckChat());
	}

	@Override
	public boolean dropLuckBox()
	{
		return on("dropLuckBox", MapCompanionConfig.super.dropLuckBox());
	}

	@Override
	public boolean showGroupOnWorldMap()
	{
		return on("showGroupOnWorldMap", MapCompanionConfig.super.showGroupOnWorldMap());
	}

	@Override
	public boolean showBoatsOnWorldMap()
	{
		return on("showBoatsOnWorldMap", MapCompanionConfig.super.showBoatsOnWorldMap());
	}

	@Override
	public boolean destinationHintArrow()
	{
		return on("destinationHintArrow", MapCompanionConfig.super.destinationHintArrow());
	}

	@Override
	public boolean drawWithShortestPath()
	{
		return on(MapCompanionConfig.KEY_SHORTEST_PATH, MapCompanionConfig.super.drawWithShortestPath());
	}

	@Override
	public boolean routeHereOnWorldMap()
	{
		return on("routeHereOnWorldMap", MapCompanionConfig.super.routeHereOnWorldMap());
	}

	@Override
	public boolean showStepOnScreen()
	{
		return on("showStepOnScreen", MapCompanionConfig.super.showStepOnScreen());
	}

	@Override
	public boolean markFarmRunInBank()
	{
		return on("markFarmRunInBank", MapCompanionConfig.super.markFarmRunInBank());
	}

	@Override
	public boolean outlineStepTeleport()
	{
		return on("outlineStepTeleport", MapCompanionConfig.super.outlineStepTeleport());
	}
}
