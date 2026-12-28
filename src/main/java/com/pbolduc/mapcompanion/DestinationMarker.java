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

import com.pbolduc.mapcompanion.RelayResponse.*;
import java.awt.Color;
import java.time.ZoneId;
import java.util.*;
import javax.annotation.*;
import javax.inject.*;
import lombok.*;
import lombok.experimental.*;
import net.runelite.api.coords.*;
import net.runelite.client.callback.*;
import net.runelite.client.ui.overlay.worldmap.*;

/**
 * The world-map markers for what the map sent: the destination, and the next meetup.
 *
 * <p>RuneLite already projects a world-map point onto the world map and clips it to the map
 * view. The overlay this replaced hand-projected a tile onto
 * {@code InterfaceID.Worldmap.MAP_CONTAINER}, whose bounds include the legend and search bar, so
 * the dot drew over chrome and the projection was approximate.
 *
 * <p>Both are {@link MapPin}s, so each stays on the map's edge, pointing the way and saying what it
 * is, while its place is out of view — which is when somebody needs a destination most. A click pans the world map;
 * it does not move the player. That is still drawing, not acting — the same line every other
 * part of this plugin holds.
 *
 * <p>The meetup is the one absolute time in the protocol, so its tooltip is computed when the map
 * asks for it rather than once: "Meetup in 12m" has to keep counting.
 *
 * <p>When the destination came with its route, each step's end has a numbered pin too, with the
 * number the sidebar and the website give that step. Of the steps, only the current one's pin holds
 * the map's edge: a row of discs round the border would say nothing about which way to go. The
 * destination's own pin holds it too, so a player panned away sees both the way to go now and the
 * place it ends, each head saying which it is. Where the two heads would lie over each other, as
 * when the step and the place lie the same way off the map, the destination draws nothing and the
 * step holds that stretch alone, since a covered label says neither. The steps
 * behind fade, and the last step's pin is left out where it would sit on the destination's own.
 *
 * <p>While Route here plans, the spot it was pressed on has the destination's pin, faded, so the
 * press shows it took on the map it was made on. It does not hold the edge, being where the player
 * is looking, and it goes with the answer: a refusal leaves nothing, and a route draws its own pins.
 * It belongs to the destinations it was pressed among, so a group left meanwhile takes it too.
 *
 * <p>At most one of each is live. Sync and remove run on the client thread because the manager
 * mutates the world map's overlay list, which is game state.
 */
@Singleton
@RequiredArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
@FieldDefaults(level = AccessLevel.PRIVATE)
public class DestinationMarker
{
	final WorldMapPointManager points;
	final DestinationState state;
	final MapCompanionConfig config;
	final ClientThread clientThread;
	final DestinationRoute route;
	final FarmRunRoute farming;
	/** Which way a held pin points. A field so the many tests that build this without a map need not hand it one. */
	@PackagePrivate
	@Inject
	MapEdge edge;
	final List<MapPin> farmStops = new ArrayList<>();
	String farmKey;

	MapPin current;
	String currentKey;
	MapPin meetup;
	String meetupKey;
	final List<MapPin> steps = new ArrayList<>();
	String stepsKey;
	/** The current step's pin, the one holding the edge, or null. Client thread, as the map draws there. */
	@Nullable
	MapPin leading;
	/** Route here's spot while its press plans, and the destinations' generation it was pressed in. */
	WorldPoint planningSpot;
	long planningGeneration;
	MapPin planning;

	/** A step's disc ahead of the player: the map's light ink, so amber stays the place you are going to. */
	static final Color STEP = new Color(228, 228, 231);

	/** Rebuild the live points from {@link DestinationState}, or remove them. */
	void sync()
	{
		clientThread.invoke(this::syncNow);
	}

	/** Drop the points. Called from shutDown so a disabled plugin leaves the map clean. */
	void remove()
	{
		clientThread.invoke(this::removeNow);
	}

	/** Mark the spot Route here was pressed on while its press plans, or take the mark away with null. */
	void planning(@Nullable WorldPoint spot)
	{
		clientThread.invoke(() ->
		{
			planningSpot = spot;
			planningGeneration = state.generation();
			syncPlanning();
		});
	}

	private void syncNow()
	{
		syncDestination();
		syncMeetup();
		syncSteps(shownSteps());
		syncFarmStops();
		syncPlanning();
	}

