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
import com.google.inject.Singleton;
import java.util.*;
import javax.annotation.Nullable;
import lombok.AllArgsConstructor;
import net.runelite.api.*;
import net.runelite.api.coords.WorldPoint;
import static com.pbolduc.mapcompanion.RelayResponse.Destination;
import static com.pbolduc.mapcompanion.RelayResponse.Route;
import static com.pbolduc.mapcompanion.RelayResponse.RouteOption;
import static com.pbolduc.mapcompanion.RelayResponse.RouteSummary;
import static com.pbolduc.mapcompanion.RelayResponse.RouteStep;

/**
 * The way to the current destination, and how far along it the player is.
 *
 * <p>The map ranks the route and words every step; this holds which way is shown, which step is
 * the current one, and whether a Reroute is on its way. Nothing here plans anything. A step is done
 * when the player stands within {@link #REACHED} tiles of where it ends, on its floor, and the next
 * step becomes the current one. The game tick asks; the sidebar and the pins read a {@link View}.
 *
 * <p><b>Never ahead on a guess.</b> Only the current step's end moves the list on, with two
 * exceptions that are not guesses: a step that names no tile is passed when the step after it is
 * reached, since nothing else could ever show it done, and standing at the end of the last step is
 * arriving whatever way was taken. A player who goes another way is not followed down it; Reroute
 * plans again from where they stand. Inside an instance the tile is trusted only where the instance
 * is one place copied whole, see {@link #standing}.
 *
 * <p><b>A voyage is ticked by the game, not by a tile.</b> Its rows say what the player does on a
 * boat, and a boat's deck is no tile of the map, so {@link #done} asks the game instead: <i>Board</i>
 * is done when the player stands on a deck; <i>Sail to …</i> when, still aboard, they are within a
 * mooring's reach of where it docks; <i>Dock at …</i> when they have stepped ashore at its end, or
 * when one of their boats now reads moored at that port where it did not before they boarded, which
 * is what settles a voyage whose landing is on another floor. A later row of a voyage that is done
 * passes the rows before it, so a deck the client would not report never strands the list. The
 * game's own last-dock varbit is deliberately unused until a live client has shown when it changes.
 *
 * <p><b>One destination, one route.</b> The route belongs to the place it was sent with, told apart
 * by the same fields {@link DestinationState} tells places apart by. A new place starts over; the
 * same place gaining its route a moment after it arrived keeps the step it is on; and once the
 * player has rerouted, the route that keeps riding in with the destination is the old answer and is
 * not put back.
 *
 * <p><b>A pick outlasts a Reroute until the player sets off.</b> A route that takes a shown one's
 * place, a Reroute's answer or the map's newer route for the same place, starts on its best way,
 * with one exception: a way the player picked over the best and has not yet started is kept, by its
 * id, where the new route still offers it and the account can take it. A player who picked the ring
 * because the home teleport is cooling down, and rerouted before leaving, keeps the ring; one who
 * has already travelled gets the best way from where they now stand. See {@link #kept}.
 *
 * <p><b>Reaching the place takes it down.</b> {@link #reaches} says when the player has come to the
 * destination itself, route or no route, and the game tick then dismisses it as the player's own
 * Dismiss would: a pin, an arrow and a card that go on saying where to go after the player is there
 * are only something to tidy away.
 *
 * <p>Read and written from three threads — the game tick, the sidebar and the Reroute reply — so
 * every field is behind this object's lock and the sidebar reads a copy.
 */
@Singleton
public class DestinationRoute
{
	/** How close counts as there: a teleport's landing scatters by a tile or two. */
	static final int REACHED = 4;
	/**
	 * How close a boat counts as arrived at a mooring: the map's own match radius between a mooring's
	 * name and its pin, which no two moorings come within sixty tiles of.
	 */
	static final int MOORED = 15;

	/**
	 * What the game says about the player's boats this tick: whether they stand on a deck, and each
	 * boat's port by slot from {@link BoatReader}, or null where it cannot say. Read here whether or
	 * not the boats are shared, to follow a voyage; nothing of it is sent.
	 */
	@AllArgsConstructor
	static final class Sailing
	{
		static final Sailing ASHORE_UNKNOWN = new Sailing(false, null);

