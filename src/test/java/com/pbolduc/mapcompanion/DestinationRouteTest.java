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

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.annotation.Nullable;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * A step is done when the player stands at its end, on its floor — and never on a guess.
 *
 * <p>The route Lumbridge → Al Kharid bank as the map words it: a teleport that lands in Al Kharid,
 * a walk to a staircase, a climb, and a walk to the counter upstairs. Each test stands the player
 * somewhere and asks which step is current.
 */
public class DestinationRouteTest
{
	static RelayResponse.RouteStep step(String slot, String title, boolean walk, @Nullable Integer x, int y, @Nullable Integer plane)
	{
		RelayResponse.RouteStep step = new RelayResponse.RouteStep();
		step.slot = slot;
		step.title = title;
		step.walk = walk;
		if (x != null)
		{
			step.at = new RelayResponse.RouteTile();
			step.at.x = x;
			step.at.y = y;
			step.at.plane = plane;
		}
		return step;
	}

	/** Teleport to (3293,3184), walk to the stairs (3300,3190), climb to floor 1, walk to the counter. */
	static List<RelayResponse.RouteStep> alKharid()
	{
		return Arrays.asList(
			step("method", "Ring of dueling", false, 3293, 3184, null),
			step("arrival-walk", "Walk 9 tiles to the stairs", true, 3300, 3190, 0),
			step("climb", "Climb the staircase", false, 3300, 3191, 1),
			step("arrival-walk", "Walk 12 tiles to the counter", true, 3310, 3200, 1));
	}

	static RelayResponse.Route route(String id, List<RelayResponse.RouteStep> steps)
	{
		RelayResponse.RouteOption way = new RelayResponse.RouteOption();
		way.id = id;
		way.label = id;
		way.best = true;
		way.steps = steps;
		RelayResponse.Route route = new RelayResponse.Route();
		route.origin = "shared";
		route.options = new ArrayList<>(Arrays.asList(way));
		return route;
	}

	static RelayResponse.Destination destination(String name, @Nullable RelayResponse.Route route)
	{
		RelayResponse.Destination d = new RelayResponse.Destination();
		d.x = 3310;
		d.y = 3200;
		d.plane = 1;
		d.name = name;
		d.route = route;
		return d;
	}

	private static int at(int current, int x, int y, int plane)
	{
		return DestinationRoute.next(alKharid(), current, new WorldPoint(x, y, plane), DestinationRoute.Sailing.ASHORE_UNKNOWN, null, null);
	}

	@Test
	public void aStepIsDoneWithinAFewTilesOfItsEnd()
	{
		assertEquals("landed two tiles off the teleport's tile", 1, at(0, 3295, 3182, 0));
		assertEquals("still in Lumbridge", 0, at(0, 3222, 3218, 0));
		assertEquals("five tiles off is not there yet", 0, at(0, 3298, 3184, 0));
	}

	@Test
	public void aStepIsDoneOnlyOnItsOwnFloor()
	{
		assertEquals("at the stairs' foot, the climb is current", 2, at(1, 3300, 3190, 0));
		assertEquals("standing under the top of the stairs is not having climbed them", 2, at(2, 3300, 3191, 0));
		assertEquals("upstairs, the climb is done", 3, at(2, 3300, 3191, 1));
		assertEquals("a step with no floor is on the ground floor: upstairs over it is not there", 0, at(0, 3293, 3184, 1));
	}

	@Test
	public void neverSkipsAheadToAStepItHasNotReached()
	{
		/* Standing at the climb's top while the walk to the stairs is current: not the current step's end. */
		assertEquals(1, at(1, 3300, 3191, 1));
		/* Nor the stairs' foot while the teleport is current — the player may be walking past it. */
		assertEquals(0, at(0, 3300, 3190, 0));
	}

	@Test
	public void standingAtTheLastStepsEndIsArrivingWhicheverWayWasTaken()
	{
		assertEquals(4, at(0, 3311, 3199, 1));
		assertEquals("and arrived stays arrived", 4, at(4, 3222, 3218, 0));
	}

