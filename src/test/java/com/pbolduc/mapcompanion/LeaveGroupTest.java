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

import java.util.Collections;
import java.util.List;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Leave group leaves the group it is pressed in, and no other.
 *
 * <p>It used to take the player out of every group at once. Nobody noticed while a player had one; with a
 * friend's, a clan's and their own, leaving one of them has to keep the other two a press away.
 */
public class LeaveGroupTest
{
	@Test
	public void theOtherGroupsStayAndStillKnowThePlayer() throws Exception
	{
		TestSidebar sidebar = new TestSidebar();
		Pairing pairing = sidebar.pairing;
		String me = sidebar.identity.id();
		pairing.rememberName("ABC234", "Iron buddies");
		assertTrue(pairing.connect(JoinCode.parse("DEF567"), () -> true));
		pairing.rememberSecret(pairing.serverUrl(), "DEF567", me, TestSidebar.SECRET);

		List<Pairing.Signed> told = leave(sidebar);

		assertEquals("", pairing.code());
		assertEquals("only the map of the group left is told", 1, told.size());
		assertEquals("DEF567", told.get(0).code);
		assertEquals(Collections.singletonList("ABC234"), pairing.knownCodes());
		assertEquals("Iron buddies", pairing.name("ABC234"));
		assertEquals("another group knows the player by this id", me, sidebar.identity.id());

		/* One press of Switch, and the map takes it: no new invite. */
		assertTrue(pairing.connect(JoinCode.parse("ABC234"), () -> true));
		assertEquals(TestSidebar.SECRET, pairing.signed(me).secret);
	}

	/** With no group left nothing links the next one to who left, which is what the id being random is for. */
	@Test
	public void leavingTheLastGroupForgetsWhoThePlayerWas() throws Exception
	{
		TestSidebar sidebar = new TestSidebar();
		String me = sidebar.identity.id(), installation = sidebar.identity.installationKey();

		assertEquals(1, leave(sidebar).size());

		assertTrue(sidebar.pairing.knownCodes().isEmpty());
		assertNotEquals(me, sidebar.identity.id());
		assertNotEquals(installation, sidebar.identity.installationKey());
		assertNull(sidebar.pairing.signed(me));
	}

	/** The other group is there to press straight after, by its name. */
	@Test
	public void theListOffersTheOtherGroupAfterwards() throws Exception
	{
		TestConnect sidebar = new TestConnect();
		sidebar.in("ABC234", "Iron buddies");
		sidebar.in("DEF567", "Sunday raids");
		sidebar.pairing.leave();
		SwingUtilities.invokeAndWait(sidebar::draw);
		assertTrue(SidebarWords.words(sidebar.card).toString(), SidebarWords.words(sidebar.card).contains("Iron buddies"));
		assertTrue(sidebar.shown(sidebar.named("join.switch")));
		sidebar.press("join.switch");
		assertEquals("ABC234", sidebar.pairing.code());
		assertTrue(sidebar.pairing.hasServerConsent());
	}

	private static List<Pairing.Signed> leave(TestSidebar sidebar)
	{
		List<Pairing.Signed> told = new java.util.ArrayList<>();
		sidebar.injector.getInstance(SettingsPage.Actions.class).leave().forEach(told::add);
		return told;
	}
}
