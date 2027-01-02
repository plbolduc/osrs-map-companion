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

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import javax.swing.JButton;
import javax.swing.SwingUtilities;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * The one list of ways into a group: the groups the player is in already, each with Switch, and the
 * ways into another, each with Join.
 *
 * <p>It was a menu under Switch ▾ with a code beside every name, a field the menu's last row opened,
 * and two buttons of the clan's own. Asked what the code was for, and what Switch did that Join did
 * not, neither had an answer on the screen.
 */
public class OneListTest
{
	private static final String INVITE = "{\"url\":\"https://osrs-map.com/map?join=ABC234&i=K7PQ2M3XABCDEFGH&task=companion\","
		+ "\"chatCode\":\"K7PQ2M3X\",\"chatCodeMs\":600000}";

	private TestConnect sidebar;

	@Before
	public void fresh()
	{
		sidebar = new TestConnect();
	}

	/** Every way in is a line of the one card, each with what it is beside its press. */
	/** The friends are last: their list opens under their line, and with the box under it every opening pushed the box down. */
	@Test
	public void theBoxIsOverTheFriends() throws Exception
	{
		String panel = Files.readString(Paths.get("src/main/java/com/pbolduc/mapcompanion/MapCompanionPanel.java"));
		assertTrue(panel, panel.contains("connectCard.ways.add(clanCard.line, 0);"));
		assertTrue(panel, panel.contains("connectCard.ways.add(friendCard.line);"));
	}

	@Test
	public void beforeAGroupItIsTheStatusCards()
	{
		sidebar.draw();
		List<String> words = sidebar.words();
		words.removeIf(String::isEmpty);
		assertEquals("one short line, and the ways in", List.of("●", "Not connected", "Your group sees where you are.", "Your own group", "Alone, or invite friends", "Connect", "Join"), words);
	}

	/** A player who left one group may still be remembered in others, and goes back with one press. */
	@Test
	public void theGroupsRememberedAreThereBeforeOneIsJoinedAgain() throws Exception
	{
		sidebar.in("KQX482", "Sunday raids");
		sidebar.in("ABC234", "Bob's group");
		sidebar.pairing.drop();
		sidebar.draw();
		List<String> words = sidebar.words();
		assertEquals(List.of("Your groups", "Sunday raids", "Switch", "Your own group"),
			words.subList(words.indexOf("Your groups"), words.indexOf("Your groups") + 4));
		sidebar.press("join.switch");
		assertEquals("KQX482", sidebar.pairing.code());
	}

	@Test
	public void inAGroupItIsFoldedUnderItsButton() throws Exception
	{
		sidebar.in("KQX482", "Sunday raids");
		sidebar.in("ABC234", "Bob's group");
		sidebar.draw();
		List<String> folded = sidebar.words();
		assertEquals(folded.toString(), List.of("Open the map", "Invite friends", "Join or switch ▾"), folded.subList(folded.indexOf("Open the map"), folded.size()));
		assertFalse(sidebar.shown(sidebar.box()));
		assertFalse("Connect is for a player with no group", sidebar.shown(sidebar.named("companion.connect")));

		sidebar.press("group.switch");
		List<String> words = sidebar.words();
		assertEquals("the group in use is not one to go to", List.of("Join or switch ▴", "Your other groups", "Sunday raids", "Switch",
			"Join"), words.subList(words.indexOf("Join or switch ▴"), words.size()));
		assertTrue(sidebar.card.groupActions.isAncestorOf(sidebar.box()));

		sidebar.press("group.switch");
		assertFalse(sidebar.shown(sidebar.box()));
	}

	/** Switch asks nobody: this RuneLite is in that group already. The list folds, as a menu did. */
	@Test
	public void switchGoesThereAndAsksNobody() throws Exception
	{
		sidebar.in("KQX482", "Sunday raids");
		sidebar.in("ABC234", "Bob's group");
		sidebar.press("group.switch");
		sidebar.press("join.switch");
		assertEquals("KQX482", sidebar.pairing.code());
		assertFalse(sidebar.card.joinOpen);
		assertTrue(sidebar.sent.isEmpty());
		sidebar.press("group.switch");
		assertTrue("and the one left is the one to go back to", sidebar.words().contains("Bob's group"));
	}

