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

/**
 * The odds at one rate, for kills that were all ordinary: the forms the tests state their cases in,
 * each the plugin's own arithmetic over a {@link DropOdds.Rate} and {@link DropOdds.Kills} of them.
 * Here rather than in the plugin, which only ever prices a drop's own mixed wait, because the Plugin
 * Hub counts the plugin's source and not its tests.
 */
final class DropOddsTestSupport
{
	private DropOddsTestSupport()
	{
	}

	static double stillWaiting(double oneIn, long kills)
	{
		return DropOdds.stillWaiting(DropOdds.Rate.of(oneIn), DropOdds.Kills.of(kills));
	}

	/** P(X ≥ k) for X ~ Binomial(n, p). */
	static double atLeast(int k, long n, double p)
	{
		return DropOdds.atLeast(k, DropOdds.Kills.of(n), p, p);
	}

	static DropOdds.Luck luck(int obtained, long kills, double oneIn)
	{
		return DropOdds.luck(obtained, DropOdds.Kills.of(kills), DropOdds.Rate.of(oneIn));
	}

	static String verdict(int obtained, long kills, long sinceLast, double oneIn)
	{
		return DropOdds.verdict(obtained, DropOdds.Kills.of(kills), DropOdds.Kills.of(sinceLast), DropOdds.Rate.of(oneIn));
	}

	static String waitComparison(long wait, double oneIn)
	{
		return DropOdds.waitComparison(DropOdds.Kills.of(wait), DropOdds.Rate.of(oneIn));
	}

	static String waitSoFar(long kills, double oneIn)
	{
		return DropOdds.waitSoFar(DropOdds.Kills.of(kills), DropOdds.Rate.of(oneIn));
	}
}
