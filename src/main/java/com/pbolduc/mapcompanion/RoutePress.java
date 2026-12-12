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
import com.google.inject.*;
import java.io.IOException;
import java.util.function.*;
import javax.annotation.Nullable;
import javax.swing.*;
import lombok.*;
import net.runelite.api.*;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.callback.ClientThread;
import okhttp3.*;
import static com.pbolduc.mapcompanion.RelayResponse.Destination;

/**
 * Route, pressed beside something in the sidebar: a search result, a clue, a death, a star, a
 * meetup, a friend. One question to the map, and its answer shown as the destination.
 *
 * <p>The answer fills the destination's card and its steps exactly as a destination the map sent
 * does — it becomes this client's own pin ({@link DestinationState#selectLocal}) with its route
 * attached — so everything built for a sent destination, the steps, the pins, the arrow and
 * Shortest Path, works on it unchanged. Because the press was the player's, the route is followed
 * from the start ({@link DestinationRoute#adoptPressed}); nothing that merely arrives ever is.
 *
 * <p><b>What it sends.</b> {@code POST /api/companion/route} with the member's own credentials, a
 * target and the tile the player stands on. The target is a public place's id where the thing has
 * one — a search result — and otherwise a tile: a clue's, a gravestone's, a star's, a meetup's, a
 * friend's. A clue step that is words names no tile, so it goes as the clue itself, its tier,
 * words and scroll, and the map places it with its own clue table; so does a map above beginner,
 * whose scroll alone names the picture's place in that table. A clue or a death the player
 * does not share travels in this request only; the map plans with it and keeps nothing, as its
 * route endpoint says. Inside a raid's rooms the client
 * cannot say where the player stands, so no {@code from} is sent and the map ranks from the
 * position the member shares, or from nowhere and says so.
 *
 * <p><b>Reroute</b> is the same question about the destination already shown: its tile, and the
 * tile the player stands on, which the map did not have if position sharing is off. A route from
 * here is the whole of what Reroute asks, so with no tile it asks nothing. A clue's way is asked about
 * as its press asked, by the clue, until its STASH row is behind. The map's routes are never
 * recomputed on their own, which keeps the server's work to presses. The answer replaces the steps
 * through {@link DestinationRoute#finishReroute}, which drops one for a destination since replaced,
 * and what it says is the route's own line rather than a press's.
 *
 * <p><b>How often.</b> One question at a time and none before the map's own wait, shared with
 * Reroute through {@link DestinationRoute#beginPress}, since the map counts both against one
 * member. A press is never repeated on its own.
 *
 * <p><b>A pin's question</b> is the Stars tab's: a press there pins the star at once, and the way to
 * it is asked a moment later ({@link #follow}). It belongs to that pin ({@link Target#pinned}): it
 * is sent, and its reply shown or said, only while the pin is still the destination, so a player
 * who has pressed on to another star is not brought back to this one. And nobody pressed Route for
 * it, so where it cannot be sent it says nothing. The same holds the other way: a pin made while
 * any press is out is the later choice, and that press's answer is dropped rather than shown over it.
 *
 * <p><b>Threads.</b> The press is Swing's; the tile and the credentials are read on the client
 * thread; the call is OkHttp's. What a press said is one immutable value behind a volatile field,
 * read by the sidebar once a second.
 */
@Singleton
final class RoutePress
{
	static final String PATH = "/api/companion/route";
	/** The least time between two presses that reached the map, whatever it answered. */
	static final long MIN_GAP_MS = 5_000L;
	/** After a reply that was not an answer and named no wait of its own. */
	static final long FAILURE_GAP_MS = 30_000L;

