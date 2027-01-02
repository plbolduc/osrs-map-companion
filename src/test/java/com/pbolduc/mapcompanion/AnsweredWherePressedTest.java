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

import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.ui.ColorScheme;
import okhttp3.OkHttpClient;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * Each of the group's presses is answered under itself, and the list a button opens opens under it.
 *
 * <p>One line above the tabs answered all of them: Invite friends and the menu at the foot of Group were
 * answered against the tab strip, out of sight once the tab had scrolled, and Join another group…
 * opened its field there too, with nothing over it. An invite is now answered under Invite friends
 * and Join or switch ▾, a rename under the press of it, in Settings or in the status card, and the list
 * sits under the same row. Before a group, and while the map refuses one, it is in the status card, where
 * nothing else offers a way in.
 */
public class AnsweredWherePressedTest
{
	private final HarnessStore store = new HarnessStore();
	private final HarnessConfig config = new HarnessConfig(store, MapCompanionConfig.DEFAULT_MAP_URL);
	private final Pairing pairing = new Pairing(store, new Gson());
	private final MemberIdentity identity = new MemberIdentity(store);
	private final ConnectCard card = new ConnectCard(new JPanel(), config, new MapCompanionPlugin(), identity, pairing,
		new RelayClient(new OkHttpClient(), new Gson()), new DirectiveStream(new OkHttpClient(), new Gson(), (action, delay) -> null),
		new ConnectClient(new OkHttpClient(), new Gson()),
		() -> { }, open -> { }, () -> MapCompanionConfig.DEFAULT_MAP_URL);
	private GroupPanel groupPanel;

	@Test
	public void joinOrSwitchOpensTheListUnderTheGroupsButtons()
	{
		assertTrue(pairing.connect(JoinCode.parse("ABC234"), () -> true));
		draw();
		assertFalse("folded in a group", shown(named("join.field")));

		((AbstractButton) named("group.switch")).doClick();
		draw();
		Component field = named("join.field");
		assertTrue("under Invite friends and Join or switch ▾", card.groupActions.isAncestorOf(field));
		assertTrue(shown(field));

		((AbstractButton) named("group.switch")).doClick();
		draw();
		assertFalse(shown(named("join.field")));

		pairing.leave();
		draw();
		assertFalse("in the status card again once there is no group", card.groupActions.isAncestorOf(field));
		assertTrue(shown(field));
	}

	@Test
	public void beforeAGroupTheFieldIsInTheStatusCard()
	{
		draw();
		Component field = named("join.field");
		assertTrue(shown(field));
		assertFalse(card.groupActions.isAncestorOf(field));
		assertTrue("one card with every way in", named("companion.sharing").getParent().isAncestorOf(field));
		assertFalse("and no large button over it", shown(named("companion.orange")));
	}

	/**
	 * Under "Not connected" there is one short line, true of every way in. RuneLite says at the install that the
	 * map is sent the player's position and progress; the line says that a group sees them, and its tooltip each
	 * part, with the server's name. A group kept from an older version that shared less waits with more words.
	 */
	@Test
	public void theLineOverConnectHasTheRestInItsTooltip()
	{
		draw();
		JLabel line = (JLabel) named("companion.sharing");
		assertTrue(shown(line));
		assertEquals("Your group sees where you are.", plain(line.getText()));
		assertEquals("small print", ColorScheme.LIGHT_GRAY_COLOR, line.getForeground());
		assertNull(((JButton) named("companion.connect")).getToolTipText());
		String tip = plain(line.getToolTipText());
		for (String said : new String[]{"your dot, training, death spot", "name, levels, quests, tasks, timers", "kills, drops and levels",
			MapCompanionConfig.FEED_KEPT, "it keeps a connection to osrs-map.com open", "your member id and its key"})
		{
			assertTrue(said, tip.contains(said));
		}

		store.put(MapCompanionConfig.KEY_RELAY_URL, "https://map.example.org");
		draw();
		assertTrue("another map is named as itself", plain(line.getToolTipText()).contains("it keeps a connection to map.example.org open"));
		store.put(MapCompanionConfig.KEY_RELAY_URL, MapCompanionConfig.DEFAULT_MAP_URL);

		assertTrue(pairing.connect(JoinCode.parse("ABC234"), () -> true));
		store.unset(Pairing.KEY_SERVER_CONSENT);
		draw();
		assertEquals("Your group sees your location and progress.", plain(line.getText()));
		assertEquals("Press Connect", ConnectCard.statusWords(true, false, false, null, Health.WAITING, "", null));
	}