	@Test
	public void aStepWithNoTileIsPassedWhenTheOneAfterItIsReached()
	{
		List<RelayResponse.RouteStep> steps = Arrays.asList(
			step("method", "Use the spirit tree", false, null, 0, null),
			step("arrival-walk", "Walk to the patch", true, 2490, 3180, 0),
			step("walk-leg", "Walk 30 tiles", true, 2520, 3180, 0));
		assertEquals(0, DestinationRoute.next(steps, 0, new WorldPoint(3222, 3218, 0), DestinationRoute.Sailing.ASHORE_UNKNOWN, null, null));
		assertEquals(2, DestinationRoute.next(steps, 0, new WorldPoint(2490, 3181, 0), DestinationRoute.Sailing.ASHORE_UNKNOWN, null, null));
	}

	@Test
	public void sameStepsCanStopBeingTheRecommendedWay()
	{
		DestinationRoute current = new DestinationRoute();
		current.sync(destination("Al Kharid bank", route("ring", alKharid())), null);
		RelayResponse.Route changed = route("ring", alKharid());
		changed.options.get(0).blocked = true;
		changed.options.get(0).best = false;
		current.sync(destination("Al Kharid bank", changed), null);
		assertTrue(current.view().ways.get(0).blocked);
		assertFalse(current.view().ways.get(0).best);
	}

	@Test
	public void aPlaceGainingItsRouteKeepsItsPlaceAndANewPlaceStartsOver()
	{
		DestinationRoute route = new DestinationRoute();
		route.sync(destination("Al Kharid bank", null), null);
		assertFalse(route.view().hasRoute());
		route.sync(destination("Al Kharid bank", route("item:ring-of-dueling", alKharid())), null);
		assertTrue(route.advance(new WorldPoint(3293, 3184, 0), DestinationRoute.Sailing.ASHORE_UNKNOWN));
		route.sync(destination("Al Kharid bank", route("item:ring-of-dueling", alKharid())), null);
		assertEquals("the same route arriving again is not a new one", 1, route.view().step);
		route.sync(destination("Varrock west bank", route("item:ring-of-dueling", alKharid())), null);
		assertEquals(0, route.view().step);
		route.sync(null, null);
		assertNull(route.view());
	}

	/**
	 * Reaching the place is what takes its pin down: within a few tiles of its own tile, on its floor
	 * and its world, with or without a route. A walk past it on the floor below is not there, and
	 * neither is its tile on another world, which is the half of a star still to be acted on.
	 */
	@Test
	public void comingToThePlaceOnItsFloorAndWorldReachesIt()
	{
		DestinationRoute route = new DestinationRoute();
		route.sync(destination("Al Kharid bank", null), null);
		assertFalse("still in Lumbridge", route.reaches(new WorldPoint(3222, 3218, 0), true));
		assertFalse("under it, on the floor below", route.reaches(new WorldPoint(3310, 3200, 0), true));
		assertFalse("five tiles off", route.reaches(new WorldPoint(3315, 3200, 1), true));
		assertFalse("at its tile on another world", route.reaches(new WorldPoint(3311, 3199, 1), false));
		assertTrue("and there, once on its world", route.reaches(new WorldPoint(3311, 3199, 1), true));
		assertFalse("where the tile cannot be trusted nothing is said", route.reaches(null, true));
		route.sync(null, null);
		assertFalse("no destination, nothing to reach", route.reaches(new WorldPoint(3311, 3199, 1), true));
	}

	/**
	 * A place pinned from where the player already stands is kept: taken down at once, the press would
	 * seem to have done nothing. It goes when they have been somewhere else and come back.
	 */
	@Test
	public void aPlacePinnedWhereThePlayerStandsIsKeptUntilTheyLeaveAndComeBack()
	{
		DestinationRoute route = new DestinationRoute();
		route.sync(destination("Al Kharid bank", null), null);
		assertFalse(route.reaches(new WorldPoint(3310, 3200, 1), true));
		assertFalse("and stays while they stand there", route.reaches(new WorldPoint(3309, 3201, 1), true));
		assertFalse(route.reaches(new WorldPoint(3293, 3184, 0), true));
		assertTrue(route.reaches(new WorldPoint(3310, 3200, 1), true));
		route.sync(destination("Varrock west bank", null), null);
		assertFalse("another place starts over", route.reaches(new WorldPoint(3310, 3200, 1), true));
	}

