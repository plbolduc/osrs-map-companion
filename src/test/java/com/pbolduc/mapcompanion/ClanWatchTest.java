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

import com.pbolduc.mapcompanion.RelayResponse.ClanCheck;
import com.pbolduc.mapcompanion.RelayResponse.ClanOffer;
import com.pbolduc.mapcompanion.RelayResponse.ClanSaid;
import com.pbolduc.mapcompanion.RelayResponse.ClanVoucher;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Before;
import org.junit.Test;

/** What this client says about its clan, which is one word for one name the map sent, and never a list. */
public class ClanWatchTest
{
	private final HarnessGame game = new HarnessGame();
	private final HarnessClan bees = clan();
	private final ClanWatch watch = new ClanWatch(game.client());

	/** Tobias owns it, Ada and Mara are its captains, Ned a recruit, and Ada is on another world. */
	static HarnessClan clan()
	{
		return new HarnessClan("Iron Bees")
			.title(0, "Recruit").title(10, "Captain").title(100, "Administrator").title(125, "Deputy Owner").title(126, "Owner")
			.member("Tobias", 126).member("Ada", 10).member("Mara", 10).member("Ned", 0)
			.chat("Tobias", 302).chat("Ada", 416).chat("Mara", 302);
	}

	@Before
	public void loggedInAsTobias()
	{
		game.login("Tobias", 302, 3222, 3218, 0);
		game.clan(bees, true);
	}

	static ClanCheck check(String id, String name, Integer world)
	{
		ClanCheck check = new ClanCheck();
		check.id = id;
		check.clan = "Iron Bees";
		check.name = name;
		check.minRank = 10;
		check.world = world;
		return check;
	}

	static ClanOffer offer(String openedBy, String voucher)
	{
		ClanOffer offer = new ClanOffer();
		offer.name = "Iron Bees";
		offer.openedBy = openedBy;
		offer.voucher = new ClanVoucher();
		offer.voucher.name = voucher;
		return offer;
	}

	private static List<String> words(List<ClanSaid> said)
	{
		return said.stream().map(one -> one.id + " " + one.says).collect(Collectors.toList());
	}

	@Test
	public void oneWordForEachWayItCanBe()
	{
		assertEquals("yes", watch.says(check("a", "Mara", 302)));
		assertEquals("rank", watch.says(check("a", "Ned", 302)));
		assertEquals("on another world than they told the map", "world", watch.says(check("a", "Ada", 302)));
		assertEquals("absent", watch.says(check("a", "Somebody", 302)));
	}

	/** Hidden in the Wilderness, a player sends no world. They are still in the chat, which a copy of their name is not. */
	@Test
	public void withNoWorldToLookForTheyAreInTheChatOnAny()
	{
		assertEquals("yes", watch.says(check("a", "Ada", null)));
		assertEquals("rank", watch.says(check("a", "Ned", null)));
		bees.member("Away", 10);
		assertEquals("in the clan, and nobody is playing it", "world", watch.says(check("a", "Away", null)));
		game.clan(bees, false);
		assertEquals("unknown", watch.says(check("a", "Ada", null)));
	}

	/** A no takes somebody out of their group, so a client that cannot tell says that and not no. */
	@Test
	public void whatItCannotTellIsUnknownAndNeverNo()
	{
		ClanCheck other = check("a", "Mara", 302);
		other.clan = "Iron Wasps";
		assertEquals("asked about a clan this player is not in", "unknown", watch.says(other));

		game.clan(bees, false);
		assertEquals("not in the chat itself, so it cannot see who is", "unknown", watch.says(check("a", "Mara", 302)));

		game.clan(null, false);
		assertEquals("no clan loaded", "unknown", watch.says(check("a", "Mara", 302)));

		game.clan(new HarnessClan("Iron Bees").member("Mara", 10).chat("Mara", 302), true);
		assertEquals("a list this player is not on is not theirs to answer from", "unknown", watch.says(check("a", "Mara", 302)));
	}

