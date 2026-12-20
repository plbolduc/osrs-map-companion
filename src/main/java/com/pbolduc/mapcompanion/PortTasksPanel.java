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

import com.google.inject.Inject;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.annotation.*;
import javax.swing.*;
import static com.pbolduc.mapcompanion.MapCompanionPanel.*;
import static com.pbolduc.mapcompanion.PortTaskReader.*;
import static net.runelite.client.ui.ColorScheme.*;

/**
 * The port tasks this character holds, what each still asks, and the run that does them, in Home.
 *
 * <p>The tasks are read in this client and drawn from the reading alone ({@link PortTaskReader}):
 * no table and no request. The Hub's Sailing plugins already draw the tasks over the game, so this
 * says the one line each that a player plans by — where the crates wait and where they go, or a
 * bounty's part and the board it goes back to — with how far along the task is as a count at the
 * right of its name, so the counts are read down one edge. Shown while the choice is on and
 * something is held or unreadable, through a hop from the reading before it; a slot the client
 * could not read is said, never folded into the free ones.
 *
 * <p>What those plugins do not draw is the order. <b>Start run</b> asks the map for it — the
 * couriers as one run within the hold, then each bounty out and back — and the run is followed
 * here as a farm run is followed on its card ({@link RunView}): numbered stops, the leg's steps
 * and its voyage on the world map, ticked by the slots' own counters. While a run is held the
 * per-task lines step aside, since every stop says its tasks in the order they are done. It is
 * offered only with Boats and moorings shared too: a run sails the player's own boat, and the map
 * plans no voyage from a boat it was never told about. Nor beside a farm run still being walked:
 * the map keeps one run a member, so a Start here would replace it.
 *
 * <p>EDT only. The reading is immutable and replaced whole, so an unchanged one rebuilds nothing.
 */
final class PortTasksPanel extends JPanel
{
	private static final int WIDTH = CARD_TEXT_WIDTH;
	private static final Color MUTED = SUBTLE;
	static final String NEEDS_BOATS = Words.of("port.needsBoats"), AFTER_FARM_RUN = Words.of("port.afterRun"),
		BOARD_ONCE = Words.of("port.boardOnce");
	private static final String START_TIP = Words.of("port.startTip");
	private final PortTaskReader reader;
	private final ConfigStore settings;
	private final FarmRunClient client;
	private final DestinationRoute routes;
	private final JPanel body = new JPanel();
	/* The card's width, as the farm run's Start run is: it acts, so it is a button and not a link. */
	private final JButton start = smallButton("Start run");
	private final JLabel hint = MapCompanionPanel.label(MUTED);
	private final JPanel starter = new JPanel(new GridLayout(1, 1));
	private final RunView run;
	private List<Slot> shown;
	private Integer shownHold;
	private boolean shownRunning;

	@Inject
	PortTasksPanel(PortTaskReader reader, MapCompanionConfig config, ConfigStore settings, GameSprites sprites,
		FarmRunState state, FarmRunClient client, FarmRunRoute follower, DestinationRoute routes, ShortestPath shortest)
	{
		this.reader = reader;
		this.settings = settings;
		this.client = client;
		this.routes = routes;
		run = new RunView(true, state, client, follower, routes, shortest, sprites, config);
		var card = taskCard(this, "portTasks", new JLabel("Port tasks"), sprites, "Sailing", settings);
		body.setOpaque(false);
		body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
		card.add(left(body));
		starter.setOpaque(false);
		pad(starter, 4, 0, 0, 0);
		hint(start, START_TIP);
		starter.add(start);
		capped(starter);
		stack(card, left(starter), hint, run);
		onClick(start, () -> client.start(FarmRunWire.PORT_TASKS));
		setVisible(false);
	}

	/** The button a press from the game presses on this card's run, or null with none shown here. EDT. */
	@Nullable
	JButton actButton(Act act)
	{
		return isVisible() ? run.actButton(act) : null;
	}