	private void syncPlanning()
	{
		var spot = planningGeneration == state.generation() ? planningSpot : null;
		if (planning != null && planning.getWorldPoint().equals(spot))
		{
			return;
		}
		removePlanning();
		if (spot == null)
		{
			return;
		}
		planning = new MapPin(spot, MapPin.AMBER, "", true, WorldMapRouteHere.OPTION, () -> "Planning the way here…");
		planning.setSnapToEdge(false);
		points.add(planning);
	}

	private void syncDestination()
	{
		var destination = state.shown(config);
		if (destination == null || (farming != null && farming.owns(destination)))
		{
			removeDestination();
			return;
		}

		var where = destination.point();
		String tooltip = destination.world == null
						 ? destination.name
						 : destination.name + " (W" + destination.world + ")";
		var key = where + "|" + tooltip;
		if (current != null && key.equals(currentKey))
		{
			return;
		}

		removeDestination();
		current = new MapPin(where, MapPin.AMBER, "", false, "Destination", () -> tooltip).atEdge(edge, destination.name);
		current.yields = this::coversStep;
		currentKey = key;
		points.add(current);
	}

	/**
	 * Whether the destination's held head would lie over the current step's held head. Asked by the
	 * destination's pin as the map draws it, each frame, because panning or zooming moves both.
	 */
	private boolean coversStep()
	{
		return edge != null && leading != null && leading.isCurrentlyEdgeSnapped() && edge.meet(current, leading);
	}

	/**
	 * The week's soonest meetup, while meetups are being received at all. A meetup with no place —
	 * a time with nowhere attached — has nothing to pin.
	 */
	private void syncMeetup()
	{
		var events = config.showDestination() ? state.getEvents() : null;
		Meetup event = events == null || events.isEmpty() ? null : events.get(0);
		if (event == null || (event.x == 0 && event.y == 0))
		{
			removeMeetup();
			return;
		}
		var where = new WorldPoint(event.x, event.y, event.plane);
		var title = Words.blank(event.title) ? "Meetup" : event.title.trim();
		var key = where + "|" + title + "|" + event.startsAtMs + "|" + Objects.toString(event.world);
		if (meetup != null && key.equals(meetupKey))
		{
			return;
		}
		removeMeetup();
		long startsAtMs = event.startsAtMs;
		Integer world = event.world;
		meetup = new MapPin(where, MapPin.AMBER, "M", false, title, () -> title + " · "
			+ MapCompanionPanel.meetupWhen(startsAtMs, System.currentTimeMillis(), ZoneId.systemDefault(),
				Locale.getDefault(Locale.Category.FORMAT), world)).atEdge(edge, title);
		meetupKey = key;
		points.add(meetup);
	}

	/**
	 * The route's step pins, while the destination they lead to is drawn and its route is the one
	 * {@link DestinationRoute} holds for it.
	 */
	private List<StepPin> shownSteps()
	{
		// Run ordinals label its stops; a second set of step ordinals would make each number ambiguous.
		if (farming != null && farming.owns(state.getDestination()))
		{
			return new ArrayList<>();
		}
		var destination = state.shown(config);
		var view = destination == null ? null : route.view();
		return view == null || !view.key.equals(DestinationRoute.keyOf(destination))
			? new ArrayList<>()
			: stepPins(view);
	}

	private void syncSteps(List<StepPin> wanted)
	{
		var key = wanted.toString();
		if (key.equals(stepsKey))
		{
			return;
		}
		removeSteps();
		/* The current step last, so it is drawn over the ones it sits near. */
		for (var pin : wanted)
		{
			if (pin.place != 0)
			{
				add(pin);
			}
		}
		for (var pin : wanted)
		{
			if (pin.place == 0)
			{
				add(pin);
			}
		}
		stepsKey = key;
	}

	private void add(StepPin pin)
	{
		var number = String.valueOf(pin.number);
		var tooltip = pin.number + ". " + pin.title;
		var drawn = new MapPin(pin.where, pin.place == 0 ? MapPin.AMBER : STEP, number, pin.place < 0,
			"Step " + number, () -> tooltip).atEdge(edge, pin.title);
		drawn.setSnapToEdge(pin.place == 0);
		if (pin.place == 0)
		{
			leading = drawn;
		}
		steps.add(drawn);
		points.add(drawn);
	}

	/** One step's pin, as plain values, so which pins a route gets is pinned by a test. */
	@AllArgsConstructor
	static final class StepPin
	{
		final int number;
		final WorldPoint where;
		final String title;
		/** Negative for a step done, zero for the current one, positive ahead. */
		final int place;