		final boolean aboard;
		@Nullable
		final Map<Integer, String> moored;

		/** The ports the boats read, by slot; a boat at no dock or with no name is left out. */
		static Sailing of(boolean aboard, @Nullable List<CompanionSnapshot.Boat> boats)
		{
			if (boats == null)
			{
				return new Sailing(aboard, null);
			}
			Map<Integer, String> moored = new HashMap<>();
			for (CompanionSnapshot.Boat boat : boats)
			{
				if (boat.port != null)
				{
					moored.put(boat.slot, boat.port);
				}
			}
			return new Sailing(aboard, moored);
		}
	}

	private String key;
	@Nullable
	private WorldPoint target;
	@Nullable
	private Route route;
	private String received;
	private boolean rerouted;
	private int chosen;
	private boolean picked;
	private boolean preferCarried;
	@Nullable
	private ConfigStore preferences;

	@Inject
	void configure(ConfigStore settings, MapCompanionConfig config)
	{
		preferences = settings;
		readPreference(config.preferCarried());
	}

	@Nullable
	private Set<String> carried;
	private RouteComparison comparison = new RouteComparison(null, null, false);
	private int step;
	/** Bumped whenever the route stops belonging to what a Reroute in flight asked about. */
	private long generation;
	/** Changes when a route or an explicit Follow/Reroute replaces the path being drawn. */
	private long revision;
	private boolean rerouting;
	/**
	 * A press of Route somewhere in the sidebar is on its way ({@link RoutePress}). It shares the
	 * one-at-a-time rule and the wait with Reroute, because the map counts both against one member.
	 */
	private boolean pressing;
	@Nullable
	private String message;
	/** Whether {@link #message} says a Reroute did not happen, rather than a notice such as Shortest Path's. */
	private boolean refused;
	private long nextRerouteMs;
	/** Whether {@link #nextRerouteMs} is a redirect's: see {@link #addressChanged}. */
	private boolean redirected;
	/**
	 * The player asked to follow this route: pressed Follow or Reroute, pressed Route here, or sent
	 * the place to their own RuneLite from the website. Only then is Shortest Path drawn on, because a
	 * destination that merely arrived — a friend's included — must never replace the target the
	 * player gave it themselves.
	 */
	private boolean following;
	/**
	 * The destination was sent to this member alone and arrived before its route: follow the route
	 * the moment it arrives, unless the player has said otherwise first. See {@link #sync(RelayResponse.Destination, String)}.
	 */
	private boolean followWhenRouted;
	/** Where the boats were moored on the last tick ashore before this voyage docked; see {@link #done}. */
	@Nullable
	private Map<Integer, String> ashore;
	/** The port the chosen way boards a boat at, while no boat reads moored there. */
	@Nullable
	private String boatAway;
	/** The player has been seen somewhere other than the destination since it was shown; see {@link #reaches}. */
	private boolean away;

	/** One moment of the route, for the sidebar and the pins. Never changes after it is made. */
	@AllArgsConstructor
	static final class View
	{
		/** The destination it belongs to; see {@link #keyOf}. */
		final String key;
		/** That destination's own tile, where its own pin already stands. */
		final WorldPoint target;
		final List<RouteOption> ways;
		final RouteComparison comparison;
		final int chosen;
		/** The current step of the chosen way; its step count once arrived. */
		final int step;
		@Nullable
		final String origin;
		final boolean rerouted;
		final boolean rerouting;
		@Nullable
		final String message;
		/** The message says a Reroute did not happen, and is drawn in the refusal pink. */
		final boolean refused;
		final long nextRerouteMs;
		final boolean following;
		final long revision;
		/**
		 * The mooring the way boards a boat at, when the boats have been read since and none is there
		 * any more: a voyage planned from where the boat was. Reroute plans from where it is.
		 */
		@Nullable
		final String boatAway;

		boolean hasRoute()
		{
			return !ways.isEmpty();
		}

		@Nullable
		RouteOption way()
		{
			return ways.isEmpty() ? null : ways.get(chosen);
		}

		List<RouteStep> steps()
		{
			RouteOption way = way();
			return way == null || way.blocked ? Collections.emptyList() : way.steps;
		}

		boolean canFollow()
		{
			return hasRoute() && !ways.get(chosen).blocked;
		}