	/** The button in Settings answers under itself; the card's link in the card. */
	@Test
	public void aRenameIsAnsweredWhereItWasPressed()
	{
		/* No secret yet, so the press stops at its first sentence and opens no dialog. */
		assertTrue(pairing.connect(JoinCode.parse("ABC234"), () -> true));
		draw();

		card.renameGroup(card.renamed);
		draw();
		assertEquals("Log in once while connected, then rename the group.", plain(card.renamed.getText()));
		assertTrue(card.renamed.isVisible());
		assertFalse("and nowhere else", shown(named("companion.cardMessage")) || shown(named("group.message")));

		((AbstractButton) named("companion.rename")).doClick();
		draw();
		JLabel link = labelOutside(card.groupActions, "Log in once while connected, then rename the group.");
		assertTrue("in the status card, beside the link", shown(link));
		assertEquals("companion.cardMessage", link.getName());
	}

	/**
	 * Before the first login there is no secret to ask the map for a link with, so Open the map opens
	 * the plain map, whose page is for strangers. It still opens, and the card says what makes the next
	 * press open the group, as Rename does. Logged in, a missing secret is a legacy group's, which
	 * never gets one, and nothing is said. The browser is never started: the press hands its link to
	 * the list instead.
	 */
	@Test
	public void openTheMapBeforeTheFirstLoginSaysToLogInOnce()
	{
		List<String> opened = new ArrayList<>();
		card.browse = opened::add;
		assertTrue(pairing.connect(JoinCode.parse("ABC234"), () -> true));
		draw();
		JButton orange = (JButton) named("companion.orange");
		orange.doClick();
		assertEquals(1, opened.size());
		assertFalse("logged in, nothing to say", shown(named("companion.cardMessage")));

		card.refreshButtons(true, true, false, pairing.knownCodes(), System.currentTimeMillis());
		orange.doClick();
		assertEquals("the map opens as ever", Arrays.asList(MapCompanionConfig.DEFAULT_MAP_URL + "/map?task=companion",
			MapCompanionConfig.DEFAULT_MAP_URL + "/map?task=companion"), opened);
		JLabel line = labelOutside(card.groupActions, "Log in once while connected, then Open the map opens your group.");
		assertTrue("in the status card, over the button", shown(line));
		assertEquals("companion.cardMessage", line.getName());
		assertEquals(MapCompanionPanel.REFUSED, line.getForeground());
	}

	/** A line about one group is not news under the next. */
	@Test
	public void aGroupsAnswerGoesWithTheGroup()
	{
		assertTrue(pairing.connect(JoinCode.parse("ABC234"), () -> true));
		card.refuseUnderGroup(ConnectCard.INVITE_FAILED);
		card.renameGroup(card.renamed);
		draw();
		assertTrue(shown(named("group.message")) && card.renamed.isVisible());

		assertTrue(pairing.connect(JoinCode.parse("DEF567"), () -> true));
		draw();
		assertFalse(shown(named("group.message")) || card.renamed.isVisible());
	}