	/** The end of the way is the place, wherever the way's last step stops short of its tile. */
	@Test
	public void theEndOfTheWayReachesThePlace()
	{
		DestinationRoute route = new DestinationRoute();
		RelayResponse.Destination far = destination("Al Kharid bank", route("item:ring-of-dueling", alKharid()));
		far.x = 3330;
		route.sync(far, null);
		assertFalse(route.reaches(new WorldPoint(3293, 3184, 0), true));
		assertTrue(route.advance(new WorldPoint(3310, 3200, 1), DestinationRoute.Sailing.ASHORE_UNKNOWN));
		assertTrue(route.view().arrived());
		assertTrue(route.reaches(new WorldPoint(3310, 3200, 1), true));
	}

	/** A destination as the map sends one to a single member: the player's own Send to RuneLite. */
	private static RelayResponse.Destination sentTo(String memberId, RelayResponse.Destination destination)
	{
		destination.targetMemberId = memberId;
		return destination;
	}

	/**
	 * A place the player sent their own RuneLite from the map is theirs, so it is followed from the
	 * start, as a place picked in the sidebar is — the box over the game and Shortest Path come up
	 * without a Follow to press.
	 */
	@Test
	public void aPlaceSentToThisMemberIsFollowedFromTheStart()
	{
		DestinationRoute route = new DestinationRoute();
		route.sync(sentTo("sim-mine", destination("Al Kharid bank", route("item:ring-of-dueling", alKharid()))), "sim-mine");
		assertTrue(route.view().following);
	}

	/** Its route can arrive a few seconds after the place; the following starts when it does. */
	@Test
	public void aRouteArrivingAfterThePlaceSentToThisMemberStartsTheFollowing()
	{
		DestinationRoute route = new DestinationRoute();
		route.sync(sentTo("sim-mine", destination("Al Kharid bank", null)), "sim-mine");
		assertFalse(route.view().following);
		route.sync(sentTo("sim-mine", destination("Al Kharid bank", route("item:ring-of-dueling", alKharid()))), "sim-mine");
		assertTrue(route.view().following);

		/* Paused, it stays paused when the same place keeps arriving with its route. */
		route.follow(false);
		route.sync(sentTo("sim-mine", destination("Al Kharid bank", route("item:ring-of-dueling", alKharid()))), "sim-mine");
		assertFalse(route.view().following);
	}

	/** A send to everyone, a friend's included, never takes over the player's own target. */
	@Test
	public void aPlaceSentToTheGroupOrToAnotherMemberArrivesUnfollowed()
	{
		DestinationRoute route = new DestinationRoute();
		route.sync(destination("Al Kharid bank", route("item:ring-of-dueling", alKharid())), "sim-mine");
		assertFalse(route.view().following);
		route.sync(sentTo("sim-friend", destination("Varrock west bank", route("item:ring-of-dueling", alKharid()))), "sim-mine");
		assertFalse(route.view().following);
		route.sync(sentTo("sim-mine", destination("Lumbridge Castle bank", route("item:ring-of-dueling", alKharid()))), null);
		assertFalse("a client that does not know its member follows nothing it was sent", route.view().following);
	}

	@Test
	public void nothingMovesWhereTheTileCannotBeTrusted()
	{
		DestinationRoute route = new DestinationRoute();
		route.sync(destination("Al Kharid bank", route("item:ring-of-dueling", alKharid())), null);
		assertFalse(route.advance(null, DestinationRoute.Sailing.ASHORE_UNKNOWN));
		assertEquals(0, route.view().step);
	}

	@Test
	public void aRerouteReplacesTheStepsAndTheOldRouteIsNotPutBack()
	{
		DestinationRoute route = new DestinationRoute();
		route.sync(destination("Al Kharid bank", route("item:ring-of-dueling", alKharid())), null);
		DestinationRoute.Ticket ticket = route.beginReroute(0L);
		assertNotNull(ticket);
		assertNull("one at a time", route.beginReroute(0L));
		route.finishReroute(ticket, route("walk", Arrays.asList(step("walk-leg", "Walk 140 tiles", true, 3310, 3200, 1))), null, 5_000L);
		assertEquals("walk", route.view().way().id);
		assertTrue(route.view().rerouted);
		route.sync(destination("Al Kharid bank", route("item:ring-of-dueling", alKharid())), null);
		assertEquals("the destination's own route is the old answer", "walk", route.view().way().id);
	}

	/** The home teleport as the best way and the ring of dueling as the other, as a Reroute might answer. */
	private static RelayResponse.Route homeOrRing()
	{
		RelayResponse.Route ways = route("spell:home-teleport", Arrays.asList(step("method", "Lumbridge Home Teleport", false, 3222, 3218, 0),
			step("arrival-walk", "Walk 140 tiles", true, 3310, 3200, 1)));
		RelayResponse.RouteOption ring = route("item:ring-of-dueling", alKharid()).options.get(0);
		ring.best = false;
		ways.options.add(ring);
		return ways;
	}