		boolean arrived()
		{
			return canFollow() && step >= steps().size();
		}

		@Nullable
		RouteStep current()
		{
			List<RouteStep> steps = steps();
			return step < steps.size() ? steps.get(step) : null;
		}

		/**
		 * Where the player is headed next: the current step's end, or the end of the first step after
		 * it that names one. Null once arrived, or when nothing ahead names a tile.
		 */
		@Nullable
		WorldPoint next()
		{
			List<RouteStep> steps = steps();
			for (int i = step; i < steps.size(); i++)
			{
				if (steps.get(i).at != null)
				{
					return point(steps.get(i).at);
				}
			}
			return null;
		}
	}

	/** What a Reroute press asked about, so an answer for a place since replaced is thrown away. */
	@AllArgsConstructor
	static final class Ticket
	{
		final long generation;
		final WorldPoint target;
		@Nullable
		final String way;
		final long revision;
	}

	/** A place as {@link DestinationState} tells places apart: everything but its route. */
	@Nullable
	static String keyOf(@Nullable Destination destination)
	{
		if (destination == null)
		{
			return null;
		}
		return destination.x + "," + destination.y + "," + destination.plane + "|" + destination.world
			+ "|" + destination.name + "|" + destination.note;
	}

	/**
	 * Bring the route in line with the destination being shown, or none. Called on the game tick
	 * with this client's member id, or null where no member is known.
	 *
	 * <p>A destination sent to this member alone is the player's own Send to RuneLite, from the map
	 * beside the game, and is followed from the start as a place picked in the sidebar is: at once if
	 * its route came with it, or the moment its route arrives, which can be a few seconds after the
	 * place. Every other destination arrives unfollowed; see {@link #following}.
	 */
	synchronized void sync(@Nullable Destination destination, @Nullable String memberId)
	{
		String incoming = keyOf(destination);
		if (!Objects.equals(incoming, key))
		{
			retarget(destination);
			following = false;
			followWhenRouted = sentHere(destination, memberId);
			followIfOwed();
			return;
		}
		if (destination != null && destination.route != null && !rerouted
			&& !signature(destination.route).equals(received))
		{
			adopt(destination.route);
			followIfOwed();
		}
	}

	/** Whether a destination was sent to this member alone. */
	static boolean sentHere(@Nullable Destination destination, @Nullable String memberId)
	{
		return destination != null && memberId != null && memberId.equals(destination.targetMemberId);
	}

	/** Start following a route sent to this member alone, once there is a route to follow. */
	private void followIfOwed()
	{
		if (followWhenRouted && usable())
		{
			followWhenRouted = false;
			following = true;
		}
	}

	/**
	 * Another destination, or none: its key and tile, a new generation that no reroute in flight
	 * belongs to, nothing said, and the route it came with. Whether it is followed is the caller's.
	 */
	private void retarget(@Nullable Destination destination)
	{
		key = keyOf(destination);
		target = destination == null ? null : new WorldPoint(destination.x, destination.y, destination.plane);
		generation++;
		rerouted = false;
		rerouting = false;
		message = null;
		refused = false;
		away = false;
		/* A pick was made for the place it was made at: another place starts on its best way. */
		route = null;
		adopt(destination == null ? null : destination.route);
	}

	/**
	 * Whether the player has just come to the destination: at the end of its way, or within
	 * {@link #REACHED} tiles of its own tile on its floor, and on its world. Called on the game tick
	 * with {@link #standing}; null, where the tile cannot be trusted, says nothing either way.
	 *
	 * <p>Only a player seen somewhere else first has come to it. A star pinned from the tile beside it
	 * stays pinned, rather than the press seeming to do nothing; so does a place reached on another
	 * world than its own, whose world is the half still to be acted on.
	 *
	 * @param onWorld whether the player is on the destination's world, or it names none
	 */
	synchronized boolean reaches(@Nullable WorldPoint where, boolean onWorld)
	{
		if (target == null || where == null)
		{
			return false;
		}
		boolean there = onWorld && (usable() && step >= route.options.get(chosen).steps.size()
			|| where.distanceTo(target) <= REACHED);
		away |= !there;
		return there && away;
	}