	/**
	 * "Invite copied. It expires in 7 days.", "Renamed to Sunday raids." and "Left the group." stayed
	 * on their lines until the next press, long after they were news. A confirmation is said for the
	 * ten seconds a run's "Run ended." is, then gives its line back; a refusal stays, since it still
	 * asks something of the player.
	 */
	@Test
	public void aConfirmationGoesAfterTenSecondsAndARefusalStays()
	{
		long now = System.currentTimeMillis();
		card.confirm("Left the group.");
		draw(now);
		JLabel left = label("Left the group.");
		assertTrue(shown(left));
		draw(now + FarmRunClient.Said.CONFIRMATION_MS + 1_000L);
		assertFalse(shown(left));

		assertTrue(pairing.connect(JoinCode.parse("ABC234"), () -> true));
		card.confirmUnderGroup("Invite copied. It expires in 7 days.");
		draw(now + 9_000L);
		assertTrue("news for a moment", shown(named("group.message")));
		draw(now + FarmRunClient.Said.CONFIRMATION_MS + 1_000L);
		assertFalse(shown(named("group.message")));

		card.refuseUnderGroup(ConnectCard.INVITE_FAILED);
		draw(now + 60_000L);
		assertTrue("a refusal is still said a minute on", shown(named("group.message")));
	}

	/**
	 * Every line under a group's press was one grey, so "Paste a friend's invite…" read as "This is the
	 * code you copied. Press Join to use it." does. A press that did not happen is in the refusal
	 * pink; a step on the way and a press that worked keep the line's grey.
	 */
	@Test
	public void aRefusalIsPinkAndAStepOrAConfirmationIsGrey()
	{
		/* Never the clipboard of whoever runs the tests. */
		card.clipboard = () -> null;
		draw();
		((AbstractButton) named("join.button")).doClick();
		draw();
		assertEquals(MapCompanionPanel.REFUSED, label("Paste an invite, or type a code first.").getForeground());
		card.say("This is the code you copied. Press Join to use it.");
		draw();
		assertEquals(ColorScheme.LIGHT_GRAY_COLOR, label("This is the code you copied. Press Join to use it.").getForeground());

		assertTrue(pairing.connect(JoinCode.parse("ABC234"), () -> true));
		card.renameGroup(card.renamed);
		draw();
		assertEquals(MapCompanionPanel.REFUSED, card.renamed.getForeground());
		card.confirmUnderGroup("Invite copied.");
		draw();
		assertEquals(ColorScheme.LIGHT_GRAY_COLOR, label("Invite copied.").getForeground());
	}

	/**
	 * An invite is asked for as a member, and a member is a character: at the login screen Invite friends
	 * waits for one, where it answered a press with "Log in to a character to copy an invite.". Join or
	 * switch ▾ acts as the player, and stays.
	 */
	@Test
	public void atTheLoginScreenCopyInviteWaitsAndSwitchStays()
	{
		assertTrue(pairing.connect(JoinCode.parse("ABC234"), () -> true));
		draw();
		assertTrue(card.copyInviteButton.isEnabled());
		assertNull("a button that can be pressed needs no reason", card.copyInviteButton.getToolTipText());
		card.refreshButtons(true, true, false, pairing.knownCodes(), System.currentTimeMillis());
		assertFalse(card.copyInviteButton.isEnabled());
		assertEquals("greyed, it says why on hover: the words were only inside the press it no longer takes",
			"Log in to a character to invite friends.", card.copyInviteButton.getToolTipText());
		assertTrue(labelled(card.groupActions, "Join or switch ▾").isEnabled());
		card.refreshButtons(true, true, true, pairing.knownCodes(), System.currentTimeMillis());
		assertNull(card.copyInviteButton.getToolTipText());
	}

