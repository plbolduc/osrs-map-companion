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
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.ui.ColorScheme;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * A group the map refuses, on the status card: a few words in the refusal pink beside a red dot,
 * and the invite field under the card with what to put in it, for as long as the map holds to it.
 *
 * <p>The card reads the refusal the relay keeps ({@link RelayClient#getRefused}) rather than its
 * sentence, which ages out every five minutes for one retry. The connection's own health in that
 * retry can be green, which is how the group's name came back between two refusals, and why these
 * draw the card with a healthy connection under a refusal.
 */
public class RefusedGroupTest
{
	private static final MediaType JSON = MediaType.get("application/json");
	private static final String SECRET = "K7PQ2M3XABCDEFGHJKMNPQRSTVWXYZ23";
	private static final Color PINK = new Color(239, 150, 150);

	private final HarnessStore store = new HarnessStore();
	private final HarnessConfig config = new HarnessConfig(store, MapCompanionConfig.DEFAULT_MAP_URL);
	private final Pairing pairing = new Pairing(store, new Gson());
	private final MemberIdentity identity = new MemberIdentity(store);
	private final RelayClient relay = new RelayClient(new OkHttpClient(), new Gson());
	/** What Connect asks the map, answered here with a new group: nothing leaves the test. */
	private final CompletableFuture<Request> connect = new CompletableFuture<>();
	private final OkHttpClient map = new OkHttpClient.Builder().addInterceptor(chain ->
	{
		connect.complete(chain.request());
		return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(201).message("")
			.body(ResponseBody.create(JSON, "{\"code\":\"MNP567\",\"name\":\"Our group\"}")).build();
	}).build();
	private final ConnectCard card = new ConnectCard(new JPanel(), config, new MapCompanionPlugin(), identity, pairing,
		relay, new DirectiveStream(new OkHttpClient(), new Gson(), (action, delay) -> null),
		new ConnectClient(map, new Gson()),
		() -> { }, open -> { }, () -> MapCompanionConfig.DEFAULT_MAP_URL);
	private GroupPanel groupPanel;

	@Test
	public void aRemovedMemberSeesTheFieldAndTheWayOutThroughTheRetries() throws Exception
	{
		joined("ABC234");
		relay.handle(reply(410, "{\"reason\":\"removed\"}"), null);

		/* The retry: the sentence has aged out and the last post to land still reads as live. */
		draw(Health.LIVE);

		List<String> words = shownWords(card);
		assertTrue(words.toString(), words.contains("Removed from this group"));
		assertEquals(PINK, label("Removed from this group").getForeground());
		assertTrue("the group's name is the second line", words.contains("ABC 234"));
		/* The way out is the orange button now, which starts a new group; Leave group cost every other group. */
		assertTrue(words.toString(), words.contains(
			"Paste another group's invite here, or press Start a new group."));
		assertTrue("the field itself", shown(named(card, "join.field")));

		relay.handle(reply(200, "{\"pollIntervalMs\":2000}"), null);
		draw(Health.LIVE);

		words = shownWords(card);
		assertTrue(words.toString(), words.contains("ABC 234"));
		assertFalse(words.toString(), words.contains("Removed from this group"));
		assertFalse("a group that took the player back folds the field away", shown(named(card, "join.field")));
	}

	@Test
	public void aGroupThatNeedsAnInviteSaysWhoToAskByName() throws Exception
	{
		joined("ABC234");
		pairing.rememberName("ABC234", "Sunday raids");
		relay.handle(reply(403, "{\"reason\":\"needs_code\"}"), null);
		draw(Health.ERROR);

		List<String> words = shownWords(card);
		assertTrue(words.toString(), words.contains("Needs an invite"));
		assertTrue(words.toString(), words.contains("Ask someone in Sunday raids for an invite and paste it here."));
		assertTrue(shown(named(card, "join.field")));
	}

	/** An invite cannot answer a map that cannot read this version, so it gets the words and no field. */
	@Test
	public void aPluginTheMapCannotReadGetsNoField() throws Exception
	{
		joined("ABC234");
		relay.handle(reply(422, "{}"), null);
		draw(Health.ERROR);

		List<String> words = shownWords(card);
		assertTrue(words.toString(), words.contains("Plugin out of date"));
		assertEquals(PINK, label("Plugin out of date").getForeground());
		assertFalse(shown(named(card, "join.field")));
	}

	/**
	 * "Plugin out of date" had no step under it: the only advice was "Update the plugin." in a
	 * tooltip, and RuneLite has no button that updates one plugin. The card says how a Plugin Hub
	 * plugin is updated, in the status card and not under the join field, which this refusal
	 * cannot use and the line must not open. It goes once the map reads this version again.
	 */
	@Test
	public void aPluginTheMapCannotReadIsToldHowToUpdate() throws Exception
	{
		String step = "Restart RuneLite to get the update from the Plugin Hub.";
		joined("ABC234");
		relay.handle(reply(422, "{}"), null);
		draw(Health.ERROR);
		draw(Health.ERROR);

		List<String> words = shownWords(card);
		assertTrue(words.toString(), words.contains(step));
		assertSame("in the status card, under the group's name", named(card, "companion.cardMessage"), label(step));
		assertEquals("advice, not a second refusal", ColorScheme.LIGHT_GRAY_COLOR, label(step).getForeground());
		assertFalse("and no field opens for it", shown(named(card, "join.field")));
		assertTrue("the dot's tooltip says the same", relay.getFatalError().endsWith(step));

		relay.handle(reply(200, "{\"pollIntervalMs\":2000}"), null);
		card.refreshStatus(Health.LIVE, pairing.code(), true, true);
		card.refreshButtons(true, true, true, pairing.knownCodes(), System.currentTimeMillis() + 11_000L);
		assertFalse("a map that reads this version again has nothing to update", shownWords(card).contains(step));
	}

	/**
	 * A group that closed has nothing to open or reconnect, so the orange button says Start a new
	 * group, where it said Open the map and the way out was Leave group, which forgets every group
	 * that issued a secret. One press forgets that group alone and asks the map for a new one; the
	 * member and the other groups, with their secrets, stay.
	 */
	@Test
	public void aClosedGroupsOrangeButtonStartsANewGroupAndKeepsTheOthers() throws Exception
	{
		String server = pairing.serverUrl();
		String member = identity.id();
		joined("KQX482");
		joined("ABC234");
		relay.handle(reply(410, "{\"reason\":\"closed\"}"), null);
		draw(Health.LIVE);
		JButton orange = (JButton) named(card, "companion.orange");
		assertEquals("Start a new group", orange.getText());

		SwingUtilities.invokeAndWait(orange::doClick);
		assertEquals("/api/companion/connect", connect.get(5, TimeUnit.SECONDS).url().encodedPath());
		assertFalse("the closed group is forgotten", pairing.knownCodes().contains("ABC234"));
		assertNull(pairing.secret(server, "ABC234", member));
		assertTrue("the other group stays", pairing.knownCodes().contains("KQX482"));
		assertEquals("with its secret", SECRET, pairing.secret(server, "KQX482", member));
		assertEquals("and the member", member, identity.id());
		/* The answer is handed to Swing from OkHttp's thread; wait for it there, five seconds at most. */
		for (long until = System.nanoTime() + 5_000_000_000L; !"MNP567".equals(pairing.code()) && System.nanoTime() < until;)
		{
			SwingUtilities.invokeAndWait(() -> { });
		}
		assertEquals("the new group is the one in use", "MNP567", pairing.code());
	}

	/** The card's words for each refusal, and what the field under it is for. */
	@Test
	public void eachRefusalHasItsWordsAndItsNextStep() throws Exception
	{
		assertEquals("Group is full", RelayClient.Refused.FULL.label);
		assertEquals("This group was closed", RelayClient.Refused.CLOSED.label);
		assertEquals("Group gone from the map", RelayClient.Refused.GONE.label);
		assertEquals("Group code not accepted", RelayClient.Refused.BAD_CODE.label);
		relay.handle(reply(410, "{\"reason\":\"clan_out\"}"), null);
		assertEquals(RelayClient.Refused.CLAN_OUT, relay.getRefused());
		assertEquals("Your clan can't see you", relay.getRefused().label);
		relay.clearRefusal();
		relay.handle(reply(403, "{\"reason\":\"clan_press\"}"), null);
		assertEquals("another character of a RuneLite the clan let in", RelayClient.Refused.CLAN_PRESS, relay.getRefused());
		assertEquals("Paste the invite again.", ConnectCard.refusedNextStep(RelayClient.Refused.BAD_CODE, "KQX 482"));
		assertEquals("Ask someone in KQX 482 to make room, or paste another group's invite here.",
			ConnectCard.refusedNextStep(RelayClient.Refused.FULL, "KQX 482"));
		assertEquals(ConnectCard.refusedNextStep(RelayClient.Refused.REMOVED, "KQX 482"),
			ConnectCard.refusedNextStep(RelayClient.Refused.CLOSED, "KQX 482"));
		assertNull(ConnectCard.refusedNextStep(RelayClient.Refused.OUT_OF_DATE, "KQX 482"));
		assertNull(ConnectCard.refusedNextStep(null, "KQX 482"));
	}

	private void joined(String code)
	{
		assertTrue(pairing.connect(JoinCode.parse(code), () -> true));
		pairing.rememberSecret(pairing.serverUrl(), pairing.code(), identity.id(), SECRET);
	}

	/** The sidebar's own order: the Group tab, then the status card, then the buttons under it. */
	private void draw(Health health)
	{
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
		groupPanel.refresh(true);
		card.refreshStatus(health, pairing.code(), true, true);
		card.refreshButtons(true, true, true, pairing.knownCodes(), System.currentTimeMillis());
	}

	/** The words a player can see: every label and button inside nothing hidden, without their markup. */
	private static List<String> shownWords(Component root)
	{
		List<String> out = new ArrayList<>();
		collect(root, out);
		return out;
	}

	private static void collect(Component component, List<String> out)
	{
		if (!component.isVisible())
		{
			return;
		}
		if (component instanceof JLabel && ((JLabel) component).getText() != null)
		{
			out.add(plain(((JLabel) component).getText()));
		}
		if (component instanceof Container)
		{
			for (Component child : ((Container) component).getComponents())
			{
				collect(child, out);
			}
		}
	}

	private static String plain(String html)
	{
		return html.replaceAll("<[^>]+>", "").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">");
	}

	private JLabel label(String words)
	{
		JLabel found = find(card, words);
		assertTrue("no label reads " + words, found != null);
		return found;
	}

	private static JLabel find(Component component, String words)
	{
		if (component instanceof JLabel && words.equals(plain(String.valueOf(((JLabel) component).getText()))))
		{
			return (JLabel) component;
		}
		if (component instanceof Container)
		{
			for (Component child : ((Container) component).getComponents())
			{
				JLabel found = find(child, words);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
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

	/** Whether nothing between this and the card is hidden. */
	private boolean shown(Component component)
	{
		for (Component at = component; at != null && at != card.getParent(); at = at.getParent())
		{
			if (!at.isVisible())
			{
				return false;
			}
		}
		return component != null;
	}

	private static Response reply(int code, String body)
	{
		return new Response.Builder()
			.request(new Request.Builder().url("https://example.invalid/api/companion/snapshot").build())
			.protocol(Protocol.HTTP_1_1)
			.code(code)
			.message("")
			.body(ResponseBody.create(JSON, body))
			.build();
	}
}
