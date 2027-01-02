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
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import javax.swing.AbstractButton;
import javax.swing.JLabel;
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
 * Both ends of a friend's way in, as somebody presses them: what a name in the list sends, what it says
 * while the friend is asked, and the card the friend gets with Let in and No. The map's half is the
 * fixture the website's own test reads, so the two cannot come to mean different things.
 */
public class FriendCardTest
{
	private static final Gson GSON = new Gson();
	private static final JsonObject CONTRACT = contract();
	private static final String NEEDS = "They need this plugin, and you on their friends list.";

	private final HarnessGame game = new HarnessGame();
	private final ClanWatch watch = new ClanWatch(game.client());
	private final TestConnect sidebar = new TestConnect();
	private final List<Request> sent = new CopyOnWriteArrayList<>();
	private final List<Request> dropped = new CopyOnWriteArrayList<>();
	/** The map's answers in order, each a status and a body. A question waits for one, as the map holds it. */
	private final LinkedBlockingDeque<Object[]> answers = new LinkedBlockingDeque<>();
	private final OkHttpClient map = new OkHttpClient.Builder().addInterceptor(chain ->
	{
		sent.add(chain.request());
		for (long until = System.nanoTime() + 10_000_000_000L; System.nanoTime() < until;)
		{
			if (chain.call().isCanceled())
			{
				dropped.add(chain.request());
				throw new IOException("Canceled");
			}
			Object[] answer = next();
			if (answer != null)
			{
				return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code((Integer) answer[0]).message("")
					.body(ResponseBody.create(MediaType.get("application/json"), (String) answer[1])).build();
			}
		}
		throw new IOException("this test never answered");
	}).build();
	private int world = 302;
	private final FriendCard card = new FriendCard(sidebar.card, new ConnectClient(map, GSON), watch, sidebar.pairing, sidebar.identity,
		() -> world, () -> { });
	private long tick;

	private static JsonObject contract()
	{
		try
		{
			return GSON.fromJson(Files.readString(Paths.get("src/test/resources/contract/friend.json")), JsonObject.class);
		}
		catch (IOException e)
		{
			throw new AssertionError(e);
		}
	}

	private Object[] next() throws IOException
	{
		try
		{
			return answers.poll(5, TimeUnit.MILLISECONDS);
		}
		catch (InterruptedException e)
		{
			throw new IOException(e);
		}
	}

	@Before
	public void loggedInAsMaraWithFriends()
	{
		sidebar.card.ways.add(card.line);
		sidebar.card.add(card.door, 0);
		game.login("Mara", 302, 3222, 3218, 0);
		Map<String, Integer> friends = new LinkedHashMap<>();
		friends.put("Iron Bob", 302);
		friends.put("Iron Ann", 416);
		friends.put("Irena", 0);
		friends.put("Zezima", 330);
		friends(friends);
	}

	@After
	public void everyAnswerWasAskedFor()
	{
		SwingUtilities.invokeLater(card::stop);
		assertTrue("the map was asked less often than this test expected", answers.isEmpty());
	}

	private void friends(Map<String, Integer> friends)
	{
		game.friends(friends);
		watch.observe(tick += 3_000L);
	}

	private void answer(int status, Object body)
	{
		answers.add(new Object[] {status, body.toString()});
	}

	private void draw()
	{
		sidebar.draw();
		card.refresh();
	}