	/** The first button reading these words. */
	private static AbstractButton labelled(Component component, String words)
	{
		if (component instanceof AbstractButton && words.equals(((AbstractButton) component).getText()))
		{
			return (AbstractButton) component;
		}
		if (component instanceof Container)
		{
			for (Component child : ((Container) component).getComponents())
			{
				AbstractButton found = labelled(child, words);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
	}

	/**
	 * An address typed without its scheme is the map meant, not a mistake: https for a map anywhere,
	 * http for one on this machine, and nothing else the address rule refuses is let through. Asked of
	 * normalizeServer itself, which every request's address goes through, so the completion cannot
	 * exist in a helper nothing calls.
	 */
	@Test
	public void anAddressTypedWithoutItsSchemeIsCompleted()
	{
		assertEquals("https://osrs-map.com", Pairing.normalizeServer(" osrs-map.com "));
		assertEquals("https://example.test/map", Pairing.normalizeServer("example.test/map/"));
		assertEquals("http://localhost:3000", Pairing.normalizeServer("localhost:3000"));
		assertEquals("http://127.0.0.1:3000", Pairing.normalizeServer("127.0.0.1:3000"));
		assertEquals("http://localhost:3000", Pairing.normalizeServer("http://localhost:3000"));
		assertNull("a scheme of its own is judged as it is", Pairing.normalizeServer("http://example.test"));
		assertNull(Pairing.normalizeServer("file:///tmp/map"));
		assertNull(Pairing.normalizeServer("example.test?key=value"));
		assertEquals("empty is still the default map", MapCompanionConfig.DEFAULT_MAP_URL,
			Pairing.normalizeServer(""));
	}

	/** The sidebar's own order: the Group tab, then the status card, then the buttons under it. */
	private void draw()
	{
		draw(System.currentTimeMillis());
	}

	/** The same, as of {@code atMs}. */
	private void draw(long atMs)
	{
		boolean paired = !pairing.code().isEmpty();
		boolean ready = paired && pairing.hasServerConsent();
		if (groupPanel == null)
		{
			DestinationState destinations = new DestinationState(new Gson());
			GroupState group = new GroupState(destinations);
			ClientThread now = new ClientThread()
			{
				@Override
				public void invokeLater(Runnable r)
				{
					r.run();
				}
			};
			RoutePress press = new RoutePress(new OkHttpClient(), new Gson(), MeetupClientTest.game(false), now, pairing,
				identity, new DestinationRoute(), destinations, new DestinationMarker(null, null, null, null, null)
				{
					@Override
					void sync()
					{
					}
				});
			MeetupClient meetups = new MeetupClient(new OkHttpClient(), new Gson(), MeetupClientTest.game(false), now,
				pairing, identity, destinations, group, link -> { });
			groupPanel = new GroupPanel(destinations, group, press, meetups, new GameSprites(null, null, null));
		}
		groupPanel.refresh(ready, atMs);
		card.refreshStatus(Health.LIVE, pairing.code(), paired, ready);
		card.refreshButtons(paired, ready, true, pairing.knownCodes(), atMs);
	}

	/** The first label reading these words, in the card above the tabs or in the Group tab's foot. */
	private JLabel label(String words)
	{
		JLabel found = find(card, words, null);
		found = found != null ? found : find(card.groupActions, words, null);
		assertTrue("no label reads " + words, found != null);
		return found;
	}

	/** The same, in the card above the tabs only. */
	private JLabel labelOutside(Container outside, String words)
	{
		JLabel found = find(card, words, outside);
		assertTrue("no label outside reads " + words, found != null);
		return found;
	}

	/** By name, in the card above the tabs or in the Group tab's foot, which the sidebar places apart. */
	private Component named(String name)
	{
		Component found = named(card, name);
		return found != null ? found : named(card.groupActions, name);
	}

	private static JLabel find(Component component, String words, Container outside)
	{
		if (component == outside)
		{
			return null;
		}
		if (component instanceof JLabel && words.equals(plain(((JLabel) component).getText())))
		{
			return (JLabel) component;
		}
		if (component instanceof Container)
		{
			for (Component child : ((Container) component).getComponents())
			{
				JLabel found = find(child, words, outside);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
	}

	private static String plain(String html)
	{
		return html == null ? "" : html.replaceAll("<[^>]+>", "").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">");
	}

	private static Component named(Component component, String name)
	{
		if (name.equals(component.getName()))
		{
			return component;
		}
		if (component instanceof Container)
		{
			for (Component child : ((Container) component).getComponents())
			{
				Component found = named(child, name);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
	}

	/** Whether nothing between this and the card, or the Group tab's foot, is hidden. */
	private boolean shown(Component component)
	{
		if (component == null)
		{
			return false;
		}
		for (Component at = component; at != null; at = at.getParent())
		{
			if (!at.isVisible())
			{
				return false;
			}
			if (at == card || at == card.groupActions)
			{
				return true;
			}
		}
		return true;
	}
}
