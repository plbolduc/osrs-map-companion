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

import com.pbolduc.mapcompanion.FarmRunState.*;
import com.pbolduc.mapcompanion.RelayResponse.*;
import java.awt.*;
import java.awt.image.*;
import java.util.*;
import java.util.List;
import javax.annotation.*;
import javax.swing.*;
import javax.swing.border.*;
import lombok.*;
import lombok.experimental.*;
import net.runelite.client.util.*;
import static com.pbolduc.mapcompanion.MapCompanionPanel.*;
import static com.pbolduc.mapcompanion.RouteStepsView.*;
import static java.awt.BorderLayout.*;
import static net.runelite.client.ui.ColorScheme.*;

/**
 * One received run as the sidebar follows it: its stops, the current leg's steps, and Follow,
 * Reroute and End, with Skip under a charting run's next stop. Shared by the two cards that start a
 * run, each showing only its own kind.
 *
 * <p>The farm run card shows every kind but {@code port-tasks}; the Port tasks card shows that one.
 * There is one run at a time — the map keeps one a member — so a Start on either card replaces the
 * run held. Neither offers one beside a run still being walked, planned or ended, its own or the
 * other card's, and the card that did not start a run simply stops showing it. What a stop says
 * under its name is its own evidence: a farm stop's way there and the Time Tracking note; a
 * port-task stop's way and one line a task, the words the map ticks it by. A stop behind the
 * player folds to one line with its Done or Visited, and the leg being walked sits under the stop
 * it leads to.
 *
 * <p>The list rebuilds when its content changes, not on the sidebar's one-second refresh, so an
 * unchanged frame cannot swallow a press or close the bank checklist under the pointer. EDT only.
 */
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
final class RunView extends JPanel
{
	private static final int WIDTH = CARD_TEXT_WIDTH;
	/** A stop's picture, at the size This leg draws a step's. */
	private static final int PICTURE = 16;
	static final String CHANGED = Words.of("run.changed");
	/** A birdhouse stop not yet done: what will tick it, in the player's words rather than the evidence's. */
	static final String BIRDHOUSE_PENDING = Words.of("run.birdhousePending");

	FarmRunState state;
	FarmRunClient client;
	FarmRunRoute follower;
	DestinationRoute routes;
	ShortestPath shortest;
	GameSprites sprites;
	MapCompanionConfig config;
	/** True on the Port tasks card: it shows port-task runs, and the farm run card every other. */
	boolean port;
	/**
	 * The farm run card's own heading, which names the kind of run held: a charting run farms nothing.
	 * The card's name, its fold's key and the run's keys on the wire stay farmRun. Unused on Port tasks.
	 */
	@PackagePrivate
	JLabel heading = new JLabel("Farm run");
	JLabel title = label(Color.WHITE), progress = label(SUBTLE);
	/** How much of a run is done, as a bar over the count that says it in words. */
	JProgressBar bar = new JProgressBar();
	JLabel changed = label(MapPin.AMBER);
	JButton before = linkButton("▸ Before you leave");
	JPanel bring = column(), stops = column();
	/*
	 * Small buttons, as the destination card's are: these act, and a link is a fold's own opener. A
	 * third of the card is too narrow for "Pause route", so the button says Pause and its tip the rest.
	 */
	JButton follow = smallButton("Follow"), reroute = smallButton("Reroute");
	JButton end = smallButton("End run");
	/*
	 * A link under the next stop of a charting run, the stop it passes over: a task the player cannot
	 * do, icy seas with no brazier or a wreck out of reach, held the run however many after it they
	 * charted, since only the game's charts tick one. Offered while another stop is left to go to.
	 */
	JButton skip = linkButton("Skip this stop");
	/** The stop Skip names, as of the last refresh, so a chart ticked since cannot move the press on. */
	@NonFinal
	int skipping;
	JPanel actions = new JPanel(new GridLayout(1, 0, 4, 0));
	@NonFinal
	List<JButton> shownActions = List.of();
	/** A run shown, or one being planned or ended: the card's own Start would replace it. EDT. */
	@NonFinal
	boolean busy;
	/** The same of the other card's run, with stops left: a Start here would replace that one. EDT. */
	@NonFinal
	boolean otherBusy;
	/*
	 * A hairline and its own heading over the steps of the leg being walked. Without them the leg's
	 * Walk, Board, Sail and Dock read as more stops. Shown with the steps, under the leg's own stop.
	 * The heading says the leg's length, which the steps' way line said under it in the words of the
	 * stop's own line just above.
	 */
	JLabel legHead = label(SUBTLE);
	RouteStepsView steps;
	/* And one under them, so the leg's last numbered step does not run on into the next stop's number. */
	JLabel legEnd = new JLabel();
	/*
	 * Where the leg was, while another destination has paused the run: what it waits for and the way
	 * back. Without it a detour reads as the run's opposite, the destination above being followed while
	 * this card offers Follow.
	 */
	JLabel paused = label(MapPin.AMBER), message = label(SUBTLE);
	@NonFinal
	boolean bringOpen;
	/** The checklist's teleports the client can see are not carried, as of its last rebuild. */
	@NonFinal
	int missing;
	@NonFinal
	String shown, shownRun;

