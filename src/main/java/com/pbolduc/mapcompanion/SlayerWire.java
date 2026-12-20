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

import com.pbolduc.mapcompanion.RelayResponse.*;
import java.util.*;
import javax.annotation.*;
import static com.pbolduc.mapcompanion.RouteWire.*;

/** The site's ranked answer, bounded and cleaned independently of the surrounding reply. */
final class SlayerWire
{
	static final int MAX_SPOTS = 80, MAX_KINDS = 128;

	@Nullable
	static SlayerOptions normalize(@Nullable SlayerOptions value)
	{
		if (value == null || text(value.taskName, 100) == null || value.rows == null
			|| !Arrays.asList("best", "single").contains(value.order))
		{
			return null;
		}
		value.taskName = text(value.taskName, 100);
		value.areaName = text(value.areaName, 100);
		var rows = new ArrayList<SlayerSpot>();
		var ids = new HashSet<String>();
		for (var row : RouteWire.first(value.rows, MAX_SPOTS))
		{
			if (row == null || row.id == null || row.id.length() > 200
				|| !row.id.matches("slayer:[^<>\\r\\n]{1,160}#[0-9]+:[0-9]+,[0-9]+,[0-3]")
				|| row.rank < 1 || row.rank > MAX_SPOTS || !ids.add(row.id))
			{
				continue;
			}
			row.name = text(row.name, 120);
			row.target = RouteWire.tile(row.target);
			if (row.name == null || row.target == null)
			{
				continue;
			}
			if (row.target.plane == null)
			{
				row.target.plane = 0;
			}
			row.tier = tier(row.tier);
			row.kinds = words(row.kinds, 32, 100);
			row.labels = words(row.labels, 12, 160);
			var asks = new ArrayList<SlayerAsk>();
			for (var ask : RouteWire.first(row.asks, 24))
			{
				if (ask == null || (ask.text = text(ask.text, 200)) == null)
				{
					continue;
				}
				ask.tier = tier(ask.tier);
				ask.skill = text(ask.skill, 24);
				asks.add(ask);
			}
			row.asks = asks;
			rows.add(row);
		}
		value.rows = rows;
		value.ranked = Math.max(0, Math.min(10_000, value.ranked));
		value.hiddenWilderness = Math.max(0, Math.min(10_000, value.hiddenWilderness));
		value.rate = text(value.rate, 300);
		value.page = text(value.page, 160);
		value.note = text(value.note, 300);
		value.notes = words(value.notes, 12, 300);
		var kinds = new ArrayList<SlayerKind>();
		for (var kind : RouteWire.first(value.kinds, MAX_KINDS))
		{
			if (kind == null || (kind.name = text(kind.name, 100)) == null)
			{
				continue;
			}
			kind.facts = text(kind.facts, 200);
			kind.best = text(kind.best, 160);
			kinds.add(kind);
		}
		value.kinds = kinds;
		var bosses = new ArrayList<SlayerBoss>();
		for (var boss : RouteWire.first(value.bosses, 32))
		{
			if (boss == null || (boss.name = text(boss.name, 100)) == null)
			{
				continue;
			}
			boss.where = text(boss.where, 160);
			boss.entrance = RouteWire.tile(boss.entrance);
			if (boss.entrance != null && boss.entrance.plane == null)
			{
				boss.entrance.plane = 0;
			}
			bosses.add(boss);
		}
		value.bosses = bosses;
		return value;
	}

	private static String tier(String value)
	{
		return Arrays.asList("met", "unmet").contains(value) ? value : "unknown";
	}
	private static List<String> words(@Nullable List<String> values, int count, int length)
	{
		var result = new ArrayList<String>();
		for (var value : RouteWire.first(values, count))
		{
			var clean = text(value, length);
			if (clean != null)
			{
				result.add(clean);
			}
		}
		return result;
	}
}
