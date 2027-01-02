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
import com.google.gson.JsonObject;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * The clan's line in the list and its leader's part as somebody presses them: what each sends, what it says back, and that a group the
 * clan's own list does not bear out is never joined.
 */
public class ClanCardTest
{
	private static final MediaType JSON = MediaType.get("application/json");
	private static final String SECRET = "K7PQ2M3XABCDEFGHJKMNPQRSTVWXYZ23";
	private static final Color PINK = new Color(239, 150, 150);

	private final HarnessGame game = new HarnessGame();
	private final HarnessClan bees = ClanWatchTest.clan();
	private final HarnessStore store = new HarnessStore();
	private final HarnessConfig config = new HarnessConfig(store, MapCompanionConfig.DEFAULT_MAP_URL);
	private final Pairing pairing = new Pairing(store, new Gson());
	private final MemberIdentity identity = new MemberIdentity(store);
	private final DestinationState destinations = new DestinationState(new Gson());
	private final ClanWatch watch = new ClanWatch(game.client());
	private final List<Request> sent = new CopyOnWriteArrayList<>();
	/** The map's answers in order, each a status and a body. */
	private final Deque<Object[]> answers = new ArrayDeque<>();
	private final ConnectClient client = new ConnectClient(new OkHttpClient.Builder().addInterceptor(chain ->
	{
		sent.add(chain.request());
		Object[] answer = answers.remove();
		return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code((Integer) answer[0]).message("")
			.body(ResponseBody.create(JSON, (String) answer[1])).build();
	}).build(), new Gson());
	private final ConnectCard connect = new ConnectCard(new JPanel(), config, new MapCompanionPlugin(), identity, pairing,
		new RelayClient(new OkHttpClient(), new Gson()), new DirectiveStream(new OkHttpClient(), new Gson(), (action, delay) -> null),
		client, () -> { }, open -> { }, () -> MapCompanionConfig.DEFAULT_MAP_URL);
	private final ClanCard card = new ClanCard(connect, client, watch, destinations, pairing, identity, () -> 302, Runnable::run, this::draw);

	private boolean runs;
	private RelayClient.Refused refused;

	@Before
	public void loggedInAsMara()
	{
		game.login("Mara", 302, 3222, 3218, 0);
		game.clan(bees, true);
		watch.observe(0L);
	}

	@After
	public void everyAnswerWasAskedFor()
	{
		assertTrue("the map was asked less often than this test expected", answers.isEmpty());
	}

	private void draw()
	{
		boolean paired = !pairing.code().isEmpty();
		connect.refused = refused;
		connect.refreshButtons(paired, paired, watch.getPlayer() != null, pairing.knownCodes(), 0L);
		card.refresh(paired, runs, refused);
	}

