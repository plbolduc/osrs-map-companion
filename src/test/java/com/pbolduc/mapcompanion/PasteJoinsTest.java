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

import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * The one button beside the box: it says Join whatever is in it, and with nothing in it reads the
 * clipboard.
 *
 * <p>There were two, Paste and Join, and in a group Paste only filled the box, so that a stray press
 * could not move anybody out of the group they were in. There the box is now behind Join or switch ▾
 * and the button says Join, so a press of it means join, in a group as before one. What still waits
 * for a second press is a group's code alone, whose six characters can spell a word.
 */
public class PasteJoinsTest
{
	/** The whole message Invite friends puts on a clipboard, as a friend pastes it. */
	private static final String INVITE = ConnectCard.inviteMessage(
		"https://osrs-map.com/map?join=KQX482&task=companion&i=K7PQ2M3XABCDEFGH");
	private static final String JOINED = "{\"code\":\"KQX482\",\"name\":\"Sunday raids\",\"runeliteCode\":\"KQX482-K7PQ2M3X\"}";

	private TestConnect sidebar;

	@Before
	public void fresh()
	{
		sidebar = new TestConnect();
	}

	@Test
	public void anEmptyBoxJoinsTheInviteThatWasCopied() throws Exception
	{
		sidebar.clipboard = INVITE;
		sidebar.answer(200, JOINED);
		sidebar.draw();
		assertEquals("nothing looks at the clipboard before the press", 0, sidebar.looked);
		sidebar.press("join.button");
		sidebar.waitFor(() -> "KQX482".equals(sidebar.pairing.code()));
		assertEquals("{\"code\":\"KQX482\",\"invite\":\"K7PQ2M3XABCDEFGH\"}", sidebar.asked().toString());
		assertEquals("once, for the one press", 1, sidebar.looked);
		assertEquals("and the box is empty for the next", "", sidebar.box().getText());
	}

	@Test
	public void inAGroupTheSamePressMovesToTheNewOneAndFoldsTheList() throws Exception
	{
		sidebar.in("ABC234", "Bob's group");
		sidebar.clipboard = INVITE;
		sidebar.answer(200, JOINED);
		sidebar.card.joinOpen = true;
		sidebar.press("join.button");
		sidebar.waitFor(() -> "KQX482".equals(sidebar.pairing.code()));
		assertFalse(sidebar.card.joinOpen);
		assertTrue("the one left is a press away", sidebar.pairing.knownCodes().contains("ABC234"));
	}

	/** A friend reads it in the game's chat and types it, in any case, with or without the gap. */
	@Test
	public void aCodeTypedFromTheGamesChatJoins() throws Exception
	{
		sidebar.draw();
		sidebar.box().setText("k7pq 2m3x");
		sidebar.answer(200, JOINED);
		sidebar.press("join.button");
		sidebar.waitFor(() -> "KQX482".equals(sidebar.pairing.code()));
		assertEquals("{\"chatCode\":\"K7PQ2M3X\"}", sidebar.asked().toString());
		assertEquals("Sunday raids", sidebar.pairing.name("KQX482"));
		assertEquals("what was typed is what is joined, whatever is on the clipboard", 0, sidebar.looked);
	}

	/** The map's sentence, under the box it is about, with what was typed still in it to put right. */
	@Test
	public void aCodeThatRanOutIsSaidUnderTheBox() throws Exception
	{
		String over = "That code is wrong or has run out. It works for 10 minutes, so ask for a new one.";
		sidebar.draw();
		sidebar.box().setText("K7PQ 2M3X");
		sidebar.answer(403, "{\"reason\":\"chat_code\",\"error\":\"" + over + "\"}");
		sidebar.press("join.button");
		sidebar.waitFor(() -> sidebar.words().contains(over));
		assertEquals("K7PQ 2M3X", sidebar.box().getText());
		assertEquals("", sidebar.pairing.code());
	}

	/** Six legal characters can spell a word, so a group's code alone waits for a second press. */
	@Test
	public void aCopiedGroupCodeIsPutInTheBoxAndWaits() throws Exception
	{
		sidebar.clipboard = " THANKS ";
		sidebar.press("join.button");
		assertEquals("THANKS", sidebar.box().getText());
		assertTrue(sidebar.words().toString(), sidebar.words().contains("This is the code you copied. Press Join to use it."));
		assertEquals("", sidebar.pairing.code());
		sidebar.press("join.button");
		assertEquals("THANKS", sidebar.pairing.code());
		assertTrue("a group's code is kept as it is, and the map is asked nothing", sidebar.sent.isEmpty());
	}

	@Test
	public void whatIsNoInviteIsSaidAndNeverPutInTheBox() throws Exception
	{
		for (String copied : new String[] {null, "   ", "see you at the GE at 8", "STRENGTH"})
		{
			sidebar.clipboard = copied;
			sidebar.press("join.button");
			assertEquals(copied, "", sidebar.box().getText());
			assertTrue(sidebar.words().toString(), sidebar.words().contains("Paste an invite, or type a code first."));
		}
		sidebar.box().setText("hello");
		sidebar.press("join.button");
		assertTrue(sidebar.words().toString(), sidebar.words().contains("That isn't an invite or a code. Ask a friend in the group for one."));
		assertTrue(sidebar.sent.isEmpty());
	}

	/** Enter is Join for what was typed. Only the button, which says so on hover, reads the clipboard. */
	@Test
	public void enterInAnEmptyBoxReadsNothing() throws Exception
	{
		sidebar.clipboard = INVITE;
		sidebar.draw();
		sidebar.box().postActionEvent();
		assertEquals(0, sidebar.looked);
		assertTrue(sidebar.sent.isEmpty());

		sidebar.box().setText("K7PQ2M3X");
		sidebar.answer(200, JOINED);
		sidebar.box().postActionEvent();
		sidebar.waitFor(() -> "KQX482".equals(sidebar.pairing.code()));
	}

	/** Invite friends leaves the player's own invite on the clipboard, where the next press of Join finds it. */
	@Test
	public void thePlayersOwnInviteIsNotSpent() throws Exception
	{
		sidebar.in("KQX482", "Sunday raids");
		sidebar.clipboard = INVITE;
		sidebar.card.joinOpen = true;
		sidebar.press("join.button");
		assertTrue(sidebar.words().toString(), sidebar.words().contains("That invite is for the group you're in now."));
		assertTrue(sidebar.sent.isEmpty());
	}
}
