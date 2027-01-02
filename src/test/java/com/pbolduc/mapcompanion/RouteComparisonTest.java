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
import java.awt.Component;
import java.awt.Container;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.*;
import java.util.stream.Collectors;
import javax.swing.*;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import com.pbolduc.mapcompanion.RelayResponse.Route;
import com.pbolduc.mapcompanion.RelayResponse.RoutePreview;
import com.pbolduc.mapcompanion.RelayResponse.RouteSummary;
import static org.junit.Assert.*;
import org.junit.Test;

/** Real output from the website, including three ways without steps. Reaching
 * the party's bank and inspecting a locked fairy ring must be independent. */
public class RouteComparisonTest
{
	static Route chambers() throws Exception
	{
		String fixture = Files.readString(Paths.get("src/test/resources/contract/route-comparison.json"));
		return RouteWire.normalize(new Gson().fromJson(fixture, Route.class));
	}

	private static DestinationRoute route(Route ways)
	{
		DestinationRoute route = new DestinationRoute();
		route.sync(DestinationRouteTest.destination("Chambers", ways), null);
		return route;
	}

	private static List<Integer> ranks(List<RouteSummary> ways)
	{
		return ways.stream().map(w -> w.rank).collect(Collectors.toList());
	}

	@Test
	public void theFirstNamedItemBelongsToTheChoiceAndTheCartStillBelongsToItsStep() throws Exception
	{
		Route ways = chambers();
		RelayResponse.RouteOption cart = ways.options.get(1);
		assertEquals(Integer.valueOf(ItemID.ZEAH_BLESSING_EASY), RouteChoicesView.choicePicture(cart).itemId);
		assertEquals(Integer.valueOf(ItemID.VEOS_KHAREDSTS_MEMOIRS), RouteChoicesView.choicePicture(ways.options.get(2)).itemId);
		assertEquals(Integer.valueOf(ItemID.RING_OF_SHADOWS), RouteChoicesView.choicePicture(ways.compare.get(1)).itemId);
		assertEquals("mountain_guide", RouteChoicesView.choicePicture(ways.compare.get(2)).rideIcon);
		assertEquals("minecart", cart.steps.get(2).rideIcon);

		// Starting at the station has no approach to picture.
		cart.itemId = null;
		cart.face = "Minecart 8";
		cart.steps = cart.steps.subList(2, cart.steps.size());
		assertEquals("minecart", RouteChoicesView.choicePicture(cart).rideIcon);
	}

