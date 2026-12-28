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
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import net.runelite.api.ItemComposition;
import net.runelite.api.gameval.ItemID;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** The bank marks what the sidebar marks as not on you, by the rule that decides what is on you. */
public class FarmBankOverlayTest
{
	private static RelayResponse.FarmBring line(String kind, String name)
	{
		RelayResponse.FarmBring line = new RelayResponse.FarmBring();
		line.kind = kind;
		line.name = name;
		return line;
	}

	private static FarmRunState.View run(String kind, List<String> carried)
	{
		return run(kind, carried, Collections.emptySet());
	}

	/** A run of one stop, with the stops in {@code done} replanted. */
	private static FarmRunState.View run(String kind, List<String> carried, Set<Integer> done)
	{
		RelayResponse.FarmRun run = new RelayResponse.FarmRun();
		run.kind = kind;
		RelayResponse.FarmStop stop = new RelayResponse.FarmStop();
		stop.n = 1;
		run.stops = Collections.singletonList(stop);
		run.bring = Arrays.asList(
			line("teleport", "Amulet of glory"),
			line("teleport", "Ring of the elements"),
			/* A tablet no travel flag names: the sidebar abstains on it, and so does the bank. */
			line("teleport", "Catherby tablet"),
			line("supply", "2 herb seeds"));
		return new FarmRunState.View(run, done, Collections.emptySet(), Collections.emptySet(),
			false, 1, 1, carried, false);
	}

	/**
	 * A run with every stop behind it stays held, reading "Run finished", until the next run or three
	 * hours pass. A player banking after it saw amber outlines on teleports for a run that needs
	 * none; the setting says "while a farm run is going".
	 */
	@Test
	public void marksNothingOnceTheRunIsFinished()
	{
		assertEquals("a stop still ahead", 2, FarmBankOverlay.wanted(run("herb", Collections.emptyList())).size());
		assertTrue(FarmBankOverlay.wanted(run("herb", Collections.emptyList(), Collections.singleton(1))).isEmpty());
	}

	@Test
	public void marksATeleportTheRunNeedsThatIsNotCarried()
	{
		List<CapabilityEvaluator.ItemTest> wanted = FarmBankOverlay.wanted(run("herb", Collections.emptyList()));
		assertEquals("the glory and the ring; not the tablet, not the seeds", 2, wanted.size());
		assertTrue(FarmBankOverlay.grants(wanted, 1712, "Amulet of glory(4)"));
		assertFalse("an emptied glory carries nothing", FarmBankOverlay.grants(wanted, 1704, "Amulet of glory"));
		assertTrue("the charged ring, by its id", FarmBankOverlay.grants(wanted, ItemID.RING_OF_ELEMENTS_CHARGED, "Ring of the elements"));
		assertFalse("the spent ring has the same name", FarmBankOverlay.grants(wanted, ItemID.RING_OF_ELEMENTS_CHARGED + 1, "Ring of the elements"));
		assertFalse(FarmBankOverlay.grants(wanted, 8007, "Catherby teleport"));
	}

	/**
	 * A bank with no glory left still shows one: its placeholder, under the same name, which the
	 * glory's pattern matches. The outline said a teleport was there to take, and the slot was empty.
	 */
	@Test
	public void marksNoPlaceholder()
	{
		List<CapabilityEvaluator.ItemTest> wanted = FarmBankOverlay.wanted(run("herb", Collections.emptyList()));
		assertTrue(FarmBankOverlay.marks(wanted, 1712, item("Amulet of glory(4)", -1)));
		assertFalse(FarmBankOverlay.marks(wanted, 1713, item("Amulet of glory(4)", 14401)));
	}

	/** An item definition with only its name and whether it is a placeholder. */
	private static ItemComposition item(String name, int placeholderTemplateId)
	{
		return (ItemComposition) Proxy.newProxyInstance(ItemComposition.class.getClassLoader(), new Class<?>[] {ItemComposition.class},
			(proxy, method, args) -> "getName".equals(method.getName()) ? name
				: "getPlaceholderTemplateId".equals(method.getName()) ? (Object) placeholderTemplateId : null);
	}

	@Test
	public void marksNothingCarriedUnreadOrForAPortTaskRun()
	{
		assertTrue("both carried", FarmBankOverlay.wanted(run("herb", Arrays.asList("amuletOfGlory", "ringOfTheElements"))).isEmpty());
		assertTrue("the inventory not read yet: abstain", FarmBankOverlay.wanted(run("herb", null)).isEmpty());
		assertTrue(FarmBankOverlay.wanted(run(FarmRunWire.PORT_TASKS, Collections.emptyList())).isEmpty());
		assertTrue("no run going", FarmBankOverlay.wanted(null).isEmpty());
	}
}