	private void adopt(@Nullable Route incoming)
	{
		revision++;
		comparison = new RouteComparison(incoming, carried, preferCarried);
		chosen = kept(incoming);
		route = incoming;
		following &= usable();
		received = incoming == null ? "" : signature(incoming);
		step = 0;
		ashore = null;
		boatAway = null;
	}

	/**
	 * Move on if the current step is done, asking the game about a voyage's rows. Called on the game
	 * tick with {@link #standing}; null — an instance whose tiles cannot be trusted, or no player —
	 * moves nothing unless the player is aboard.
	 *
	 * @return whether the current step changed
	 */
	synchronized boolean advance(@Nullable WorldPoint where, Sailing sailing)
	{
		if (!usable())
		{
			return false;
		}
		RouteOption way = route.options.get(chosen);
		int next = where == null && !sailing.aboard ? step : next(way.steps, step, where, sailing, ashore, way.voyage);
		int dock = firstSlot(way.steps, RouteWire.DOCK);
		/* Kept only before the boat docks, and after the step is judged, so a landing compares with the boarding. */
		if (!sailing.aboard && sailing.moored != null && next <= (dock < 0 ? way.steps.size() : dock))
		{
			ashore = sailing.moored;
		}
		boatAway = boatAway(way, next, sailing);
		if (next == step)
		{
			return false;
		}
		step = next;
		return true;
	}

	/**
	 * The port a way boards the player's own boat at, when the boats read ashore are known and none
	 * of them is there, while the boarding is still ahead. Null otherwise, including for a way whose
	 * voyage boards no known boat, which has no {@code board} row.
	 */
	@Nullable
	static String boatAway(RouteOption way, int step, Sailing sailing)
	{
		int board = firstSlot(way.steps, RouteWire.BOARD);
		if (board < 0 || step > board || way.voyage == null || sailing.aboard || sailing.moored == null)
		{
			return null;
		}
		return sailing.moored.containsValue(way.voyage.from) ? null : way.voyage.from;
	}

	private static int firstSlot(List<RouteStep> steps, String slot)
	{
		for (int i = 0; i < steps.size(); i++)
		{
			if (slot.equals(steps.get(i).slot))
			{
				return i;
			}
		}
		return -1;
	}

	/** Follow this route, or stop. The player's own press; see {@link #following}. */
	synchronized void follow(boolean on)
	{
		followWhenRouted = false;
		following = on && usable();
		if (following)
		{
			revision++;
		}
		message = null;
		refused = false;
	}

	/** Stop following because something else took Shortest Path over, and say so. */
	synchronized void stopFollowing(String why)
	{
		followWhenRouted = false;
		if (following)
		{
			following = false;
			message = why;
			refused = false;
		}
	}

	/** Show another of the ways, from its first step. The player's own press. */
	synchronized void choose(int way)
	{
		// The index refers to the full, step-bearing response. A lock has no journey to follow.
		if (route != null && way >= 0 && way < route.options.size() && !route.options.get(way).blocked && way != chosen)
		{
			picked = true;
			chosen = way;
			revision++;
			ashore = null;
			step = 0;
			boatAway = null;
		}
	}

	/**
	 * Start a Reroute, or say why not. Only one at a time, and none before the map's own wait is over.
	 *
	 * @return what to ask about, or null when nothing is to be sent
	 */
	@Nullable
	synchronized Ticket beginReroute(long now)
	{
		return beginReroute(now, null, null);
	}

	/** A row belongs to the destination and revision its button was drawn for.
	 * A second pin or response between Swing and the game tick invalidates it. */
	@Nullable
	synchronized Ticket beginReroute(long now, @Nullable View shown, @Nullable String way)
	{
		if (route == null || target == null || rerouting || pressing)
		{
			return null;
		}
		if (way != null && (shown == null || shown.revision != revision || !shown.key.equals(key)
			|| route.compare == null || route.compare.stream().noneMatch(w -> way.equals(w.id) && !w.blocked)))
		{
			return null;
		}
		if (now < nextRerouteMs)
		{
			/* The seconds are said as the line is drawn, from the wait itself: see MapWait. */
			message = MapWait.ASKED;
			refused = true;
			return null;
		}
		rerouting = true;
		message = null;
		refused = false;
		return new Ticket(generation, target, way, revision);
	}