	/** A press with no character logged in, so nobody to ask the map as; the sidebar offers none then. */
	static final String LOG_IN = "Log in to plan a route.";
	/**
	 * Logged in, but not yet a member the map takes: no group, no member secret issued yet, or the map
	 * refusing this member. The status card is where the cause is said, so this points there.
	 */
	static final String NOT_CONNECTED = Words.of("route.notConnected");
	/** The cause and the one step that fixes it: the game gives no tile inside a raid's rooms, and does outside. */
	static final String NEEDS_TILE = Words.of("route.needsTile");
	static final String NO_WAY = Words.of("route.noWay");
	static final String NOT_FOUND = Words.of("route.notFound");
	static final String UNREACHABLE = "The map could not be reached.";
	static final String FAILED = Words.of("route.failed");
	static final String REDIRECTS = Words.of("map.redirects");
	static final String UNREADABLE = Words.of("route.unreadable");
	static final String ONE_AT_A_TIME = Words.of("route.oneAtATime");
	private static final int MAX_NAME = 120;
	/** The longest refusal the map's words may make, as a farm run's are cut. */
	private static final int MAX_REFUSAL = 240;
	/** The game's tile space, as {@link RouteWire} bounds a step's tile. */
	private static final int MAX_COORDINATE = 16_383;

	/** What a press asks for, and what the destination's card will call it. */
	@AllArgsConstructor(access = AccessLevel.PRIVATE)
	static final class Target
	{
		/** Which button asked, so the sidebar can say what came of it beside that button. */
		final String source;
		/** A public place's id, which the map resolves; or null for a bare tile. */
		@Nullable
		final String id;
		/** The tile to plan to, or for an id the tile its row stood on, used if the map names none. */
		@Nullable
		final WorldPoint tile;
		final String name;
		@Nullable
		final Integer world;
		@Nullable
		final String note;
		/**
		 * A clue step that is words, or a map known by its scroll, sent as the snapshot carries it so
		 * the map places it from its own clue table; a step with a tile of its own goes as that tile
		 * instead.
		 */
		@Nullable
		final CompanionSnapshot.Clue clue;
		/** What the row that asked drew beside it, for the destination's card; never sent. */
		@Nullable
		final Picture picture;
		/** The destination this is the way to, where the press pinned it before asking; never sent. */
		@Nullable
		final Destination pin;

		static Target place(String source, String id, String name, @Nullable WorldPoint stood, @Nullable String note)
		{
			return new Target(source, id, stood, name, null, note, null, null, null);
		}

		static Target tile(String source, WorldPoint tile, String name, @Nullable Integer world, @Nullable String note)
		{
			return new Target(source, null, tile, name, world, note, null, null, null);
		}

		static Target clue(String source, CompanionSnapshot.Clue clue, String name, @Nullable String note)
		{
			return new Target(source, null, null, name, null, note, clue, null, null);
		}

		/** The same target, with the picture the destination's card draws beside the answer. */
		Target showing(@Nullable Picture shown)
		{
			return new Target(source, id, tile, name, world, note, clue, shown, pin);
		}

		/** The same target, as the way to a destination already pinned: asked and answered only while it stands. */
		Target pinned(Destination pinned)
		{
			return new Target(source, id, tile, name, world, note, clue, picture, pinned);
		}
	}

	/**
	 * The picture a press's own row drew beside what it asked about — a clue's scroll, a search row's
	 * sprite or icon, a friend's disc — for the destination's card to draw beside the answer, so the
	 * card shows what it leads to before it is read. Local only: it stays here and on the card, and
	 * {@link #request} builds the body from the id, the clue and the tile alone.
	 */
	interface Picture
	{
		/** Put the picture on {@code label}, fitted to {@code box} square, now or when the cache answers. EDT. */
		void draw(JLabel label, int box);
	}

	/** The picture of the destination the last answered press made, and what it asked, by that destination's key. */
	@AllArgsConstructor
	private static final class Shown
	{
		final String key;
		@Nullable
		final Picture picture;
		final long generation;
		final Target asked;
	}

	/** What the last press said, for the sidebar. Never changes after it is made. */
	@AllArgsConstructor
	static final class Said
	{
		final String source;
		final boolean planning;
		@Nullable
		final String message;
		/** The destination the press made, so a row can tell that the card is its own. */
		@Nullable
		final String key;
		/** {@link DestinationState#generation} when the press was made. */
		final long generation;

		/** A press that did not happen. A route that came back says nothing: the card it filled is the answer. */
		boolean refused()
		{
			return !planning && message != null;
		}
	}

