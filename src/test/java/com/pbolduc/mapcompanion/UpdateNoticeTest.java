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

/** An update is told once, to a player who used the plugin before, and never to a new one. */
public class UpdateNoticeTest
{
	@Test
	public void aPlayerWhoUsedTheLastVersionHearsTheLineOnce()
	{
		HarnessStore store = new HarnessStore();
		assertEquals(UpdateNotice.LINE, UpdateNotice.due(store, true, false));
		assertNull("the second login of the same version says nothing", UpdateNotice.due(store, true, false));
		assertEquals(CompanionVersion.VERSION, store.get(UpdateNotice.KEY_TOLD));
	}

	@Test
	public void aFreshInstallRecordsTheVersionWithoutAWord()
	{
		HarnessStore store = new HarnessStore();
		assertNull(UpdateNotice.due(store, false, false));
		assertEquals(CompanionVersion.VERSION, store.get(UpdateNotice.KEY_TOLD));
		assertNull("connecting later is not an update", UpdateNotice.due(store, true, false));
	}

	@Test
	public void theNextVersionIsToldEvenToAPlayerNotConnectedNow()
	{
		HarnessStore store = new HarnessStore();
		store.set(UpdateNotice.KEY_TOLD, "1.0.0");
		assertEquals(UpdateNotice.LINE, UpdateNotice.due(store, false, false));
	}

	/**
	 * The line is said under the version number as what that version changed, so a release that moves
	 * the number without writing a new line would greet every updated player with the last release's
	 * news. Write the line for the new version, then move {@link CompanionVersion#LINE_VERSION}.
	 */
	@Test
	public void theLineWasWrittenForTheVersionItIsSaidUnder()
	{
		assertEquals("CompanionVersion.VERSION moved and UpdateNotice.LINE still describes " + CompanionVersion.LINE_VERSION
			+ ": write what this version changed, then move LINE_VERSION", CompanionVersion.VERSION, CompanionVersion.LINE_VERSION);
	}
}