	@Test
	public void withNoOtherGroupThereIsNoHeadingForThem() throws Exception
	{
		sidebar.in("ABC234", "Bob's group");
		sidebar.press("group.switch");
		assertFalse(sidebar.words().contains("Your other groups"));
		assertTrue(sidebar.shown(sidebar.box()));
	}

	/** Two groups of one name are told apart by the code nobody else is shown. */
	@Test
	public void onlyTwoGroupsOfOneNameShowTheirCodes() throws Exception
	{
		sidebar.in("KQX482", "Our group");
		sidebar.in("MNP567", "Sunday raids");
		sidebar.in("ABC234", "Our group");
		sidebar.press("group.switch");
		assertTrue(sidebar.words().toString(), sidebar.words().contains("Our group · KQX 482"));
		assertTrue(sidebar.words().toString(), sidebar.words().contains("Sunday raids"));
	}

	/** Once a second it is drawn again, and a line replaced then would lose the press already on it. */
	@Test
	public void aLineIsReplacedOnlyWhenAGroupChanged() throws Exception
	{
		sidebar.in("KQX482", "Sunday raids");
		sidebar.in("ABC234", "Bob's group");
		sidebar.draw();
		Object before = sidebar.named("join.switch");
		sidebar.draw();
		assertTrue(before == sidebar.named("join.switch"));
		sidebar.pairing.rememberName("KQX482", "Monday raids");
		sidebar.draw();
		assertFalse(before == sidebar.named("join.switch"));
	}

	/** Under a friend's line it read as being about the friend's group. It is in Settings: {@code SettingsGroupTest}. */
	@Test
	public void renameIsNotInTheList() throws Exception
	{
		sidebar.in("ABC234", "Bob's group");
		sidebar.plugin.noteGroupOwner(sidebar.pairing.serverUrl(), "ABC234", true);
		sidebar.press("group.switch");
		assertFalse(sidebar.words().toString(), sidebar.words().stream().anyMatch(words -> words.startsWith("Rename")));
		assertTrue(sidebar.card.mayRename());
	}

	/**
	 * The link for Discord goes on the clipboard, and the code for the game's chat is drawn to be typed,
	 * with how long it still works. It goes when that is over, and with the group it is for.
	 */
	@Test
	public void copyInviteShowsACodeForTheGame() throws Exception
	{
		sidebar.in("KQX482", "Sunday raids");
		sidebar.in("ABC234", "Bob's group");
		sidebar.answer(201, INVITE);
		sidebar.press("group.copy");
		sidebar.waitFor(() -> !sidebar.copied.isEmpty());
		assertEquals(List.of("Join my group on the OSRS map: get OSRS Map Companion from RuneLite's Plugin Hub and paste this in it, or open "
			+ "https://osrs-map.com/map?join=ABC234&i=K7PQ2M3XABCDEFGH&task=companion"), sidebar.copied);
		List<String> words = sidebar.words();
		int at = words.indexOf("Invite copied. Send it to a friend.");
		assertEquals(words.toString(), List.of("Or tell them this code:", "K7PQ 2M3X", "Works for 10 minutes", "Done"), words.subList(at + 1, at + 5));
		assertFalse("said once", sidebar.shown(sidebar.named("group.message")));

		long now = System.currentTimeMillis();
		sidebar.draw(now + 8 * 60_000L + 30_000L);
		assertTrue(sidebar.words().toString(), sidebar.words().contains("Works for 2 minutes"));
		sidebar.draw(now + 9 * 60_000L + 30_000L);
		assertTrue(sidebar.words().toString(), sidebar.words().contains("Works for 1 minute"));
		sidebar.draw(now + 11 * 60_000L);
		assertFalse("a code that has run out is not one to type", sidebar.shown(sidebar.named("group.chatCode")));

		sidebar.draw();
		assertTrue(sidebar.shown(sidebar.named("group.chatCode")));
		sidebar.press("group.switch");
		sidebar.press("join.switch");
		sidebar.answer(201, INVITE.replace("K7PQ2M3X\"", "ABCD2345\""));
		sidebar.press("group.copy");
		sidebar.waitFor(() -> sidebar.copied.size() == 2);
		assertTrue("nor is one group's code the next one's", sidebar.words().contains("ABCD 2345"));
	}

