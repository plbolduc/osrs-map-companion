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
import javax.annotation.*;
import lombok.experimental.*;

/**
 * The longer things the plugin says to a player, by key, from words.txt:
 * {@code Words.of("route.needsTile")} is the text after the = on that key's line, where \n is a line
 * break and a leading space is kept.
 *
 * <p>Why they live there rather than in Java: the Plugin Hub reviews an update automatically only
 * below a size it counts in the source, and it does not count resources. Only a player's words move.
 * Sidebar phrases use %s for player names and other values. Keep the entire sentence together
 * so the punctuation and spacing stay with the text. The format comes from the bundled file.
 *
 * <p>The table is read once, when a word is first asked for, and only read after that, so any thread
 * may ask. A key the file lacks is its own text rather than an exception, so a missing line costs a
 * player one odd label and never the sidebar; {@code WordsTest} fails the build on it first.
 */
@UtilityClass
class Words
{
	private final Map<String, String> WORDS = new HashMap<>();

	static
	{
		for (var line : Resources.lines("/words.txt"))
		{
			int split = line.indexOf('=');
			if (split > 0)
			{
				WORDS.put(line.substring(0, split), line.substring(split + 1).replace("\\n", "\n"));
			}
		}
	}

	String capitalise(String text)
	{
		return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
	}

	String of(String key)
	{
		return WORDS.getOrDefault(key, key);
	}

	/** Some fields use spaces literally. Only trim where the caller explicitly asks. */
	String format(String key, Object... values)
	{
		var text = of(key);
		return values.length == 0 ? text : String.format(Locale.ROOT, text, values);
	}

	boolean empty(@Nullable String value)
	{
		return value == null || value.isEmpty();
	}

	boolean blank(@Nullable String value)
	{
		return trim(value).isEmpty();
	}

	String trim(@Nullable String value)
	{
		return value == null ? "" : value.trim();
	}

	/** Simple regular plurals, with any trailing qualifier added by the caller. */
	String count(long n, String noun)
	{
		return n + " " + noun + (n == 1 ? "" : "s");
	}
}