	/** Reroute once, answered with {@code answer}. */
	private static void reroute(DestinationRoute route, RelayResponse.Route answer)
	{
		route.finishReroute(route.beginReroute(0L), answer, null, 0L);
	}

	/**
	 * A Reroute went back to the best way whatever the player had picked. A player who picked the
	 * ring because the home teleport is cooling down, and rerouted before leaving, got the home
	 * teleport back. The pick is kept, by its id, until the player sets off.
	 */
	@Test
	public void aPickIsKeptThroughARerouteUntilThePlayerSetsOff()
	{
		DestinationRoute route = new DestinationRoute();
		route.sync(destination("Al Kharid bank", homeOrRing()), null);
		assertEquals("the best way first", "spell:home-teleport", route.view().way().id);
		route.choose(1);
		/* The answer lists the ring first, so it is the id that is kept and not its place in the list. */
		RelayResponse.Route answer = homeOrRing();
		answer.options.add(0, answer.options.remove(1));
		reroute(route, answer);
		assertEquals("item:ring-of-dueling", route.view().way().id);
		assertEquals(0, route.view().chosen);
		assertEquals(0, route.view().step);
		assertTrue(route.view().rerouted);

		reroute(route, homeOrRing());
		assertEquals("and through the next one", "item:ring-of-dueling", route.view().way().id);
	}

	/** One who has already travelled gets the best way from where they now stand. */
	@Test
	public void aRerouteAfterSettingOffStartsOnTheBestWay()
	{
		DestinationRoute route = new DestinationRoute();
		route.sync(destination("Al Kharid bank", homeOrRing()), null);
		route.choose(1);
		assertTrue("the ring's teleport is done", route.advance(new WorldPoint(3293, 3184, 0), DestinationRoute.Sailing.ASHORE_UNKNOWN));
		reroute(route, homeOrRing());
		assertEquals("spell:home-teleport", route.view().way().id);
		assertEquals(0, route.view().step);
	}

	@Test
	public void onlyLocksMeansRequirementsWithoutDirectionsOrAFalseArrival()
	{
		DestinationRoute route = new DestinationRoute();
		RelayResponse.Route blocked = homeOrRing();
		blocked.options.forEach(way -> way.blocked = true);
		route.adoptPressed(destination("Al Kharid bank", blocked));
		route.follow(true);
		assertFalse(route.view().following);
		assertNull(route.view().current());
		assertNull(route.view().next());
		assertTrue(route.view().steps().isEmpty());
		assertFalse(route.view().arrived());
		assertFalse(route.advance(new WorldPoint(3222, 3218, 0), DestinationRoute.Sailing.ASHORE_UNKNOWN));
		route.sync(destination("Al Kharid bank", homeOrRing()), null);
		assertNotNull("an unlock alone changes the answer", route.view().current());
	}

	/** A pick the answer no longer offers, or offers as a way the account cannot take, is not kept. */
	@Test
	public void aPickTheAnswerCannotHonourGivesWayToTheBest()
	{
		DestinationRoute route = new DestinationRoute();
		route.sync(destination("Al Kharid bank", homeOrRing()), null);
		route.choose(1);
		RelayResponse.Route blocked = homeOrRing();
		blocked.options.get(1).blocked = true;
		reroute(route, blocked);
		assertEquals("the ring is there, and cannot be taken", "spell:home-teleport", route.view().way().id);

		// A press on a lock opens its requirements in place. It cannot change the route.
		route.choose(1);
		assertEquals("spell:home-teleport", route.view().way().id);
		reroute(route, homeOrRing());
		route.choose(1);
		assertEquals("item:ring-of-dueling", route.view().way().id);
		RelayResponse.Route gone = homeOrRing();
		gone.options.get(1).id = "item:amulet-of-glory";
		reroute(route, gone);
		assertEquals("the ring is not among the ways any more", "spell:home-teleport", route.view().way().id);

		reroute(route, homeOrRing());
		assertEquals("and the best way, never picked over, stays the best", "spell:home-teleport", route.view().way().id);
	}

