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

import java.util.Arrays;

/**
 * A region's diary varbits, read from the same {@code diaries.txt} rows {@link DiaryReader} reads,
 * for the tests that set them. Kept here rather than in the reader because nothing in the plugin
 * asks for them, and the Plugin Hub counts every character of the plugin's source. The tests that
 * drive the real reader with these ids are what hold its reading of the columns to this one.
 */
final class DiaryTable
{
	private DiaryTable()
	{
	}

	/** The four completion varbits, easy to elite; empty for a name not in the table. */
	static int[] completionOf(String region)
	{
		return column(region, 1);
	}

	/** The four reward varbits, likewise. */
	static int[] rewardsOf(String region)
	{
		return column(region, 2);
	}

	private static int[] column(String region, int column)
	{
		return Resources.lines("/diaries.txt").stream()
			.map(line -> line.split("\t"))
			.filter(row -> row[0].equals(region))
			.map(row -> Arrays.stream(row[column].split(",")).mapToInt(Integer::parseInt).toArray())
			.findFirst().orElse(new int[0]);
	}
}
