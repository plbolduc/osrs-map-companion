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
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * A route rides on a reply that carries far more than the route, so a bad one may cost only itself.
 *
 * <p>Every test reads a whole {@link RelayResponse} through the plain Gson the plugin is handed,
 * because the failure being guarded against is the reply — the claim receipt, the secret, the
 * destination — being lost to one value of the wrong kind inside the steps.
 */
public class RouteWireTest
{
	private final Gson gson = new Gson();

	private static String reply(String route)
	{
		return "{\"claimed\":true,\"directive\":{\"destination\":{\"x\":3222,\"y\":3218,\"plane\":0,"
			+ "\"name\":\"Lumbridge\"" + (route == null ? "" : ",\"route\":" + route) + "}}}";
	}

	private static final String STEP = "{\"slot\":\"method\",\"title\":\"Amulet of glory\",\"at\":{\"x\":3087,\"y\":3496}}";

	@Test
	public void readsAValidRoute()
	{
		RelayResponse r = gson.fromJson(reply("{\"origin\":\"shared\",\"options\":[{\"id\":\"item:glory\","
			+ "\"label\":\"Amulet of glory\",\"best\":true,\"tiles\":40,\"unknown\":1,\"steps\":[" + STEP + "]}]}"), RelayResponse.class);
		RelayResponse.Route route = r.directive.destination.route;
		assertNotNull(route);
		assertEquals("shared", route.origin);
		assertEquals("Amulet of glory", route.options.get(0).steps.get(0).title);
		assertNull("no floor is no floor, not the ground floor written down", route.options.get(0).steps.get(0).at.plane);
	}

	@Test
	public void anAbsentRouteIsTodaysDestination()
	{
		RelayResponse r = gson.fromJson(reply(null), RelayResponse.class);
		assertEquals("Lumbridge", r.directive.destination.name);
		assertNull(r.directive.destination.route);
	}

	@Test
	public void aRouteOfTheWrongKindCostsOnlyItself()
	{
		for (String bad : new String[]{
			"\"steps\"",
			"[1,2]",
			"{\"options\":5}",
			"{\"options\":[{\"id\":\"x\",\"label\":\"X\",\"steps\":[{\"slot\":\"walk-leg\",\"title\":\"Walk\",\"walk\":[true]}]}]}",
			"{\"options\":[{\"id\":\"x\",\"label\":\"X\",\"steps\":[{\"slot\":\"walk-leg\",\"title\":\"Walk\",\"at\":{\"x\":\"far\"}}]}]}",
		})
		{
			RelayResponse r = gson.fromJson(reply(bad), RelayResponse.class);
			assertTrue("the rest of the reply is still read for " + bad, r.claimed);
			assertEquals(bad, "Lumbridge", r.directive.destination.name);
			assertNull(bad, r.directive.destination.route);
		}
	}

	@Test
	public void blockedWaysCanBeInspectedButNeverRecommended()
	{
		String blocked = "{\"id\":\"gloves\",\"label\":\"Karamja gloves\",\"blocked\":true,\"steps\":[" + STEP + "]}";
		String marked = blocked.replace("\"blocked\"", "\"best\":true,\"blocked\"");
		String usable = "{\"id\":\"walk\",\"label\":\"Walk\",\"steps\":[" + STEP + "]}";
		for (String options : new String[]{blocked, marked + "," + blocked})
		{
			RelayResponse.Route read = gson.fromJson(reply("{\"options\":[" + options + "]}"), RelayResponse.class).directive.destination.route;
			assertEquals("gloves", read.options.get(0).id);
			assertFalse(read.options.stream().anyMatch(way -> way.best));
		}
		RelayResponse.Route mixed = gson.fromJson(reply("{\"options\":[" + marked + "," + usable + "]}"), RelayResponse.class).directive.destination.route;
		assertFalse(mixed.options.get(0).best);
		assertTrue(mixed.options.get(1).best);
	}

