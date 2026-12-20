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

import com.google.gson.*;
import com.google.inject.*;
import javax.annotation.*;
import lombok.*;
import static com.pbolduc.mapcompanion.RelayResponse.Destination;

/**
 * Whatever the map last asked this client to show.
 *
 * <p>A place and a name, or a meetup and a time. Both arrive on the reply to a snapshot the plugin
 * was posting anyway, and on the receive-only stream — there is no write path from this plugin
 * other than the snapshot POST.
 *
 * <p><b>It is a thing to look at and nothing else.</b> A world-map point is registered for the
 * place; the sidebar prints a line. No code here or anywhere else in this plugin clicks, walks, or
 * queues an action. That is a rule about what this feature is, not an unimplemented feature.
 *
 * <p>Dismiss is local. The map has {@code DELETE /api/companion/destination}, but issuing that
 * from here would be a new write path and would break the README's "that connection only
 * receives". The same directive keeps arriving on stream frames and POST replies; a fingerprint
 * of the dismissed destination is what keeps it hidden without touching the relay. A
 * <em>different</em> destination clears the dismissal.
 */
@Singleton
public class DestinationState
{
	private final Gson gson;

	@Getter
	private volatile Destination destination;

	/**
	 * The group's other members and its week of meetups, from the same directive, soonest meetup
	 * first. Null while the map sends none. See {@link #acceptSocial}.
	 */
	@Getter
	private volatile java.util.List<RelayResponse.RosterRow> roster;
	@Getter
	private volatile java.util.List<RelayResponse.Meetup> events;

	/** Gson of the destination the player hid. Null when nothing is dismissed. */
	private volatile String dismissedFingerprint;
	/** A pin chosen here survives unchanged group heartbeats; a new map destination replaces it. */
	private volatile Destination localDestination;
	private volatile String lastRemoteFingerprint;
	/**
	 * The last place from the map the chat box was told of, and one it is still to be told of. Unlike
	 * {@link #lastRemoteFingerprint} the first outlives a reply that carries no destination, so a place
	 * sent once is news once however its copies arrive; {@link #clear} forgets both.
	 */
	private String announced;
	@Nullable
	private Destination arrival;
	/**
	 * Counts {@link #clear}s: a group left, a lifetime ended. A route asked for before one is the old
	 * group's answer, and {@link RoutePress} drops it by this.
	 */
	private volatile long generation;
	/**
	 * Counts {@link #pin}s. A star is pinned the moment it is pressed, with no question to the map, so
	 * a Route press still out has no other way to tell it was pressed before that pin. A farm run's
	 * next stop and a press's own answer are not counted: neither is a press, and a press still out
	 * when the run moves on is still the player's last choice.
	 */
	private volatile long pins;
	/** The relay process directives come from: a new one has lost every destination; see {@link #accept}. */
	private final DirectiveEpoch epoch = new DirectiveEpoch();

	public synchronized void selectLocal(Destination selected)
	{
		localDestination = selected;
		destination = selected;
		dismissedFingerprint = null;
	}

	/** A place the player pinned by pressing it, with no question to the map: see {@link #pins}. */
	synchronized void pin(Destination selected)
	{
		selectLocal(selected);
		pins++;
	}

	public boolean hasLocalDestination() { return localDestination != null; }

	long generation()
	{
		return generation;
	}

	long pins()
	{
		return pins;
	}

	@Inject
	DestinationState(Gson gson)
	{
		this.gson = gson;
	}

	public synchronized void accept(@Nullable RelayResponse.Directive directive)
	{
		var seen = directive == null ? null : epoch.accept(directive.relayEpoch);
		/* A well-formed epoch the map has moved on from: the old process's late answer changes nothing. */
		if (seen == DirectiveEpoch.Seen.INVALID && directive.relayEpoch != null)
		{
			return;
		}
		if (directive == null || directive.destination == null)
		{
			/*
			 * The map restarted, and it keeps destinations only in memory, so its new process sends
			 * none: that is a deploy, not the sender's Clear. A place the map sent stays, as a pin of
			 * the player's own as a pressed star is, until Dismiss or another place replaces it.
			 */
			if (seen == DirectiveEpoch.Seen.NEW && localDestination == null)
			{
				localDestination = destination;
			}
			destination = localDestination;
			lastRemoteFingerprint = null;
			return;
		}
		var incoming = fingerprint(directive.destination);
		if (localDestination != null && incoming.equals(lastRemoteFingerprint))
		{
			destination = localDestination;
			return;
		}
		lastRemoteFingerprint = incoming;
		localDestination = null;
		if (incoming.equals(dismissedFingerprint))
		{
			destination = null;
			return;
		}
		dismissedFingerprint = null;
		destination = directive.destination;
		destination.readAtMs = System.currentTimeMillis();
		if (!incoming.equals(announced))
		{
			announced = incoming;
			arrival = destination;
		}
	}

	/** A place from the map not yet said in the chat box, once; null when there is none. */
	@Nullable
	synchronized Destination takeArrival()
	{
		var taken = arrival;
		arrival = null;
		return taken;
	}

	/**
	 * The friends and the meetups a directive carries, kept apart from {@link #accept} because they
	 * are read on a different condition: the roster whenever the map sends one, since it is the group
	 * the panel already shows and no setting receives it, and the meetups only while destinations and
	 * meetups are shown.
	 *
	 * <p>A directive without them leaves them as they were rather than clearing them. The held stream
	 * and the snapshot reply both carry a directive, and a map that has the roster on one and not the
	 * other must not make the list flicker; a group change clears them through {@link #clear}.
	 */
	public synchronized void acceptSocial(@Nullable RelayResponse.Directive directive, boolean meetups)
	{
		if (directive == null)
		{
			return;
		}
		if (directive.roster != null)
		{
			roster = java.util.Collections.unmodifiableList(directive.roster);
		}
		if (!meetups)
		{
			events = null;
		}
		else if (directive.events != null)
		{
			events = java.util.Collections.unmodifiableList(directive.events);
		}
	}

	/**
	 * Hide the current destination on this client only.
	 *
	 * <p>Does not talk to the relay. The next identical directive is dropped; a new one shows.
	 */
	public synchronized void dismiss()
	{
		var current = destination;
		if (current == null)
		{
			return;
		}
		dismissedFingerprint = localDestination != null && lastRemoteFingerprint != null ? lastRemoteFingerprint : fingerprint(current);
		localDestination = null;
		destination = null;
	}

	public synchronized void clear()
	{
		generation++;
		destination = null;
		roster = null;
		events = null;
		dismissedFingerprint = null;
		localDestination = null;
		lastRemoteFingerprint = null;
		announced = null;
		arrival = null;
	}

	/**
	 * The place, without its route. The map ranks a route after the place is sent, so one
	 * destination arrives first bare and then with steps; counted as two, the second would bring
	 * back a destination the player dismissed and replace a star they had just pinned.
	 */
	private String fingerprint(Destination dest)
	{
		var place = new Destination();
		place.x = dest.x;
		place.y = dest.y;
		place.plane = dest.plane;
		place.name = dest.name;
		place.world = dest.world;
		place.note = dest.note;
		return gson.toJson(place);
	}

	/** Local pins stay visible even when the player declines shared destinations. */
	@Nullable
	Destination shown(MapCompanionConfig config)
	{
		return config.showDestination() || hasLocalDestination() ? destination : null;
	}
}