	/** A code to give away over a box to type one in read as one thing, so one of the two is in sight at a time. */
	@Test
	public void theInviteAndTheListAreNeverOpenTogether() throws Exception
	{
		sidebar.in("ABC234", "Bob's group");
		sidebar.press("group.switch");
		sidebar.answer(201, INVITE);
		sidebar.press("group.copy");
		sidebar.waitFor(() -> !sidebar.copied.isEmpty());
		assertTrue(sidebar.words().toString(), sidebar.words().contains("K7PQ 2M3X"));
		assertFalse("the list folds", sidebar.shown(sidebar.box()));

		sidebar.press("group.switch");
		assertTrue(sidebar.shown(sidebar.box()));
		assertFalse("and the invite goes", sidebar.shown(sidebar.named("group.chatCode")));
		sidebar.press("group.switch");
		assertFalse("and is not what folding the list brings", sidebar.shown(sidebar.named("group.chatCode")));
	}

	/** Done puts the card away and nothing else: the code still works, so the next press shows and copies the same one. */
	@Test
	public void doneHidesACodeThatStillWorks() throws Exception
	{
		sidebar.in("ABC234", "Bob's group");
		sidebar.answer(201, INVITE);
		sidebar.press("group.copy");
		sidebar.waitFor(() -> !sidebar.copied.isEmpty());
		sidebar.press("group.inviteDone");
		assertFalse(sidebar.shown(sidebar.named("group.chatCode")));
		assertFalse(sidebar.shown(sidebar.box()));

		sidebar.press("group.copy");
		assertTrue(sidebar.words().toString(), sidebar.words().contains("K7PQ 2M3X"));
		assertEquals("the same invite again", List.of(sidebar.copied.get(0), sidebar.copied.get(0)), sidebar.copied);
		assertEquals("and the map is not asked for another", 1, sidebar.sent.size());
	}

	/** With the clipboard held by another program there is still a code to tell, and the card does not say that the link was copied. */
	@Test
	public void aClipboardThatRefusesLeavesTheCode() throws Exception
	{
		sidebar.in("ABC234", "Bob's group");
		sidebar.card.copy = text ->
		{
			throw new IllegalStateException("held");
		};
		sidebar.answer(201, INVITE);
		sidebar.press("group.copy");
		sidebar.waitFor(() -> sidebar.words().contains("Couldn't put the invite on the clipboard."));
		assertTrue(sidebar.words().toString(), sidebar.words().contains("K7PQ 2M3X"));
		assertFalse(sidebar.words().contains("Invite copied. Send it to a friend."));
	}

	/** A map that makes none, one with no room, and one this build does not understand: the link, and nothing beside it. */
	@Test
	public void withNoCodeCopyInviteIsTheLinkAlone() throws Exception
	{
		sidebar.in("ABC234", "Bob's group");
		for (String extra : new String[] {"", ",\"chatCode\":\"K7PQ2M3X\"", ",\"chatCode\":\"<b>hi</b>\",\"chatCodeMs\":600000"})
		{
			sidebar.answer(201, "{\"url\":\"https://osrs-map.com/map?join=ABC234&i=K7PQ2M3XABCDEFGH&task=companion\"" + extra + "}");
			sidebar.copied.clear();
			sidebar.press("group.copy");
			sidebar.waitFor(() -> !sidebar.copied.isEmpty());
			assertFalse(extra, sidebar.shown(sidebar.named("group.chatCode")));
		}
	}