	@Test
	public void aDescentOnItsOwnIsNotARecommendation()
	{
		String descent = "{\"options\":[{\"id\":\"approach\",\"label\":\"Enter\",\"steps\":[{\"slot\":\"inside\",\"title\":\"Continue inside\"}]}]}";
		RelayResponse.Route read = gson.fromJson(reply(descent), RelayResponse.class).directive.destination.route;
		assertFalse(read.options.get(0).best);
	}

	@Test
	public void dropsWhatItCannotDrawAndKeepsTheRest()
	{
		String route = "{\"options\":["
			/* A way with no steps it can print is not a way. */
			+ "{\"id\":\"empty\",\"label\":\"Nothing\",\"best\":true,\"steps\":[{\"slot\":\"Method!\",\"title\":\"Bad kind\"},{\"slot\":\"method\"}]},"
			+ "{\"id\":\"ring\",\"label\":\"Ring <col=ff0000>of</col>\\u0007 dueling\",\"face\":\"  Al   Kharid \",\"tiles\":-3,\"steps\":["
			+ "{\"slot\":\"method\",\"title\":\"Ring of dueling\",\"notes\":[\"\",\"  Wilderness  \"],\"at\":{\"x\":3315,\"y\":3235,\"plane\":7}},"
			+ "{\"slot\":\"later-kind\",\"title\":\"Something the map adds tomorrow\",\"walk\":true,\"at\":{\"x\":3300,\"y\":3230,\"plane\":1}}]}]}";
		RelayResponse.Route read = gson.fromJson(reply(route), RelayResponse.class).directive.destination.route;
		assertEquals(1, read.options.size());
		RelayResponse.RouteOption ring = read.options.get(0);
		assertTrue("the one way left is the best one", ring.best);
		assertNull("a negative price is no price", ring.tiles);
		assertEquals("control bytes folded; tags are escaped where they are drawn", "Ring <col=ff0000>of</col> dueling", ring.label);
		assertEquals("and the name its chip wears is tidied the same way", "Al Kharid", ring.face);
		assertNull("a fifth floor is no floor: the pin goes", ring.steps.get(0).at);
		assertEquals("Ring of dueling", ring.steps.get(0).title);
		assertEquals(java.util.Collections.singletonList("Wilderness"), ring.steps.get(0).notes);
		assertEquals("a kind this build does not know is printed, not dropped", "later-kind", ring.steps.get(1).slot);
		assertNull("the origin it does not know is from nowhere", read.origin);
	}

	/** A picture is decoration: one a step, the item before the spell, and an id that is no id costs only itself. */
	@Test
	public void keepsOnePictureAStepAndDropsAnIdThatIsNone()
	{
		String route = "{\"options\":[{\"id\":\"x\",\"label\":\"X\",\"best\":true,\"steps\":["
			+ "{\"slot\":\"method\",\"title\":\"Item\",\"itemId\":3853},"
			+ "{\"slot\":\"method\",\"title\":\"Spell\",\"spriteId\":356},"
			+ "{\"slot\":\"method\",\"title\":\"Both\",\"itemId\":8008,\"spriteId\":356},"
			+ "{\"slot\":\"method\",\"title\":\"None\",\"itemId\":-1,\"spriteId\":0},"
			+ "{\"slot\":\"method\",\"title\":\"Too far\",\"itemId\":" + (RouteWire.MAX_GAME_ID + 1) + "}]}]}";
		java.util.List<RelayResponse.RouteStep> steps = gson.fromJson(reply(route), RelayResponse.class).directive.destination.route.options.get(0).steps;
		assertEquals(Integer.valueOf(3853), steps.get(0).itemId);
		assertNull(steps.get(0).spriteId);
		assertEquals(Integer.valueOf(356), steps.get(1).spriteId);
		assertNull(steps.get(1).itemId);
		assertEquals(Integer.valueOf(8008), steps.get(2).itemId);
		assertNull("one picture a step, and the item wins", steps.get(2).spriteId);
		assertNull(steps.get(3).itemId);
		assertNull(steps.get(3).spriteId);
		assertNull(steps.get(4).itemId);
		assertEquals("the step itself stays", "Too far", steps.get(4).title);
	}

