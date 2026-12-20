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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import org.junit.Test;

/** The game's boss icon for the log's names, which the hiscores spell their own way. */
public class MonsterIconsTest
{
	@Test
	public void aBossHasTheHiscoresIcon()
	{
		assertEquals(Integer.valueOf(4291), MonsterIcons.spriteFor("Nex"));
		assertEquals(Integer.valueOf(4288), MonsterIcons.spriteFor("Chambers of Xeric"));
		assertEquals("the Theatre's own 'the' is not an article", Integer.valueOf(4290), MonsterIcons.spriteFor("Theatre of Blood"));
	}

	@Test
	public void theLogsOwnNamesFindTheirBoss()
	{
		assertEquals(MonsterIcons.spriteFor("Barrows Chests"), MonsterIcons.spriteFor("Barrows"));
		assertEquals(MonsterIcons.spriteFor("The Gauntlet"), MonsterIcons.spriteFor("Crystalline Hunllef"));
		assertEquals(MonsterIcons.spriteFor("The Corrupted Gauntlet"), MonsterIcons.spriteFor("Corrupted Hunllef"));
		assertEquals(MonsterIcons.spriteFor("Vardorvis"), MonsterIcons.spriteFor("Vardorvis (awakened)"));
		assertEquals(MonsterIcons.spriteFor("The Royal Titans"), MonsterIcons.spriteFor("Royal Titans"));
		assertEquals(MonsterIcons.spriteFor("The Royal Titans"), MonsterIcons.spriteFor("Branda the Fire Queen"));
	}

	@Test
	public void aMonsterTheHiscoresDoNotNameHasNone()
	{
		assertNull(MonsterIcons.spriteFor("Abyssal demon"));
		assertNull(MonsterIcons.spriteFor("Chicken"));
	}
}