	/**
	 * Called on the EDT by the sidebar refresh, beside the farm run card. With no character logged in,
	 * Start run waits for one.
	 */
	void refresh(boolean connected, boolean loggedIn)
	{
		var slots = settings.on("sharePortTasks") ? reader.shown() : null;
		/* Through a hop's window these are the tasks from before it: shown, but not a reading to plan from. */
		var kept = slots != null && reader.latest() == null;
		var worth = slots != null && slots.stream().anyMatch(s -> s.held() || UNKNOWN.equals(s.state));
		boolean showing = run.refresh(connected, loggedIn, nowMs());
		setVisible(worth || showing);
		/*
		 * A run already held is the order: no second Start beside it. A refusal or "Run ended." is
		 * said under the card with no run behind it, so the tasks stay, and the Start that can try again.
		 */
		boolean running = run.busy();
		var offer = startable(slots) && !running;
		/* The farm card's run being walked holds Start back too, and the line where it was says so. */
		var after = offer && settings.on("shareBoats") && run.otherBusy();
		visible(offer && settings.on("shareBoats") && !after, starter);
		start.setEnabled(connected && loggedIn && client.ready() && !kept);
		/* Greyed by the wait every Route shares, it says how long is left. A hop's window is not that wait. */
		MapWait.tip(start, loggedIn ? START_TIP : RoutePress.LOG_IN, kept ? 0L : routes.pressWait(nowMs()));
		visible(offer && (!settings.on("shareBoats") || after), hint);
		setWrapped(hint, after ? AFTER_FARM_RUN : NEEDS_BOATS, WIDTH);
		if (!worth)
		{
			shown = null;
			visible(false, body);
			return;
		}
		visible(true, body);
		Integer hold = reader.shownHold();
		if (slots.equals(shown) && Objects.equals(hold, shownHold) && running == shownRunning)
		{
			return;
		}
		shown = slots;
		shownHold = hold;
		shownRunning = running;
		body.removeAll();
		for (Slot slot : slots)
		{
			if (!slot.held() || running)
			{
				continue;
			}
			/* A courier with every crate in is finished, and greyed as a finished stop on a run is. */
			boolean finished = delivered(slot);
			/*
			 * How far along the task is, as a count at the right edge of its name's row, where the
			 * tasks' counts make a column; the name gives up the count's width, so the two fit the card.
			 */
			var count = count(slot);
			var tally = MapCompanionPanel.label(finished ? MEDIUM_GRAY_COLOR : MUTED);
			tally.setName("port.count");
			tally.setText(count);
			top(tally);
			var name = wrapped(title(slot), finished ? MEDIUM_GRAY_COLOR : Color.WHITE,
				count == null ? WIDTH : WIDTH - widthOf(tally) - 4);
			var head = left(bar(4, null, null, name, count == null ? null : tally));
			head.setOpaque(false);
			pad(head, 4, 0, 0, 0);
			/* A hairline between tasks, so two lines of one do not run on into the next one's name. */
			stack(body, capped(body.getComponentCount() == 0 ? head : ruled(head, 5, 3)),
				line(next(slot), finished ? MEDIUM_GRAY_COLOR : MUTED, 0));
		}
		body.add(line(footer(slots, hold), MUTED, running ? 4 : 6));
		relayout(this);
	}

	/** Something a run can do: a courier or a bounty, read this session. */
	static boolean startable(@Nullable List<Slot> slots)
	{
		return slots != null && slots.stream().anyMatch(Slot::held);
	}

	/** A courier whose every crate is delivered: what {@link #next} says as "Delivered". */
	static boolean delivered(Slot slot)
	{
		return COURIER.equals(slot.state) && slot.needed > 0 && slot.delivered >= slot.needed;
	}

	/** The game's own name for the task, or its kind where the table gave none. */
	static String title(Slot slot)
	{
		if (slot.name != null)
		{
			return slot.name;
		}
		return COURIER.equals(slot.state) ? "Courier task" : "Bounty task";
	}

	/**
	 * What the task asks next, in the order it is done, under its name: the crates' port and where
	 * they go, then where to deliver them; a bounty's part and the board it goes back to. How many is
	 * {@link #count}'s to say, beside the name.
	 */
	static String next(Slot slot)
	{
		var to = slot.to == null ? "the board" : slot.to;
		if (COURIER.equals(slot.state))
		{
			if (delivered(slot))
			{
				return "Delivered";
			}
			return slot.taken < slot.needed ? "Collect" + (slot.from == null ? "" : " at " + slot.from) + " for " + to
				: "Deliver to " + to;
		}
		/* The part's own name, unpluralised: "Orca teeth" and "Narwhal blubber" have no plural to add. */
		return (slot.part == null ? "Parts" : slot.part) + " · hand in at " + to;
	}

	/**
	 * How far along the task is, as a count: a courier's crates taken of those asked while any is
	 * still to collect, "0/3", then delivered of those asked, up to "3/3"; a bounty's parts had of
	 * those asked, "6/15", or the parts still owed, "9 left", where the game gave no total. Null for
	 * a courier whose crates were not counted.
	 */
	@Nullable
	static String count(Slot slot)
	{
		if (COURIER.equals(slot.state))
		{
			return slot.needed <= 0 ? null
				: (delivered(slot) ? slot.needed : slot.taken < slot.needed ? slot.taken : slot.delivered) + "/" + slot.needed;
		}
		int owed = Math.max(0, slot.remaining);
		return slot.needed > 0 ? Math.max(0, slot.needed - owed) + "/" + slot.needed : owed + " left";
	}

	/**
	 * Unreadable tasks, free slots and what the hold fits; the order is Start run's, beneath it. A
	 * hold not seen yet is a step to take rather than a fact, so it is said as the step. The hold is
	 * a capacity, and "carries 30 crates" reads as cargo aboard.
	 */
	static String footer(List<Slot> slots, @Nullable Integer hold)
	{
		var said = new ArrayList<String>();
		long free = slots.stream().filter(s -> EMPTY.equals(s.state)).count();
		long unknown = slots.stream().filter(s -> UNKNOWN.equals(s.state)).count();
		if (unknown > 0)
		{
			said.add(Words.count(unknown, "task") + " couldn't be read");
		}
		if (free > 0)
		{
			said.add(Words.count(free, "slot") + " free");
		}
		if (hold != null)
		{
			said.add("hold fits " + hold + " crates");
		}
		var line = String.join(" · ", said);
		line = line.isEmpty() ? "" : Words.capitalise(line) + ".";
		return hold != null ? line : (line.isEmpty() ? "" : line + " ") + BOARD_ONCE;
	}

	private static JLabel line(String text, Color color, int top)
	{
		var label = wrapped(text, color, WIDTH);
		pad(label, top, 0, 0, 0);
		return label;
	}
}