	@Test
	public void onlyAnUnlockedRankedWayCanBeRecommended()
	{
		String ring = "{\"id\":\"ring\",\"label\":\"B L S\",\"best\":true,\"blocked\":true,\"steps\":[" + STEP + "]}";
		String cart = "{\"id\":\"cart\",\"label\":\"Cart\",\"steps\":[" + STEP + "]}";
		RelayResponse.Route locked = gson.fromJson(reply("{\"options\":[" + ring + "]}"), RelayResponse.class).directive.destination.route;
		assertFalse(locked.options.get(0).best);
		RelayResponse.Route both = gson.fromJson(reply("{\"options\":[" + ring + "," + cart + "]}"), RelayResponse.class).directive.destination.route;
		assertFalse(both.options.get(0).best);
		assertTrue(both.options.get(1).best);
		RelayResponse.Route unranked = gson.fromJson(reply("{\"options\":[" + cart + "]}"), RelayResponse.class).directive.destination.route;
		assertFalse("descent-only instructions make no recommendation", unranked.options.get(0).best);
	}

	@Test
	public void keepsTheBestWayAndAtMostFour()
	{
		StringBuilder route = new StringBuilder("{\"options\":[");
		for (int i = 0; i < 6; i++)
		{
			route.append(i == 0 ? "" : ",").append("{\"id\":\"way").append(i).append("\",\"label\":\"Way ").append(i)
				.append("\",\"best\":").append(i == 5).append(",\"steps\":[").append(STEP).append("]}");
		}
		route.append("]}");
		RelayResponse.Route read = gson.fromJson(reply(route.toString()), RelayResponse.class).directive.destination.route;
		assertEquals(RouteWire.MAX_WAYS, read.options.size());
		assertEquals("way5", read.options.get(3).id);
		assertTrue(read.options.get(3).best);
		assertFalse(read.options.get(0).best);
	}

	/** One place arriving bare and then with its steps is one destination, not two. */
	@Test
	public void aRouteArrivingLaterDoesNotUndoADismissal()
	{
		DestinationState state = new DestinationState(gson);
		state.accept(gson.fromJson(reply(null), RelayResponse.class).directive);
		state.dismiss();
		RelayResponse.Directive withSteps = gson.fromJson(reply("{\"options\":[{\"id\":\"g\",\"label\":\"G\",\"steps\":[" + STEP + "]}]}"), RelayResponse.class).directive;
		state.accept(withSteps);
		assertNull(state.getDestination());

		DestinationState pinned = new DestinationState(gson);
		pinned.accept(gson.fromJson(reply(null), RelayResponse.class).directive);
		RelayResponse.Destination star = new RelayResponse.Destination();
		star.name = "Rimmington mine";
		pinned.selectLocal(star);
		pinned.accept(withSteps);
		assertEquals("a star pinned here outlasts the same map destination gaining a route",
					 "Rimmington mine", pinned.getDestination().name);
	}

	@Test
	public void theSameDestinationKeepsItsLatestRoute()
	{
		DestinationState state = new DestinationState(gson);
		state.accept(gson.fromJson(reply(null), RelayResponse.class).directive);
		state.accept(gson.fromJson(reply("{\"options\":[{\"id\":\"g\",\"label\":\"G\",\"steps\":[" + STEP + "]}]}"), RelayResponse.class).directive);
		assertNotNull(state.getDestination().route);
	}