	@Test
	public void comparingUnlocksAndFoldingDoNotTouchTheMapOrSendARequest() throws Exception
	{
		Route ways = chambers();
		DestinationRoute route = route(ways);
		route.follow(true);
		route.carried(Collections.singletonList("radasBlessing"));
		assertEquals(Integer.valueOf(12), route.view().way().tiles);
		assertEquals(Arrays.asList(1, 2, 3, 5), ranks(route.view().comparison.compact));
		List<String> requested = new ArrayList<>();
		RouteStepsView view = new RouteStepsView(route::choose, null, (v, way) -> requested.add(way), route::preferCarried);
		view.show(route.view(), null);
		// Inventory can sort the list without adding a warning to each row.
		assertTrue(route.view().comparison.missing(ways.options.get(0)));
		assertFalse(button(view, "routes.rank.1").getAccessibleContext().getAccessibleName().contains("Not on you"));
		assertTrue(text(view), text(view).contains("Rada's blessing > Cart 8  20s"));
		assertTrue(button(view, "routes.rank.2").getAccessibleContext().getAccessibleName().contains("Rada's blessing → Minecart 8"));
		assertTrue(text(view), text(view).contains("Memoirs > Guide 1"));
		assertTrue(text(view), text(view).contains("Ring of shadows > Boat"));
		assertTrue(button(view, "routes.rank.2").getToolTipText().contains("8: Mount Quidamortem"));
		assertEquals("All 6 routes ▾", button(view, "routes.compare").getText());
		assertEquals("minecart", ways.options.get(1).thenRide);
		assertEquals("mountain_guide", ways.options.get(2).thenRide);
		assertEquals("rowboat", ways.compare.get(1).thenRide);
		assertFalse(button(view, "routes.prefer").isSelected());
		button(view, "routes.prefer").doClick(0);
		view.show(route.view(), null);
		assertEquals(Integer.valueOf(72), route.view().way().tiles);
		assertEquals("Use Rada's blessing", route.view().current().title);
		assertEquals(Arrays.asList(2, 1, 3, 5), ranks(route.view().comparison.compact));
		assertEquals(Arrays.asList(1, 2, 3, 4, 5, 6), ranks(route.view().comparison.all));
		assertNull(find(view, "routes.rank.4"));
		long revision = route.view().revision;
		button(view, "routes.compare").doClick(0);
		button(view, "routes.rank.4").doClick(0);
		assertTrue(text(view), text(view).contains("Growing Pains"));
		assertTrue(text(view), text(view).contains("Cure a Queen"));
		assertFalse(text(view), text(view).contains("Not on you"));
		assertTrue(text(view), text(view).contains("About 30s slower than yours"));
		button(view, "routes.compare").doClick(0);
		assertNull(find(view, "routes.rank.4"));
		assertTrue(route.view().following);
		assertEquals(revision, route.view().revision);
		assertEquals(Integer.valueOf(72), route.view().way().tiles);
		assertTrue(requested.isEmpty());
		button(view, "routes.rank.5").doClick(0);
		assertEquals(Collections.singletonList(ways.compare.get(1).id), requested);
		assertEquals(revision, route.view().revision);
		button(view, "routes.rank.1").doClick(0);
		assertEquals("the sorted row still opens its own steps", "Use Xeric's talisman", route.view().current().title);
	}

	@Test
	public void unknownAndManualSelectionsNeverMoveForAnInventoryChange() throws Exception
	{
		Route ways = chambers();
		DestinationRoute route = route(ways);
		HarnessStore store = new HarnessStore();
		route.configure(store, new HarnessConfig(store, MapCompanionConfig.DEFAULT_MAP_URL));
		route.preferCarried(true);
		assertFalse(route.view().comparison.canPrefer);
		assertFalse(route.view().comparison.missing(ways.options.get(0)));
		assertEquals(0, route.view().chosen);
		route.carried(Collections.singletonList("radasBlessing"));
		assertEquals(1, route.view().chosen);
		route.choose(0);
		route.preferCarried(false);
		route.preferCarried(true);
		route.carried(null);
		assertFalse(route.view().comparison.canPrefer);
		route.carried(Collections.singletonList("radasBlessing"));
		assertEquals(0, route.view().chosen);

		DestinationRoute later = route(chambers());
		later.configure(store, new HarnessConfig(store, MapCompanionConfig.DEFAULT_MAP_URL));
		later.carried(Collections.singletonList("radasBlessing"));
		assertTrue("the preference survives reload", later.view().comparison.prefer);
		assertEquals(1, later.view().chosen);
		later.follow(true);
		later.carried(Collections.singletonList("xericsTalisman"));
		assertEquals("using up a charge does not change a followed trip", 1, later.view().chosen);
	}

	@Test
	public void fourCarriedWaysLeaveTheFastestTripInSight() throws Exception
	{
		Route ways = chambers();
		List<String> gear = Arrays.asList("radasBlessing", "kharedstMemoirs", "ringOfShadows");
		DestinationRoute bank = route(ways);
		bank.carried(gear);
		bank.preferCarried(true);
		assertEquals(Arrays.asList(2, 3, 5, 1), ranks(bank.view().comparison.compact));

		// Add a faster lock and make the last offer a complete way the player can select.
		ways.compare.get(0).rank = 1;
		ways.compare.get(0).tiles = 6;
		ways.options.get(0).rank = 2;
		ways.options.get(1).rank = 3;
		ways.options.get(2).rank = 6;
		ways.compare.get(2).rank = 4;
		DestinationRoute route = route(ways);
		route.carried(gear);
		route.preferCarried(true);
		assertEquals(Arrays.asList(3, 4, 2, 1), ranks(route.view().comparison.compact));
		route.choose(2);
		assertEquals(Arrays.asList(3, 6, 2, 1), ranks(route.view().comparison.shortList(route.view().way())));
	}

