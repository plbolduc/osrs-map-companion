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

import java.util.regex.*;
import lombok.experimental.*;

/**
 * How long a way takes, said as the website says it.
 *
 * <p>The map prices a whole trip in tiles run, with its casts and rides turned into tiles at the
 * same pace, two a tick. Printed as <i>31t</i> beside <i>Walk 23t</i> for the same way, that read as
 * two distances that disagree. A trip is said in time and a walk in tiles.
 */
@UtilityClass
class TravelTime
{
	private final Pattern TILES = Pattern.compile("\\b(\\d{1,6})t\\b");

	/**
	 * A trip's time for a column: "5s", "20s", "1m30s", "7m". To the nearest five seconds under a
	 * minute, half minutes up to five and whole ones above, since menus, dialogue and run energy are
	 * not counted. Never less than 5s.
	 */
	String figure(int tiles)
	{
		double seconds = Math.max(0, tiles) / 2.0 * 0.6;
		long rounded = Math.round(seconds / 5) * 5;
		if (rounded < 60)
		{
			return Math.max(5, rounded) + "s";
		}
		long halves = Math.round(seconds / 30);
		return seconds >= 300 ? Math.round(seconds / 60) + "m" : halves / 2 + "m" + (halves % 2 == 0 ? "" : "30s");
	}

	/** Whether a difference is one the figures can tell. Under half their smallest step it is not. */
	boolean tells(int tiles)
	{
		return tiles / 2.0 * 0.6 >= 2.5;
	}

	/** The map's "Walk 23t east" as "Walk 23 tiles east". */
	String spelled(String words)
	{
		return TILES.matcher(words).replaceAll(found -> Words.count(Integer.parseInt(found.group(1)), "tile"));
	}
}
