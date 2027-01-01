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
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Insets;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.TimeUnit;
import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.ListCellRenderer;
import javax.swing.SwingUtilities;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.ui.ColorScheme;
import okhttp3.Dispatcher;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * The two cards that start a run, Farm run and Port tasks, read off their real components as a
 * player sees them, over the one run the map keeps a member.
 *
 * <p>Presses go through the cards' own buttons, {@link FarmRunClient} and {@link FarmRunState}. The
 * map's reply is made here and handed back inside the press, so nothing leaves the machine and a
 * press has landed by the time it returns.
 */
public class RunCardsTest
{
	private static final String SECRET = "K7PQ2M3XABCDEFGHJKMNPQRSTVWXYZ23";
	private static final String EPOCH = "contract-relay-epoch";
	private static final String HONEY = "Port Sarim honey delivery";
	private static final String NO_BOAT = "The map doesn't know where your boat is. Turn on Boats and moorings, then log in.";

	private final Gson gson = new Gson();
	private final HarnessGame game = new HarnessGame();
	private final HarnessStore store = new HarnessStore();
	private final HarnessConfig config = new HarnessConfig(store, MapCompanionConfig.DEFAULT_MAP_URL);
	private final Pairing pairing = new Pairing(store, gson);
	private final MemberIdentity identity = new MemberIdentity(store);
	private final FarmRunState state = new FarmRunState();
	private final DestinationState destinations = new DestinationState(gson);
	private final DestinationRoute route = new DestinationRoute();
	private final ClientThread thread = new ClientThread()
	{
		@Override
		public void invokeLater(Runnable action)
		{
			action.run();
		}
	};
	/** The map's answer to the next press. */
	private int status = 200;
	private String body = "{}";
	/** Every press that reached the map, and the body of the last. */
	private int asked;
	private String sent;
	private final FarmRunClient client = new FarmRunClient(answering(), gson, game.client(), thread, pairing, identity,
		state, destinations, route);
	private final FarmRunRoute follower = new FarmRunRoute(state, destinations, route, thread);
	private final ShortestPath shortest = new ShortestPath(message -> { });
	private final GameSprites sprites = new GameSprites(null, null, null);
	/** A courier and a bounty held, as the reader would have them once the session settled. */
	private final List<PortTaskReader.Slot> slots = Arrays.asList(
		new PortTaskReader.Slot(0, PortTaskReader.COURIER, 6, HONEY, "Catherby", "Port Sarim", 3, 0, 0, 0, null, 0),
		new PortTaskReader.Slot(1, PortTaskReader.BOUNTY, 438, "Port Sarim tern bounty", null, "Port Sarim", 15, 0, 0, 9, "Tern feather", 0),
		PortTaskReader.Slot.plain(2, PortTaskReader.EMPTY), PortTaskReader.Slot.plain(3, PortTaskReader.EMPTY),
		PortTaskReader.Slot.plain(4, PortTaskReader.LOCKED));
	private final PortTaskReader tasks = new PortTaskReader(game.client(), new CargoHolds())
	{
		@Override
		List<Slot> latest()
		{
			return slots;
		}

		@Override
		Integer latestHold()
		{
			return 30;
		}
	};
	private PortTasksPanel ports;
	private FarmRunPanel farm;

	private RunView.Model runModel(GameSprites pictures)
	{
		return new RunView.Model(state, client, follower, route, shortest, pictures, config, store);
	}

	public RunCardsTest() throws Exception
	{
		game.login("Example", 444, 3222, 3218, 0);
		assertTrue(pairing.connect(JoinCode.parse("ABC234"), () -> true));
		pairing.rememberSecret(pairing.serverUrl(), pairing.code(), identity.id(), SECRET);
		state.bind(identity.id());
		SwingUtilities.invokeAndWait(() ->
		{
			ports = new PortTasksPanel(tasks, runModel(sprites));
			farm = new FarmRunPanel(runModel(sprites));
		});
	}

	/**
	 * Either card's Start replaces the run held, so a farm run being walked holds back Port tasks'
	 * Start run, and a line where it was says why. The tasks still show; Start comes back when the
	 * farm run ends.
	 */
	@Test
	public void aFarmRunBeingWalkedHoldsBackPortTasksStartRun() throws Exception
	{
		state.acceptFor(identity.id(), EPOCH, run("/contract/farm-run.json"), 1, System.currentTimeMillis());
		refresh();
		List<String> waiting = shown(ports);
		assertTrue(waiting.toString(), waiting.contains(HONEY));
		assertFalse(waiting.toString(), waiting.contains("Start run"));
		assertTrue(waiting.toString(), waiting.contains(PortTasksPanel.AFTER_FARM_RUN));

		status = 204;
		press(farm, "End run");
		refresh();
		List<String> free = shown(ports);
		assertTrue(free.toString(), free.contains("Start run"));
		assertFalse(free.toString(), free.contains(PortTasksPanel.AFTER_FARM_RUN));
	}

	/**
	 * The card that starts every run but a port-task one is headed "Farm run", and kept that heading
	 * over a sea charting run, which farms nothing: <i>Farm run</i> over <i>Charting: Kharidian
	 * Sea</i>. While it holds a charting run it is headed for that, and the Port tasks card's line
	 * about waiting says "the current run", since the run it waits for may not be a farm run.
	 */
	@Test
	public void aChartingRunIsNotHeadedFarmRun() throws Exception
	{
		refresh();
		assertTrue(shown(farm).toString(), shown(farm).contains("Farm run"));

		state.acceptFor(identity.id(), EPOCH, run("/contract/sea-chart-run.json"), 1, System.currentTimeMillis());
		refresh();
		List<String> charting = shown(farm);
		assertTrue(charting.toString(), charting.contains("Charting run"));
		assertFalse(charting.toString(), charting.contains("Farm run"));
		assertTrue("the run's own name stays under it", charting.contains("Charting: Kharidian Sea"));
		assertEquals("Start run after the current run ends.", PortTasksPanel.AFTER_FARM_RUN);
		assertTrue(shown(ports).toString(), shown(ports).contains(PortTasksPanel.AFTER_FARM_RUN));
		assertEquals("the card's name is what its fold is saved under, and stays", "farmRun", farm.getName());

		status = 204;
		press(farm, "End run");
		refresh();
		assertTrue(shown(farm).toString(), shown(farm).contains("Farm run"));

		state.acceptFor(identity.id(), EPOCH, run("/contract/farm-run.json"), 1, System.currentTimeMillis());
		refresh();
		assertTrue("a farm run is a farm run", shown(farm).contains("Farm run"));
	}

	/**
	 * And a port-task run being walked holds back the farm card's kind of run and Start run, with one
	 * line in their place. A finished run has nothing left to lose, so the picker comes back with it.
	 */
	@Test
	public void aPortRunBeingWalkedHoldsBackTheFarmPicker() throws Exception
	{
		state.acceptFor(identity.id(), EPOCH, portRun(), 1, System.currentTimeMillis());
		refresh();
		List<String> waiting = shown(farm);
		assertFalse(waiting.toString(), waiting.contains("Start run"));
		assertTrue(waiting.toString(), waiting.contains(FarmRunPanel.AFTER_PORT_RUN));

		/* The fixture's slots, every stop's counters reached, then every slot let go. */
		state.observePorts(Arrays.asList(empty(0), courier(1, 84, 3, 0), courier(2, 121, 0, 0), bounty(3, 466, 9), empty(4)));
		state.observePorts(Arrays.asList(empty(0), courier(1, 84, 3, 3), courier(2, 121, 3, 3), bounty(3, 466, 0), empty(4)));
		state.observePorts(Arrays.asList(empty(0), empty(1), empty(2), empty(3), empty(4)));
		refresh();
		// "Route finished." until the card said what the run came to.
		assertTrue(shown(ports).toString(), shown(ports).contains("Run finished · 4 done"));
		List<String> free = shown(farm);
		assertTrue(free.toString(), free.contains("Start run"));
		assertFalse(free.toString(), free.contains(FarmRunPanel.AFTER_PORT_RUN));
	}

	/**
	 * Runs live in the map's memory, so a map restart forgets the one held: the stops, the ticks and
	 * Follow go, and the card falls back to its picker. It used to do that without a word, and a
	 * player mid-run read it as the plugin losing the run. The card that held it now says what
	 * happened and what to press, in the refusal pink, and the other card says nothing. A new map
	 * with no run held to lose says nothing either, nor one that forgets a finished run, which stays
	 * on its card now that no End run is asked for.
	 */
	@Test
	public void aMapRestartSaysTheRunWentOnTheCardThatHeldIt() throws Exception
	{
		String restarted = "The map restarted; start or send the run again.";
		state.acceptFor(identity.id(), EPOCH, null, 0, System.currentTimeMillis());
		refresh();
		assertFalse("nothing held, nothing lost", shown(farm).contains(restarted));

		state.acceptFor(identity.id(), EPOCH, run("/contract/farm-run.json"), 1, System.currentTimeMillis());
		refresh();
		state.acceptFor(identity.id(), "restarted-relay-epoch", null, 0, System.currentTimeMillis());
		refresh();
		List<String> farmCard = shown(farm);
		assertTrue(farmCard.toString(), farmCard.contains(restarted));
		assertTrue("under the picker that starts another: " + farmCard, farmCard.contains("Start run"));
		assertEquals(MapCompanionPanel.REFUSED, label(farm, restarted).getForeground());
		assertFalse(shown(ports).toString(), shown(ports).contains(restarted));

		state.acceptFor(identity.id(), "restarted-relay-epoch", portRun(), 1, System.currentTimeMillis());
		refresh();
		state.acceptFor(identity.id(), "third-relay-epoch", null, 0, System.currentTimeMillis());
		refresh();
		assertTrue(shown(ports).toString(), shown(ports).contains(restarted));
		assertFalse(shown(farm).toString(), shown(farm).contains(restarted));

		/* A run sent again from the map takes the line with it, as a press would. */
		state.acceptFor(identity.id(), "third-relay-epoch", portRun(), 1, System.currentTimeMillis());
		refresh();
		assertFalse(shown(ports).toString(), shown(ports).contains(restarted));

		/* A restart first heard in the reply that brings a new run has lost nothing to say. */
		state.acceptFor(identity.id(), "fourth-relay-epoch", run("/contract/farm-run.json"), 1, System.currentTimeMillis());
		refresh();
		assertFalse(shown(farm).toString(), shown(farm).contains(restarted));
		assertFalse(shown(ports).toString(), shown(ports).contains(restarted));

		replant("falador-herb");
		replant("catherby-herb");
		assertNull("finished", state.view().next());
		state.acceptFor(identity.id(), "fifth-relay-epoch", null, 0, System.currentTimeMillis());
		refresh();
		assertFalse(shown(farm).toString(), shown(farm).contains(restarted));
	}