	/** A press that never reached the network, with the sentence saying why. */
	synchronized void refuse(String why)
	{
		message = why;
		refused = true;
	}

	/**
	 * The answer to a Reroute: the new ways, or null with a sentence. The wait the map asked for is
	 * kept even when the destination has changed since, because it is the member's and not the place's.
	 */
	synchronized void finishReroute(Ticket ticket, @Nullable Route answer, @Nullable String why, long nextAllowedMs)
	{
		nextRerouteMs = Math.max(nextRerouteMs, nextAllowedMs);
		if (ticket.generation != generation)
		{
			return;
		}
		rerouting = false;
		int wanted = -1;
		if (ticket.way != null)
		{
			if (ticket.revision != revision)
			{
				return;
			}
			if (answer != null)
			{
				for (int i = 0; i < answer.options.size(); i++)
				{
					RouteOption option = answer.options.get(i);
					if (!option.blocked && ticket.way.equals(option.id))
					{
						wanted = i;
						break;
					}
				}
				if (wanted < 0)
				{
					refuse("That way is no longer available.");
					return;
				}
			}
		}
		message = why;
		refused = why != null;
		if (answer != null)
		{
			adopt(answer);
			if (wanted >= 0)
			{
				chosen = wanted;
				picked = true;
			}
			rerouted = true;
			/* Reroute is a press of the player's own, as Follow is. */
			followWhenRouted = false;
			following = usable();
		}
	}

	/**
	 * Start a press of Route, or say why not: the same rule as {@link #beginReroute}, one question at
	 * a time and none before the map's own wait is over.
	 *
	 * @return null when the press may go, else the sentence to show beside the button
	 */
	@Nullable
	synchronized String beginPress(long now)
	{
		if (pressing || rerouting)
		{
			return RoutePress.ONE_AT_A_TIME;
		}
		if (now < nextRerouteMs)
		{
			return MapWait.ASKED;
		}
		pressing = true;
		return null;
	}

	/** A press's answer landed, or failed; the wait the map asked for is the member's either way. */
	synchronized void finishPress(long nextAllowedMs)
	{
		pressing = false;
		nextRerouteMs = Math.max(nextRerouteMs, nextAllowedMs);
	}

	/** Whether the reply a press, Reroute or run just finished with was a redirect. */
	synchronized void redirected(boolean redirect)
	{
		redirected = redirect;
	}

	/**
	 * Map address was changed. A redirect's wait is the old address's, which answers the same way
	 * until it is changed, so it is lifted; a wait the map named is the member's and stays.
	 */
	synchronized void addressChanged()
	{
		if (redirected)
		{
			nextRerouteMs = 0;
			redirected = false;
		}
	}

	/** Whether a press of Route would be sent now, for enabling its button. */
	synchronized boolean pressReady(long now)
	{
		return !pressing && !rerouting && now >= nextRerouteMs;
	}

	/** How long the map's wait between presses has left at {@code now}, or 0 once it is over. */
	synchronized long pressWait(long now)
	{
		return Math.max(0L, nextRerouteMs - now);
	}

	/**
	 * Show a route the player asked for with a press here, as the destination's own, and follow it.
	 *
	 * <p>The destination is the one {@link DestinationState#selectLocal} now holds, so the next tick's
	 * {@link #sync} finds the same place with the same route and keeps both, the step it is on and
	 * the following. Following is on because the press was the player's own, as Follow and Reroute
	 * are; a destination that merely arrives still never draws in Shortest Path.
	 */
	synchronized void adoptPressed(Destination destination)
	{
		retarget(destination);
		followWhenRouted = false;
		following = usable();
	}

	/** Forget everything: a group left, a lifetime ended. */
	synchronized void clear()
	{
		key = null;
		target = null;
		route = null;
		received = null;
		rerouted = false;
		rerouting = false;
		followWhenRouted = false;
		following = false;
		message = null;
		refused = false;
		chosen = 0;
		picked = false;
		carried = null;
		comparison = new RouteComparison(null, null, preferCarried);
		step = 0;
		ashore = null;
		boatAway = null;
		generation++;
	}

	synchronized boolean hasRoute()
	{
		return route != null;
	}