	/** The map's answer: the ways, and where it planned to. */
	static final class Answer extends RelayResponse.Route
	{
		AnswerTarget target;
	}

	static final class AnswerTarget
	{
		int x;
		int y;
		Integer plane;
		String name;
	}

	/** The body: where to, and where from. Never kept, here or by the map. */
	static final class Question
	{
		Object target;
		Tile from;
		@Nullable
		String way;
	}

	static final class Tile
	{
		final int x;
		final int y;
		final int plane;
		/** "death" for the last death's tile, which the map sends to a boss's way in rather than into its arena. */
		@Nullable
		String kind;

		Tile(WorldPoint point)
		{
			this.x = point.getX();
			this.y = point.getY();
			this.plane = point.getPlane();
		}
	}

	/** What a reply came to: the map's answer, or why there is none, and when the next question may go. */
	interface Landing
	{
		void land(@Nullable Answer answer, @Nullable String why, long nextAllowedMs);
	}

	/** A clue step by its words or its scroll, which the map turns into a place with its own clue table. */
	@AllArgsConstructor
	static final class ClueTarget
	{
		final CompanionSnapshot.Clue clue;
	}

	/** A public place, by the id the map's own search gave it. */
	@AllArgsConstructor
	static final class PlaceId
	{
		final String id;
	}

	private final OkHttpClient http;
	private final Gson gson;
	private final Client client;
	private final ClientThread clientThread;
	private final Pairing pairing;
	private final MemberIdentity identity;
	private final DestinationRoute route;
	private final DestinationState destinations;
	private final DestinationMarker marker;

	@Nullable
	private volatile Said said;
	/**
	 * Kept apart from {@link #said}, which the next press replaces even when it is refused: the card
	 * still shows this answer then, and its picture with it.
	 */
	@Nullable
	private volatile Shown shown;

	@Inject
	RoutePress(OkHttpClient http, Gson gson, Client client, ClientThread clientThread, Pairing pairing,
		MemberIdentity identity, DestinationRoute route, DestinationState destinations, DestinationMarker marker)
	{
		this.http = CompanionHttp.pinnedToServer(http);
		this.gson = gson;
		this.client = client;
		this.clientThread = clientThread;
		this.pairing = pairing;
		this.identity = identity;
		this.route = route;
		this.destinations = destinations;
		this.marker = marker;
	}

	/** The press. Any thread; the work happens on the client thread and OkHttp's. */
	void press(Target target)
	{
		long pinned = destinations.pins();
		clientThread.invokeLater(() -> start(target, false, pinned));
	}

	/**
	 * The way to a place a press has already pinned, asked after it with no press of Route: see the
	 * class comment. Planning is said from here, so the pinned star's head says it without a gap.
	 * Any thread.
	 *
	 * <p>A hop or a loading screen is not "logged out", but it has no character to ask as, and a star
	 * hunter presses the next star while the last hop is still loading. Asked then, the question would
	 * be dropped as nobody's and the star left pinned with no way. So it is handed back to
	 * {@code notYet}, on Swing's thread, to be asked again once the player is on a world.
	 */
	void follow(Target target, Runnable notYet)
	{
		said = new Said(target.source, true, null, null, destinations.generation());
		long pinned = destinations.pins();
		clientThread.invokeLater(() ->
		{
			if (StarsClient.betweenWorlds(client.getGameState()))
			{
				SwingUtilities.invokeLater(notYet);
				return;
			}
			start(target, true, pinned);
		});
	}

	/**
	 * Whether the pin a question is the way to has been replaced, unpinned or cleared since, or, for
	 * any question, whether something was pinned after it was asked ({@link DestinationState#pins}
	 * was {@code pinned} then): a star pressed while a search's Route is out is the later press.
	 */
	private boolean moved(Target target, long pinned)
	{
		return destinations.pins() != pinned
			|| target.pin != null && !DestinationRoute.keyOf(target.pin).equals(DestinationRoute.keyOf(destinations.getDestination()));
	}