	@Test
	public void onlyAnUnlockedWayCanMakeTheCarriedPreferenceUseful() throws Exception
	{
		Route ways = chambers();
		DestinationRoute route = route(ways);
		route.carried(Arrays.asList("xericsTalisman", "radasBlessing", "kharedstMemoirs", "ringOfShadows"));
		RouteStepsView view = new RouteStepsView(route::choose, null, (v, way) -> fail("inspecting a lock is local"), route::preferCarried);
		view.show(route.view(), null);
		assertNull(find(view, "routes.prefer"));
		button(view, "routes.compare").doClick(0);
		assertTrue(route.view().comparison.missing(ways.compare.get(0)));
		String lock = button(view, "routes.rank.4").getAccessibleContext().getAccessibleName();
		assertTrue(lock, lock.contains(Words.of("choices.locked")));
		assertFalse(lock, lock.contains("Not on you"));
		route.carried(Collections.singletonList("radasBlessing"));
		view.show(route.view(), null);
		assertNotNull(find(view, "routes.prefer"));
	}

	@Test
	public void bringingTheStaffDoesNotUnlockTheRingAndSafetyComesBeforeTheBag() throws Exception
	{
		Route ways = chambers();
		RoutePreview ring = ways.compare.get(0);
		ring.rank = 1;
		ring.tiles = 8;
		ways.options.get(0).rank = 4;
		ways.options.get(1).avoid = true;
		DestinationRoute route = route(ways);
		route.carried(Arrays.asList("radasBlessing", "dramenStaff"));
		route.preferCarried(true);
		assertFalse(route.view().comparison.missing(ring));
		assertTrue(ring.blocked);
		assertFalse(route.view().way().avoid);
		assertFalse(route.view().way().blocked);
		assertEquals(4, route.view().comparison.compact.size());
		assertEquals(ring, route.view().comparison.compact.get(3));
		assertNull(route.beginReroute(0L, route.view(), ring.id));
	}

	@Test
	public void directionsThatDisappearedOrArriveAfterANewerPickCannotTakeOver() throws Exception
	{
		Route ways = chambers();
		DestinationRoute route = route(ways);
		route.choose(1);
		String wanted = ways.compare.get(1).id;
		DestinationRoute.View shown = route.view();
		DestinationRoute.Ticket ticket = route.beginReroute(0L, shown, wanted);
		route.finishReroute(ticket, ways, null, 0L);
		assertEquals(1, route.view().chosen);
		assertTrue(route.view().refused);
		assertFalse(route.view().rerouting);
		ticket = route.beginReroute(1L, shown, wanted);
		route.choose(2);
		route.finishReroute(ticket, DestinationRouteTest.route(wanted, DestinationRouteTest.alKharid()), null, 0L);
		assertEquals(2, route.view().chosen);
		assertNull(route.beginReroute(2L, shown, wanted));
		assertFalse(route.view().rerouting);

		ticket = route.beginReroute(3L, route.view(), wanted);
		Route reply = chambers();
		reply.options.add(DestinationRouteTest.route(wanted, DestinationRouteTest.alKharid()).options.get(0));
		reply.options.get(3).best = false;
		route.finishReroute(ticket, RouteWire.normalize(reply), null, 0L);
		assertEquals(wanted, route.view().way().id);
		assertEquals(3, route.view().chosen);
		assertTrue(route.view().following);
	}