	private void edt(Runnable does) throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			does.run();
			draw();
		});
	}

	private void press(String name) throws Exception
	{
		edt(() ->
		{
			draw();
			AbstractButton button = (AbstractButton) sidebar.named(name);
			assertTrue(name + " is there to press", button != null && sidebar.shown(button) && button.isEnabled());
			button.doClick();
		});
	}

	/** Open the list and press that friend. */
	private void ask(String name) throws Exception
	{
		press("friend.ask");
		edt(() ->
		{
			for (Component pick : card.names.getComponents())
			{
				if (name.equals(((AbstractButton) pick).getText()))
				{
					((AbstractButton) pick).doClick();
					return;
				}
			}
			throw new AssertionError(name + " is not in the list: " + labels(card.names));
		});
	}

	private void waitFor(BooleanSupplier done) throws Exception
	{
		boolean[] met = {false};
		for (long until = System.nanoTime() + 5_000_000_000L; !met[0] && System.nanoTime() < until;)
		{
			edt(() -> met[0] = done.getAsBoolean());
		}
		assertTrue("never happened; sent " + sent + ", said " + sidebar.words(), met[0]);
	}

	private boolean says(String words)
	{
		return sidebar.words().contains(words);
	}

	/** What the friend's line says on its button: what a press of it does now. */
	private String button()
	{
		return ((AbstractButton) sidebar.named("friend.ask")).getText();
	}

	private static JsonObject body(Request request) throws IOException
	{
		Buffer buffer = new Buffer();
		request.body().writeTo(buffer);
		return GSON.fromJson(buffer.readString(StandardCharsets.UTF_8), JsonObject.class);
	}

	/** One press, one name: the friend's as the game spells it, this character's, and its world. Nothing else of the list. */
	@Test
	public void aFriendsNameAsksThemAndTheirLetInJoins() throws Exception
	{
		edt(() -> { });
		assertTrue("nothing is asked before the press", sent.isEmpty());
		ask("Iron Bob");
		waitFor(() -> sent.size() == 1);
		assertEquals("/api/companion/friend", sent.get(0).url().encodedPath());
		assertEquals(CONTRACT.get("ask"), body(sent.get(0)));
		assertEquals(sidebar.identity.installationKey(), sent.get(0).header("X-Companion-Installation"));
		assertTrue(sidebar.words().toString(), says("Asking Iron Bob…") && says("They press Let in") && says(NEEDS));
		assertEquals("Cancel", button());
		assertEquals("once asked there is nothing to choose", 0, card.names.getComponentCount());

		answer(202, CONTRACT.get("waiting"));
		waitFor(() -> sent.size() == 2);
		assertEquals("the same question again while they make up their mind", CONTRACT.get("ask"), body(sent.get(1)));
		assertTrue("and the line stays", says("Asking Iron Bob…") && says(NEEDS));
		assertEquals("", sidebar.pairing.code());

		answer(200, CONTRACT.get("joined"));
		waitFor(() -> "ABC234".equals(sidebar.pairing.code()));
		assertEquals("Iron Bob's group", sidebar.pairing.name("ABC234"));
		sidebar.card.joinOpen = true;
		edt(() -> { });
		assertEquals("Ask ▾", button());
		assertFalse("nobody is asked any more", says("Asking Iron Bob…") || says(NEEDS));
		assertTrue("no invite was spent", sidebar.sent.isEmpty());
	}

	/** Everybody who can be asked, and nobody who cannot: in order of name, each with the world the game shows, in its colour. */
	@Test
	public void askOpensThoseOnlineWithTheirWorlds() throws Exception
	{
		edt(() -> { });
		assertTrue(sidebar.words().toString(), says("A friend's group") && says("3 online"));
		assertEquals("Ask ▾", button());
		assertEquals("no name before the press", 0, card.names.getComponentCount());
		press("friend.ask");
		assertEquals("Ask ▴", button());
		assertEquals("without the one who looks offline", List.of("Iron Ann", "Iron Bob", "Zezima"), labels(card.names));
		assertEquals(List.of("W416", "W302", "W330"), worlds());
		assertEquals(List.of(FriendCard.OTHER_WORLD, FriendCard.SAME_WORLD, FriendCard.OTHER_WORLD), colours());
		assertTrue("looking sends nothing", sent.isEmpty());

		world = 416;
		edt(() -> { });
		assertEquals("after a hop", List.of(FriendCard.SAME_WORLD, FriendCard.OTHER_WORLD, FriendCard.OTHER_WORLD), colours());
		friends(Map.of("Iron Bob", 302, "Iron Ann", 0));
		edt(() -> { });
		assertEquals("whoever logs off goes", List.of("Iron Bob"), labels(card.names));
		press("friend.ask");
		assertEquals("a second press folds it", 0, card.names.getComponentCount());
		assertTrue(sent.isEmpty());
	}

	/** The question would be dropped as Connect lands, so nobody is offered one. */
	@Test
	public void whileConnectingNobodyCanBeAsked() throws Exception
	{
		press("friend.ask");
		assertEquals(3, card.names.getComponentCount());
		edt(() -> sidebar.card.asking = true);
		assertEquals("an open list folds", 0, card.names.getComponentCount());
		assertFalse(sidebar.named("friend.ask").isEnabled());
		edt(() -> sidebar.card.asking = false);
		assertTrue(sidebar.named("friend.ask").isEnabled());
	}

	/** Six names as they are. From the seventh the list keeps its height and scrolls, with the worlds clear of the bar. */
	@Test
	public void aLongListScrolls() throws Exception
	{
		Map<String, Integer> many = new LinkedHashMap<>();
		for (char end = 'a'; end < 'g'; end++)
		{
			many.put("Swat " + end, 302);
		}
		friends(many);
		press("friend.ask");
		Component scroll = card.names.getParent().getParent();
		assertEquals(6, labels(card.names).size());
		assertEquals("all of them, and no bar", card.names.getPreferredSize().height, scroll.getPreferredSize().height);
		int six = scroll.getPreferredSize().height;

		for (int i = 0; i < 60; i++)
		{
			many.put("Zed " + i, 330);
		}
		friends(many);
		edt(() -> { });
		assertEquals("every one of them is there", 66, labels(card.names).size());
		int tall = scroll.getPreferredSize().height;
		assertTrue("half a name shows there are more: " + six + ", " + tall, tall > six && tall < six + six / 6);
	}

	/** Nobody to ask is said on the line itself, so the way in is still one they have heard of. */
	@Test
	public void withNobodyToAskTheLineSaysWhy() throws Exception
	{
		friends(Map.of("Irena", 0));
		edt(() -> { });
		assertTrue(sidebar.words().toString(), says("A friend's group") && says("No friends online. You both need private chat on."));
		assertFalse("and there is nothing to press", sidebar.shown(sidebar.named("friend.ask")));
		watch.forget();
		edt(() -> { });
		assertTrue(sidebar.words().toString(), says("Log in first to see who is online."));
		assertFalse(sidebar.shown(sidebar.named("friend.ask")));
	}

	private List<String> worlds()
	{
		List<String> out = new ArrayList<>();
		for (Component pick : card.names.getComponents())
		{
			out.add(((JLabel) ((Container) pick).getComponent(0)).getText());
		}
		return out;
	}

	private List<Color> colours()
	{
		List<Color> out = new ArrayList<>();
		for (Component pick : card.names.getComponents())
		{
			out.add(((Container) pick).getComponent(0).getForeground());
		}
		return out;
	}

	private static List<String> labels(Container names)
	{
		List<String> out = new ArrayList<>();
		for (Component name : names.getComponents())
		{
			out.add(((AbstractButton) name).getText());
		}
		return out;
	}

	/** Anybody can tell the map a name, so the game's own list decides whether it was the friend who answered. */
	@Test
	public void anAnswerThatIsNotTheFriendsIsNeverJoined() throws Exception
	{
		card.settleMs = 0L;
		for (String by : new String[] {"{\"name\":\"Stranger\",\"world\":302}", "{\"name\":\"Iron Bob\",\"world\":416}", "{\"name\":\"Iron Bob\"}"})
		{
			JsonObject joined = CONTRACT.getAsJsonObject("joined").deepCopy();
			joined.add("friend", GSON.fromJson(by, JsonObject.class));
			answer(200, joined);
			ask("Iron Bob");
			waitFor(() -> says("That answer didn't come from Iron Bob. Ask them for an invite."));
			assertEquals(by, "", sidebar.pairing.code());
			assertEquals("Ask ▾", button());
		}
	}

	/** The map hears of a hop before the game's list does, so a friend who hopped and pressed at once is waited for. */
	@Test
	public void aFriendWhoJustHoppedIsWaitedFor() throws Exception
	{
		friends(Map.of("Iron Bob", 330));
		ask("Iron Bob");
		answer(200, CONTRACT.get("joined"));
		waitFor(answers::isEmpty);
		Thread.sleep(300L);
		edt(() -> { });
		assertEquals("not yet, and not refused", "", sidebar.pairing.code());
		assertTrue(sidebar.words().toString(), says("Asking Iron Bob…"));
		friends(Map.of("Iron Bob", 302));
		waitFor(() -> "ABC234".equals(sidebar.pairing.code()));
	}

	/** Connect's own group would take the friend's place as it landed. The yes waits, and goes with the question if it did. */
	@Test
	public void aYesWaitsForAConnectOnItsWay() throws Exception
	{
		ask("Iron Bob");
		waitFor(() -> sent.size() == 1);
		sidebar.card.asking = true;
		answer(200, CONTRACT.get("joined"));
		waitFor(answers::isEmpty);
		Thread.sleep(300L);
		edt(() -> { });
		assertEquals("", sidebar.pairing.code());
		edt(() ->
		{
			sidebar.in("MNP567", "Mara's group");
			sidebar.card.asking = false;
		});
		Thread.sleep(700L);
		edt(() -> { });
		assertEquals("MNP567", sidebar.pairing.code());
	}

	/** A hop has no character for a moment, and no list. The question goes on, by the name it was asked under. */
	@Test
	public void aHopDoesNotTakeTheQuestionBack() throws Exception
	{
		ask("Iron Bob");
		waitFor(() -> sent.size() == 1);
		game.logout();
		friends(Map.of());
		edt(() -> { });
		assertTrue(sidebar.words().toString(), says("Asking Iron Bob…"));
		answer(202, CONTRACT.get("waiting"));
		waitFor(() -> sent.size() == 2);
		assertEquals(CONTRACT.get("ask"), body(sent.get(1)));
	}

	/** Already in it, from another character of theirs: the map has nobody to ask, and says only which group. */
	@Test
	public void alreadyInTheFriendsGroupNobodyIsAsked() throws Exception
	{
		answer(200, "{\"code\":\"ABC234\",\"name\":\"Iron Bob's group\"}");
		ask("Iron Bob");
		waitFor(() -> "ABC234".equals(sidebar.pairing.code()));
	}

	@Test
	public void cancelTakesTheQuestionBack() throws Exception
	{
		ask("Iron Bob");
		waitFor(() -> sent.size() == 1);
		press("friend.ask");
		waitFor(() -> dropped.size() == 1);
		assertEquals("Ask ▾", button());
		assertFalse(sidebar.words().toString(), says("Asking Iron Bob…") || says(NEEDS));
		assertEquals("the list stays folded", 0, card.names.getComponentCount());
		assertEquals("and nobody is asked by itself", 1, sent.size());
	}

	/** The answer would put the player in a group they have since left behind, so the question goes with the move. */
	@Test
	public void goingToAnotherGroupOrTheLoginScreenTakesTheQuestionBack() throws Exception
	{
		ask("Iron Bob");
		waitFor(() -> sent.size() == 1);
		edt(() -> sidebar.in("MNP567", "Sunday raids"));
		waitFor(() -> dropped.size() == 1);

		sidebar.card.joinOpen = true;
		ask("Iron Bob");
		waitFor(() -> sent.size() == 2);
		edt(watch::forget);
		waitFor(() -> dropped.size() == 2);
		assertTrue(sidebar.words().toString(), says("Log in first to see who is online."));
		assertEquals("MNP567", sidebar.pairing.code());
	}

	/** A hop has no world for a moment, and the question outlives it. */
	@Test
	public void duringAHopTheLastWorldIsTold() throws Exception
	{
		ask("Iron Bob");
		waitFor(() -> sent.size() == 1);
		world = 0;
		answer(202, CONTRACT.get("waiting"));
		waitFor(() -> sent.size() == 2);
		assertEquals(302, body(sent.get(1)).get("world").getAsInt());
	}

	@Test
	public void afterFiveMinutesItSaysWhatTheFriendNeeds() throws Exception
	{
		ask("Iron Bob");
		waitFor(() -> sent.size() == 1);
		Field until = FriendCard.class.getDeclaredField("until");
		until.setAccessible(true);
		long left = until.getLong(card) - System.currentTimeMillis();
		assertTrue("five minutes from the press: " + left, left > FriendCard.WAIT_MS - 10_000L && left <= FriendCard.WAIT_MS);
		until.setLong(card, 0L);
		answer(202, CONTRACT.get("waiting"));
		waitFor(() -> says("No answer from Iron Bob. They need this plugin, a group, and you on their friends list."));
		assertEquals("Ask ▾", button());
		assertEquals(1, sent.size());
	}

	@Test
	public void theMapsRefusalIsSaidUnderTheLine() throws Exception
	{
		answer(507, "{\"reason\":\"group_full\",\"error\":\"That group is full right now: 50 players are on.\"}");
		ask("Iron Bob");
		waitFor(() -> says("That group is full right now: 50 players are on."));
		assertEquals("Ask ▾", button());
		press("friend.ask");
		assertFalse("and it goes with the next press", says("That group is full right now: 50 players are on."));
	}

	private void knocking(String id, String name, int on) throws Exception
	{
		watch.setFriendAsks(List.of(ClanWatchTest.check(id, name, on)));
		watch.knocks();
		edt(() -> { });
	}

	/** On the other side: who it is, and two buttons. The press is signed as the member it is, and the card goes at once. */
	@Test
	public void letInTellsTheMapAndTheCardGoes() throws Exception
	{
		sidebar.in("ABC234", "Mara's group");
		edt(() -> { });
		assertNull("nobody asks, nothing shows", sidebar.named("friend.letIn"));
		knocking("Q1W2E3R4T5Y6", "iron bob", 302);
		assertTrue(sidebar.words().toString(), says("Iron Bob wants to join"));
		assertEquals("over everything else", "Iron Bob wants to join", sidebar.words().get(0));

		answer(204, "");
		press("friend.letIn");
		assertFalse("gone with the press", says("Iron Bob wants to join"));
		waitFor(() -> sent.size() == 1);
		assertEquals("/api/companion/friend/answer", sent.get(0).url().encodedPath());
		assertEquals(CONTRACT.get("answer"), body(sent.get(0)));
		assertEquals("ABC234", sent.get(0).header("X-Companion-Code"));
		assertEquals(TestConnect.SECRET, sent.get(0).header("X-Companion-Member-Secret"));
		waitFor(answers::isEmpty);

		watch.setFriendAsks(List.of());
		watch.knocks();
		edt(() -> { });
		assertNull(sidebar.named("friend.letIn"));
	}

	@Test
	public void noIsOnePressToo() throws Exception
	{
		sidebar.in("ABC234", "Mara's group");
		knocking("Q1W2E3R4T5Y6", "Iron Bob", 302);
		answer(204, "");
		press("friend.no");
		waitFor(() -> sent.size() == 1);
		assertFalse(body(sent.get(0)).get("letIn").getAsBoolean());
		assertFalse(says("Iron Bob wants to join"));
	}

	/** What the map would not take is said where it was pressed, with the buttons back. */
	@Test
	public void aRefusedAnswerComesBackWithTheReason() throws Exception
	{
		sidebar.in("ABC234", "Mara's group");
		knocking("Q1W2E3R4T5Y6", "Iron Bob", 302);
		answer(404, CONTRACT.get("gone"));
		press("friend.letIn");
		waitFor(() -> says("They stopped asking."));
		assertTrue(says("Iron Bob wants to join"));
	}

	/** A card drawn again under the cursor would lose the press, so it is drawn when who is asking changes and not before. */
	@Test
	public void theCardStaysPutWhileTheSameFriendAsks() throws Exception
	{
		sidebar.in("ABC234", "Mara's group");
		knocking("Q1W2E3R4T5Y6", "Iron Bob", 302);
		Object button = sidebar.named("friend.letIn");
		knocking("Q1W2E3R4T5Y6", "Iron Bob", 302);
		assertTrue(button == sidebar.named("friend.letIn"));
		knocking("ANOTHERQUEST", "Zezima", 330);
		assertFalse(button == sidebar.named("friend.letIn"));
		assertTrue(says("Zezima wants to join"));
	}
}
