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

/**
 * Hand-ticked garden travel for this character. The sign records the choice and the magnitude
 * is the edit time in milliseconds. Zero means untouched, so connecting a fresh character
 * cannot erase an existing tick. Keeping each time separately lets two offline edits coexist.
 * Only the two numbers travel. The RuneScape profile key stays here.
 */
public final class GardenChoices
{
	public long fairyRing;
	public long spiritTree;

	private static final String RING = "gardenFairyRing";
	private static final String TREE = "gardenSpiritTree";

	static synchronized GardenChoices read(ConfigStore profile)
	{
		GardenChoices choices = new GardenChoices();
		String scope = profile.scopeKey();
		if (scope != null)
		{
			choices.fairyRing = value(profile, scope, RING);
			choices.spiritTree = value(profile, scope, TREE);
		}
		return choices;
	}

	private static long value(ConfigStore profile, String scope, String key)
	{
		try
		{
			String raw = profile.getScoped(scope, key);
			long saved = raw == null ? 0 : Long.parseLong(raw);
			return valid(saved) ? saved : 0;
		}
		catch (NumberFormatException ignored)
		{
			return 0;
		}
	}

	private static boolean valid(long choice)
	{
		return choice != Long.MIN_VALUE && Math.abs(choice) <= System.currentTimeMillis() + 300_000L;
	}

	static synchronized void choose(ConfigStore profile, boolean ring, boolean checked)
	{
		String scope = profile.scopeKey();
		if (scope == null)
		{
			return;
		}
		String key = ring ? RING : TREE;
		long time = Math.max(System.currentTimeMillis(), Math.abs(value(profile, scope, key)) + 1);
		profile.setScoped(scope, key, Long.toString(checked ? time : -time));
	}

	/** A reply can cross both a local click and a character change. */
	static synchronized void adopt(ConfigStore profile, String scope, GardenChoices reply)
	{
		if (scope != null && scope.equals(profile.scopeKey()) && reply != null)
		{
			merge(profile, scope, RING, reply.fairyRing);
			merge(profile, scope, TREE, reply.spiritTree);
		}
	}

	private static void merge(ConfigStore profile, String scope, String key, long remote)
	{
		long local = value(profile, scope, key);
		if (valid(remote) && (Math.abs(remote) > Math.abs(local)
			|| (Math.abs(remote) == Math.abs(local) && remote < local)))
		{
			profile.setScoped(scope, key, Long.toString(remote));
		}
	}
}