	private static DestinationRoute example(int index, String name, int x, int y) throws Exception
	{
		String data = Files.readString(Paths.get("src/test/resources/contract/route-extras.json"));
		Route way = RouteWire.normalize(new Gson().fromJson(data, Route[].class)[index]);
		RelayResponse.Destination target = DestinationRouteTest.destination(name, way);
		target.x = x;
		target.y = y;
		target.plane = 0;
		DestinationRoute route = new DestinationRoute();
		route.sync(target, null);
		route.follow(true);
		return route;
	}

	@Test
	public void bothShipsHaveTheirOwnPictureAndTheWalkBetweenThemStillAdvances() throws Exception
	{
		DestinationRoute route = example(2, "Ynysdail", 2220, 3475);
		List<RelayResponse.RouteStep> steps = route.view().steps();
		int[] numbers = RouteWire.numbers(steps);
		assertArrayEquals(new int[] {1, 2, 0, 3, 0}, numbers);
		assertEquals(3, RouteWire.pin(numbers, 2));
		assertEquals(3, RouteWire.pin(numbers, 4));
		assertEquals(steps.get(1).title, steps.get(3).title);
		assertEquals("boat", steps.get(1).rideIcon);
		assertEquals("rowboat", steps.get(3).rideIcon);
		assertEquals(Integer.valueOf(32399), steps.get(0).itemId);
		for (int i = 0; i < steps.size(); i++)
		{
			assertTrue(route.view().following);
			assertEquals("each unnumbered walk is still a full step", i, route.view().step);
			RelayResponse.RouteTile tile = route.view().current().at;
			assertNotNull(tile);
			assertTrue(route.advance(new WorldPoint(tile.x, tile.y, 0), DestinationRoute.Sailing.ASHORE_UNKNOWN));
		}
		assertTrue(route.view().arrived());
	}

	/** The short list ends with the quicker lock. The full one starts with it, and says what it needs without a second press. */
	@Test
	public void openingTheListSaysWhatTheQuickerLockNeeds() throws Exception
	{
		DestinationRoute route = example(0, "Nature Altar mine", 2845, 3037);
		RouteStepsView view = new RouteStepsView(route::choose, null, (v, way) -> fail("local only"), prefer -> {});
		route.choose(2);
		view.show(route.view(), null);
		AbstractButton link = button(view, "routes.compare");
		assertTrue(link.getText(), link.getText().matches("All \\d routes ▾"));
		var lock = route.view().comparison.shortcut;
		assertSame(route.view().comparison.all.get(0), lock);
		assertTrue(text(view).contains("saves 30s"));
		assertFalse(text(view), text(view).contains(lock.needs.get(0)));
		link.doClick(0);
		assertEquals("Show fewer ▴", button(view, "routes.compare").getText());
		assertTrue(text(view), text(view).contains(lock.needs.get(0)));
		assertTrue(text(view), text(view).contains("quicker than yours"));
		assertEquals("only looked at", 2, route.view().chosen);
		button(view, "routes.rank.1").doClick(0);
		assertFalse(text(view), text(view).contains("quicker than yours"));
		for (var way : route.view().comparison.all)
		{
			if (way.blocked)
			{
				String more = way.needs.size() > 1 ? " +" + (way.needs.size() - 1) : "";
				String need = way.needs.get(0).split(" - ")[0] + more;
				assertTrue("closed, each lock names what it needs: " + need, text(view).contains(need));
				assertTrue(button(view, "routes.rank." + way.rank).getAccessibleContext().getAccessibleName().endsWith("Locked, " + need));
			}
		}
	}

	/** Stand where the current step ends, as the player does who has taken it. */
	private static void takeStep(DestinationRoute route, RouteStepsView view)
	{
		RelayResponse.RouteTile at = route.view().current().at;
		assertTrue(route.advance(new WorldPoint(at.x, at.y, at.plane == null ? 0 : at.plane), DestinationRoute.Sailing.ASHORE_UNKNOWN));
		view.show(route.view(), null);
	}