	/** The game writes a space in a name as its own, and counts a hyphen and an underscore as one. */
	@Test
	public void aNameIsTheGamesNameHoweverItIsSpelled()
	{
		bees.member("Iron\u00a0Mara", 10).chat("<img=2>Iron\u00a0Mara", 302);
		assertEquals("yes", watch.says(check("a", "iron mara", 302)));
		assertEquals("yes", watch.says(check("a", "Iron_Mara", 302)));
		assertEquals("absent", watch.says(check("a", "Iron Mar", 302)));
		assertFalse("nobody is nobody's name", ClanWatch.same(null, null));
	}

	/**
	 * Somebody who has just hopped is on one world for the chat and another for the map. Only that answer
	 * waits for the two to agree, and each question is answered once.
	 */
	@Test
	public void onlyAnotherWorldWaitsBeforeItIsSaid()
	{
		ClanCheck hopped = check("hop", "Ada", 302);
		hopped.waitMs = 20_000L;
		ClanCheck low = check("low", "Ned", 302);
		low.waitMs = 20_000L;
		watch.ask(Arrays.asList(hopped, low), 1_000L);
		assertEquals(Collections.singletonList("low rank"), words(watch.answers(1_000L)));
		assertEquals("the same question on the next frame keeps its own clock", Collections.emptyList(), words(watch.answers(15_000L)));
		watch.ask(Arrays.asList(hopped, low), 15_000L);

		bees.chat("Ada", 302);
		assertEquals(Collections.singletonList("hop yes"), words(watch.answers(16_000L)));
		assertEquals("once", Collections.emptyList(), words(watch.answers(60_000L)));
	}

	@Test
	public void anotherWorldIsSaidOnceTheWaitIsOver()
	{
		ClanCheck hopped = check("hop", "Ada", 302);
		hopped.waitMs = 20_000L;
		watch.ask(Collections.singletonList(hopped), 1_000L);
		assertTrue(watch.answers(20_999L).isEmpty());
		assertEquals(Collections.singletonList("hop world"), words(watch.answers(21_000L)));
	}

	@Test
	public void aQuestionTheMapNoLongerAsksIsNotAnswered()
	{
		watch.ask(Collections.singletonList(check("a", "Mara", 302)), 0L);
		watch.ask(null, 0L);
		assertTrue(watch.answers(0L).isEmpty());
		watch.ask(Collections.singletonList(check("a", "Mara", 302)), 0L);
		watch.forget();
		assertTrue("logged out: nobody to answer as", watch.answers(0L).isEmpty());
	}

	/** The ranks to choose from are the clan's own names, and only for somebody who may open a group to it. */
	@Test
	public void whoLeadsTheClanChoosesFromItsOwnRanks()
	{
		watch.observe(0L);
		ClanWatch.Mine mine = watch.getMine();
		assertEquals("Iron Bees", mine.clan);
		assertEquals("Tobias", mine.player);
		assertEquals("Owner", mine.rankName);
		assertTrue(mine.chatting);
		assertEquals(Arrays.asList("Recruit and up", "Captain and up", "Administrator and up", "Deputy Owner and up", "Owner and up"),
			mine.ranks.stream().map(String::valueOf).collect(Collectors.toList()));

		bees.member("Tobias", 10);
		watch.observe(1_000L);
		assertFalse("read again every three seconds", watch.getMine().ranks.isEmpty());
		watch.observe(3_000L);
		assertEquals("Captain", watch.getMine().rankName);
		assertTrue("a captain opens nothing", watch.getMine().ranks.isEmpty());

		game.clan(null, false);
		watch.observe(6_000L);
		assertNull(watch.getMine());
	}

