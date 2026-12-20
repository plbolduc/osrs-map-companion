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

import java.util.ArrayList;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import org.junit.Test;

public class ViewKeyTest
{
	private static String key(Object... values)
	{
		ViewKey key = new ViewKey();
		key.add(values);
		return key.toString();
	}

	@Test
	public void adjacentCountsAndPlayerNamesCannotHideARedraw()
	{
		assertNotEquals(key(1, 23), key(12, 3));
		assertNotEquals(key("A|B", "C"), key("A", "B|C"));
		assertNotEquals(key("A:3", "D"), key("A", "3:D"));
		assertNotEquals(key("A", null), key("A", "null"));
		assertNotEquals(key("A", null), key("A", ""));
	}

	@Test
	public void theKeyKeepsWhatWasDrawn()
	{
		ArrayList<String> party = new ArrayList<>();
		party.add("A");
		ViewKey shown = new ViewKey();
		shown.add(7, "W301");
		shown.add(party);
		String original = key(7, "W301", party);
		party.add("B");
		assertEquals(original, shown.toString());
		assertNotEquals(key(7, "W301", party), shown.toString());
	}
}