	/**
	 * The ways stood over the steps from the bank to the door, so the step being walked was under three
	 * rows about a choice already made. They fold behind their
	 * link once the first step is done. The link opens every way, the tick box with them, and an opened
	 * list is only folded by the player from then on.
	 */
	@Test
	public void theWaysFoldBehindTheirLinkOnceTheFirstStepIsDone() throws Exception
	{
		DestinationRoute route = route(chambers());
		route.carried(Collections.singletonList("radasBlessing"));
		route.choose(1);
		RouteStepsView view = new RouteStepsView(route::choose, null, (v, way) -> fail("local only"), route::preferCarried);
		view.show(route.view(), null);
		assertNotNull("as before until then", find(view, "routes.rank.2"));
		assertNotNull(find(view, "routes.prefer"));
		button(view, "routes.compare").doClick(0);
		assertNotNull(find(view, "routes.rank.4"));

		takeStep(route, view);
		assertEquals(1, route.view().step);
		assertEquals("All 6 routes ▾", button(view, "routes.compare").getText());
		assertNull("opened before leaving, it folds all the same", find(view, "routes.rank.1"));
		assertNull(find(view, "routes.prefer"));
		assertTrue("the steps stay: " + text(view), text(view).contains(route.view().current().title));

		button(view, "routes.compare").doClick(0);
		assertEquals("Show fewer ▴", button(view, "routes.compare").getText());
		for (int rank = 1; rank <= 6; rank++)
		{
			assertNotNull("rank " + rank, find(view, "routes.rank." + rank));
		}
		assertFalse(button(view, "routes.prefer").isSelected());
		view.show(route.view(), "Shortest Path is drawing the walk for step 2.");
		assertNotNull("a refresh leaves it open", find(view, "routes.rank.4"));
		button(view, "routes.compare").doClick(0);
		assertNull(find(view, "routes.rank.1"));

		button(view, "routes.compare").doClick(0);
		button(view, "routes.rank.3").doClick(0);
		view.show(route.view(), null);
		assertEquals("a pick starts that way at its first step", 0, route.view().step);
		assertNotNull("under the list it was picked from", find(view, "routes.rank.4"));
		takeStep(route, view);
		assertFalse(route.view().arrived());
		assertNull("which folds again on the way", find(view, "routes.rank.4"));
		assertNotNull(find(view, "routes.compare"));
	}

	/** A lock that would be faster is news to somebody choosing. On the way the opened list only names what it needs. */
	@Test
	public void theQuickerLockStaysShutOnTheWay() throws Exception
	{
		DestinationRoute route = example(0, "Nature Altar mine", 2845, 3037);
		RouteStepsView view = new RouteStepsView(route::choose, null, (v, way) -> fail("local only"), prefer -> {});
		view.show(route.view(), null);
		takeStep(route, view);
		AbstractButton link = button(view, "routes.compare");
		assertTrue(link.getText(), link.getText().startsWith("All ") && link.getText().endsWith(" routes ▾"));
		assertFalse(text(view), text(view).contains("saves"));
		link.doClick(0);
		assertFalse(text(view), text(view).contains("saves"));
		assertFalse(text(view), text(view).contains("quicker than yours"));
	}

	@Test
	public void anAllLockedMineCanBeInspectedButNeverFollowed() throws Exception
	{
		DestinationRoute route = example(3, "Shilo Village gem mine", 2827, 2999);
		RouteStepsView view = new RouteStepsView(route::choose, null, (v, way) -> fail("no directions for a lock"), prefer -> {});
		view.show(route.view(), null);
		assertTrue(route.view().comparison.all.stream().allMatch(w -> w.blocked));
		assertFalse(route.view().canFollow());
		assertFalse(route.view().following);
		assertNull(route.view().current());
		assertTrue(text(view).contains(Words.of("steps.allBlocked")));
		button(view, "routes.compare").doClick(0);
		button(view, "routes.rank.1").doClick(0);
		assertTrue(text(view).contains("Karamja"));
		assertFalse(route.view().canFollow());
		assertTrue(route.view().steps().isEmpty());
		assertFalse(route.view().arrived());
	}

