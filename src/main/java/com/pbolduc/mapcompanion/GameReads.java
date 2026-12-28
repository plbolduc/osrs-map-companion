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
import java.util.regex.*;
import lombok.experimental.*;
import net.runelite.api.*;
import net.runelite.api.gameval.VarbitID;

/**
 * The rows of game-reads.txt, the table of game variables the progress readers read, and of the
 * patterns they match what the game says against.
 *
 * <p>A table rather than constants in each reader because the Plugin Hub counts the source and not
 * its resources; the file names every id's gameval constant beside its number, and its test holds
 * the two together.
 */
@UtilityClass
class GameReads
{
	/** Every row of one kind, split on its bars, without the kind. */
	private final List<String> LINES = Resources.lines("/game-reads.txt");

	/**
	 * Whether the player is where Hide me in the Wilderness hides them, by the game's own flag, which the
	 * Ferox Enclave does not raise, or anywhere on a PvP or Deadman world. Client thread, in a settled session.
	 */
	boolean exposed(Client client)
	{
		var kinds = client.getWorldType();
		return client.getVarbitValue(VarbitID.INSIDE_WILDERNESS) != 0 || kinds != null && WorldType.isPvpWorld(kinds);
	}

	List<String[]> rows(String kind)
	{
		var rows = new ArrayList<String[]>();
		for (var line : LINES)
		{
			var row = line.split("\\|");
			if (row[0].equals(kind))
			{
				rows.add(Arrays.copyOfRange(row, 1, row.length));
			}
		}
		return rows;
	}

	/** The numbers of the row of {@code kind} keyed {@code key}; a jar without it cannot read at all. */
	int[] ids(String kind, String key)
	{
		for (var row : rows(kind))
		{
			if (row[0].equals(key))
			{
				return ids(row[1]);
			}
		}
		throw new IllegalStateException(kind + "|" + key);
	}

	/**
	 * The pattern|key row's expression, bars and all, which is why it is not read by {@link #rows}. A
	 * jar without it cannot read what it matches at all, so it fails as a missing id does.
	 */
	Pattern pattern(String key)
	{
		for (var line : LINES)
		{
			if (line.startsWith("pattern|" + key + "|"))
			{
				return Pattern.compile(line.substring(key.length() + 9));
			}
		}
		throw new IllegalStateException("pattern|" + key);
	}

	/** The numbers of a NAME=id,NAME=id cell, in order. */
	int[] ids(String cell)
	{
		return Arrays.stream(cell.split(",")).mapToInt(id -> Integer.parseInt(id.substring(id.indexOf('=') + 1))).toArray();
	}

	boolean playing(Client client)
	{
		return client.getGameState() == GameState.LOGGED_IN;
	}

	/** A game value that cannot be read is distinct from a known zero. */
	int bit(Client client, int id)
	{
		try
		{
			return client.getVarbitValue(id);
		}
		catch (RuntimeException unreadable)
		{
			return -1;
		}
	}
}
