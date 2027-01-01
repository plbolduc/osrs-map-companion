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
 * right of its name, so the counts are read down one edge, and the game's own sprite of the crate or
 * the part at its left. Shown while connected, as the farm run and Slayer are: with nothing held it
 * says where a task comes from. Through a hop it keeps the reading before it; a slot the client could
 * not read is said, never folded into the free ones.
 *
 * <p>What those plugins do not draw is the order. <b>Start run</b> asks the map for it — the
 * couriers as one run within the hold, then each bounty out and back — and the run is followed
 * here as a farm run is followed on its card ({@link RunView}): numbered stops, the leg's steps
 * and its voyage on the world map, ticked by the slots' own counters. While a run is held the
 * per-task lines step aside, since every stop says its tasks in the order they are done. It is
 * not offered beside a farm run still being walked: the map keeps one run a member, so a Start here
 * would replace it.
 *
 * <p>EDT only. The reading is immutable and replaced whole, so an unchanged one rebuilds nothing.
 */
final class PortTasksPanel extends RunView.Card
{
	static final String AFTER_FARM_RUN = phrase("port.afterRun"),
		BOARD_ONCE = phrase("port.boardOnce");
	private static final String START_TIP = phrase("port.startTip");
	private final PortTaskReader reader;
	private final JPanel body = clearColumn();

	private final JLabel hint = label(SUBTLE), none = label(SUBTLE);
	private final JPanel starter = new JPanel(new GridLayout(1, 1));
	private List<Slot> shown;
	private Integer shownHold;
	private boolean shownRunning;

	@Inject
	PortTasksPanel(PortTaskReader reader, RunView.Model model)
	{
		super(model, true);
		this.reader = reader;
		var card = taskCard(this, "portTasks", new JLabel("Port tasks"), model.sprites, "Sailing", model.settings);
		stack(card, none, body);
		starter.setOpaque(false);
		pad(starter, 4, 0, 0, 0);
		hint(start, START_TIP);
		starter.add(start);
		capped(starter);
		stack(card, left(starter), hint, run);
		onClick(start, () -> model.client.start(FarmRunWire.PORT_TASKS));
		setVisible(false);
	}

	/**
	 * Called on the EDT by the sidebar refresh, beside the farm run card. With no character logged in,
	 * Start run waits for one.
	 */
	void refresh(boolean connected, boolean loggedIn)
	{
		var slots = connected ? reader.shown() : null;
		/* Through a hop's window these are the tasks from before it: shown, but not a reading to plan from. */
		var kept = slots != null && reader.latest() == null;
		var worth = slots != null && slots.stream().anyMatch(s -> s.held() || UNKNOWN.equals(s.state));
		/* Before the run draws: its stops picture the same tasks, which the map names by id alone. */
		if (slots != null)
		{
			slots.stream().filter(s -> s.held() && s.item > 0).forEach(s -> run.taskItems.put(s.taskId, s.item));
		}
		boolean showing = run.refresh(connected, loggedIn, nowMs());
		setVisible(connected || showing);
		/* Before a reading it only says to wait: a player with tasks is never told to take one. */
		showLine(none, worth || showing ? null : slots == null ? phrase("port.settling") : phrase("port.none"), CARD_WIDTH);
		/*
		 * A run being walked is the order: no second Start beside it. A finished run, a refusal or "Run
		 * ended." is said under the tasks, which stay, and under the Start that can try again.
		 */
		boolean running = run.busy();
		var offer = startable(slots) && !running;
		/* The farm card's run being walked holds Start back too, and the line where it was says so. */
		var after = offer && run.otherBusy();
		visible(offer && !after, starter);
		start.setEnabled(connected && loggedIn && model.client.ready() && !kept);
		/* Greyed by the wait every Route shares, it says how long is left. A hop's window is not that wait. */
		MapWait.tip(start, loggedIn ? START_TIP : RoutePress.LOG_IN, kept ? 0L : model.routes.pressWait(nowMs()));
		showKeeping(hint, after ? AFTER_FARM_RUN : null, CARD_WIDTH);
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
		/* A picture's place on every task when any has one, so the names line up; none where none was read. */
		var pictures = slots.stream().anyMatch(s -> s.held() && s.item > 0);
		int width = pictures ? RunView.BESIDE : CARD_WIDTH;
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
			var tally = tag("port.count", label(count, finished ? MEDIUM_GRAY_COLOR : SUBTLE));
			top(tally);
			var name = wrapped(title(slot), finished ? MEDIUM_GRAY_COLOR : Color.WHITE,
				count == null ? width : width - widthOf(tally) - 4);
			var head = left(bar(4, null, null, name, count == null ? null : tally));
			head.setOpaque(false);
			var words = clearColumn();
			stack(words, head, wrapped(next(slot), finished ? MEDIUM_GRAY_COLOR : SUBTLE, width));
			var task = pictures ? run.taskRow(slot.item, finished, words) : left(words);
			pad(task, 4, 0, 0, 0);
			/* A hairline between tasks, so two lines of one do not run on into the next one's name. */
			body.add(capped(body.getComponentCount() == 0 ? task : ruled(task, 5, 3)));
		}
		body.add(line(footer(slots, hold), SUBTLE, running ? 4 : 6));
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
		var label = wrapped(text, color, CARD_WIDTH);
		pad(label, top, 0, 0, 0);
		return label;
	}
}