	/**
	 * The map's newer route for the same place keeps a pick as a Reroute's answer does, and a new
	 * place starts on its best way though it offers a way of the same id.
	 */
	@Test
	public void aPickIsKeptForTheSamePlaceAndNotForANewOne()
	{
		DestinationRoute route = new DestinationRoute();
		route.sync(destination("Al Kharid bank", homeOrRing()), null);
		route.choose(1);
		RelayResponse.Route newer = homeOrRing();
		newer.options.get(0).steps.get(1).title = "Walk 139 tiles";
		route.sync(destination("Al Kharid bank", newer), null);
		assertEquals("the same place, its route sent again with a step reworded", "item:ring-of-dueling", route.view().way().id);
		assertEquals("Walk 139 tiles", route.view().ways.get(0).steps.get(1).title);

		route.sync(destination("Shantay Pass", homeOrRing()), null);
		assertEquals("spell:home-teleport", route.view().way().id);

		route.choose(1);
		route.adoptPressed(destination("Duel Arena", homeOrRing()));
		assertEquals("a place routed by a press here is a new place too", "spell:home-teleport", route.view().way().id);
	}

	@Test
	public void anAnswerForAPlaceSinceReplacedIsThrownAwayButItsWaitIsKept()
	{
		DestinationRoute route = new DestinationRoute();
		route.sync(destination("Al Kharid bank", route("item:ring-of-dueling", alKharid())), null);
		DestinationRoute.Ticket ticket = route.beginReroute(0L);
		route.sync(destination("Varrock west bank", route("item:varrock-teleport", alKharid())), null);
		route.finishReroute(ticket, route("walk", alKharid()), null, 20_000L);
		assertEquals("item:varrock-teleport", route.view().way().id);
		assertNull("the map's wait is the member's, not the place's", route.beginReroute(10_000L));
		assertNotNull(route.beginReroute(20_000L));
	}

	@Test
	public void theTileIsTrustedInAPlaceCopiedWholeAndNotInRoomsPutTogether()
	{
		assertEquals(new WorldPoint(3222, 3218, 0), DestinationRoute.standing(client(false, null)));
		assertNull("a raid's rooms are forty tiles apart in the store they come from",
			DestinationRoute.standing(client(true, assembled())));
		assertEquals("a boss lair is the place it was copied from", new WorldPoint(3200, 3200, 0),
			DestinationRoute.standing(client(true, copied())));
	}

	/** A chunk table whose one chunk is turned: rooms put together. */
	private static int[][][] assembled()
	{
		int[][][] chunks = new int[4][13][13];
		for (int[][] plane : chunks)
		{
			for (int[] row : plane)
			{
				Arrays.fill(row, -1);
			}
		}
		chunks[0][0][0] = (400 << 14) | (400 << 3) | (1 << 1);
		return chunks;
	}

	/** One chunk, unturned. */
	private static int[][][] copied()
	{
		int[][][] chunks = assembled();
		chunks[0][0][0] = (400 << 14) | (400 << 3);
		return chunks;
	}

	/**
	 * Just enough client for {@link DestinationRoute#standing}: a player at Lumbridge, and a top-level
	 * view that is or is not an instance.
	 */
	static Client client(boolean instance, @Nullable int[][][] chunks)
	{
		WorldView view = (WorldView) Proxy.newProxyInstance(WorldView.class.getClassLoader(), new Class<?>[]{WorldView.class},
			(proxy, method, args) ->
			{
				switch (method.getName())
				{
					case "isInstance":
						return instance;
					case "getInstanceTemplateChunks":
						return chunks;
					case "getPlane":
						return 0;
					default:
						throw new UnsupportedOperationException(method.getName());
				}
			});
		Player player = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
			(proxy, method, args) ->
			{
				switch (method.getName())
				{
					case "getLocalLocation":
						/* The first tile of the scene, whose chunk the table says was copied from 400,400. */
						return instance ? new LocalPoint(64, 64, WorldView.TOPLEVEL) : null;
					case "getWorldLocation":
						return new WorldPoint(3222, 3218, 0);
					default:
						throw new UnsupportedOperationException(method.getName());
				}
			});
		return (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class},
			(proxy, method, args) ->
			{
				switch (method.getName())
				{
					case "getLocalPlayer":
						return player;
					case "getTopLevelWorldView":
					case "getWorldView":
						return view;
					default:
						throw new UnsupportedOperationException(method.getName());
				}
			});
	}
}