	private void press(Container in, String name) throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			draw();
			JButton button = (JButton) named(in, name);
			assertTrue(name + " is there to press", shown(button, in));
			button.doClick();
		});
	}

	private void waitFor(BooleanSupplier done) throws Exception
	{
		boolean[] met = {false};
		for (long until = System.nanoTime() + 5_000_000_000L; !met[0] && System.nanoTime() < until;)
		{
			SwingUtilities.invokeAndWait(() -> met[0] = done.getAsBoolean());
		}
		assertTrue("never happened; sent " + sent, met[0]);
	}

	private static JsonObject body(Request request) throws Exception
	{
		Buffer buffer = new Buffer();
		request.body().writeTo(buffer);
		return new Gson().fromJson(buffer.readString(StandardCharsets.UTF_8), JsonObject.class);
	}

	private static String joined(String code, String openedBy, String voucher)
	{
		return "{\"code\":\"" + code + "\",\"name\":\"Bees on the map\",\"runeliteCode\":\"" + code + "-K7PQ2M3X\",\"clan\":{\"name\":\"Iron Bees\","
			+ "\"openedBy\":\"" + openedBy + "\",\"voucher\":{\"name\":\"" + voucher + "\",\"world\":302}}}";
	}

	private JLabel said()
	{
		return (JLabel) named(card.line, "clan.said");
	}

	/** One press: the clan's name and this character's, and nothing of who else is in it. */
	@Test
	public void onePressJoinsTheGroupTheClansLeaderOpened() throws Exception
	{
		answers.add(new Object[] {200, joined("ABC234", "Tobias", "Tobias")});
		SwingUtilities.invokeAndWait(this::draw);
		assertTrue("nothing is asked before the press", sent.isEmpty());
		assertEquals("the clan by name, and one press", List.of("Iron Bees", "Your clan", "Join"), shownWords(card.line));
		press(card.line, "clan.join");
		waitFor(() -> "ABC234".equals(pairing.code()));

		assertEquals(1, sent.size());
		assertEquals("/api/companion/clan/join", sent.get(0).url().encodedPath());
		assertEquals("{\"clan\":\"Iron Bees\",\"name\":\"Mara\",\"world\":302,\"skip\":[]}", body(sent.get(0)).toString());
		assertEquals(identity.installationKey(), sent.get(0).header("X-Companion-Installation"));
		waitFor(() -> pairing.vouches(pairing.serverUrl(), "ABC234"));
		assertFalse("only for the group the press was for", pairing.vouches(pairing.serverUrl(), "MNP567"));
		SwingUtilities.invokeAndWait(this::draw);
		assertFalse("and the list it is in folds once in a group", connect.list.isVisible());

		pairing.leave();
		assertFalse("Leave group forgets the press", pairing.vouches(pairing.serverUrl(), "ABC234"));
	}

	/** Anybody can open a group under a clan's name, so the clan's own list decides, and a stranger's is passed over. */
	@Test
	public void aGroupSomebodyElseOpenedUnderTheClansNameIsNeverJoined() throws Exception
	{
		answers.add(new Object[] {200, joined("XYZ789", "Stranger", "Tobias")});
		answers.add(new Object[] {200, joined("ABC234", "Tobias", "Tobias")});
		press(card.line, "clan.join");
		waitFor(() -> "ABC234".equals(pairing.code()));
		assertEquals("[\"XYZ789\"]", body(sent.get(1)).get("skip").toString());
		assertFalse(pairing.knownCodes().contains("XYZ789"));
	}

	@Test
	public void fiveSuchGroupsAndItSaysSo() throws Exception
	{
		for (String code : new String[] {"XYZ789", "XYZ788", "XYZ787", "XYZ786", "XYZ785"})
		{
			answers.add(new Object[] {200, joined(code, "Ada", "Tobias")});
		}
		press(card.line, "clan.join");
		waitFor(() -> said().isVisible() && !plain(said()).startsWith("Asking"));
		assertEquals("as many as the map lets one clan's name open", 5, sent.size());
		assertEquals("That group isn't one your clan's leaders opened.", plain(said()));
		assertEquals("", pairing.code());
		SwingUtilities.invokeAndWait(this::draw);
		assertTrue("and the button can be pressed again", named(card.line, "clan.join").isEnabled());
	}

	@Test
	public void whoIsNotReadyIsToldWhatToDoAndNothingIsSent() throws Exception
	{
		game.clan(bees, false);
		watch.observe(3_000L);
		press(card.line, "clan.join");
		assertEquals("Join your clan's chat in the game first. Somebody in it has to see you there.", plain(said()));

		game.clan(null, false);
		watch.observe(6_000L);
		SwingUtilities.invokeAndWait(() -> ((JButton) named(card.line, "clan.join")).doClick());
		assertEquals("pressed in the moment the clan went", "This character is not in a clan.", plain(said()));
		SwingUtilities.invokeAndWait(this::draw);
		assertFalse("with no clan there is nothing to press", shown(named(card.line, "clan.join"), card.line));
		assertTrue(sent.isEmpty());
	}

	/** Somebody in no clan hears that there is such a way, and what it takes; so does somebody not logged in yet. */
	@Test
	public void withNoClanTheLineSaysWhatItTakes() throws Exception
	{
		game.clan(null, false);
		watch.observe(6_000L);
		SwingUtilities.invokeAndWait(this::draw);
		assertEquals(List.of("Your clan", "Join a clan in the game, then join its group here."), shownWords(card.line));
		watch.forget();
		SwingUtilities.invokeAndWait(this::draw);
		assertEquals(List.of("Your clan", "Log in first to see your clan."), shownWords(card.line));
		assertTrue(sent.isEmpty());
	}

	/**
	 * Somebody who pressed Connect first finds their clan in the list, with the way back beside it; and
	 * once the group is the clan's own there is nothing to join. A clan of another name still is.
	 */
	@Test
	public void inAnotherGroupTheClansIsInTheListUntilTheGroupIsTheClans() throws Exception
	{
		pairing.connect(JoinCode.parse("MNP567"), () -> true);
		connect.joinOpen = true;
		SwingUtilities.invokeAndWait(this::draw);
		assertTrue(connect.list.isVisible() && card.line.isVisible());

		RelayResponse.ClanOpen open = new RelayResponse.ClanOpen();
		open.name = "iron bees";
		open.rankName = "Captain";
		open.minRank = 10;
		destinations.setClan(open);
		SwingUtilities.invokeAndWait(this::draw);
		assertFalse(card.line.isVisible());

		open.name = "Lumby Larks";
		SwingUtilities.invokeAndWait(this::draw);
		assertTrue(card.line.isVisible());
	}

	/** A clan's name is text from the game, and the line that wraps it is markup of the plugin's own. */
	@Test
	public void aClansNameIsWords() throws Exception
	{
		game.clan(new HarnessClan("<b>Bees</b>").member("Mara", 0), true);
		watch.observe(3_000L);
		SwingUtilities.invokeAndWait(this::draw);
		String line = ((JLabel) find(card.line, JLabel.class)).getText() + SidebarWords.words(card.line);
		assertFalse(line, line.contains("<b>"));
	}

	/** The map knows the rank that gets in, and only this client knows the player's own. */
	@Test
	public void tooLowARankSaysWhichRankAndThePlayersOwn() throws Exception
	{
		game.login("Ned", 302, 3222, 3218, 0);
		watch.observe(3_000L);
		answers.add(new Object[] {403, "{\"reason\":\"clan_rank\",\"error\":\"Iron Bees' group is for Captain and up.\"}"});
		press(card.line, "clan.join");
		waitFor(() -> said().isVisible() && !plain(said()).startsWith("Asking"));
		assertEquals("Iron Bees' group is for Captain and up. Your rank is Recruit.", plain(said()));
		assertEquals(PINK, said().getForeground());
	}

	@Test
	public void aClanWithNoGroupYetIsNobodysRefusal() throws Exception
	{
		answers.add(new Object[] {404, "{\"reason\":\"clan_none\",\"error\":\"Iron Bees has no group yet. Its owner or an administrator can open one.\"}"});
		press(card.line, "clan.join");
		waitFor(() -> said().isVisible() && !plain(said()).startsWith("Asking"));
		assertEquals("Iron Bees has no group yet. Its owner or an administrator can open one.", plain(said()));
		assertFalse("in the line's grey, not in pink", PINK.equals(said().getForeground()));
	}

	/** The way back in for somebody the clan stopped showing is the same line, with what to do over it. */
	@Test
	public void whoTheClanNoLongerShowsHasTheButtonBack() throws Exception
	{
		pairing.connect(JoinCode.parse("ABC234"), () -> true);
		SwingUtilities.invokeAndWait(this::draw);
		assertFalse(connect.list.isVisible());
		refused = RelayClient.Refused.CLAN_OUT;
		SwingUtilities.invokeAndWait(this::draw);
		assertTrue(connect.list.isVisible());
		assertEquals(List.of("Be in your clan's chat in the game, then press Join.", "Iron Bees", "Your clan", "Join"), shownWords(card.line));
		assertNull("and no invite is asked for", ConnectCard.refusedNextStep(refused, "ABC 234"));

		/* The map goes on refusing once the character has logged out or left the clan, and the card still says what to do. */
		game.clan(null, false);
		watch.observe(6_000L);
		SwingUtilities.invokeAndWait(this::draw);
		assertEquals(List.of("This character is not in a clan."), shownWords(card.line));
		watch.forget();
		SwingUtilities.invokeAndWait(this::draw);
		assertEquals(List.of("Log in first to see your clan."), shownWords(card.line));
	}

	/** What a player can read there now. */
	private static List<String> shownWords(Container in)
	{
		List<String> out = new ArrayList<>();
		for (Component child : in.getComponents())
		{
			if (child.isVisible())
			{
				out.addAll(child instanceof Container && ((Container) child).getComponentCount() > 0 ? shownWords((Container) child)
					: SidebarWords.words(child));
			}
		}
		return out;
	}

	private void leading() throws Exception
	{
		game.login("Tobias", 302, 3222, 3218, 0);
		watch.observe(3_000L);
		pairing.connect(JoinCode.parse("ABC234"), () -> true);
		pairing.rememberSecret(pairing.serverUrl(), "ABC234", identity.id(), SECRET);
		runs = true;
		SwingUtilities.invokeAndWait(this::draw);
	}

	/** Closed until its leader opens it, from the rank they pick: the highest the clan made itself, to begin with. */
	@Test
	public void theLeaderOpensTheGroupFromARankAndClosesItAgain() throws Exception
	{
		leading();
		answers.add(new Object[] {204, ""});
		press(card.leader, "clan.open");
		JComboBox<?> ranks = (JComboBox<?>) find(card.leader, JComboBox.class);
		assertEquals("Captain and up", String.valueOf(ranks.getSelectedItem()));
		assertTrue("looking at the form sends nothing", sent.isEmpty());
		press(card.leader, "clan.save");
		waitFor(() -> destinations.getClan() != null);

		assertEquals("PUT", sent.get(0).method());
		assertEquals("/api/companion/clan", sent.get(0).url().encodedPath());
		assertEquals("{\"clan\":\"Iron Bees\",\"name\":\"Tobias\",\"minRank\":10,\"rankName\":\"Captain\",\"beside\":false}", body(sent.get(0)).toString());
		assertEquals(SECRET, sent.get(0).header("X-Companion-Member-Secret"));
		assertTrue("who opened it can answer for it", pairing.vouches(pairing.serverUrl(), "ABC234"));
		List<String> words = SidebarWords.words(card.leader);
		assertTrue(words.toString(), words.contains("Open to Iron Bees") && words.contains("Captain and up"));

		answers.add(new Object[] {204, ""});
		press(card.leader, "clan.change");
		press(card.leader, "clan.close");
		waitFor(() -> destinations.getClan() == null);
		assertEquals("DELETE", sent.get(1).method());
	}

	/** A group already open to the clan stands in the way only if the clan says its opener leads it. */
	@Test
	public void aStrangersGroupUnderTheClansNameDoesNotStopItsLeader() throws Exception
	{
		leading();
		answers.add(new Object[] {409, "{\"reason\":\"clan_taken\",\"openedBy\":\"Stranger\",\"error\":\"Stranger already opened a group to this clan.\"}"});
		answers.add(new Object[] {204, ""});
		press(card.leader, "clan.open");
		press(card.leader, "clan.save");
		waitFor(() -> destinations.getClan() != null);
		assertFalse(body(sent.get(0)).get("beside").getAsBoolean());
		assertTrue(body(sent.get(1)).get("beside").getAsBoolean());
	}

	@Test
	public void anotherLeadersGroupIsSaidByName() throws Exception
	{
		bees.member("Ada", 100);
		leading();
		answers.add(new Object[] {409, "{\"reason\":\"clan_taken\",\"openedBy\":\"Ada\",\"error\":\"Ada already opened a group to this clan.\"}"});
		press(card.leader, "clan.open");
		press(card.leader, "clan.save");
		JLabel line = (JLabel) named(card.leader, "clan.formSaid");
		waitFor(() -> "Ada already opened a group to this clan.".equals(plain(line)));
		assertEquals(1, sent.size());
		assertNull(destinations.getClan());
		assertFalse(pairing.vouches(pairing.serverUrl(), "ABC234"));
	}

	/** Everybody in the group sees that it is open and from which rank; only who may change it is offered to. */
	@Test
	public void aMemberSeesItIsOpenAndMayNotChangeIt() throws Exception
	{
		leading();
		runs = false;
		SwingUtilities.invokeAndWait(this::draw);
		assertFalse("an administrator of the clan who does not run the group", shown(named(card.leader, "clan.open"), card.leader));

		RelayResponse.ClanOpen open = new RelayResponse.ClanOpen();
		open.name = "Iron Bees";
		open.rankName = "Captain";
		open.minRank = 10;
		destinations.setClan(open);
		SwingUtilities.invokeAndWait(this::draw);
		assertTrue(SidebarWords.words(card.leader).contains("Open to Iron Bees"));
		assertFalse(shown(named(card.leader, "clan.change"), card.leader));
		assertFalse("already in it, so nobody is sent to it", card.line.isVisible());

		runs = true;
		bees.member("Tobias", 10);
		watch.observe(6_000L);
		SwingUtilities.invokeAndWait(this::draw);
		assertFalse("who runs the group but no longer leads the clan", shown(named(card.leader, "clan.change"), card.leader));
	}

	private static String plain(JLabel label)
	{
		return String.valueOf(label.getText()).replaceAll("<[^>]+>", "").replace("&#39;", "'").replace("&amp;", "&");
	}

	private static boolean shown(Component component, Container within)
	{
		for (Component at = component; at != null; at = at.getParent())
		{
			if (!at.isVisible())
			{
				return false;
			}
			if (at == within)
			{
				return true;
			}
		}
		return false;
	}

	private static Component named(Container in, String name)
	{
		for (Component child : in.getComponents())
		{
			Component found = name.equals(child.getName()) ? child : child instanceof Container ? named((Container) child, name) : null;
			if (found != null)
			{
				return found;
			}
		}
		return null;
	}

	private static Component find(Container in, Class<?> type)
	{
		for (Component child : in.getComponents())
		{
			Component found = type.isInstance(child) ? child : child instanceof Container ? find((Container) child, type) : null;
			if (found != null)
			{
				return found;
			}
		}
		return null;
	}
}