	/**
	 * One tidying for every line somebody else typed. A destination's name, a meetup's title, a
	 * group's name, a search and a route's text each ran their own pair of patterns, compiled on every
	 * call, and a destination's label is tidied every frame it is drawn. This holds the one rule to
	 * what the pairs did: control bytes to spaces, then runs of whitespace to one.
	 */
	@Test
	public void aLineIsTidiedAsTheTwoPatternsItReplacedDid()
	{
		String[] typed = {"Star at Rimmington", "  Star \t at\n\nRimmington  ", "a\u0000b", "a\u007fb", "\u0001\u0002", "",
			"a \u0000 b", "tab\tend\r\n", "no\u00a0break", "\u001f lead", "trail \u0000", "x\u000by\fz"};
		for (String text : typed)
		{
			assertEquals(text.replaceAll("\\p{Cntrl}", " ").replaceAll("\\s+", " ").trim(), RouteWire.oneLine(text));
		}
		assertEquals("never null", "", RouteWire.oneLine(null));
		assertEquals("a b", RouteWire.text(" a\u0000\u0000 b ", 10));
		assertEquals("cut, then trimmed again", "a", RouteWire.text("a b", 2));
		assertNull(RouteWire.text("\u0000 \t", 10));
		assertNull(RouteWire.text(null, 10));
		assertEquals("Sunday raids", Pairing.tidyName(" Sunday\u0007 raids\n"));
		assertNull(Pairing.tidyName(null));
		assertEquals("abyssal whip", SearchClient.fold("  abyssal \t whip\u0000"));
		assertEquals("", SearchClient.fold(null));
		assertEquals("Lumbridge", DestinationSceneOverlay.name("<col=ff0000>Lumbridge</col>\u0000 ", 40));
	}
	/**
	 * Numbered as the map numbers them: what the player does is counted, and a walk between two of those
	 * is their thread and wears none; a way of nothing but walking still counts its walk. A walk's pin
	 * wears the step it walks to, or the last one before it.
	 */
	@Test
	public void numbersWhatThePlayerDoesAndPinsAWalkToTheStepItWalksTo()
	{
		int[] numbers = RouteWire.numbers(java.util.Arrays.asList(step(false), step(true), step(false), step(true)));
		assertEquals("[1, 0, 2, 0]", java.util.Arrays.toString(numbers));
		assertEquals("[1, 2, 2, 2]", java.util.Arrays.toString(new int[] {RouteWire.pin(numbers, 0), RouteWire.pin(numbers, 1),
			RouteWire.pin(numbers, 2), RouteWire.pin(numbers, 3)}));
		assertEquals("[1]", java.util.Arrays.toString(RouteWire.numbers(java.util.Collections.singletonList(step(true)))));
	}

	@Test
	public void ridesUseOnlyTheLocalPictureForTheirLeg()
	{
		RelayResponse.RouteStep ride = step(false);
		ride.slot = "chain-ride";
		ride.title = "Take the ship";
		for (String name : RideIcons.NAMES)
		{
			ride.rideIcon = name;
			RelayResponse.RouteStep clean = RouteWire.step(ride);
			assertEquals(name, clean.rideIcon);
			assertNull(clean.itemId);
			assertNull(clean.spriteId);
			assertSamePicture(clean);
		}
		ride.rideIcon = "../icon";
		assertNull(RouteWire.step(ride).rideIcon);
		ride.rideIcon = "boat";
		ride.walk = true;
		assertNull(RouteWire.step(ride).rideIcon);
		ride.walk = false;
		ride.spriteId = 356;
		assertNull(RouteWire.step(ride).rideIcon);
		ride.itemId = 8008;
		assertNull(RouteWire.step(ride).rideIcon);
		assertEquals(Integer.valueOf(8008), RouteWire.step(ride).itemId);
	}

	private static void assertSamePicture(RelayResponse.RouteStep step)
	{
		java.awt.image.BufferedImage image = RideIcons.image(step.rideIcon);
		assertTrue(step.rideIcon, image.getWidth() <= RouteStepsView.PICTURE && image.getHeight() <= RouteStepsView.PICTURE);
		assertEquals(step, RouteStepsView.firstPictured(java.util.Collections.singletonList(step)));
		javax.swing.JLabel slot = new javax.swing.JLabel();
		RouteStepsView.draw(slot, step, null);
		assertEquals(image, ((javax.swing.ImageIcon) slot.getIcon()).getImage());
	}

	private static RelayResponse.RouteStep step(boolean walk)
	{
		RelayResponse.RouteStep step = new RelayResponse.RouteStep();
		step.walk = walk;
		return step;
	}
}