	/** The game's own list, spelled its way, with the world each is on and 0 for who looks offline. */
	@Test
	public void theFriendsListIsReadAsTheGameHasIt()
	{
		game.friends(Map.of("Iron\u00a0Bob", 302, "Zezima", 0));
		watch.observe(0L);
		assertEquals(Map.of("Iron Bob", 302, "Zezima", 0), watch.getFriends());
		assertEquals("Iron Bob", watch.friend("iron_bob").getKey());
		assertNull("nobody is called that", watch.friend("Iron"));
		assertNull(watch.friend(""));
		assertNull(watch.friend(null));
	}

	private static List<String> knocks(ClanWatch watch, ClanCheck... asks)
	{
		watch.setFriendAsks(Arrays.asList(asks));
		return watch.knocks();
	}

	/** Anybody can tell the map a name, so only one the game has as a friend on that world is shown, and is news once. */
	@Test
	public void onlyAFriendWhereTheySayTheyAreIsShownAsking()
	{
		game.friends(Map.of("Iron Bob", 302, "Ada", 416));
		watch.observe(0L);
		assertEquals(Collections.emptyList(), knocks(watch, check("s", "Stranger", 302), check("a", "Ada", 302)));
		assertEquals("a stranger, and a friend's name from another world", Map.of(), watch.getWaiting());

		assertEquals(List.of("Iron Bob"), knocks(watch, check("b", "iron bob", 302)));
		assertEquals("as the game spells them", Map.of("b", "Iron Bob"), watch.getWaiting());
		assertEquals("said in the chat once", Collections.emptyList(), knocks(watch, check("b", "iron bob", 302)));

		game.friends(Map.of("Iron Bob", 416));
		watch.observe(3_000L);
		assertEquals(Collections.emptyList(), knocks(watch, check("b", "iron bob", 302)));
		assertEquals("a hop reaches the map late and takes nobody away", Map.of("b", "Iron Bob"), watch.getWaiting());

		knocks(watch);
		assertEquals("they stopped asking", Map.of(), watch.getWaiting());
	}

	@Test
	public void loggedOutThereAreNoFriendsAndNobodyIsAsking()
	{
		game.friends(Map.of("Iron Bob", 302));
		watch.observe(0L);
		assertEquals(List.of("Iron Bob"), knocks(watch, check("b", "Iron Bob", 302)));
		watch.forget();
		assertEquals(Map.of(), watch.getFriends());
		assertEquals("the login screen runs no tick to take them away", Map.of(), watch.getWaiting());
		assertEquals(Collections.emptyList(), watch.knocks());
	}

	/** Just after a hop the game has no list for a moment, which is not a player with no friends. */
	@Test
	public void aListStillOnItsWayIsTheLastOne()
	{
		game.friends(Map.of("Iron Bob", 302));
		watch.observe(0L);
		game.friends(Map.of());
		watch.observe(3_000L);
		assertEquals(Map.of("Iron Bob", 302), watch.getFriends());
		game.friends(Map.of("Ada", 416));
		watch.observe(6_000L);
		assertEquals(Map.of("Ada", 416), watch.getFriends());
	}

	/** The map takes a clan's name on trust, so the group it offers is the clan's only if the clan says so. */
	@Test
	public void aGroupIsTheClansOnlyWhenItsLeaderOpenedItAndItsChatLetThePlayerIn()
	{
		assertTrue(watch.proves(offer("Tobias", "Mara")));
		assertTrue("a hop is told to the map late, so their world is not compared", watch.proves(offer("Tobias", "Ada")));
		assertFalse("a captain may not open one", watch.proves(offer("Mara", "Tobias")));
		assertFalse("nor a stranger", watch.proves(offer("Somebody", "Tobias")));
		assertFalse("the one who let them in is not in the chat", watch.proves(offer("Tobias", "Ned")));
		ClanOffer other = offer("Tobias", "Mara");
		other.name = "Iron Wasps";
		assertFalse("another clan's", watch.proves(other));
		ClanOffer nobody = offer("Tobias", "Mara");
		nobody.voucher = null;
		assertFalse(watch.proves(nobody));
	}
}