	/** Whether the way followed sails: only a voyage's rows read the boats, a database look-up a port. */
	synchronized boolean sails()
	{
		return usable() && route.options.get(chosen).voyage != null;
	}

	/** The route as it stands, or null when the destination being shown has none. */
	@Nullable
	synchronized View view()
	{
		if (key == null)
		{
			return null;
		}
		List<RouteOption> ways = route == null
			? Collections.<RouteOption>emptyList()
			: Collections.unmodifiableList(route.options);
		return new View(key, target, ways, comparison, chosen, step, route == null ? null : route.origin, rerouted, rerouting,
			message, refused, nextRerouteMs, following, revision, boatAway);
	}

	/**
	 * The step after {@code current} that the player standing at {@code where} has made current.
	 * Static and plain so the rule is pinned by a test without a client. A row of a voyage is done by
	 * {@link #done}, and one not yet done is passed by a later row of the same voyage that is.
	 *
	 * @param where where the player stands, or null where that cannot be known
	 * @param ashore the boats' ports read before boarding, or null
	 */
	static int next(List<RouteStep> steps, int current, @Nullable WorldPoint where, Sailing sailing,
		@Nullable Map<Integer, String> ashore, @Nullable RelayResponse.Voyage voyage)
	{
		if (current >= steps.size())
		{
			return current;
		}
		int last = -1;
		for (int i = steps.size() - 1; i >= current; i--)
		{
			if (steps.get(i).at != null || RouteWire.voyageSlot(steps.get(i).slot))
			{
				last = i;
				break;
			}
		}
		if (last < 0)
		{
			return current;
		}
		if (done(steps.get(last), where, sailing, ashore, voyage))
		{
			return last + 1;
		}
		for (int i = current; i < last; i++)
		{
			RouteStep step = steps.get(i);
			boolean voyageRow = RouteWire.voyageSlot(step.slot);
			if (step.at == null && !voyageRow)
			{
				continue;
			}
			if (done(step, where, sailing, ashore, voyage))
			{
				return i + 1;
			}
			for (int j = i + 1; voyageRow && j < last && RouteWire.voyageSlot(steps.get(j).slot); j++)
			{
				if (done(steps.get(j), where, sailing, ashore, voyage))
				{
					return j + 1;
				}
			}
			return current;
		}
		return current;
	}

	/**
	 * Whether one row is done: by its tile for every row but a voyage's, which the game says; see the
	 * class comment. Static and plain so each rule is pinned by a test without a client.
	 */
	static boolean done(RouteStep step, @Nullable WorldPoint where, Sailing sailing,
		@Nullable Map<Integer, String> ashore, @Nullable RelayResponse.Voyage voyage)
	{
		if (RouteWire.BOARD.equals(step.slot))
		{
			return sailing.aboard;
		}
		if (RouteWire.SAIL.equals(step.slot))
		{
			return sailing.aboard && where != null && step.at != null
				&& where.distanceTo2D(point(step.at)) <= MOORED;
		}
		if (RouteWire.DOCK.equals(step.slot))
		{
			if (sailing.aboard)
			{
				return false;
			}
			if (where != null && step.at != null && reached(step.at, where))
			{
				return true;
			}
			return voyage != null && voyage.to != null && mooredAnew(voyage.to, ashore, sailing.moored);
		}
		return where != null && step.at != null && reached(step.at, where);
	}

	/** A boat now reads moored at {@code port} that did not before the voyage boarded. */
	static boolean mooredAnew(String port, @Nullable Map<Integer, String> before, @Nullable Map<Integer, String> now)
	{
		if (before == null || now == null)
		{
			return false;
		}
		for (Map.Entry<Integer, String> boat : now.entrySet())
		{
			if (port.equals(boat.getValue()) && !port.equals(before.get(boat.getKey())))
			{
				return true;
			}
		}
		return false;
	}

	/** Within {@link #REACHED} tiles each way, on the step's own floor; no floor is the ground floor. */
	static boolean reached(RelayResponse.RouteTile at, WorldPoint where)
	{
		return where.distanceTo(point(at)) <= REACHED;
	}

	/** A step's end as a tile of the world, on its floor. */
	static WorldPoint point(RelayResponse.RouteTile at)
	{
		return new WorldPoint(at.x, at.y, at.plane == null ? 0 : at.plane);
	}