	/** Reroute, pressed under the destination's steps. Any thread, as {@link #press} is. */
	void reroute()
	{
		clientThread.invokeLater(() -> startReroute(null, null));
	}

	/** Only an explicit press on a step-less comparison can name a way. */
	void directions(DestinationRoute.View shown, String way)
	{
		clientThread.invokeLater(() -> startReroute(shown, way));
	}

	/**
	 * A press that never reached the network, said beside the button it came from as the map's own
	 * refusal would be: for one the sidebar turned away before it named a {@link Target}. Any thread.
	 */
	void refuse(String source, String why)
	{
		said = new Said(source, false, why, null, destinations.generation());
	}

	/** Whether a press would be sent now, for enabling a Route button. */
	boolean ready()
	{
		return route.pressReady(System.currentTimeMillis());
	}

	/** How long the wait shared by every Route, Reroute and run has left at {@code now}, or 0. */
	long waitMs(long now)
	{
		return route.pressWait(now);
	}

	/**
	 * What a press said, as it is drawn at {@code now}: a wait it met counts down from the wait the
	 * gate holds, "The map is busy. Try again in 25s.", and every other sentence is said as it is.
	 */
	String words(Said said, long now)
	{
		return MapWait.words(said.message, waitMs(now));
	}

	/**
	 * What the last press from this button said, or null when the last press was another's, or was
	 * made before the destinations were last cleared — in a group since left, or a lifetime ended.
	 */
	@Nullable
	Said said(String source)
	{
		Said now = said;
		return now != null && now.source.equals(source) && now.generation == destinations.generation() ? now : null;
	}

	/** What the last press said, whichever button made it; null as {@link #said} would be after a clear. */
	@Nullable
	Said last()
	{
		Said now = said;
		return now != null && now.generation == destinations.generation() ? now : null;
	}

	/**
	 * The picture for the destination on the card, while it is the one a press made: the same place,
	 * by {@link DestinationRoute#keyOf}, since the destinations were last cleared. Null otherwise, so
	 * a destination sent since, or a press that drew nothing, shows no picture.
	 */
	@Nullable
	Picture picture(@Nullable Destination destination)
	{
		Shown now = shown;
		return now != null && destination != null && now.generation == destinations.generation()
			&& now.key.equals(DestinationRoute.keyOf(destination)) ? now.picture : null;
	}

	/**
	 * Client thread: the credentials, the tile, then the call.
	 *
	 * @param quiet nobody pressed Route, so one that is not sent says nothing
	 * @param pinned {@link DestinationState#pins} when it was asked
	 */
	private void start(Target target, boolean quiet, long pinned)
	{
		long asked = destinations.generation();
		Consumer<String> refuse = why -> said = new Said(target.source, false, quiet ? null : why, null, asked);
		Pairing.Signed signed = signed(refuse);
		if (signed == null || (target.id == null && target.tile == null && target.clue == null))
		{
			return;
		}
		/* Null inside a raid's rooms: the map then ranks from the shared position, or from nowhere. */
		WorldPoint from = DestinationRoute.standing(client);
		/* A pin since replaced has no question left to ask, and that is no refusal to say. */
		String refused = moved(target, pinned) ? null : route.beginPress(System.currentTimeMillis());
		if (refused != null || moved(target, pinned))
		{
			refuse.accept(refused);
			return;
		}
		said = new Said(target.source, true, null, null, asked);
		send(signed, target, from, pressed(asked, pinned, target));
	}

	/** Client thread: as a press, but from the tile the player stands on or not at all, and about the destination shown. */
	private void startReroute(@Nullable DestinationRoute.View shown, @Nullable String way)
	{
		Pairing.Signed signed = signed(route::refuse);
		if (signed == null)
		{
			return;
		}
		WorldPoint from = DestinationRoute.standing(client);
		if (from == null)
		{
			route.refuse(NEEDS_TILE);
			return;
		}
		DestinationRoute.Ticket ticket = route.beginReroute(System.currentTimeMillis(), shown, way);
		if (ticket != null)
		{
			send(signed, again(ticket, route.view()), from, ticket.way, rerouted(ticket));
		}
	}

