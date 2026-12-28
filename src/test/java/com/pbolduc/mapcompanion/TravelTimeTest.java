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

import java.util.Arrays;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** A trip in time and a walk in tiles, with the figures the website gives for the same prices. */
public class TravelTimeTest
{
	@Test
	public void aTripIsSaidToFiveSecondsThenHalfMinutesThenMinutes()
	{
		assertEquals("5s", TravelTime.figure(-1));
		assertEquals("5s", TravelTime.figure(0));
		assertEquals("5s", TravelTime.figure(12));
		assertEquals("10s", TravelTime.figure(31));
		assertEquals("45s", TravelTime.figure(143));
		assertEquals("55s", TravelTime.figure(191));
		assertEquals("a figure that rounds up to sixty seconds is the minute it is", "1m", TravelTime.figure(192));
		assertEquals("1m", TravelTime.figure(249));
		assertEquals("1m30s", TravelTime.figure(250));
		assertEquals("2m", TravelTime.figure(350));
		assertEquals("4m30s", TravelTime.figure(949));
		assertEquals("5m", TravelTime.figure(950));
		assertEquals("5m", TravelTime.figure(1090));
		assertEquals("7m", TravelTime.figure(1340));
	}

	@Test
	public void aDifferenceTooSmallToRoundIsNotOne()
	{
		assertFalse(TravelTime.tells(0));
		assertFalse(TravelTime.tells(8));
		assertTrue(TravelTime.tells(9));
	}

	@Test
	public void aWalksLetterIsSpelledOut()
	{
		assertEquals("Walk 23 tiles east", TravelTime.spelled("Walk 23t east"));
		assertEquals("Walk 1 tile north", TravelTime.spelled("Walk 1t north"));
		assertEquals("at least 9 tiles inside · 4 tiles east", TravelTime.spelled("at least 9t inside · 4t east"));
		for (String kept : Arrays.asList("Use Lumbridge tablet", "Take the 2nd boat", "Sail 513 tiles", "Dial D L R", "Walk 99999999999999999999t"))
		{
			assertEquals(kept, TravelTime.spelled(kept));
		}
	}

	@Test
	public void aStepFromTheMapIsSpelledOutAsItIsRead()
	{
		RelayResponse.RouteStep step = DestinationRouteTest.step("walk-leg", "Walk 23t east", true, 3200, 3200, 0);
		step.detail = "12t inside to the boss";
		RelayResponse.RouteStep read = RouteWire.step(step);
		assertEquals("Walk 23 tiles east", read.title);
		assertEquals("12 tiles inside to the boss", read.detail);
	}
}