	/**
	 * Where the player stands, for comparing with the map's tiles, or null where that cannot be known.
	 *
	 * <p>Inside an instance the client's tile is a copy's; {@link WorldTiles} maps it back to the
	 * place it was copied from. That is the real place when the instance is one place copied whole
	 * — a boss lair, an arena — and a room in a store of rooms when it was put together from them, as
	 * a raid is. There, two tiles side by side can be forty apart, so nothing is moved on from it.
	 * Client thread only.
	 */
	@Nullable
	static WorldPoint standing(Client client)
	{
		Player player = client.getLocalPlayer();
		if (player == null)
		{
			return null;
		}
		if (WorldTiles.isInstance(client) && !WorldTiles.COPY.equals(WorldTiles.layout(client)))
		{
			return null;
		}
		return WorldTiles.of(client, player);
	}

	/**
	 * The way to show of a route about to take the shown one's place: the way the player picked, when
	 * they picked one over the best and have not started it, and the incoming route offers a way of
	 * the same id that the account can take; its best way otherwise. Asked before the shown route is
	 * replaced, since it is the shown one's pick and step that decide.
	 */
	private int kept(@Nullable Route incoming)
	{
		if (route != null && incoming != null && step == 0 && picked)
		{
			String id = route.options.get(chosen).id;
			for (int i = 0; i < incoming.options.size(); i++)
			{
				RouteOption option = incoming.options.get(i);
				if (!option.blocked && id != null && id.equals(option.id))
				{
					return i;
				}
			}
		}
		picked = false;
		return comparison.initial;
	}

	private boolean usable()
	{
		return route != null && !route.options.get(chosen).blocked;
	}

	/** A snapshot that cannot read the containers, or a sharing opt-out, means unknown.
	 * Once a journey is under way, using up a charge cannot change the route. */
	synchronized void carried(@Nullable List<String> flags)
	{
		Set<String> next = flags == null ? null : new HashSet<>(flags);
		if (!Objects.equals(next, carried))
		{
			boolean firstRead = carried == null;
			carried = next;
			reconsider(firstRead || !following);
		}
	}

	synchronized boolean looksAtPack()
	{
		return comparison.all.stream().anyMatch(way -> way.pack != null && !way.pack.isEmpty());
	}

	synchronized boolean packUnknown()
	{
		return carried == null;
	}

	void preferCarried(boolean prefer)
	{
		readPreference(prefer);
		if (preferences != null)
		{
			preferences.set("preferCarried", Boolean.toString(prefer));
		}
	}

	synchronized void readPreference(boolean prefer)
	{
		if (preferCarried != prefer)
		{
			preferCarried = prefer;
			reconsider(true);
		}
	}

	private void reconsider(boolean allowChange)
	{
		comparison = new RouteComparison(route, carried, preferCarried);
		if (allowChange && !picked && step == 0 && chosen != comparison.initial)
		{
			chosen = comparison.initial;
			revision++;
			ashore = null;
			boatAway = null;
		}
	}

	private static String signature(Route route)
	{
		StringBuilder sb = new StringBuilder();
		for (RouteOption option : route.options)
		{
			describe(sb, option);
			sb.append(option.best).append('|');
			for (RouteStep step : option.steps)
			{
				sb.append(step.title).append('|');
				if (step.at != null)
				{
					sb.append(step.at.x).append(',').append(step.at.y).append(',').append(step.at.plane).append('|');
				}
			}
			sb.append(';');
		}
		if (route.compare != null)
		{
			route.compare.forEach(way ->
			{
				describe(sb, way);
				sb.append(way.rideIcon).append('|');
			});
		}
		return sb.toString();
	}

	private static void describe(StringBuilder sb, RouteSummary way)
	{
		sb.append(way.id).append('|').append(way.label).append('|').append(way.face).append('|')
			.append(way.blocked).append('|').append(way.rank).append('|')
			.append(way.tiles).append('|').append(way.needs).append('|').append(way.pack).append('|')
			.append(way.avoid).append('|').append(way.viaHouse).append('|')
			.append(way.itemId).append('|').append(way.spriteId).append('|').append(way.thenRide).append('|');
	}
}