		/**
		 * The place in the list, from 1, of the last step this pin stands for: a step ending on its tile
		 * right after it shares it. Not its number, which a walk between numbered steps does not have.
		 */
		final int lastStep;

		@Override
		public String toString()
		{
			return number + "@" + where.getX() + "," + where.getY() + "," + where.getPlane() + (place < 0 ? "-" : place == 0 ? "*" : "+");
		}
	}

	/**
	 * A pin for each step of the way being shown that names where it ends, numbered as the sidebar
	 * numbers it, a walk's pin with the step it walks to ({@link RouteWire#pin}) — none once arrived,
	 * and none on the destination's own tile, where its pin is.
	 *
	 * <p>Steps that end on the same tile one after another share one pin: a voyage's walk to the
	 * mooring and its boarding both end at the mooring, and two numbers stacked there would hide each
	 * other. The shared pin carries the current step's number while one of them is current, and the
	 * first's otherwise.
	 */
	static List<StepPin> stepPins(DestinationRoute.View view)
	{
		var pins = new ArrayList<StepPin>();
		if (!view.canFollow() || view.arrived())
		{
			return pins;
		}
		var list = view.steps();
		var numbers = RouteWire.numbers(list);
		for (int i = 0; i < list.size(); i++)
		{
			var at = list.get(i).at;
			if (at == null)
			{
				continue;
			}
			var where = DestinationRoute.point(at);
			if (where.equals(view.target))
			{
				continue;
			}
			StepPin before = pins.isEmpty() ? null : pins.get(pins.size() - 1);
			if (before != null && before.where.equals(where) && before.lastStep == i)
			{
				if (i == view.step)
				{
					pins.set(pins.size() - 1, new StepPin(RouteWire.pin(numbers, i), where, list.get(i).title, 0, i + 1));
				}
				else
				{
					pins.set(pins.size() - 1, new StepPin(before.number, where, before.title, before.place, i + 1));
				}
				continue;
			}
			pins.add(new StepPin(RouteWire.pin(numbers, i), where, list.get(i).title, Integer.compare(i, view.step), i + 1));
		}
		return pins;
	}

	private void syncFarmStops()
	{
		var view = farming == null ? null : farming.view();
		var next = view == null ? null : view.next();
		/* A finished run leaves no pins: its card has no End run left to take them down. */
		var key = next == null ? null : view.run.id + "|" + view.revision + "|" + view.done + "|" + view.visited + "|" + view.following;
		if (Objects.equals(key, farmKey))
		{
			return;
		}
		removeFarmStops();
		farmKey = key;
		if (next == null)
		{
			return;
		}
		var ordered = new ArrayList<FarmStop>(view.run.stops);
		ordered.remove(next);
		ordered.add(next); // The current stop draws over another stop on the same tile.
		for (var stop : ordered)
		{
			var done = view.done.contains(stop.n);
			var visited = view.visited.contains(stop.n);
			var current = stop.n == next.n;
			var words = stop.n + ". " + stop.name + (done ? " · done" : visited ? " · visited" : current ? " · next" : "");
			var pin = new MapPin(FarmRunState.point(stop), current ? MapPin.AMBER : STEP, String.valueOf(stop.n),
				done || visited, "Farm stop " + stop.n, () -> words).atEdge(edge, stop.name);
			pin.setSnapToEdge(current && view.following);
			farmStops.add(pin);
			points.add(pin);
		}
	}

	private void removeFarmStops()
	{
		farmStops.forEach(pin -> points.remove(pin));
		farmStops.clear();
		farmKey = null;
	}

	private void removeNow()
	{
		removeDestination();
		removeMeetup();
		removeSteps();
		removeFarmStops();
		planningSpot = null;
		removePlanning();
	}

	private void removePlanning()
	{
		if (planning != null)
		{
			points.remove(planning);
			planning = null;
		}
	}

	private void removeSteps()
	{
		steps.forEach(pin -> points.remove(pin));
		steps.clear();
		leading = null;
		stepsKey = null;
	}

	private void removeDestination()
	{
		if (current != null)
		{
			points.remove(current);
			current = null;
			currentKey = null;
		}
	}

	private void removeMeetup()
	{
		if (meetup != null)
		{
			points.remove(meetup);
			meetup = null;
			meetupKey = null;
		}
	}
}