	/**
	 * End run on a port-task run leaves "Run ended." under the card, and that sentence is not a run.
	 * The card used to take any sentence for one, so the task lines and Start run stayed away for the
	 * rest of the session: the next run could not be started from the card that offers it.
	 */
	@Test
	public void anEndedPortRunGivesBackTheTasksAndStartRun() throws Exception
	{
		state.acceptFor(identity.id(), EPOCH, portRun(), 1, System.currentTimeMillis());
		refresh();
		List<String> walked = shown(ports);
		assertFalse("while a run is held its stops say the tasks: " + walked, walked.contains(HONEY));
		assertFalse("and it is the order: no second Start beside it", walked.contains("Start run"));

		status = 204;
		press(ports, "End run");
		refresh();
		List<String> ended = shown(ports);
		assertTrue(ended.toString(), ended.contains(HONEY));
		assertTrue(ended.toString(), ended.contains("Start run"));
		assertTrue("the run's last word stays, under the button that can start another: " + ended,
			ended.indexOf("Run ended.") > ended.indexOf("Start run"));
	}

	/**
	 * A refusal under a run's card was the grey of its stops' notes, so "The map doesn't know where
	 * your boat is." read as one more line of the card. It is in the refusal pink; "Run ended." keeps
	 * the line's grey, since that press did what it asked.
	 */
	@Test
	public void aRefusalIsSaidInPinkAndRunEndedInGrey() throws Exception
	{
		refresh();
		status = 409;
		body = "{\"error\":\"" + NO_BOAT + "\"}";
		press(ports, "Start run");
		refresh();
		assertEquals(MapCompanionPanel.REFUSED, label(ports, NO_BOAT).getForeground());

		state.acceptFor(identity.id(), EPOCH, portRun(), 1, System.currentTimeMillis());
		refresh();
		status = 204;
		press(ports, "End run");
		refresh();
		assertEquals(ColorScheme.LIGHT_GRAY_COLOR, label(ports, "Run ended.").getForeground());
	}

	/**
	 * A busy run said "Try the run again shortly." while every Route and Start was held for half a
	 * minute. It says the wait the routes share, counted down as the card is drawn.
	 */
	@Test
	public void aBusyRunSaysTheSharedWaitAndCountsItDown() throws Exception
	{
		refresh();
		choose("Herb run");
		status = 429;
		body = "{\"reason\":\"busy\"}";
		press(farm, "Start run");
		long now = System.currentTimeMillis();
		long opens = now + route.pressWait(now);
		RunView card = runView(farm);
		SwingUtilities.invokeAndWait(() -> card.refresh(true, true, opens - 25_000L));
		assertTrue(shown(farm).toString(), shown(farm).contains("The map is busy. Try again in 25s."));
		SwingUtilities.invokeAndWait(() -> card.refresh(true, true, opens));
		assertTrue(shown(farm).toString(), shown(farm).contains("The map was busy."));
	}

