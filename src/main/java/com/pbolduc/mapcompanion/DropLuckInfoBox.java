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

import java.awt.Color;
import java.awt.image.*;
import javax.annotation.*;
import lombok.*;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.ui.overlay.infobox.InfoBox;

/**
 * The small box over the game while a monster is being killed: the card's lead drop, the kills
 * since the last one, and the colour of how dry that is.
 *
 * <p>Only where it answers a question the player has right now. It shows while the last kill was
 * recent ({@link LootLog#current}) and that monster has a rated drop; between grinds, on a monster
 * with no odds and on a world that is not counted, there is nothing to say and it goes. The
 * sentence is in its tooltip, so the box itself is a number and a picture, as RuneLite's own are.
 */
final class DropLuckInfoBox extends InfoBox
{
	/** Publish the text, colour and tooltip together to the overlay renderer. */
	volatile Glance current;

	DropLuckInfoBox(BufferedImage image, Plugin plugin, Glance current)
	{
		super(image, plugin);
		this.current = current;
	}

	@Override
	public String getText()
	{
		return current.text;
	}

	@Override
	public Color getTextColor()
	{
		return current.color;
	}

	@Override
	public String getTooltip()
	{
		return current.tooltip;
	}

	/** What the box says about a monster, or nothing; a pure function, so it is tested without a client. */
	@AllArgsConstructor
	static final class Glance
	{
		final int itemId;
		final String text;
		final Color color;
		final String tooltip;
	}

	/**
	 * The card's lead drop for {@code monster} — the pinned one, else Any unique, else the first — and
	 * its wait. Null where the monster has no rated drop: a count with no odds behind it is noise.
	 */
	@Nullable
	static Glance glance(@Nullable LootLog.Monster monster, @Nullable String[] pin)
	{
		LootLog.Drop drop = monster == null ? null : DropLuckView.selected(monster, null, pin);
		if (drop == null || drop.oneIn == null)
		{
			return null;
		}
		int shown = DropOdds.shown(DropOdds.within(drop.rate(), drop.sinceKills()));
		Color color = shown >= DropOdds.VERY ? DropLuckPanel.VERY_DRY : shown >= DropOdds.NOTABLE ? DropLuckPanel.DRY : Color.WHITE;
		String tooltip = monster.npc + "</br>" + drop.item + ": " + DropLuckView.units(monster, drop.sinceLast)
			+ (drop.obtained > 0 ? " since the last" : " so far") + "</br>" + Words.capitalise(DropOdds.waitSoFar(drop.sinceKills(), drop.rate()));
		return new Glance(DropLuckView.pictured(monster, drop).itemId,
			compact(drop.sinceLast), color, tooltip);
	}

	/** A count in an infobox's four characters: 999, then 1.2k, then 12k. */
	static String compact(long n)
	{
		if (n < 1000)
		{
			return Long.toString(n);
		}
		if (n < 10_000)
		{
			long tenths = n / 100;
			return tenths % 10 == 0 ? tenths / 10 + "k" : tenths / 10 + "." + tenths % 10 + "k";
		}
		return n / 1000 + "k";
	}
}