	/** Two friends' groups both read "Our group" in one list, so a group starts as its maker's. */
	@Test
	public void connectCallsTheGroupAfterWhoMadeIt() throws Exception
	{
		sidebar.card.player = () -> "Bob";
		sidebar.answer(201, "{\"code\":\"ABC234\",\"name\":\"Bob's group\",\"runeliteCode\":\"ABC234-K7PQ2M3X\"}");
		sidebar.press("companion.connect");
		sidebar.waitFor(() -> "ABC234".equals(sidebar.pairing.code()));
		assertEquals("{\"name\":\"Bob's group\"}", sidebar.asked().toString());
		assertTrue(sidebar.words().contains("Bob's group"));
		assertFalse("named already, so the card offers nothing", sidebar.shown(sidebar.named("companion.rename")));
	}

	/** The longest name the game allows, in a group's twenty-four characters. */
	@Test
	public void everyCharactersGroupFitsTheMapsLimit()
	{
		assertTrue(MapCompanionPanel.phrase("connect.groupOf", "WWWWWWWWWWWW").length() <= Pairing.MAX_GROUP_NAME);
	}

	/** On the login screen there is nobody to name it after: the first character to log in, once the map says they run it. */
	@Test
	public void aGroupMadeOnTheLoginScreenIsNamedAtTheFirstLogin() throws Exception
	{
		madeWithNobodyLoggedIn();
		sidebar.loggedIn = true;
		sidebar.card.player = () -> "Bob";
		SwingUtilities.invokeAndWait(sidebar::draw);
		assertEquals("not before the map has let them in", 1, sidebar.sent.size());

		sidebar.pairing.rememberSecret(sidebar.pairing.serverUrl(), "ABC234", sidebar.identity.id(), TestConnect.SECRET);
		sidebar.plugin.noteGroupOwner(sidebar.pairing.serverUrl(), "ABC234", true);
		sidebar.answer(200, "{\"code\":\"ABC234\",\"name\":\"Bob's group\"}");
		SwingUtilities.invokeAndWait(sidebar::draw);
		sidebar.waitFor(() -> "Bob's group".equals(sidebar.pairing.name("ABC234")));
		assertEquals("PATCH", sidebar.sent.get(1).method());
		SwingUtilities.invokeAndWait(sidebar::draw);
		assertEquals("once", 2, sidebar.sent.size());
	}

	@Test
	public void aNameSomebodyGaveItFirstIsKept() throws Exception
	{
		madeWithNobodyLoggedIn();
		sidebar.pairing.rememberSecret(sidebar.pairing.serverUrl(), "ABC234", sidebar.identity.id(), TestConnect.SECRET);
		sidebar.plugin.noteGroupOwner(sidebar.pairing.serverUrl(), "ABC234", true);
		sidebar.pairing.rememberName("ABC234", "Sunday raids");
		sidebar.loggedIn = true;
		sidebar.card.player = () -> "Bob";
		SwingUtilities.invokeAndWait(sidebar::draw);
		assertEquals(1, sidebar.sent.size());
	}

	private void madeWithNobodyLoggedIn() throws Exception
	{
		sidebar.loggedIn = false;
		sidebar.answer(201, "{\"code\":\"ABC234\",\"name\":\"Our group\",\"runeliteCode\":\"ABC234-K7PQ2M3X\"}");
		sidebar.press("companion.connect");
		sidebar.waitFor(() -> "ABC234".equals(sidebar.pairing.code()));
		assertEquals("{}", sidebar.asked().toString());
	}

	/** An invite in the box is joined by the orange button too, and a friend's code from the game is as plainly meant. */
	@Test
	public void connectJoinsACodeFromTheGameInTheBox() throws Exception
	{
		sidebar.draw();
		sidebar.box().setText("K7PQ 2M3X");
		sidebar.draw();
		assertEquals("Join the group in the box", ((JButton) sidebar.named("companion.connect")).getToolTipText());
		sidebar.answer(200, "{\"code\":\"ABC234\",\"name\":\"Bob's group\"}");
		sidebar.press("companion.connect");
		sidebar.waitFor(() -> "ABC234".equals(sidebar.pairing.code()));
		assertEquals("{\"chatCode\":\"K7PQ2M3X\"}", sidebar.asked().toString());
		assertNull("the map let this RuneLite in without a ticket", sidebar.pairing.suffix());
	}
}
