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
import lombok.*;
import lombok.experimental.*;
import net.runelite.api.coords.*;

/**
 * The region selects the meaning of a farming transmit slot. Falador and Catherby both use D
 * for herbs; reading D everywhere and assigning it to both sites invents another person's run.
 *
 * <p>These slot/region pairs and boundary exceptions are transcribed from RuneLite
 * 1.13.4 FarmingWorld (see farming-LICENSE.txt). Only ground-floor observations are accepted;
 * seaweed and the coral nursery's own floor are the exceptions. Site ids are the map's
 * permanent wire ids, including its separate Catherby/White Wolf Mountain sites.
 */
@UtilityClass
class FarmingPatchCatalog
{
	@AllArgsConstructor
	final class Patch
	{
		final String id, kind;
		final int varbit;
		final int[] regions;

		boolean isLocal(WorldPoint location)
		{
			if (location == null || (location.getPlane() != 0 && !kind.equals("SEAWEED")
				&& !(kind.equals("CORAL") && location.getPlane() == 1)))
			{
				return false;
			}
			var matched = false;
			for (int region : regions)
				if (region == location.getRegionID())
				{
					matched = true;
				}
			if (!matched)
			{
				return false;
			}
			int x = location.getX();
			int y = location.getY();
			if (id.equals("port-sarim-spirit-tree"))
			{
				return y < 3272;
			}
			if (id.startsWith("fossil-island-"))
			{
				// RuneLite excludes these stairs: a different floor's slots arrive a tick early.
				if (x == 3753 && y >= 3868 && y <= 3870)
				{
					return false;
				}
				if ((x == 3729 || x == 3728 || x == 3747 || x == 3746) && y >= 3830 && y <= 3832)
				{
					return false;
				}
			}
			if ((id.startsWith("falador-") && !kind.equals("TREE")))
			{
				return y >= 3272;
			}
			if (id.equals("catherby-fruit-tree"))
			{
				return x >= 2840 || y < 3440;
			}
			if ((id.startsWith("catherby-") && !kind.equals("FRUIT_TREE")) && x >= 2816 && y < 3456)
			{
				return x < 2840 && y >= 3440;
			}
			return true;
		}
	}

	/** Every patch the plugin reads, in the order farming-patches.txt lists them. */
	final List<Patch> PATCHES = load();

	private List<Patch> load()
	{
		var slots = new HashMap<String, Integer>();
		for (var row : GameReads.rows("patch"))
		{
			slots.put(row[0], GameReads.ids(row[1])[0]);
		}
		var patches = new ArrayList<Patch>();
		for (var line : Resources.lines("/farming-patches.txt"))
		{
			var row = line.split("\\|");
			patches.add(new Patch(row[0], row[1], slots.get(row[2]),
				Arrays.stream(row[3].split(",")).mapToInt(Integer::parseInt).toArray()));
		}
		return Collections.unmodifiableList(patches);
	}

}