	/**
	 * At the login screen a run's card offers nothing that asks the map as a member: the kind of run and
	 * Start run wait, and a run's Reroute, while End run, which ends the run here, stays.
	 */
	@Test
	public void atTheLoginScreenARunWaitsButEndRunStays() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			farm.refresh(true, false);
			ports.refresh(true, false);
		});
		assertTrue(button(farm, "Start run") != null && !enabled(farm, "Start run"));
		assertFalse(combo(farm).isEnabled());
		/* Each greyed press says why on hover, as a Route does, where it kept the tip of a press that could be made. */
		assertEquals(RoutePress.LOG_IN, button(farm, "Start run").getToolTipText());
		assertTrue(button(ports, "Start run") != null && !enabled(ports, "Start run"));
		assertEquals(RoutePress.LOG_IN, button(ports, "Start run").getToolTipText());

		state.acceptFor(identity.id(), EPOCH, run("/contract/farm-run.json"), 1, System.currentTimeMillis());
		SwingUtilities.invokeAndWait(() -> farm.refresh(true, false));
		assertTrue(button(farm, "Reroute") != null && !enabled(farm, "Reroute"));
		assertEquals(RoutePress.LOG_IN, button(farm, "Reroute").getToolTipText());
		assertTrue(enabled(farm, "End run"));

		state.end();
		refresh();
		assertEquals("logged in, Start run says what it asks again", Words.of("farm.startTip"),
			button(farm, "Start run").getToolTipText());
		assertEquals(Words.of("port.startTip"), button(ports, "Start run").getToolTipText());
	}

	/** A refused Start is no run either: the tasks stay, and so does the button that can try again. */
	@Test
	public void aRefusedStartKeepsTheTasksAndStartRun() throws Exception
	{
		refresh();
		status = 409;
		body = "{\"error\":\"" + NO_BOAT + "\"}";
		press(ports, "Start run");
		refresh();
		List<String> refused = shown(ports);
		assertTrue(refused.toString(), refused.contains(NO_BOAT));
		assertTrue(refused.toString(), refused.contains(HONEY));
		assertTrue(refused.toString(), refused.contains("Start run"));
	}

	/**
	 * A new player's first press on Start run was refused: the list opened on Ready now, which needs a
	 * patch the plugin has seen. It opens on Herb run, which with nothing shared and nothing picked is
	 * sent as it is.
	 */
	@Test
	public void aNewPlayersFirstStartRunAsksForAHerbRun() throws Exception
	{
		refresh();
		assertEquals("Herb run", picked(farm));
		assertTrue(shown(farm).toString(), enabled(farm, "Start run"));
		assertNull("nothing picked, so nothing kept", store.get(FarmRunPanel.LAST));
		click(farm, "Start run");
		assertEquals("preset:herb", gson.fromJson(sent, JsonObject.class).get("start").getAsString());
	}

	/**
	 * The list went back to its first run each time RuneLite started, two presses a day for somebody
	 * who always takes another. What was picked is kept by the kind the map plans, and is what the
	 * card opens on over the same settings; a kind this version does not list, or none, is the first.
	 */
	@Test
	public void theRunLastPickedIsStillPickedAfterARestart() throws Exception
	{
		refresh();
		choose("Ready now");
		choose("Birdhouses");
		assertEquals("birdhouses", store.get(FarmRunPanel.LAST));
		farm = restarted();
		refresh();
		assertEquals("Birdhouses", picked(farm));
		click(farm, "Start run");
		assertEquals("birdhouses", gson.fromJson(sent, JsonObject.class).get("start").getAsString());

		for (String kept : new String[] {"preset:gone", "", "Birdhouses", "ready-now|Ready now"})
		{
			store.put(FarmRunPanel.LAST, kept);
			assertEquals("kept as " + kept, "Herb run", picked(restarted()));
		}
		store.put(FarmRunPanel.LAST, "sea-charts");
		assertEquals("Sea charting run", picked(restarted()));
	}

	/** The card as RuneLite builds it at its next start, over the settings this one wrote. */
	private FarmRunPanel restarted() throws Exception
	{
		FarmRunPanel[] card = new FarmRunPanel[1];
		SwingUtilities.invokeAndWait(() -> card[0] = new FarmRunPanel(runModel(sprites)));
		return card[0];
	}

	private static String picked(Component card) throws Exception
	{
		String[] picked = new String[1];
		SwingUtilities.invokeAndWait(() -> picked[0] = (String) combo(card).getSelectedItem());
		return picked[0];
	}

	/**
	 * The dailies run is planned from the account the map already reads: Start run asks the map for it
	 * by its wire name.
	 */
	@Test
	public void theDailiesRunAsksForItself() throws Exception
	{
		refresh();
		choose("Dailies run");
		assertTrue(enabled(farm, "Start run"));
		click(farm, "Start run");
		assertEquals(1, asked);
		assertEquals("dailies", gson.fromJson(sent, JsonObject.class).get("start").getAsString());
	}

	/** The sea charting run asks the map for itself by its wire name. */
	@Test
	public void theSeaChartingRunAsksForItself() throws Exception
	{
		refresh();
		choose("Sea charting run");
		click(farm, "Start run");
		assertEquals(1, asked);
		assertEquals(FarmRunWire.SEA_CHARTS, gson.fromJson(sent, JsonObject.class).get("start").getAsString());
	}

	/**
	 * Pausing changed one word, on the button, and a search pick or a friend's destination paused the
	 * run with no word on its card at all. The count says the run is paused now, and while the
	 * destination that paused it is shown, the card names it and the way back.
	 *
	 * <p>The count ends with how far is left now, as a charting run's does: the two stops ahead are
	 * 26 and 29 tiles, so the lines this pinned read "· 55 tiles left" after the words they had. They
	 * said "1 of 3 tracked done" of a run of four stops; the count is now of every stop,
	 * and the bank already visited is one of the two behind the player.
	 */
	@Test
	public void aPausedRunSaysSoAndNamesTheRouteThatPausedIt() throws Exception
	{
		state.acceptFor(identity.id(), EPOCH, run("/contract/farm-run.json"), 1, System.currentTimeMillis());
		follower.sync();
		refresh();
		assertTrue(shown(farm).toString(), shown(farm).contains("2 of 4 done · 55 tiles left"));

		press(farm, "Pause");
		refresh();
		List<String> paused = shown(farm);
		assertTrue(paused.toString(), paused.contains("Paused · 2 of 4 done · 55 tiles left"));
		assertFalse("the player paused it: nothing else to name", paused.contains(RunView.pausedLine("1. Falador farm")));

		press(farm, "Follow");
		follower.sync();
		destinations.selectLocal(bank());
		follower.sync();
		refresh();
		List<String> detour = shown(farm);
		assertTrue(detour.toString(), detour.contains("Paused · 2 of 4 done · 55 tiles left"));
		assertTrue(detour.toString(), detour.contains(RunView.pausedLine("Lumbridge Castle bank")));

		destinations.dismiss();
		refresh();
		List<String> dismissed = shown(farm);
		assertTrue("still paused, as the README says", dismissed.contains("Paused · 2 of 4 done · 55 tiles left"));
		assertFalse("but no longer for a destination gone from the screen",
			dismissed.contains(RunView.pausedLine("Lumbridge Castle bank")));
	}

	/**
	 * A finished run said only "Route finished." in grey, and kept Pause and Reroute greyed beside End
	 * run. It says what it came to, done and visited apart.
	 *
	 * <p>This pinned End run as its one press, with every struck stop still listed and the kinds of run
	 * hidden until it was pressed: a run that was over stood in the way of the next one. It
	 * folds itself, to its name, a full bar and that line, under the picker
	 * and Start run. The next run takes their place.
	 */
	@Test
	public void aFinishedRunIsTwoLinesUnderStartRunUntilTheNextOne() throws Exception
	{
		state.acceptFor(identity.id(), EPOCH, run("/contract/farm-run.json"), 1, System.currentTimeMillis());
		refresh();
		SwingUtilities.invokeAndWait(() -> opener(farm).doClick());
		refresh();
		assertTrue(shown(farm).toString(), shown(farm).contains("Catherby tablet"));
		replant("falador-herb");
		replant("catherby-herb");
		choose("Herb run");
		refresh();
		List<String> finished = shown(farm);
		assertEquals("Start run, then the run that was, and nothing under it",
			Arrays.asList("Start run", "Herb run", "Run finished · 3 done, 1 visited"),
			finished.subList(finished.indexOf("Start run"), finished.size()));
		assertTrue(enabled(farm, "Start run"));
		javax.swing.JProgressBar bar = (javax.swing.JProgressBar) bar(farm);
		assertTrue(drawn(bar));
		assertEquals("full", bar.getMaximum(), bar.getValue());
		assertEquals("and as thick as a run's being walked: its cap was under its own height",
			bar.getPreferredSize().height, bar.getMaximumSize().height);

		RelayResponse.FarmRun next = run("/contract/farm-run.json");
		next.id = "the-run-after-it";
		next.stops.forEach(stop -> stop.done = stop.visited = false);
		RelayResponse.Directive reply = new RelayResponse.Directive();
		reply.relayEpoch = EPOCH;
		reply.run = next;
		reply.runRevision = 2;
		body = gson.toJson(reply);
		press(farm, "Start run");
		refresh();
		List<String> walked = shown(farm);
		assertTrue(walked.toString(), walked.contains("0 of 4 done · 323 tiles left") && walked.contains("End run"));
		assertFalse(walked.toString(), walked.contains("Start run"));
	}

	/**
	 * The Port tasks card hid the tasks held and Start run until End run was pressed on the finished
	 * run, and said the tasks had changed since it was planned, naming a Reroute it no longer had. The
	 * tasks and Start run are back with the last stop, over the same bar and line; the card's heading
	 * names its one kind of run, so nothing repeats it.
	 */
	@Test
	public void aFinishedPortRunGivesTheTasksAndStartRunBack() throws Exception
	{
		state.acceptFor(identity.id(), EPOCH, portRun(), 1, System.currentTimeMillis());
		refresh();
		assertFalse(shown(ports).toString(), shown(ports).contains(HONEY));
		state.observePorts(Arrays.asList(empty(0), courier(1, 84, 3, 0), courier(2, 121, 0, 0), bounty(3, 466, 9), empty(4)));
		state.observePorts(Arrays.asList(empty(0), courier(1, 84, 3, 3), courier(2, 121, 3, 3), bounty(3, 466, 0), empty(4)));
		/* The board's next tasks, taken as the last was handed in. */
		state.observePorts(Arrays.asList(courier(0, 6, 0, 0), empty(1), empty(2), empty(3), empty(4)));
		refresh();
		List<String> finished = shown(ports);
		assertTrue(finished.toString(), finished.contains(HONEY));
		assertEquals("Start run, then what the run came to, and nothing under it", Arrays.asList("Start run", "Run finished · 4 done"),
			finished.subList(finished.indexOf("Start run"), finished.size()));
		assertTrue(drawn(bar(ports)));
	}

	/** A finished charting run is under the picker that starts any run, so the card has its own name back. */
	@Test
	public void aFinishedChartingRunGivesTheCardItsNameBack() throws Exception
	{
		RelayResponse.FarmRun chart = run("/contract/sea-chart-run.json");
		state.acceptFor(identity.id(), EPOCH, chart, 1, System.currentTimeMillis());
		refresh();
		assertTrue(shown(farm).toString(), shown(farm).contains("Charting run"));
		chart.stops.forEach(stop -> stop.visited = true);
		state.acceptFor(identity.id(), EPOCH, chart, 2, System.currentTimeMillis());
		refresh();
		List<String> finished = shown(farm);
		assertTrue(finished.toString(), finished.contains("Farm run") && finished.contains("Start run"));
		assertTrue(finished.toString(), finished.contains(chart.name) && finished.contains("Run finished · 4 charted"));
		assertFalse(finished.toString(), finished.contains("Charting run"));
	}

	/**
	 * A run that lands is answered by its stops: "Run ready." stayed under them for the run's whole
	 * life. "Run ended." is news for ten seconds, then gives the card's row back.
	 */
	@Test
	public void aConfirmationIsSaidOnlyWhileItIsNews() throws Exception
	{
		refresh();
		choose("Herb run");
		RelayResponse.Directive reply = new RelayResponse.Directive();
		reply.relayEpoch = EPOCH;
		reply.run = run("/contract/farm-run.json");
		reply.runRevision = 1;
		body = gson.toJson(reply);
		press(farm, "Start run");
		refresh();
		List<String> ready = shown(farm);
		assertTrue(ready.toString(), ready.contains("1. Falador farm"));
		assertFalse(ready.toString(), ready.contains("Run ready."));

		status = 204;
		press(farm, "End run");
		refresh();
		assertTrue(shown(farm).toString(), shown(farm).contains("Run ended."));
		RunView card = runView(farm);
		SwingUtilities.invokeAndWait(() -> card.refresh(true, true, System.currentTimeMillis() + FarmRunClient.Said.CONFIRMATION_MS));
		assertFalse(shown(farm).toString(), shown(farm).contains("Run ended."));
	}

	/**
	 * Mid-detour the Reroute key rerouted the paused run and the Follow key took the run back, throwing
	 * away the route being walked. While another route is followed the run's card leaves the keys, and
	 * the step box's menu, to the destination card; a destination merely shown, not followed, leaves
	 * them with the run.
	 */
	@Test
	public void duringAFollowedDetourTheKeysLeaveThePausedRunAlone() throws Exception
	{
		state.acceptFor(identity.id(), EPOCH, run("/contract/farm-run.json"), 1, System.currentTimeMillis());
		follower.sync();
		refresh();
		assertEquals("Pause", act(MapCompanionPanel.Act.FOLLOW).getText());
		assertEquals("Reroute", act(MapCompanionPanel.Act.REROUTE).getText());
		assertEquals("the box's menu ends the run, as the card does", "End run", act(MapCompanionPanel.Act.END).getText());

		RelayResponse.Destination bank = DestinationRouteTest.destination("Lumbridge Castle bank",
			DestinationRouteTest.route("Lumbridge Home Teleport", DestinationRouteTest.alKharid()));
		destinations.selectLocal(bank);
		route.adoptPressed(bank);
		follower.sync();
		refresh();
		assertTrue("a Route press follows what it planned", route.view().following);
		assertNull(act(MapCompanionPanel.Act.FOLLOW));
		assertNull(act(MapCompanionPanel.Act.REROUTE));
		assertNull("ending the run is not the detour's to do", act(MapCompanionPanel.Act.END));

		route.follow(false);
		refresh();
		assertEquals("Follow", act(MapCompanionPanel.Act.FOLLOW).getText());
	}

	/**
	 * The farm card had seven pixels more of its own colour above and below than the task cards beside
	 * it, and bare words where theirs carry their skill's icon, so the three read as one block.
	 */
	@Test
	public void theFarmCardHasTheTaskCardsInsetAndItsSkillsIcon() throws Exception
	{
		List<String> skills = new ArrayList<>();
		GameSprites recording = new GameSprites(null, null, null)
		{
			@Override
			void skill(JLabel label, String name, int box)
			{
				skills.add(name + " " + box);
			}
		};
		Insets[] insets = new Insets[2];
		SwingUtilities.invokeAndWait(() ->
		{
			insets[0] = new FarmRunPanel(runModel(recording)).getInsets();
			insets[1] = new PortTasksPanel(tasks, runModel(recording)).getInsets();
		});
		assertEquals(insets[1], insets[0]);
		assertTrue(skills.toString(), skills.contains("Farming 16"));
	}

	/**
	 * The leg's steps came after the last stop, two stops below the one they lead to, and a stop behind
	 * the player kept every line. The leg sits under its own stop and moves on with it; a finished
	 * stop is one line that keeps its status word.
	 *
	 * <p>This found the leg by its heading, "This leg · 26 tiles". The heading said the stop's own
	 * length again and is gone, so the leg is found by its first step, between its two hairlines.
	 */
	@Test
	public void theLegSitsUnderItsStopAndAStopBehindIsOneLine() throws Exception
	{
		state.acceptFor(identity.id(), EPOCH, run("/contract/farm-run.json"), 1, System.currentTimeMillis());
		follower.sync();
		refresh();
		List<String> first = shown(farm);
		int leg = first.indexOf("Use Explorer's ring 2: Teleport");
		assertTrue(first.toString(), leg > first.indexOf("1. Falador farm") && leg < first.indexOf("2. Catherby"));
		assertTrue("a line over the leg and one under it", ruled(farm));
		assertTrue(first.toString(), first.contains("4. My bank · Visited"));
		assertFalse("a visited stop's way there is spent", first.contains("Draynor Manor Teleport"));

		replant("falador-herb");
		follower.sync();
		refresh();
		List<String> second = shown(farm);
		assertTrue(second.toString(), second.contains("1. Falador farm · Done"));
		assertFalse("a done stop's way there is spent", second.contains("Explorer's ring 2: Teleport"));
		int moved = second.indexOf("Use Catherby tablet");
		assertTrue(second.toString(), moved > second.indexOf("2. Catherby") && moved < second.indexOf("4. My bank · Visited"));
	}

	/** Whether the leg's steps stand between two lines that are drawn. */
	private static boolean ruled(Container parent)
	{
		for (Component child : parent.getComponents())
		{
			if (child instanceof RouteStepsView)
			{
				int at = parent.getComponentZOrder(child);
				return drawn(parent.getComponent(at - 1)) && drawn(parent.getComponent(at + 1));
			}
			if (child instanceof Container && ruled((Container) child))
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * The leg's way line said the way the stop's own line just above it says, "Explorer's ring 2:
	 * Teleport" twice in four lines, and its heading, "This leg · 26 tiles", which this pinned, said
	 * the length at the right edge of the same stop. The stop says both, once.
	 */
	@Test
	public void theStopAloneSaysItsWayAndItsLength() throws Exception
	{
		state.acceptFor(identity.id(), EPOCH, run("/contract/farm-run.json"), 1, System.currentTimeMillis());
		follower.sync();
		refresh();
		List<String> words = shown(farm);
		assertEquals(words.toString(), 1, Collections.frequency(words, "Explorer's ring 2: Teleport"));
		assertEquals(words.toString(), 1, words.stream().filter(line -> line.contains("26")).count());
	}

	/**
	 * The bar and the words counted the stops something can witness, "1 of 3 tracked done" of four
	 * stops on the card. They count every stop now, wherever it is on the list: one done before its
	 * turn, and one that can only be visited, which its own row still calls Visited. A charting task
	 * passed over with Skip is behind the player and was not charted, so it counts for neither.
	 */
	@Test
	public void theCountIsOfEveryStopBehindThePlayer() throws Exception
	{
		RelayResponse.FarmRun herbs = run("/contract/farm-run.json");
		herbs.stops.forEach(stop -> stop.done = stop.visited = false);
		assertEquals("0 of 4", counted(herbs, Collections.emptySet(), Collections.emptySet()));
		assertEquals("done before the stop ahead of it", "1 of 4", counted(herbs, Collections.singleton(2), Collections.emptySet()));
		assertEquals("only visited", "1 of 4", counted(herbs, Collections.emptySet(), Collections.singleton(4)));
		assertEquals("2 of 4", counted(herbs, Collections.singleton(2), Collections.singleton(4)));
		assertEquals("a number that is on no stop", "0 of 4", counted(herbs, Collections.singleton(9), Collections.emptySet()));

		RelayResponse.FarmRun chart = run("/contract/sea-chart-run.json");
		assertEquals("a skipped task is not a charted one", "1 of 4", counted(chart, Collections.singleton(2), Collections.singleton(1)));
		assertEquals("nor when it is charted after all", "2 of 4",
			counted(chart, Collections.singleton(2), new HashSet<>(Arrays.asList(1, 2))));

		state.acceptFor(identity.id(), EPOCH, herbs, 1, System.currentTimeMillis());
		replant("catherby-herb");
		refresh();
		assertTrue(shown(farm).toString(), shown(farm).contains("1. Falador farm") && shown(farm).contains("2. Catherby · Done"));
		assertTrue(shown(farm).toString(), shown(farm).stream().anyMatch(line -> line.startsWith("1 of 4 done")));
		assertEquals(1, ((javax.swing.JProgressBar) bar(farm)).getValue());
	}

	/**
	 * The website sends the beds of one place as one stop, "Falador farm · herb, allotments, flower".
	 * It is one row with one way and one length, it is done when every bed it names is planted, in any
	 * order and with a Reroute between two of them, and then it is one cut line with its word.
	 */
	@Test
	public void aStopOfSeveralBedsIsDoneWhenAllOfThemArePlanted() throws Exception
	{
		String name = "1. Falador farm · herb, allotments, flower";
		RelayResponse.FarmRun run = run("/contract/farm-run.json");
		RelayResponse.FarmStop beds = run.stops.get(0);
		beds.name = name.substring(3);
		beds.patchIds = Arrays.asList("falador-herb", "falador-north-allotment", "falador-south-allotment", "falador-flower");
		run.stops.get(3).visited = false;
		state.acceptFor(identity.id(), EPOCH, run, 1, System.currentTimeMillis());
		refresh();
		List<String> words = shown(farm);
		assertEquals("one length and one way under one name: " + words, Arrays.asList("26t", "Explorer's ring 2: Teleport"),
			words.subList(words.indexOf(name) + 1, words.indexOf(name) + 3));
		assertTrue(words.toString(), words.contains("1 of 4 done · 183 tiles left"));
		SwingUtilities.invokeAndWait(() -> assertTrue("the name wraps beside its length and is not cut",
			label(farm, name).getPreferredSize().width + label(farm, "26t").getPreferredSize().width <= MapCompanionPanel.CARD_WIDTH));

		replant("falador-flower");
		replant("falador-north-allotment");
		replant("falador-herb");
		assertEquals("three of its four beds", 1, state.view().next().n);
		state.acceptFor(identity.id(), EPOCH, run, 2, System.currentTimeMillis());
		assertEquals("rerouted, it still wants the fourth", 1, state.view().next().n);
		replant("falador-south-allotment");
		assertEquals(2, state.view().next().n);
		refresh();
		assertTrue(shown(farm).toString(), shown(farm).contains("2 of 4 done · 157 tiles left"));
		String struck = shown(farm).stream().filter(line -> line.endsWith(" · Done")).findFirst().orElse("");
		assertTrue(struck, struck.startsWith("1. Falador farm · herb, ") && struck.contains("… · Done"));
	}

	/** The count as the words give it and as the bar does, which must agree. */
	private static String counted(RelayResponse.FarmRun run, Set<Integer> done, Set<Integer> visited)
	{
		FarmRunState.View view = new FarmRunState.View(run, done, visited, Collections.emptySet(), true, 0, 1, null, false);
		String count = RunView.through(view) + " of " + run.stops.size();
		assertTrue(RunView.progressLine(view), RunView.progressLine(view).startsWith(count + (view.charting() ? " charted" : " done")));
		return count;
	}

	/**
	 * A farm stop said how far its way was only while it was the leg being walked, in a heading over
	 * its steps, so the stops ahead could not be compared. A stop still ahead that the map priced has
	 * its length at the right edge of its name's row, in the column a charting run's lengths make,
	 * with no word under it since its way is the line below; and the count under the bar says how far
	 * is left. A stop behind the player keeps its one struck line.
	 */
	@Test
	public void aFarmStopAheadSaysItsLengthAtTheRightAndTheCountWhatIsLeft() throws Exception
	{
		state.acceptFor(identity.id(), EPOCH, run("/contract/farm-run.json"), 1, System.currentTimeMillis());
		refresh();
		List<String> words = shown(farm);
		assertTrue(words.toString(), words.contains("2 of 4 done · 55 tiles left"));
		int falador = words.indexOf("1. Falador farm");
		assertEquals("the length follows the name it is beside: " + words, "26t", words.get(falador + 1));
		assertEquals("and the stop's way is still the line under it", "Explorer's ring 2: Teleport", words.get(falador + 2));
		assertEquals("29t", words.get(words.indexOf("2. Catherby") + 1));
		assertFalse("a stop behind the player says no length: " + words, words.contains("140t") || words.contains("128t"));
		assertFalse("no word under a farm stop's length", raw(farm, "26t").contains("<br>"));
		SwingUtilities.invokeAndWait(() ->
		{
			JLabel length = label(farm, "26t");
			JLabel name = label(farm, "1. Falador farm");
			assertSame("on the name's row", name.getParent(), length.getParent());
			assertEquals("at its right edge", BorderLayout.EAST,
				((BorderLayout) length.getParent().getLayout()).getConstraints(length));
			assertEquals("on its first line", JLabel.TOP, length.getVerticalAlignment());
			assertTrue("the name gives up the length's width, so a long one wraps beside it and is not cut: " + name.getText(),
				name.getText().contains("width='" + (MapCompanionPanel.CARD_WIDTH - length.getPreferredSize().width - 4) + "'"));
			assertTrue("a stop with no length keeps the whole width",
				label(farm, "4. My bank · Visited").getText().contains("width='" + MapCompanionPanel.CARD_WIDTH + "'"));
			assertEquals("in the grey a charting run's length has", ColorScheme.LIGHT_GRAY_COLOR, length.getForeground());
		});

		replant("falador-herb");
		refresh();
		words = shown(farm);
		assertTrue(words.toString(), words.contains("3 of 4 done · 29 tiles left"));
		assertFalse("a done stop's length is spent with its way: " + words, words.contains("26t"));
	}

	/**
	 * A stop the map priced nothing for has no length, and then there is no total to give: one stop
	 * in words alone would make "tiles left" a part of the way called the whole. A voyage's stop has
	 * none either, since its Sail step says the distance sailed, and no number is too long for the row.
	 */
	@Test
	public void aFarmStopTheMapDidNotPriceHasNoLengthAndTheCountNoTotal() throws Exception
	{
		RelayResponse.FarmRun herbs = run("/contract/farm-run.json");
		herbs.stops.get(1).costTiles = 0;
		state.acceptFor(identity.id(), EPOCH, herbs, 1, System.currentTimeMillis());
		refresh();
		List<String> words = shown(farm);
		assertTrue(words.toString(), words.contains("2 of 4 done"));
		assertEquals("the priced stop still says its own", "26t", words.get(words.indexOf("1. Falador farm") + 1));
		assertEquals("the other is as it was", "Catherby tablet", words.get(words.indexOf("2. Catherby") + 1));

		RelayResponse.FarmStop stop = new RelayResponse.FarmStop();
		assertEquals(-1, RunView.tiles(stop));
		stop.costTiles = 29;
		assertEquals(29, RunView.tiles(stop));
		stop.costTiles = 100_001;
		assertEquals("bounded as a leg's length is", -1, RunView.tiles(stop));
		stop.costTiles = 29;
		stop.voyage = new RelayResponse.Voyage();
		assertEquals("a voyage's stop is priced by its Sail step", -1, RunView.tiles(stop));
		stop.leg = new RelayResponse.FarmLeg();
		stop.leg.tiles = 0;
		assertEquals("a leg in numbers is the length, nought included", 0, RunView.tiles(stop));
	}

	/**
	 * The next stop had a separate amber "Next" line, and a visited stop kept a white name while the
	 * world map faded its pin with the done ones. The next stop's number is amber, as its pin is, and
	 * a stop behind the player is struck and grey whether done or visited; its word tells them apart.
	 */
	@Test
	public void theNextStopIsItsAmberNumberAndAStopBehindIsStruck() throws Exception
	{
		state.acceptFor(identity.id(), EPOCH, run("/contract/farm-run.json"), 1, System.currentTimeMillis());
		refresh();
		assertFalse(shown(farm).toString(), shown(farm).contains("Next"));
		String next = raw(farm, "1. Falador farm");
		assertTrue(next, next.contains("<b><font color='#f59e0b'>1.</font></b> Falador farm"));
		assertFalse("only the next stop's number", raw(farm, "2. Catherby").contains("#f59e0b"));
		assertTrue(raw(farm, "4. My bank · Visited").contains("<strike>4. My bank</strike>"));
	}

	/**
	 * A stop's picture came from the item it names alone, so a spell such as Draynor Manor Teleport
	 * had none though the leg's steps drew one for the same step, and a stop with no picture lost its
	 * place, moving its way twenty pixels left of the others'. The picture is the one the steps draw, and
	 * every stop of a run keeps a picture's place when any has one; a run with none keeps none.
	 */
	@Test
	public void eachStopShowsTheTeleportItsStepsDrawInOneColumn() throws Exception
	{
		/* The stops' pictures only: the bank checklist's lines ask for theirs too, and have their own test. */
		List<String> asked = new ArrayList<>();
		GameSprites recording = new GameSprites(null, null, null)
		{
			@Override
			void item(JLabel label, int itemId, int box)
			{
				if (!(label instanceof RunView.Picture))
				{
					asked.add("item " + itemId);
				}
			}

			@Override
			void sprite(JLabel label, int spriteId, int box)
			{
				if (!(label instanceof RunView.Picture))
				{
					asked.add("sprite " + spriteId);
				}
			}

			@Override
			void farmTravelItem(JLabel label, String name, int box)
			{
				if (!(label instanceof RunView.Picture))
				{
					asked.add("named " + name);
				}
			}
		};
		RelayResponse.FarmRun herbs = run("/contract/farm-run.json");
		for (RelayResponse.FarmStop stop : herbs.stops)
		{
			stop.done = false;
			stop.visited = false;
		}
		state.acceptFor(identity.id(), EPOCH, herbs, 1, System.currentTimeMillis());
		FarmRunPanel[] card = new FarmRunPanel[1];
		SwingUtilities.invokeAndWait(() ->
		{
			card[0] = new FarmRunPanel(runModel(recording));
			card[0].refresh(true, true);
		});
		assertEquals(Arrays.asList("item 13126", "item 24961", "sprite 1253"), asked);
		assertEquals("the birdhouse's walk keeps a picture's place too", 4, slots(card[0]));

		state.acceptFor(identity.id(), EPOCH, portRun(), 2, System.currentTimeMillis());
		refresh();
		assertEquals("a run with no picture keeps no place for one", 0, slots(ports));
	}

	/**
	 * The bar is drawn while a run is held and never on a card with none: a bar is visible until
	 * told otherwise, and a card with no run once drew an empty one under Start run.
	 *
	 * <p>This asserted that a farm run had no bar, when the bar was the charting run's alone. Every
	 * run says its count in words, so every run now has the bar over them, counting what they count:
	 * a charting run's tasks charted, and any other run's stops behind the player. It counted a farm
	 * run's tracked stops alone, three of the four on the card; it counts every stop now.
	 */
	@Test
	public void theBarIsDrawnForARunAndNeverOnACardWithNone() throws Exception
	{
		FarmRunPanel[] card = new FarmRunPanel[1];
		SwingUtilities.invokeAndWait(() ->
		{
			card[0] = new FarmRunPanel(runModel(sprites));
			card[0].refresh(true, true);
		});
		assertFalse("no run, no bar", drawn(bar(card[0])));

		state.acceptFor(identity.id(), EPOCH, run("/contract/sea-chart-run.json"), 1, System.currentTimeMillis());
		SwingUtilities.invokeAndWait(() -> card[0].refresh(true, true));
		assertTrue("a charting run's", drawn(bar(card[0])));
		javax.swing.JProgressBar charting = (javax.swing.JProgressBar) bar(card[0]);
		assertEquals("one of its four tasks charted", "1 of 4", charting.getValue() + " of " + charting.getMaximum());

		state.acceptFor(identity.id(), EPOCH, run("/contract/farm-run.json"), 2, System.currentTimeMillis());
		SwingUtilities.invokeAndWait(() -> card[0].refresh(true, true));
		assertTrue("and the farm run's that replaced it", drawn(bar(card[0])));
		javax.swing.JProgressBar farm = (javax.swing.JProgressBar) bar(card[0]);
		assertEquals("counting the stops the line under it counts", "2 of 4", farm.getValue() + " of " + farm.getMaximum());
	}

	private static Component bar(Container parent)
	{
		for (Component child : parent.getComponents())
		{
			Component found = child instanceof javax.swing.JProgressBar ? child : child instanceof Container ? bar((Container) child) : null;
			if (found != null)
			{
				return found;
			}
		}
		return null;
	}

	/** Whether a component and everything it sits in is visible. */
	private static boolean drawn(Component component)
	{
		for (Component at = component; at != null; at = at.getParent())
		{
			if (!at.isVisible())
			{
				return false;
			}
		}
		return true;
	}

	/**
	 * A charting stop the player cannot do held the run: only the game's charts tick one, so it stayed
	 * the next stop, and its steps led to it, however many after it were charted. Skip, under the
	 * next stop, passes it over at once and presses Reroute with it in done, which the map reads for
	 * this kind as passed over and never as charted, and answers with the stop moved last.
	 */
	@Test
	public void skipPassesAChartingStopOverAndReroutesWithItLast() throws Exception
	{
		state.acceptFor(identity.id(), EPOCH, run("/contract/sea-chart-run.json"), 1, System.currentTimeMillis());
		refresh();
		assertEquals(2, state.view().next().n);
		assertTrue(shown(farm).toString(), shown(farm).contains("Skip this stop"));

		/* The map's answer: the stop passed over goes last, and the two after it take its number and the next. */
		RelayResponse.FarmRun rerouted = run("/contract/sea-chart-run.json");
		RelayResponse.FarmStop passed = rerouted.stops.remove(1);
		rerouted.stops.get(1).n = 2;
		rerouted.stops.get(2).n = 3;
		passed.n = 4;
		rerouted.stops.add(passed);
		RelayResponse.Directive reply = new RelayResponse.Directive();
		reply.relayEpoch = EPOCH;
		reply.run = rerouted;
		reply.runRevision = 2;
		body = gson.toJson(reply);
		press(farm, "Skip this stop");

		JsonObject reroute = gson.fromJson(sent, JsonObject.class).getAsJsonObject("reroute");
		assertEquals("the stop passed over, as done", "[2]", reroute.get("done").toString());
		assertEquals("and the map's own tick, as before", "[1]", reroute.get("visited").toString());
		refresh();
		FarmRunState.View view = state.view();
		assertEquals("the run moves on to the task after it", rerouted.stops.get(1).name, view.next().name);
		assertFalse("and the one passed over is still to do, last", view.done.contains(4));
		assertFalse("nothing is struck for it", shown(farm).stream().anyMatch(line -> line.endsWith("Skipped")));
	}

	/**
	 * A map that refuses the Reroute still leaves the stop passed over here, struck and saying so, since
	 * the player said to; with one stop left there is nothing to pass it over for, and a farm run's
	 * stops are ticked by its own evidence, so neither offers Skip.
	 */
	@Test
	public void aSkippedStopSaysSoAndSkipNeedsAnotherChartingStopLeft() throws Exception
	{
		state.acceptFor(identity.id(), EPOCH, run("/contract/sea-chart-run.json"), 1, System.currentTimeMillis());
		refresh();
		status = 409;
		body = "{\"reason\":\"no_sea_charts\",\"error\":\"Turn on Sea charts charted.\"}";
		press(farm, "Skip this stop");
		refresh();
		assertEquals(3, state.view().next().n);
		assertTrue(shown(farm).toString(), shown(farm).stream().anyMatch(line -> line.endsWith(" · Skipped")));
		assertTrue("stops 3 and 4 are left, so it is offered for 3", shown(farm).contains("Skip this stop"));

		/* Stop 3 charted: only 4 is left, and the skipped stop stays passed over through the map's frame. */
		RelayResponse.FarmRun charted = run("/contract/sea-chart-run.json");
		charted.stops.get(2).visited = true;
		state.acceptFor(identity.id(), EPOCH, charted, 2, System.currentTimeMillis());
		refresh();
		assertEquals(4, state.view().next().n);
		assertFalse(shown(farm).toString(), shown(farm).contains("Skip this stop"));
		RelayResponse.FarmRun all = run("/contract/sea-chart-run.json");
		all.stops.get(2).visited = true;
		all.stops.get(3).visited = true;
		state.acceptFor(identity.id(), EPOCH, all, 3, System.currentTimeMillis());
		assertEquals("what the run came to keeps the two apart", "Run finished · 1 skipped, 3 charted",
			RunView.progressLine(state.view()));

		state.acceptFor(identity.id(), EPOCH, run("/contract/farm-run.json"), 4, System.currentTimeMillis());
		refresh();
		assertFalse("a farm run never offers it", shown(farm).contains("Skip this stop"));
	}

	/**
	 * A sea charting run was eight sentences at one weight, each with "Sail 71 tiles" in grey under
	 * it, and a charted task stayed three struck lines. A stop the map gives a tool and a leg in
	 * numbers is one row to scan: the tool's picture, the task, and the leg's length at the right
	 * edge. The count says how far is left, and a charted stop is one cut line with its word.
	 */
	@Test
	public void aChartingStopIsItsToolsPictureItsTaskAndItsLength() throws Exception
	{
		List<String> asked = new ArrayList<>();
		GameSprites recording = new GameSprites(null, null, null)
		{
			@Override
			void farmTravelItem(JLabel label, String name, int box)
			{
				asked.add(name);
			}
		};
		state.acceptFor(identity.id(), EPOCH, run("/contract/sea-chart-run.json"), 1, System.currentTimeMillis());
		FarmRunPanel[] card = new FarmRunPanel[1];
		SwingUtilities.invokeAndWait(() ->
		{
			card[0] = new FarmRunPanel(runModel(recording));
			card[0].refresh(true, true);
		});
		assertEquals("the stops still ahead, each by its task's tool", Arrays.asList("Spyglass", "Captain's log", "Current duck"), asked);
		String words = String.join("\n", SidebarWords.words(card[0]));
		assertTrue(words, words.contains("1 of 4 charted · 122 tiles left"));
		assertTrue("a leg's length over its way: " + words, words.contains("71tsail") && words.contains("20twalk"));
		assertFalse("and not the line it replaced", words.contains("Sail 71 tiles"));
		assertTrue("the charted stop is cut to one line with its word", words.contains("… · Charted"));
		/* The card's margin is narrower than a length, so a name wrapped at the card's width was cut by it. */
		SwingUtilities.invokeAndWait(() ->
		{
			JLabel length = label(card[0], "71tsail");
			JLabel name = (JLabel) ((BorderLayout) length.getParent().getLayout()).getLayoutComponent(BorderLayout.CENTER);
			assertTrue("the task gives up its picture's and its length's width, so it wraps beside them: " + name.getText(),
				name.getText().contains("width='" + (MapCompanionPanel.CARD_WIDTH - 20 - length.getPreferredSize().width - 4) + "'"));
		});
	}

	/**
	 * Before you leave was closed with no count, and open it was grey words alone, "not on you" at
	 * the end of one line in the same ink as the seeds. Closed, it now says how many teleports are not
	 * on you; open, each line has its picture, and a teleport not on you is amber beside its greyed
	 * picture. A line nothing here can check makes no claim either way.
	 */
	@Test
	public void beforeYouLeaveCountsWhatIsNotOnYouAndPicturesEachLine() throws Exception
	{
		List<String> asked = new ArrayList<>();
		GameSprites recording = new GameSprites(null, null, null)
		{
			@Override
			void item(JLabel label, int itemId, int box)
			{
				if (label instanceof RunView.Picture)
				{
					asked.add("item " + itemId);
				}
			}

			@Override
			void farmTravelItem(JLabel label, String name, int box)
			{
				if (label instanceof RunView.Picture)
				{
					asked.add("named " + name);
				}
			}

			@Override
			void itemNamed(JLabel label, String name, int box)
			{
				asked.add("supply " + name);
			}
		};
		RelayResponse.FarmRun herbs = run("/contract/farm-run.json");
		herbs.bring.add(teleport("Stony basalt"));
		herbs.bring.add(teleport("Skills necklace"));
		state.acceptFor(identity.id(), EPOCH, herbs, 1, System.currentTimeMillis());
		state.carried(Collections.singletonList("skillsNecklace"));
		FarmRunPanel[] card = new FarmRunPanel[1];
		SwingUtilities.invokeAndWait(() ->
		{
			card[0] = new FarmRunPanel(runModel(recording));
			card[0].refresh(true, true);
		});
		List<String> closed = shown(card[0]);
		assertTrue(closed.toString(), closed.contains("▸ Before you leave · 1 not on you"));
		assertEquals("amber while it counts", MapPin.AMBER, opener(card[0]).getForeground());

		SwingUtilities.invokeAndWait(() -> opener(card[0]).doClick());
		SwingUtilities.invokeAndWait(() -> card[0].refresh(true, true));
		List<String> open = shown(card[0]);
		assertTrue("open, the lines say it: " + open, open.contains("▾ Before you leave"));
		assertEquals(Arrays.asList("item 13126", "item 24961", "supply 2 herb seeds", "supply Rake",
			"named Stony basalt", "named Skills necklace"), asked);
		Object[] drawn = new Object[4];
		SwingUtilities.invokeAndWait(() ->
		{
			JLabel absent = label(card[0], "Stony basalt · not on you");
			JLabel carried = label(card[0], "Skills necklace");
			drawn[0] = absent.getForeground();
			drawn[1] = picture(absent).faded;
			drawn[2] = carried.getForeground();
			drawn[3] = picture(carried).faded;
		});
		assertEquals(MapPin.AMBER, drawn[0]);
		assertEquals(true, drawn[1]);
		assertEquals(ColorScheme.LIGHT_GRAY_COLOR, drawn[2]);
		assertEquals(false, drawn[3]);

		SwingUtilities.invokeAndWait(() -> opener(card[0]).doClick());
		state.carried(Arrays.asList("skillsNecklace", "stonyBasalt"));
		SwingUtilities.invokeAndWait(() -> card[0].refresh(true, true));
		assertTrue("nothing missing, nothing added", shown(card[0]).contains("▸ Before you leave"));
		assertEquals(ColorScheme.LIGHT_GRAY_COLOR, opener(card[0]).getForeground());
	}

	private static RelayResponse.FarmBring teleport(String name)
	{
		RelayResponse.FarmBring line = new RelayResponse.FarmBring();
		line.kind = "teleport";
		line.name = name;
		return line;
	}

	/** The checklist's opener, whatever its count says. */
	private static AbstractButton opener(Component component)
	{
		if (component instanceof AbstractButton && plain(((AbstractButton) component).getText()).contains("Before you leave"))
		{
			return (AbstractButton) component;
		}
		if (component instanceof Container)
		{
			for (Component child : ((Container) component).getComponents())
			{
				AbstractButton found = opener(child);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
	}

	/** The picture on a checklist line's own row. */
	private static RunView.Picture picture(JLabel line)
	{
		List<Component> row = new ArrayList<>();
		gather(line.getParent(), row);
		for (Component part : row)
		{
			if (part instanceof RunView.Picture)
			{
				return (RunView.Picture) part;
			}
		}
		return null;
	}

	private static void gather(Component component, List<Component> out)
	{
		out.add(component);
		if (component instanceof Container)
		{
			for (Component child : ((Container) component).getComponents())
			{
				gather(child, out);
			}
		}
	}

	/** A courier with every crate delivered is finished, and greyed as a finished stop is. */
	@Test
	public void aDeliveredCourierIsGreyed() throws Exception
	{
		PortTaskReader delivered = new PortTaskReader(game.client(), new CargoHolds())
		{
			@Override
			List<Slot> latest()
			{
				return Arrays.asList(
					new PortTaskReader.Slot(0, PortTaskReader.COURIER, 6, HONEY, "Catherby", "Port Sarim", 3, 3, 3, 0, null, 0),
					new PortTaskReader.Slot(1, PortTaskReader.BOUNTY, 438, "Port Sarim tern bounty", null, "Port Sarim", 15, 0, 0, 9, "Tern feather", 0));
			}

			@Override
			Integer latestHold()
			{
				return 30;
			}
		};
		Color[] colours = new Color[2];
		SwingUtilities.invokeAndWait(() ->
		{
			PortTasksPanel card = new PortTasksPanel(delivered, runModel(sprites));
			card.refresh(true, true);
			colours[0] = label(card, HONEY).getForeground();
			colours[1] = label(card, "Port Sarim tern bounty").getForeground();
		});
		assertEquals(ColorScheme.MEDIUM_GRAY_COLOR, colours[0]);
		assertEquals("a task still to do stays white", Color.WHITE, colours[1]);
	}

	/**
	 * The game is read into a new list of slots on every tick, so a card that asked whether the list
	 * was the same object drew a held task again each second. It asks whether the reading differs.
	 */
	@Test
	public void theSameTasksReadAgainAreNotDrawnAgain() throws Exception
	{
		int[] collected = {0};
		PortTaskReader ticking = new PortTaskReader(game.client(), new CargoHolds())
		{
			@Override
			List<Slot> latest()
			{
				return Arrays.asList(
					new PortTaskReader.Slot(0, PortTaskReader.COURIER, 6, HONEY, "Catherby", "Port Sarim", 3, collected[0], 0, 0, null, 0),
					PortTaskReader.Slot.plain(1, PortTaskReader.EMPTY));
			}

			@Override
			Integer latestHold()
			{
				return 30;
			}
		};
		SwingUtilities.invokeAndWait(() ->
		{
			PortTasksPanel card = new PortTasksPanel(ticking, runModel(sprites));
			card.refresh(true, true);
			JLabel drawn = label(card, HONEY);
			card.refresh(true, true);
			assertSame("a second reading of the same tasks leaves the rows as they are", drawn, label(card, HONEY));

			collected[0] = 1;
			card.refresh(true, true);
			assertNotSame("a crate collected is a different reading, and is drawn", drawn, label(card, HONEY));
			assertTrue(label(card, "1/3") != null);
		});
	}

	/**
	 * An idle task said how far along it was inside a sentence under its name. It is a count at the
	 * right edge of the name's row now, top-aligned, so the tasks' counts are read down one edge; the
	 * name gives up the count's width, the line under it keeps the card's, and a finished courier's
	 * count is greyed with its name.
	 */
	@Test
	public void anIdleTasksProgressIsACountAtTheRightOfItsName() throws Exception
	{
		PortTaskReader held = new PortTaskReader(game.client(), new CargoHolds())
		{
			@Override
			List<Slot> latest()
			{
				return Arrays.asList(
					new PortTaskReader.Slot(0, PortTaskReader.COURIER, 6, HONEY, "Catherby", "Port Sarim", 3, 3, 3, 0, null, 0),
					new PortTaskReader.Slot(1, PortTaskReader.COURIER, 7, "Port Khazard fruit delivery", "Brimhaven", "Port Khazard", 3, 1, 0, 0, null, 0),
					new PortTaskReader.Slot(2, PortTaskReader.BOUNTY, 438, "Port Sarim tern bounty", null, "Port Sarim", 15, 0, 0, 9, "Tern feather", 0));
			}

			@Override
			Integer latestHold()
			{
				return 30;
			}
		};
		SwingUtilities.invokeAndWait(() ->
		{
			PortTasksPanel card = new PortTasksPanel(held, runModel(sprites));
			card.refresh(true, true);
			List<String> words = shown(card);
			assertEquals("each count follows its task's name, before the line under it: " + words,
				Arrays.asList(HONEY, "3/3", "Delivered", "Port Khazard fruit delivery", "1/3", "Collect at Brimhaven for Port Khazard",
					"Port Sarim tern bounty", "6/15", "Tern feather · hand in at Port Sarim"),
				words.subList(words.indexOf(HONEY), words.indexOf(HONEY) + 9));
			JLabel count = label(card, "1/3");
			JLabel name = label(card, "Port Khazard fruit delivery");
			assertSame("on the name's row", name.getParent(), count.getParent());
			assertEquals("at its right edge", BorderLayout.EAST, ((BorderLayout) count.getParent().getLayout()).getConstraints(count));
			assertEquals("on its first line", JLabel.TOP, count.getVerticalAlignment());
			assertTrue("the name gives up the count's width: " + name.getText(),
				name.getText().contains("width='" + (MapCompanionPanel.CARD_WIDTH - count.getPreferredSize().width - 4) + "'"));
			assertTrue("the line under it keeps the card's", label(card, "Collect at Brimhaven for Port Khazard").getText()
				.contains("width='" + MapCompanionPanel.CARD_WIDTH + "'"));
			assertEquals("a finished courier's count is greyed with its name", ColorScheme.MEDIUM_GRAY_COLOR,
				label(card, "3/3").getForeground());
			assertEquals(ColorScheme.LIGHT_GRAY_COLOR, count.getForeground());
		});
	}

	/**
	 * A task was words alone. The crate or the part it is about is drawn at its left, from the item the
	 * game's own table gives: a port's crates wear its colours, so three couriers are told apart as
	 * they are in the hold. A delivered task's picture fades with its words, and a task whose item was
	 * not read keeps the place, so the names start in one column.
	 */
	@Test
	public void eachTaskIsDrawnBesideItsCrateOrPart() throws Exception
	{
		List<String> asked = new ArrayList<>();
		PortTaskReader held = holding(Arrays.asList(
			new PortTaskReader.Slot(0, PortTaskReader.COURIER, 6, HONEY, "Catherby", "Port Sarim", 3, 3, 3, 0, null, 32_435),
			new PortTaskReader.Slot(1, PortTaskReader.COURIER, 7, "Port Khazard fruit delivery", "Brimhaven", "Port Khazard", 3, 1, 0, 0, null, 0),
			new PortTaskReader.Slot(2, PortTaskReader.BOUNTY, 438, "Port Sarim tern bounty", null, "Port Sarim", 15, 0, 0, 9, "Tern feather", 32_000)));
		SwingUtilities.invokeAndWait(() ->
		{
			PortTasksPanel card = new PortTasksPanel(held, runModel(recordingTasks(asked)));
			card.refresh(true, true);
			assertEquals(Arrays.asList("32435 faded", "0", "32000"), asked);
			card.setSize(MapCompanionPanel.CARD_WIDTH + 16, card.getPreferredSize().height);
			layout(card);
			int column = left(card, HONEY);
			assertEquals("a picture and its gap in from the card's own words", left(card, PortTasksPanel.BOARD_ONCE) + 20, column);
			for (String words : Arrays.asList("Delivered", "Port Khazard fruit delivery", "Collect at Brimhaven for Port Khazard",
				"Port Sarim tern bounty", "Tern feather · hand in at Port Sarim"))
			{
				assertEquals(words, column, left(card, words));
			}
			assertTrue("the line under a name keeps to what is left beside the picture",
				label(card, "Delivered").getText().contains("width='" + RunView.BESIDE + "'"));
		});
	}

	/**
	 * A port-task run's stops named their tasks in words alone. The map sends a task by its id, and
	 * this client's slots say which item it is about, so each task's line has its picture once the
	 * slots are read, and keeps it after a slot lets go of a task the run still lists.
	 */
	@Test
	public void aRunsTasksShowWhatEachIsAbout() throws Exception
	{
		List<String> asked = new ArrayList<>();
		List<PortTaskReader.Slot> read = new ArrayList<>();
		PortTasksPanel[] card = new PortTasksPanel[1];
		state.acceptFor(identity.id(), EPOCH, portRun(), 1, System.currentTimeMillis());
		SwingUtilities.invokeAndWait(() ->
		{
			card[0] = new PortTasksPanel(holding(read), runModel(recordingTasks(asked)));
			card[0].refresh(true, true);
			assertEquals("nothing to draw before the slots are read", Collections.emptyList(), asked);

			read.add(new PortTaskReader.Slot(2, PortTaskReader.COURIER, 121, "Ardougne sand delivery", "Port Khazard", "Ardougne", 3, 3, 0, 0, null, 32_500));
			read.add(new PortTaskReader.Slot(3, PortTaskReader.BOUNTY, 466, "Brimhaven osprey bounty", null, "Brimhaven", 15, 0, 0, 9, "Osprey feather", 31_900));
			card[0].refresh(true, true);
			assertEquals("the sand, the hunt and the hand-in, and nothing for the stop behind",
				Arrays.asList("32500", "31900", "31900"), asked);

			asked.clear();
			read.set(1, empty(3));
			state.accept(rerouted(), 2, System.currentTimeMillis());
			card[0].refresh(true, true);
			assertEquals("the feather is still the bounty's", Arrays.asList("32500", "31900", "31900"), asked);
		});
	}

	/** The port-task run again, as Reroute's answer sends it: the same run, under a later revision. */
	private RelayResponse.FarmRun rerouted()
	{
		try
		{
			return portRun();
		}
		catch (Exception e)
		{
			throw new AssertionError(e);
		}
	}

	private PortTaskReader holding(List<PortTaskReader.Slot> held)
	{
		return new PortTaskReader(game.client(), new CargoHolds())
		{
			@Override
			List<Slot> latest()
			{
				return held.isEmpty() ? null : new ArrayList<>(held);
			}
		};
	}

	/** Each task's picture as it is asked for: its item, and whether it is drawn faded. */
	private static GameSprites recordingTasks(List<String> asked)
	{
		return new GameSprites(null, null, null)
		{
			@Override
			void item(JLabel label, int itemId, int box)
			{
				if (label instanceof RunView.Picture)
				{
					asked.add(itemId + (((RunView.Picture) label).faded ? " faded" : ""));
				}
			}
		};
	}

	/** Where a shown label's words start, from the card's own left edge. */
	private static int left(Container card, String words)
	{
		JLabel label = label(card, words);
		return SwingUtilities.convertPoint(label, 0, 0, card).x;
	}

	private static void layout(Container parent)
	{
		parent.doLayout();
		for (Component child : parent.getComponents())
		{
			if (child instanceof Container)
			{
				layout((Container) child);
			}
		}
	}

	/** The raw text of the shown label whose words are these, tags and all. */
	private static String raw(Component root, String words) throws Exception
	{
		String[] text = new String[1];
		SwingUtilities.invokeAndWait(() -> text[0] = label(root, words).getText());
		return text[0];
	}

	private static JLabel label(Component component, String words)
	{
		if (!component.isVisible())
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
				JLabel found = label(child, words);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
	}

	/** Shown labels with no words that hold a picture's 16 pixels: the stops' picture places. */
	private static int slots(Component component) throws Exception
	{
		int[] count = new int[1];
		SwingUtilities.invokeAndWait(() -> count[0] = countSlots(component));
		return count[0];
	}

	private static int countSlots(Component component)
	{
		if (!component.isVisible())
		{
			return 0;
		}
		int count = 0;
		if (component instanceof JLabel && plain(((JLabel) component).getText()).isEmpty()
			&& component.getPreferredSize().width == 16 && component.getPreferredSize().height == 16)
		{
			count++;
		}
		if (component instanceof Container)
		{
			for (Component child : ((Container) component).getComponents())
			{
				count += countSlots(child);
			}
		}
		return count;
	}

	private JButton act(MapCompanionPanel.Act act) throws Exception
	{
		JButton[] button = new JButton[1];
		SwingUtilities.invokeAndWait(() -> button[0] = farm.actButton(act));
		return button[0];
	}

	private static RunView runView(Component component)
	{
		if (component instanceof RunView)
		{
			return (RunView) component;
		}
		if (component instanceof Container)
		{
			for (Component child : ((Container) component).getComponents())
			{
				RunView found = runView(child);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
	}

	/** Lumbridge Castle bank, picked from the search: a destination of the player's own. */
	private static RelayResponse.Destination bank()
	{
		RelayResponse.Destination bank = new RelayResponse.Destination();
		bank.name = "Lumbridge Castle bank";
		bank.x = 3208;
		bank.y = 3220;
		bank.plane = 2;
		return bank;
	}

	/** A replant this client watched, as the farming reader reports one. */
	private void replant(String patch)
	{
		CompanionSnapshot.Patch replanted = new CompanionSnapshot.Patch();
		replanted.id = patch;
		replanted.state = "growing";
		replanted.completionId = "replanted-" + patch;
		replanted.completedMsAgo = 0L;
		state.observe(Collections.singletonList(replanted), null, null, System.currentTimeMillis());
	}

	/** Pick a kind of run in the farm card's picker, as the player does. */
	private void choose(String kind) throws Exception
	{
		choose(farm, kind);
	}

	private static void choose(Component card, String kind) throws Exception
	{
		SwingUtilities.invokeAndWait(() -> combo(card).setSelectedItem(kind));
	}

	/**
	 * A birdhouse said "Done · seeded sighting", and before that, in 10px, "Tracked by Time Tracking
	 * sightings"; every checklist teleport said "· 1 leg". Time Tracking is still named as the
	 * evidence, in the words a player uses, and a teleport says its legs only when it serves several.
	 *
	 * <p>What will tick a birdhouse stood under each one still ahead, four times on a birdhouse run,
	 * and this found it under the third stop with two before it. It is said under the birdhouse the
	 * player is on, and nowhere else, since 26 December 2026.
	 */
	@Test
	public void aRunSaysItsEvidenceInThePlayersWords() throws Exception
	{
		RelayResponse.FarmRun herbs = run("/contract/farm-run.json");
		RelayResponse.FarmStop birdhouse = herbs.stops.get(2);
		assertEquals("Done · seen by Time Tracking", RunView.status(new FarmRunState.View(herbs, Collections.singleton(3),
			Collections.emptySet(), Collections.emptySet(), true, 0, 1, null, false), birdhouse));

		birdhouse.done = false;
		herbs.bring.get(0).uses = 2;
		state.acceptFor(identity.id(), EPOCH, herbs, 1, System.currentTimeMillis());
		refresh();
		SwingUtilities.invokeAndWait(() -> opener(farm).doClick());
		refresh();
		assertFalse("two stops are before it: " + shown(farm), shown(farm).contains(RunView.BIRDHOUSE_PENDING));
		replant("falador-herb");
		replant("catherby-herb");
		refresh();
		List<String> words = shown(farm);
		assertEquals(words.toString(), 1, Collections.frequency(words, RunView.BIRDHOUSE_PENDING));
		assertTrue(words.toString(), words.contains("Explorer's ring 2 · 2 legs"));
		assertTrue(words.toString(), words.contains("Catherby tablet"));
		/*
		 * Once 10px under lines of 11. The card's lines are all RuneLite's small face at its own size now,
		 * so this asks for the face of the line beside it rather than for a size, which said 11 until
		 * the sidebar stopped shrinking RuneLite's fonts.
		 */
		java.awt.Font[] fonts = new java.awt.Font[2];
		SwingUtilities.invokeAndWait(() ->
		{
			fonts[0] = label(farm, RunView.BIRDHOUSE_PENDING).getFont();
			fonts[1] = label(farm, "Explorer's ring 2 · 2 legs").getFont();
		});
		assertEquals("as large as the lines around it", fonts[1], fonts[0]);
	}

	/**
	 * While a run was planned the card was one full-width End run over "Planning run…", and the run
	 * chosen was gone. It names the run, and the button that calls the plan off says so.
	 */
	@Test
	public void aRunBeingPlannedIsNamedAndOffersCancel() throws Exception
	{
		FarmRunClient waiting = new FarmRunClient(neverAnswering(), gson, game.client(), thread, pairing, identity,
			state, destinations, route);
		FarmRunPanel[] card = new FarmRunPanel[1];
		SwingUtilities.invokeAndWait(() ->
		{
			card[0] = new FarmRunPanel(new RunView.Model(state, waiting, follower, route, shortest, sprites, config, store));
			card[0].refresh(true, true);
		});
		choose(card[0], "Herb run");
		press(card[0], "Start run");
		SwingUtilities.invokeAndWait(() -> card[0].refresh(true, true));
		List<String> planning = shown(card[0]);
		assertTrue(planning.toString(), planning.contains("Planning Herb run…"));
		assertTrue(planning.toString(), planning.contains("Cancel"));
		assertFalse(planning.toString(), planning.contains("End run"));
		assertTrue(enabled(card[0], "Cancel"));
	}

	/** "Ready now ▾" alone read as a status. Closed, the picker names what it picks; its list stays plain. */
	@Test
	public void theClosedPickerNamesWhatItPicks() throws Exception
	{
		String[] drawn = new String[2];
		SwingUtilities.invokeAndWait(() ->
		{
			@SuppressWarnings("unchecked")
			ListCellRenderer<Object> rows = (ListCellRenderer<Object>) combo(farm).getRenderer();
			drawn[0] = ((JLabel) rows.getListCellRendererComponent(new JList<>(), "Ready now", -1, false, false)).getText();
			drawn[1] = ((JLabel) rows.getListCellRendererComponent(new JList<>(), "Ready now", 0, false, false)).getText();
		});
		assertEquals("Run: Ready now", drawn[0]);
		assertEquals("Ready now", drawn[1]);
	}

	/**
	 * After End run the kind of run was greyed with Start run for the wait between presses, though
	 * choosing asks the map nothing, and neither said why. The picker stays; Start run waits and says
	 * how long, on this card and on Port tasks, which the same wait holds.
	 */
	@Test
	public void theWaitBetweenPressesHoldsStartRunAndNotThePicker() throws Exception
	{
		state.acceptFor(identity.id(), EPOCH, run("/contract/farm-run.json"), 1, System.currentTimeMillis());
		refresh();
		status = 204;
		press(farm, "End run");
		refresh();
		assertTrue(route.pressWait(System.currentTimeMillis()) > 0L);
		assertTrue(combo(farm).isEnabled());
		choose("Herb run");
		assertFalse(enabled(farm, "Start run"));
		assertTrue(tip(farm), tip(farm).startsWith("The map asked to wait: "));
		assertFalse(enabled(ports, "Start run"));
		assertTrue(tip(ports), tip(ports).startsWith("The map asked to wait: "));
	}

	/**
	 * The farm card's Start run had no tooltip, where Port tasks' says what its press asks the map. It
	 * says the same of its own; the wait between presses still takes the tooltip over, as above.
	 */
	@Test
	public void theFarmCardsStartRunSaysWhatItAsks() throws Exception
	{
		/* A preset, which needs no sharing choice, so the button is a press and not held back by one. */
		choose("Herb run");
		refresh();
		assertTrue(enabled(farm, "Start run"));
		assertEquals("Ask the map for the run chosen above, starting from where you stand", tip(farm));
	}

	/** Start run's tooltip on a card, or "" with none. */
	private static String tip(Component card) throws Exception
	{
		String[] tip = new String[1];
		SwingUtilities.invokeAndWait(() -> tip[0] = button(card, "Start run").getToolTipText());
		return tip[0] == null ? "" : tip[0];
	}

	/** Calls queued on a dispatcher that never runs them: a press stays in flight for the whole test. */
	private static OkHttpClient neverAnswering()
	{
		AbstractExecutorService never = new AbstractExecutorService()
		{
			@Override
			public void execute(Runnable command)
			{
			}

			@Override
			public void shutdown()
			{
			}

			@Override
			public List<Runnable> shutdownNow()
			{
				return Collections.emptyList();
			}

			@Override
			public boolean isShutdown()
			{
				return false;
			}

			@Override
			public boolean isTerminated()
			{
				return false;
			}

			@Override
			public boolean awaitTermination(long timeout, TimeUnit unit)
			{
				return true;
			}
		};
		return new OkHttpClient.Builder().dispatcher(new Dispatcher(never)).build();
	}

	private static JComboBox<?> combo(Component component)
	{
		if (component instanceof JComboBox)
		{
			return (JComboBox<?>) component;
		}
		if (component instanceof Container)
		{
			for (Component child : ((Container) component).getComponents())
			{
				JComboBox<?> found = combo(child);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
	}

	/** Whether a shown button with these words can be pressed. */
	private static boolean enabled(Component root, String words) throws Exception
	{
		boolean[] enabled = new boolean[1];
		SwingUtilities.invokeAndWait(() ->
		{
			AbstractButton button = button(root, words);
			enabled[0] = button != null && button.isEnabled();
		});
		return enabled[0];
	}

	/** A click that does what a click does, enabled or not: a disabled button takes no press. */
	private static void click(Component root, String words) throws Exception
	{
		SwingUtilities.invokeAndWait(() -> button(root, words).doClick());
	}

	private RelayResponse.FarmRun portRun() throws Exception
	{
		return run("/contract/port-task-run.json");
	}

	private RelayResponse.FarmRun run(String fixture) throws Exception
	{
		String json = new String(getClass().getResourceAsStream(fixture).readAllBytes(), StandardCharsets.UTF_8);
		return gson.fromJson(json, RelayResponse.FarmRun.class);
	}

	private static PortTaskReader.Slot courier(int slot, int taskId, int taken, int delivered)
	{
		return new PortTaskReader.Slot(slot, PortTaskReader.COURIER, taskId, null, null, null, 3, taken, delivered, 0, null, 0);
	}

	private static PortTaskReader.Slot bounty(int slot, int taskId, int remaining)
	{
		return new PortTaskReader.Slot(slot, PortTaskReader.BOUNTY, taskId, null, null, null, 15, 0, 0, remaining, "Osprey feather", 0);
	}

	private static PortTaskReader.Slot empty(int slot)
	{
		return PortTaskReader.Slot.plain(slot, PortTaskReader.EMPTY);
	}

	/** Both cards, as the sidebar's one-second refresh does them. */
	private void refresh() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			farm.refresh(true, true);
			ports.refresh(true, true);
		});
	}

	/** A click on a button the player can see and press, on the event thread as Swing makes it. */
	private static void press(Component root, String words) throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			AbstractButton button = button(root, words);
			assertTrue("no " + words + " to press: " + shown(root), button != null && button.isEnabled());
			button.doClick();
		});
	}

	private static AbstractButton button(Component component, String words)
	{
		if (!component.isVisible())
		{
			return null;
		}
		if (component instanceof AbstractButton && words.equals(((AbstractButton) component).getText()))
		{
			return (AbstractButton) component;
		}
		if (component instanceof Container)
		{
			for (Component child : ((Container) component).getComponents())
			{
				AbstractButton found = button(child, words);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
	}

	/** The words on screen, in order: every label and button shown, inside parents that are shown. */
	private static List<String> shown(Component root)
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
		String text = component instanceof JLabel ? ((JLabel) component).getText()
			: component instanceof AbstractButton ? ((AbstractButton) component).getText() : null;
		if (text != null && !text.isEmpty())
		{
			out.add(plain(text));
		}
		if (component instanceof Container)
		{
			for (Component child : ((Container) component).getComponents())
			{
				collect(child, out);
			}
		}
	}

	/** A label's words as a player reads them: its markup dropped and its escapes read back. */
	private static String plain(String text)
	{
		return text == null ? "" : text.replaceAll("<[^>]+>", "").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").trim();
	}

	/**
	 * Calls run on the thread that makes them and are answered here, never sent: a press has landed
	 * when it returns, and no test waits on another thread for it.
	 */
	private OkHttpClient answering()
	{
		AbstractExecutorService inline = new AbstractExecutorService()
		{
			@Override
			public void execute(Runnable command)
			{
				command.run();
			}

			@Override
			public void shutdown()
			{
			}

			@Override
			public List<Runnable> shutdownNow()
			{
				return Collections.emptyList();
			}

			@Override
			public boolean isShutdown()
			{
				return false;
			}

			@Override
			public boolean isTerminated()
			{
				return false;
			}

			@Override
			public boolean awaitTermination(long timeout, TimeUnit unit)
			{
				return true;
			}
		};
		return new OkHttpClient.Builder().dispatcher(new Dispatcher(inline)).addInterceptor(chain ->
		{
			asked++;
			Buffer buffer = new Buffer();
			if (chain.request().body() != null)
			{
				chain.request().body().writeTo(buffer);
			}
			sent = buffer.readUtf8();
			return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(status).message("")
				.header("X-Companion-Relay-Epoch", EPOCH)
				.body(ResponseBody.create(MediaType.get("application/json"), body)).build();
		}).build();
	}
}