	RunView(boolean port, FarmRunState state, FarmRunClient client, FarmRunRoute follower, DestinationRoute routes,
			ShortestPath shortest, GameSprites sprites, MapCompanionConfig config)
	{
		this.port = port;
		steps = new RouteStepsView(ignored -> {}, sprites);
		this.state = state;
		this.client = client;
		this.follower = follower;
		this.routes = routes;
		this.shortest = shortest;
		this.sprites = sprites;
		this.config = config;
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		setOpaque(false);
		left(this);
		setName(port ? "portTaskRun" : "farmRunView");
		add(title);
		bar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 4));
		pad(bar, 3, 0, 0, 0);
		add(left(bar));
		add(progress);
		add(changed);
		add(before);
		add(bring);
		add(stops);
		/* The paused line, This leg and its steps go under the next stop's row: see showStops. */
		pad(paused, 6, 0, 0, 0);
		visible(false, paused);
		legHead.setText(legHeading(null));
		bold(legHead);
		legHead.setBorder(new CompoundBorder(
			new EmptyBorder(6, 0, 0, 0),
			new CompoundBorder(
				BorderFactory.createMatteBorder(1, 0, 0, 0, MEDIUM_GRAY_COLOR),
				new EmptyBorder(5, 0, 1, 0))));
		capped(legHead);
		visible(false, legHead);
		capped(ruled(legEnd, 6, 0));
		visible(false, legEnd);
		actions.setOpaque(false);
		pad(actions, 5, 0, 0, 0);
		add(left(actions));
		add(message);

		onClick(reroute, () -> client.reroute());
		hint(skip, Words.of("run.skipTip"));
		onClick(skip, () ->
		{
			state.skip(skipping);
			client.reroute();
		});
		onClick(end, () -> client.end());
		onClick(follow, () ->
		{
			var view = state.view();
			if (view != null)
			{
				follower.follow(!view.following);
			}
		});
		onClick(before, () ->
		{
			bringOpen = !bringOpen;
			showBring();
		});
	}

	/** Whether a run is one this card shows. */
	boolean ours(FarmRun run)
	{
		return port == FarmRunWire.PORT_TASKS.equals(run.kind);
	}

	/** Whether this card holds a run, or one being planned or ended, as of its last refresh. EDT. */
	boolean busy()
	{
		return busy;
	}

	/**
	 * Whether the other card holds a run with stops left, or one being planned or ended, as of this
	 * card's last refresh. A finished run holds nothing back: there is nothing left of it to lose. EDT.
	 */
	boolean otherBusy()
	{
		return otherBusy;
	}

	/**
	 * The button a press from the game presses here: Reroute, Follow and Pause, or End run, while this
	 * card shows a run and no other route is being followed. During a detour — a search pick, Route
	 * here, a friend's destination followed — the keys and the box's menu belong to the route being
	 * walked, so the destination card's own buttons answer them and the paused run is left as it is;
	 * its Follow is still a click away. EDT.
	 */
	@Nullable
	JButton actButton(Act act)
	{
		if (!shownActions.contains(follow))
		{
			return null;
		}
		var route = routes.view();
		if (route != null && route.following && !follower.ownsDestinationRoute(route))
		{
			return null;
		}
		return act == Act.REROUTE ? reroute : act == Act.FOLLOW ? follow : end;
	}

	/**
	 * Called on the EDT by the card's refresh, as of {@code now}: a confirmation is drawn only while it
	 * is news. True when this card has a run, a press or a message of its own to show; the card decides
	 * its own visibility with that.
	 *
	 * <p>It knows whether a character is logged in: with none, Reroute is not offered, since it asks
	 * the map as one. Follow, Pause and End run stay, because each acts here; End run tells the map too
	 * once it can.
	 */
	boolean refresh(boolean connected, boolean loggedIn, long now)
	{
		var any = state.view();
		View view = any != null && ours(any.run) ? any : null;
		var active = view != null;
		var said = client.said();
		var mine = said != null && said.port == port;
		var planning = mine && said.planning;
		// An End whose run id never arrived has no run to say whose it was; the farm card keeps it, as before.
		var ending = state.ending() && (said == null ? !port : said.port == port);
		var ready = connected && loggedIn && client.ready();
		/* A run with every stop behind it has nothing to follow or reorder: End run is its one press. */
		var left = active && view.next() != null;
		reroute.setEnabled(ready && left);
		/* Greyed by the wait every Route shares, it says how long that wait has left; for want of a character, that. */
		MapWait.tip(reroute, loggedIn ? null : RoutePress.LOG_IN, routes.pressWait(now));
		/* Only Skip ticks a charting stop done and only the map visited, so the two never share a stop. */
		visible(left && view.charting() && view.done.size() + view.visited.size() + 1 < view.run.stops.size(), skip);
		skip.setEnabled(reroute.isEnabled());
		skipping = left ? view.next().n : 0;
		end.setEnabled(!client.endingRequest() && (active || planning || (ending && ready)));
		/* While a new run is planned there is no run to end yet: the same press calls the plan off. */
		end.setText(!active && planning && !client.endingRequest() ? "Cancel" : "End run");
		var wanted = new ArrayList<JButton>();
		if (left)
		{
			wanted.add(follow);
			wanted.add(reroute);
		}
		wanted.add(end);
		shownActions = syncRow(actions, wanted, shownActions);
		// The Port tasks card's own heading already names its one kind of run.
		visible(active && !port, title);
		heading.setText(active && view.charting() ? Words.of("run.charting") : "Farm run");
		visible(active, progress);
		/* With the count it sits over, and never on a card that holds no run: a bar is visible until told otherwise. */
		visible(active, bar);
		visible(active && view.changed, changed);
		visible(active && !view.run.bring.isEmpty(), before);
		visible(active || planning || ending, actions);
		busy = active || planning || ending;
		// The other card's held run, its press in flight, or its End whose run id never arrived.
		otherBusy = (any != null && !ours(any.run) && any.next() != null)
			|| (said != null && said.port != port && said.planning)
			|| (state.ending() && (said == null ? port : said.port != port));
		if (active)
		{
			var newRun = !Objects.equals(shownRun, view.run.id);
			if (newRun)
			{
				bringOpen = false;
			}
			shownRun = view.run.id;
			setWrapped(title, view.run.name, WIDTH);
			setWrapped(progress, progressLine(view), WIDTH);
			/* It counts what the line under it counts: the stops something can witness, or every stop where nothing can. */
			var witnessed = view.tracked() > 0;
			bar.setMaximum(witnessed ? view.tracked() : view.run.stops.size());
			bar.setValue(witnessed ? view.trackedDone() : view.visited.size());
			progress.setForeground(left ? SUBTLE : Color.WHITE);
			setWrapped(changed, CHANGED, WIDTH);
			follow.setText(view.following ? "Pause" : "Follow");
			hint(follow, view.following ? Words.of("run.unfollowTip") : null);
			follow.setEnabled(left);
			var key = view.run.id + "|" + view.revision + "|" + view.done + "|" + view.visited + "|" + view.here + "|" + view.carried;
			if (!key.equals(shown))
			{
				shown = key;
				showBringList(view);
				showStops(view);
			}
		}
		else if (shown != null)
		{
			/* Only after a run was drawn: emptying a list marks the sidebar's layout stale, even an empty one. */
			shown = null;
			shownRun = null;
			stops.removeAll();
			bring.removeAll();
			missing = 0;
		}
		showBring();
		var route = routes.view();
		var following = active && follower.ownsDestinationRoute(route);
		var drawable = following && config.drawWithShortestPath() && shortest.installed() && !route.arrived();
		steps.showRunLeg(following ? route : null, following ? shortestPathLine(route, drawable, shortest.drawing()) : null);
		visible(steps.isVisible(), legHead);
		var heading = legHeading(steps.tiles());
		if (!heading.equals(legHead.getText()))
		{
			legHead.setText(heading);
		}
		visible(steps.isVisible(), legEnd);
		var detour = left && !view.following ? follower.pausedFor() : null;
		showLine(paused, detour == null ? null : pausedLine(detour), WIDTH);
		var speaks = mine && said.shown(now);
		showLine(message, speaks ? client.words(said, now) : null, WIDTH);
		/* A refusal in pink; Planning…, Ending run… and Run ended. in the line's grey. */
		tone(message, speaks && said.refused());
		return active || speaks || planning || ending;
	}

	/**
	 * The run's state, then what its count counts: a farm run the patches it can witness, a port-task
	 * run its stops, all ticked by counters, and a sea charting run the tasks the game says are charted. A run not followed says so first, since Pause or another
	 * route changes nothing else on the card; a finished one says what it came to, done and visited
	 * kept apart as the stops keep them.
	 */
	static String progressLine(View view)
	{
		if (view.next() == null)
		{
			int done = 0;
			int visited = 0;
			for (var stop : view.run.stops)
			{
				done += view.done.contains(stop.n) ? 1 : 0;
				visited += view.visited.contains(stop.n) ? 1 : 0;
			}
			var came = new ArrayList<String>();
			if (done > 0)
			{
				came.add(done + (view.charting() ? " skipped" : " done"));
			}
			if (visited > 0)
			{
				came.add(visited + " " + reached(view));
			}
			return "Run finished" + (came.isEmpty() ? "" : " · " + String.join(", ", came));
		}
		String count;
		if (FarmRunWire.PORT_TASKS.equals(view.run.kind))
		{
			count = view.trackedDone() + " of " + view.tracked() + " stops done";
		}
		else
		{
			count = view.tracked() > 0 ? view.trackedDone() + " of " + view.tracked() + " tracked done"
				: view.visited.size() + " of " + view.run.stops.size() + " " + reached(view);
		}
		/*
		 * How far is left, where every stop ahead says its length in numbers: a charting run past its
		 * first leg, a farm run whose stops the map priced. One stop in words alone and there is no
		 * total to give, so none is given.
		 */
		int left = 0;
		for (var stop : view.run.stops)
		{
			if (!view.done.contains(stop.n) && !view.visited.contains(stop.n))
			{
				int tiles = tiles(stop);
				left = tiles < 0 || left < 0 ? -1 : left + tiles;
			}
		}
		if (left > 0)
		{
			count += " · " + left + " tiles left";
		}
		return view.following ? count : "Paused · " + count;
	}

	/**
	 * A stop's length in tiles, for the column at the rows' right edge and for what is left: its leg's
	 * where the map sent one in numbers, else what the map priced a farm stop's way at, the number
	 * This leg's heading says. Less than zero where it gave neither, a voyage's stop included, since
	 * its Sail step says the distance sailed. Bounded as a leg's is, so no number can widen the card.
	 */
	static int tiles(FarmStop stop)
	{
		return stop.leg != null ? stop.leg.tiles
			: stop.voyage == null && stop.costTiles > 0 && stop.costTiles <= 100_000 ? stop.costTiles : -1;
	}

	/** What a stop ticked without a replant came to: charted on a sea charting run, else visited. */
	static String reached(View view)
	{
		return view.charting() ? "charted" : "visited";
	}

	/**
	 * "This leg · 26 tiles": the heading over the leg's steps, with the leg's length where the map
	 * priced one. A voyage's leg has none, since its Sail step says the sailed distance.
	 */
	static String legHeading(@Nullable Integer tiles)
	{
		return "This leg" + (tiles == null ? "" : " · " + tiles + " tiles");
	}

	/** Where the leg was, while a destination shown since has paused the run. */
	static String pausedLine(String destination)
	{
		return "Paused for " + destination + ". Follow takes the run back.";
	}

	/**
	 * What a stop says it is at: done, visited, or under the player. The next stop says it by its
	 * number, amber as its pin is on the world map, rather than by a line of its own.
	 */
	static String status(View view, FarmStop stop)
	{
		if (view.done.contains(stop.n))
		{
			// A birdhouse is ticked by weaker evidence than a replant, so it says which; a charting stop only by Skip.
			return view.charting() ? "Skipped"
				: stop.birdhouseId == null ? "Done" : "Done · seen by Time Tracking";
		}
		return view.visited.contains(stop.n) ? (view.charting() ? "Charted" : "Visited")
			: view.here.contains(stop.n) ? "You're here" : "";
	}

	/** The stop's name, its number bold and amber when it is the next stop, as the world map draws its pin. */
	static String stopName(FarmStop stop, boolean next, int width)
	{
		var name = escape(stop.name);
		var number = stop.n + ".";
		/* What a leg says besides its length, "ashore at The Onyx Crest", in grey under the name it belongs to. */
		var more = stop.leg == null || stop.leg.more == null ? ""
			: "<br><font color='#c6c6c6'>" + escape(stop.leg.more) + "</font>";
		return "<html><body width='" + width + "'>" + (next ? "<b><font color='" + MapPin.AMBER_FONT + "'>" + number + "</font></b>" : number)
			+ " " + name + more + "</body></html>";
	}

	/**
	 * The bank checklist, a picture to a line. A teleport the client can see is not carried is drawn
	 * amber, the colour the bank overlay outlines it in, beside its picture greyed; one carried, or
	 * one nothing here can check, is drawn as it is, since no claim is made about it.
	 */
	private void showBringList(View view)
	{
		bring.removeAll();
		missing = 0;
		for (var line : view.run.bring)
		{
			Boolean carrying = line.kind.equals("teleport") ? CapabilityEvaluator.carrying(line.name, view.carried) : null;
			var absent = Boolean.FALSE.equals(carrying);
			missing += absent ? 1 : 0;
			// A teleport for one leg is every teleport's default, as the website's checklist leaves it unsaid.
			var words = line.name + (line.uses == null || line.uses == 1 ? "" : " · " + line.uses + " legs")
						   + (absent ? " · not on you" : "")
						   + (line.note == null ? "" : " · " + line.note);
			var picture = new Picture(absent);
			bringPicture(picture, line, view.run);
			var row = new JPanel(new BorderLayout(4, 0));
			row.setOpaque(false);
			pad(row, 1, 0, 1, 0);
			var top = new JPanel(new BorderLayout());
			top.setOpaque(false);
			top.add(picture, NORTH);
			row.add(top, WEST);
			row.add(wrapped(words, absent ? MapPin.AMBER : SUBTLE,
				WIDTH - PICTURE - 4), CENTER);
			bring.add(left(row));
		}
	}

	/**
	 * A checklist line's picture: for a teleport, the one its stop's own step carries, the map naming
	 * the stop's item as the checklist names it, else the item by name; for a supply, the item by its
	 * exact name, so "Rake" has one and "4 herb seeds" none.
	 */
	private void bringPicture(JLabel picture, FarmBring line, FarmRun run)
	{
		if (!line.kind.equals("teleport"))
		{
			sprites.itemNamed(picture, line.name, PICTURE);
			return;
		}
		for (var stop : run.stops)
		{
			if (line.name.equalsIgnoreCase(stop.item) && firstPictured(stop.steps) != null)
			{
				picture(picture, stop);
				return;
			}
		}
		sprites.farmTravelItem(picture, line.name, PICTURE);
	}

	private void showStops(View view)
	{
		stops.removeAll();
		var next = view.next();
		/* A picture's place on every stop when any has one, so the ways line up; none on a run with none. */
		var pictures = view.run.stops.stream().anyMatch(RunView::pictured);
		for (var stop : view.run.stops)
		{
			var done = view.done.contains(stop.n);
			var at = status(view, stop);
			var row = column();
			pad(row, 6, 0, 0, 0);
			/*
			 * A stop behind the player is one line that keeps its status word: its way there and its
			 * tasks are spent, and the rows left are the ones still to walk. Done and visited are drawn
			 * alike, struck and grey, as the world map fades both their pins; the word tells them apart.
			 */
			if (done || view.visited.contains(stop.n))
			{
				var line = label(DONE);
				var name = stop.n + ". " + stop.name;
				/*
				 * A name too long for the card, a charting task's sentence, is cut to share one line with
				 * its word: behind the player its number and "Charted" are what is read, not three struck lines.
				 */
				var fm = line.getFontMetrics(line.getFont());
				if (fm.stringWidth(name) > WIDTH)
				{
					int room = WIDTH - fm.stringWidth("… · " + at);
					while (name.length() > 1 && fm.stringWidth(name) > room)
					{
						name = name.substring(0, name.length() - 1);
					}
					name = name.trim() + "…";
				}
				var named = escape(name);
				line.setText("<html><body width='" + WIDTH + "'><strike>" + named + "</strike>"
					+ escape(" · " + at) + "</body></html>");
				row.add(line);
				stops.add(left(row));
				continue;
			}
			/*
			 * A stop whose leg is numbers is one row to scan: its picture, its name, and how far at the
			 * right edge, so the lengths make a column. Any other stop keeps its way in words under its
			 * name, and a farm stop the map priced has its length in the same column, beside its name,
			 * with no word under it: its way is the line below. A name gives up the length's width
			 * either way, so the two fit the card however long the name is: the card's own margin is
			 * narrower than a length, and a name wrapped at the card's full width was cut by it.
			 */
			var far = stop.leg != null;
			int tiles = tiles(stop);
			var length = label(SUBTLE);
			length.setText("<html><div align='right'>" + tiles + "t"
				+ (far ? "<br><font color='#7d7d7d'>" + stop.leg.by + "</font>" : "") + "</div></html>");
			top(length);
			int beside = pictures ? WIDTH - PICTURE - 4 : WIDTH;
			var name = label(Color.WHITE);
			name.setText(stopName(stop, next != null && stop.n == next.n,
				tiles < 0 ? WIDTH : (far ? beside : WIDTH) - widthOf(length) - 4));
			var method = new JPanel(new BorderLayout(4, 0));
			method.setOpaque(false);
			if (pictures)
			{
				var icon = new JLabel();
				fixed(icon, PICTURE, PICTURE);
				top(icon);
				hint(icon, stop.tool);
				picture(icon, stop);
				method.add(icon, WEST);
			}
			if (far)
			{
				method.add(name, CENTER);
				method.add(length, EAST);
			}
			else
			{
				row.add(tiles < 0 ? name : left(bar(4, SURFACE, null, name, length)));
				method.add(wrapped(stop.method == null ? "Walk" : stop.method, SUBTLE, beside), CENTER);
			}
			row.add(left(method));
			if (stop.tasks != null)
			{
				stop.tasks.forEach(task -> row.add(wrapped(task.text, SUBTLE, WIDTH)));
			}
			if (!at.isEmpty())
			{
				row.add(wrapped(at, MapPin.AMBER, WIDTH));
			}
			if (stop.birdhouseId != null)
			{
				row.add(wrapped(BIRDHOUSE_PENDING, SUBTLE, WIDTH));
			}
			stops.add(left(row));
			if (next != null && stop.n == next.n)
			{
				/*
				 * The leg being walked, under the stop it leads to, so the step a player reads rises as
				 * stops are finished instead of sinking under them. Single components, re-parented here
				 * at every rebuild; with no stop left they belong to no row and show nowhere.
				 */
				stack(stops, skip, paused, legHead, steps, legEnd);
			}
		}
	}

	/** Whether a stop has a picture to show: a step the map gave an item or spell id, or an item it names. */
	private static boolean pictured(FarmStop stop)
	{
		return stop.item != null || stop.tool != null || firstPictured(stop.steps) != null;
	}

	/**
	 * The stop's picture, by the id its own step carries, the one This leg draws, so a teleport the
	 * map names no item for (a spell) still has one. The item's name is only the fallback.
	 */
	private void picture(JLabel icon, FarmStop stop)
	{
		var step = firstPictured(stop.steps);
		/* A charting stop's picture is its task's tool, whatever its leg rides: the task is what the row is about. */
		if (stop.tool != null)
		{
			sprites.farmTravelItem(icon, stop.tool, PICTURE);
		}
		else if (step != null)
		{
			draw(icon, step, sprites);
		}
		else if (stop.item != null)
		{
			sprites.farmTravelItem(icon, stop.item, PICTURE);
		}
	}

	/**
	 * The fold's opener: closed, it carries its answer, how many teleports are not on you, when any
	 * are, and is drawn amber while it does. One run of one colour: a coloured span after the words is
	 * placed by their width at one scale, so when the sidebar is painted at another, as the README's
	 * pictures are, a gap opens in front of it.
	 */
	private void showBring()
	{
		var counts = !bringOpen && missing > 0;
		before.setText((bringOpen ? "▾ " : "▸ ") + "Before you leave" + (counts ? " · " + missing + " not on you" : ""));
		before.setForeground(counts ? MapPin.AMBER : SUBTLE);
		visible(before.isVisible() && bringOpen, bring);
	}

	/**
	 * A 16-pixel picture in a fixed slot, so the words beside it start in one column whether or not a
	 * picture comes. One for an item not on you is drawn grey and faint, as Drop luck draws a drop not
	 * had yet, the collection log's own way of saying "not yet"; greyed on every paint, since the
	 * sprite may land after the row is built. Nothing is drawn behind it.
	 */
	static final class Picture extends JLabel
	{
		final boolean faded;

		Picture(boolean faded)
		{
			this.faded = faded;
			fixed(this, PICTURE, PICTURE);
			setHorizontalAlignment(CENTER);
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			var icon = getIcon();
			if (!faded || !(icon instanceof ImageIcon) || !(((ImageIcon) icon).getImage() instanceof BufferedImage))
			{
				super.paintComponent(g);
				return;
			}
			var image = (BufferedImage) ((ImageIcon) icon).getImage();
			var g2 = (Graphics2D) g.create();
			g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.35f));
			g2.drawImage(ImageUtil.grayscaleImage(image), (getWidth() - image.getWidth()) / 2,
				(getHeight() - image.getHeight()) / 2, null);
			g2.dispose();
		}
	}

	private static JPanel column()
	{
		var column = MapCompanionPanel.column(SURFACE);
		column.setOpaque(false);
		return column;
	}
}
