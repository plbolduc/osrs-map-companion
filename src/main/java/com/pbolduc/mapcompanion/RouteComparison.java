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
import javax.annotation.Nullable;
import com.pbolduc.mapcompanion.RelayResponse.Route;
import com.pbolduc.mapcompanion.RelayResponse.RouteOption;
import com.pbolduc.mapcompanion.RelayResponse.RouteSummary;

/**
 * One immutable presentation of the map's ranking. A lock can preview an unlock
 * and a missing item can change the short list. Neither changes the cost the
 * map measured. Step-less ways stay here until their own directions arrive.
 */
final class RouteComparison
{
	final List<RouteSummary> all;
	final List<RouteSummary> compact;
	final boolean canPrefer;
	final boolean prefer;
	final int initial;
	@Nullable
	private final RouteSummary fastest;
	/** Compare against the quickest usable trip before inventory or a manual pick moves it. */
	final int saving;
	private final Set<String> missing = new HashSet<>();

	RouteComparison(@Nullable Route route, @Nullable Set<String> flags, boolean prefer)
	{
		this.prefer = prefer;
		List<RouteOption> ways = route == null ? Collections.emptyList() : route.options;
		List<RouteSummary> ranked = new ArrayList<>(ways);
		if (route != null && route.compare != null)
		{
			ranked.addAll(route.compare);
		}
		ranked.sort(Comparator.comparingInt(RouteWire::rankSlot));
		all = Collections.unmodifiableList(ranked);
		List<RouteSummary> landings = new ArrayList<>();
		List<RouteSummary> usable = new ArrayList<>();
		int first = -1;
		for (RouteSummary w : ranked)
		{
			if (flags != null && w.pack != null && !flags.containsAll(w.pack))
			{
				missing.add(w.id);
			}
			if (w.viaHouse)
			{
				continue;
			}
			landings.add(w);
			if (!w.blocked)
			{
				usable.add(w);
				if (w instanceof RouteOption && (first < 0 || ((RouteOption) w).best))
				{
					first = ways.indexOf(w);
				}
			}
		}
		// Only usable routes can make the preference worth showing.
		canPrefer = usable.stream().anyMatch(this::missing) && usable.stream().anyMatch(w -> !missing(w));
		fastest = usable.isEmpty() ? null : usable.get(0);
		RouteSummary shortcut = null;
		int gain = 0;
		if (fastest != null)
		{
			RouteSummary top = landings.get(0);
			Integer cost = fastest.tiles;
			if (top.blocked && top.tiles != null && cost != null && top.tiles < cost)
			{
				shortcut = top;
				gain = cost - top.tiles;
			}
		}
		saving = gain;
		if (prefer && canPrefer)
		{
			/* Safety stays ahead of the pack. A comparison with no steps can
			 * move up the list, but only its button may ask for directions. */
			usable.sort(Comparator.comparingInt(w -> (w.avoid ? 2 : 0) + (missing(w) ? 1 : 0)));
			for (RouteSummary w : usable)
			{
				int index = ways.indexOf(w);
				if (index >= 0)
				{
					first = index;
					break;
				}
			}
		}
		initial = Math.max(0, first);
		List<RouteSummary> small = new ArrayList<>(RouteWire.first(usable.isEmpty() ? landings : usable,
			RouteWire.MAX_WAYS - (shortcut == null ? 0 : 1)));
		// The shortest way may be worth a bank stop even when every other item is on hand.
		if (fastest != null && small.size() > 1 && !small.contains(fastest))
		{
			small.set(small.size() - 1, fastest);
		}
		if (shortcut != null)
		{
			small.add(shortcut);
		}
		compact = Collections.unmodifiableList(small);
	}

	boolean missing(RouteSummary way)
	{
		return missing.contains(way.id);
	}

	/** Folding the list must leave the button for the active journey in sight. */
	List<RouteSummary> shortList(RouteOption current)
	{
		if (current.blocked || compact.contains(current))
		{
			return compact;
		}
		List<RouteSummary> visible = new ArrayList<>(compact);
		if (current.viaHouse)
		{
			for (int i = 0; i < visible.size(); i++)
			{
				if (current.rank.equals(visible.get(i).rank))
				{
					visible.set(i, current);
					return visible;
				}
			}
		}
		int at = visible.size();
		if (at > 0 && visible.get(at - 1).blocked)
		{
			at--;
		}
		if (visible.size() == RouteWire.MAX_WAYS)
		{
			// Keep the quickest trip, the carried recommendation and the faster unlock.
			int slot = visible.get(at - 1) == fastest ? at - 2 : at - 1;
			visible.set(slot, current);
			return visible;
		}
		visible.add(at, current);
		return visible;
	}
}