	/**
	 * What a Reroute asks: the destination's tile, or the clue the press asked about while it is that
	 * press's destination and no STASH row is behind. The tile is the emote spot or the dig, and a way
	 * to it alone drops the unit, the key's note and the hot and cold one.
	 */
	private Target again(DestinationRoute.Ticket ticket, @Nullable DestinationRoute.View view)
	{
		Shown pressed = shown;
		return pressed != null && pressed.asked.clue != null && view != null && pressed.generation == destinations.generation()
			&& pressed.key.equals(view.key) && view.steps().stream().limit(view.step).noneMatch(done -> "stash".equals(done.slot))
			? pressed.asked : Target.tile(NowCards.DESTINATION, ticket.target, "", null, null);
	}

	/** The member's credentials to ask with, or null once {@code refuse} has said why there are none. Client thread. */
	@Nullable
	private Pairing.Signed signed(Consumer<String> refuse)
	{
		Pairing.Signed signed = pairing.signed(identity.id());
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			refuse.accept(LOG_IN);
			return null;
		}
		if (signed == null || HttpUrl.parse(signed.server + PATH) == null)
		{
			refuse.accept(NOT_CONNECTED);
			return null;
		}
		return signed;
	}

	private void send(Pairing.Signed signed, Target target, @Nullable WorldPoint from, Landing landing)
	{
		send(signed, target, from, null, landing);
	}

	private void send(Pairing.Signed signed, Target target, @Nullable WorldPoint from, @Nullable String way, Landing landing)
	{
		CompanionHttp.enqueue(http.newCall(request(signed.server, signed.code, signed.member, signed.secret, target, from, way)),
			(failed, error) -> landing.land(null, UNREACHABLE, System.currentTimeMillis() + FAILURE_GAP_MS),
			(completed, response) -> read(response, landing));
	}

	/** One question, as the map's {@code POST /api/companion/route} reads it. */
	Request request(String server, String code, String member, String secret, Target target, @Nullable WorldPoint from)
	{
		return request(server, code, member, secret, target, from, null);
	}

	Request request(String server, String code, String member, String secret, Target target, @Nullable WorldPoint from,
		@Nullable String way)
	{
		Question question = new Question();
		question.way = way;
		question.target = target.id != null ? new PlaceId(target.id)
			: target.clue != null ? new ClueTarget(target.clue)
			: new Tile(target.tile);
		if (question.target instanceof Tile && "death".equals(target.source))
		{
			((Tile) question.target).kind = "death";
		}
		question.from = from == null ? null : new Tile(from);
		return CompanionHttp.member(server + PATH, code, member, secret).post(CompanionHttp.json(gson, question))
			.build();
	}

	/**
	 * Read one reply into the map's answer or a sentence, with the wait before the next question: a
	 * press's and a Reroute's are read alike, and differ only in where they land. OkHttp's thread.
	 */
	void read(Response response, Landing landing)
	{
		ObjLongConsumer<String> refused = (why, wait) -> landing.land(null, why, System.currentTimeMillis() + wait);
		CompanionHttp.read(response, FAILURE_GAP_MS, UNREADABLE, reply ->
		{
			int status = reply.code();
			if (!reply.isSuccessful())
			{
				refused.accept(status == 404 ? notFound(reply) : MapWait.why(status, FAILED),
					MapWait.after(reply, status == 404 ? MIN_GAP_MS : FAILURE_GAP_MS));
			}
			else
			{
				long now = System.currentTimeMillis();
				landing.land(gson.fromJson(CompanionHttp.readBounded(reply.body()), Answer.class),
					null, now + MapWait.after(reply, MIN_GAP_MS));
			}
		}, refused);
	}

	/** Read a press's reply into a destination or a sentence. Package-private for its test; OkHttp's thread. */
	void handle(long asked, Target target, Response response)
	{
		read(response, pressed(asked, destinations.pins(), target));
	}

	private Landing pressed(long asked, long pinned, Target target)
	{
		return (answer, why, next) ->
		{
			RelayResponse.Route ways = RouteWire.normalize(answer);
			Destination destination = ways == null ? null : destination(target, answer.target, ways);
			route.finishPress(next);
			route.redirected(REDIRECTS.equals(why));
			/*
			 * Checked and shown under the destinations' own lock, so a group left between the check
			 * and the pin cannot keep the old group's route, and a pin replaced meanwhile stays replaced.
			 */
			synchronized (destinations)
			{
				if (destination == null || moved(target, pinned))
				{
					/* A reply about a pin since replaced is about a place nobody is going to, and says nothing. */
					said = new Said(target.source, false, moved(target, pinned) ? null : why != null ? why : NO_WAY, null, asked);
					return;
				}
				if (asked != destinations.generation())
				{
					return;
				}
				destinations.selectLocal(destination);
				route.adoptPressed(destination);
				shown = new Shown(DestinationRoute.keyOf(destination), target.picture, asked, target);
			}
			said = new Said(target.source, false, null, DestinationRoute.keyOf(destination), asked);
			marker.sync();
		};
	}

	/** A Reroute's reply lands on the route: the new ways, or the sentence its line says. Package-private for its test. */
	Landing rerouted(DestinationRoute.Ticket ticket)
	{
		return (answer, why, next) ->
		{
			RelayResponse.Route ways = RouteWire.normalize(answer);
			route.redirected(REDIRECTS.equals(why));
			route.finishReroute(ticket, ways, ways == null && why == null ? NO_WAY : why, next);
		};
	}

	/**
	 * Why the map has no way there, in its own words when its 404 gives them: a clue step whose words
	 * it does not know and one that names no single place are different answers, and the map says
	 * which. Its sentence is cleaned as anything the map sends is, and a 404 without one, from an
	 * older map, keeps the plugin's own.
	 */
	private String notFound(Response response)
	{
		try
		{
			String said = CompanionHttp.said(gson, CompanionHttp.readBounded(response.body()), MAX_REFUSAL);
			return said != null ? said : NOT_FOUND;
		}
		catch (IOException | RuntimeException unreadable)
		{
			return NOT_FOUND;
		}
	}

	/**
	 * The destination the answer makes: where the map planned to, under the name the press knew it
	 * by — or the map's, for a place it resolved, since an item's route goes to whatever drops it,
	 * and for a spot picked on the world map, which the press had no name for. Null when neither the
	 * answer nor the press names a tile on the map.
	 */
	@Nullable
	static Destination destination(Target target, @Nullable AnswerTarget planned, RelayResponse.Route ways)
	{
		Destination destination = new Destination();
		if (planned != null && planned.x > 0 && planned.y > 0 && planned.x <= MAX_COORDINATE && planned.y <= MAX_COORDINATE
			&& (planned.plane == null || (planned.plane >= 0 && planned.plane <= 3)))
		{
			destination.x = planned.x;
			destination.y = planned.y;
			destination.plane = planned.plane == null ? 0 : planned.plane;
		}
		else if (target.tile != null)
		{
			destination.x = target.tile.getX();
			destination.y = target.tile.getY();
			destination.plane = target.tile.getPlane();
		}
		else
		{
			return null;
		}
		String resolved = planned == null ? null : RouteWire.text(planned.name, MAX_NAME);
		/* The map names what it resolved: an item's drop, or the place a clue's words lead to. */
		destination.name = (target.id != null || target.clue != null) && resolved != null ? resolved : RouteWire.text(target.name, MAX_NAME);
		if (resolved != null && WorldMapRouteHere.SOURCE.equals(target.source))
		{
			/*
			 * A spot picked on the world map takes the landmark words the map's roster gives a friend's
			 * spot, "near Lumbridge Castle", capitalised to head the card. A map that names none leaves
			 * the press's own words.
			 */
			destination.name = Character.toUpperCase(resolved.charAt(0)) + resolved.substring(1);
		}
		destination.world = target.world;
		destination.note = RouteWire.text(target.note, MAX_NAME);
		destination.route = ways;
		return destination;
	}
}