	@Test
	public void theGardenIsAnAlternativeAtTheSameLandingAndSurvivesFolding() throws Exception
	{
		String data = Files.readString(Paths.get("src/test/resources/contract/route-garden.json"));
		Route[] replies = new Gson().fromJson(data, Route[].class);
		DestinationRoute route = route(RouteWire.normalize(replies[0]));
		List<String> requests = new ArrayList<>();
		RouteStepsView view = new RouteStepsView(route::choose, null, (shown, id) -> requests.add(id), route::preferCarried);
		view.show(route.view(), null);
		assertNull(find(view, "routes.house.1"));
		button(view, "routes.compare").doClick(0);
		assertNotNull(button(view, "routes.rank.1"));
		button(view, "routes.house.1").doClick(0);
		assertEquals(1, requests.size());
		DestinationRoute.Ticket ticket = route.beginReroute(0L, route.view(), requests.get(0));
		route.finishReroute(ticket, RouteWire.normalize(replies[1]), null, 0L);
		view.show(route.view(), null);
		button(view, "routes.compare").doClick(0);
		assertNotNull(button(view, "routes.house.1"));
		assertNull("only one trip to this landing in the short list", find(view, "routes.rank.1"));
		assertEquals("Teleport to your house", route.view().current().title);
		assertEquals("Fairy ring · Dial A K S", route.view().current().detail);
		assertEquals(1, requests.size());
		assertEquals("Spirit tree → 2: Gnome Stronghold", RouteWire.normalize(replies[2]).options.get(2).steps.get(0).detail);
	}

	@Test
	public void aComparisonMayCarryOnlyBoundedPresentationData() throws Exception
	{
		Route ways = chambers();
		RoutePreview ring = ways.compare.get(0);
		ring.rideIcon = "../../icon";
		ways.options.get(1).thenRide = "../../icon";
		ring.pack = Arrays.asList("notTracked", "dramenStaff", null);
		ring.needs = Arrays.asList(" Fairytale\nstart ", "x".repeat(120), "three", "four", "five");
		ways.compare.get(1).rank = 99;
		ways.compare.get(2).rank = ways.options.get(0).rank;
		Gson gson = new Gson();
		String extra = gson.toJson(ways).replace("\"compare\":[{",
			"\"compare\":[{\"steps\":[{\"title\":\"A pin\"}],\"best\":true,\"voyage\":{\"from\":\"A\"},");
		Route read = RouteWire.normalize(gson.fromJson(extra, Route.class));
		assertEquals(1, read.compare.size());
		RoutePreview clean = read.compare.get(0);
		String kept = gson.toJson(clean);
		assertFalse(kept.contains("\"steps\""));
		assertFalse(kept.contains("\"voyage\""));
		assertFalse(kept.contains("\"best\""));
		assertNull(clean.rideIcon);
		assertNull(read.options.get(1).thenRide);
		assertEquals(Collections.singletonList("dramenStaff"), clean.pack);
		assertEquals(4, clean.needs.size());
		assertEquals("Fairytale start", clean.needs.get(0));
		assertEquals(80, clean.needs.get(1).length());
	}

	private static AbstractButton button(Container parent, String key)
	{
		AbstractButton button = find(parent, key);
		assertNotNull(key, button);
		return button;
	}

	private static AbstractButton find(Component component, String key)
	{
		if (component instanceof AbstractButton && key.equals(component.getName()))
		{
			return (AbstractButton) component;
		}
		if (component instanceof Container)
		{
			for (Component child : ((Container) component).getComponents())
			{
				AbstractButton found = find(child, key);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
	}

	private static String text(Component component)
	{
		StringBuilder text = new StringBuilder();
		if (component instanceof JLabel)
		{
			text.append(SidebarWords.plain(((JLabel) component).getText()));
		}
		else if (component instanceof Container)
		{
			for (Component child : ((Container) component).getComponents())
			{
				text.append(text(child)).append(" ");
			}
		}
		return text.toString();
	}
}
