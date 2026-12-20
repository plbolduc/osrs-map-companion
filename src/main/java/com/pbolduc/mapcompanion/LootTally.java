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

import java.util.*;
import javax.annotation.*;
import net.runelite.client.game.ItemStack;
import static com.pbolduc.mapcompanion.LootLog.*;
import static java.lang.Boolean.TRUE;

/**
 * One monster's saved counts and observation windows. LootLog owns these under its lock.
 * Gson uses the field names in the character's existing save. All repairs happen before
 * a tally is made available to a reader or used to combine two names for one source.
 */
final class LootTally
{
	int kills;
	/** Wall-clock milliseconds of the last kill; zero for a log written before this was kept. */
	long lastKillMs;
	/**
	 * The kill count from which collection items other than the rated ones were watched.
	 *
	 * <p>Null in a log written before they were: such a monster's earlier kills watched only
	 * its rated drops, so the window for everything else starts at the count it was loaded with.
	 */
	Integer collectionSince;
	/** Item name to how many fell, and the kill count when the last one did. */
	Map<String, Integer> obtained, killsAtLast;
	/** New rate-table entries start now; old kills cannot prove an item was being watched. */
	Map<String, Integer> trackedSince;
	/** Item name to the id it last fell as, for its picture. Rated zeroes look theirs up. */
	Map<String, Integer> itemIds;
	/**
	 * The rows kept as collection items rather than for a rate.
	 *
	 * <p>Provenance, because the two are watched differently: a rated row is watched on every
	 * kill, a collection row only on kills the vocabulary could judge. Without it a rate dropped
	 * from the table left its row looking like a collection item, and the rate coming back
	 * re-adopted a history nobody had watched in between.
	 */
	Set<String> collection;
	/**
	 * Kills under each boosting condition, ever: "slayer-task" to 412. A boosted drop's wait is
	 * priced by two rates, so its kills are counted apart — per condition rather than per item,
	 * because one kill is on a task for every item at once.
	 */
	Map<String, Integer> boostedKills;
	/** Per boosted item, {@link #boostedKills} under its condition at its last reset or drop. */
	Map<String, Integer> boostedAtLast;
	/** Per boosted item, the same counter where its watching began. */
	Map<String, Integer> boostedAtStart;
	/**
	 * Per rated item, the kills that were worth other than one whole kill of it, ever, and what
	 * they were worth summed: a kill shared with others is the player's share of one, a reward
	 * claimed deep in the Doom more than one. Absent is none.
	 */
	Map<String, double[]> weighted;
	/**
	 * Per rated item, {@link #weighted} at its last drop or reset, and where its watching began —
	 * as {@link #boostedAtLast} and {@link #boostedAtStart} are for a boost. Absent is zeroes.
	 */
	Map<String, double[]> sharedAtLast, sharedAtStart;
	/**
	 * Per unique row watched for longer than the monster's newest unique row: the kill that row's
	 * watching began at, and this row's count then. Any unique is priced over the kills since,
	 * and an older row's drops inside them can only be told apart with its count as they began.
	 */
	Map<String, int[]> atWindow;

	/** Initialize a fresh log or fill in fields missing from an older save before use. */
	LootTally initialize()
	{
		obtained = orEmpty(obtained);
		killsAtLast = orEmpty(killsAtLast);
		trackedSince = orEmpty(trackedSince);
		itemIds = orEmpty(itemIds);
		if (collection == null)
		{
			collection = new LinkedHashSet<>();
		}
		boostedKills = orEmpty(boostedKills);
		boostedAtLast = orEmpty(boostedAtLast);
		boostedAtStart = orEmpty(boostedAtStart);
		/* Discard damaged pairs before computing shared kills. */
		weighted = pairs(weighted);
		sharedAtLast = pairs(sharedAtLast);
		sharedAtStart = pairs(sharedAtStart);
		atWindow = orEmpty(atWindow);
		lastKillMs = Math.max(0, lastKillMs);
		if (collectionSince == null || collectionSince < 0 || collectionSince > kills)
		{
			collectionSince = kills;
		}
		return this;
	}

	/**
	 * Dusk kills came before the Guardians table. Shift the table's kill numbers together
	 * so none of its waits or watched counts changes. Only unrated collection sightings
	 * can carry over. An old collection item with a rate was reset by ensureTracked.
	 */
	LootTally prepend(LootTally old)
	{
		int offset = Math.min(old.kills, MAX_COUNT - kills);
		kills += offset;
		lastKillMs = Math.max(lastKillMs, old.lastKillMs);
		trackedSince.replaceAll((item, start) -> start + offset);
		killsAtLast.replaceAll((item, last) -> last + offset);
		atWindow.values().forEach(at -> at[0] += offset);
		collectionSince = collectionSince > 0 ? collectionSince + offset : Math.min(offset, old.collectionSince);
		for (var item : old.collection)
		{
			collection.add(item);
			obtained.merge(item, old.obtained.get(item), (a, b) -> Math.min(MAX_COUNT, a + b));
			killsAtLast.putIfAbsent(item, Math.min(offset, old.killsAtLast.get(item)));
			trackedSince.put(item, Math.min(offset, old.trackedSince.get(item)));
			if (old.itemIds.containsKey(item))
			{
				itemIds.putIfAbsent(item, old.itemIds.get(item));
			}
		}
		return this;
	}

	/** Each saved pair holds the number of shared kills and their total worth. */
	private static Map<String, double[]> pairs(@Nullable Map<String, double[]> stored)
	{
		var rows = orEmpty(stored);
		rows.entrySet().removeIf(e -> e.getKey() == null || e.getValue() == null || e.getValue().length != 2);
		return rows;
	}

	/** A map an older blob may predate: empty rather than null, so nothing reading it dereferences null. */
	private static <V> Map<String, V> orEmpty(@Nullable Map<String, V> stored)
	{
		return stored == null ? new LinkedHashMap<>() : stored;
	}

	/** An item’s weighted kills, copied so a baseline cannot change with the next kill. */
	private double[] sharedNow(String item)
	{
		return weighted.getOrDefault(item, new double[2]).clone();
	}

	/**
	 * A shared baseline set to now, kept only where it is not zeroes, which absent already means: the
	 * log is rewritten into synced config while killing, and a pair per row was most of it. An old one
	 * is removed rather than left, or it would come back with the next load.
	 */
	private void shareBaseline(Map<String, double[]> baselines, String item)
	{
		var now = sharedNow(item);
		if (now[0] == 0 && now[1] == 0)
		{
			baselines.remove(item);
		}
		else
		{
			baselines.put(item, now);
		}
	}

	/**
	 * The shared kills and the share of them since a baseline, absent being all zeroes: [count, share].
	 * A baseline past the counters — a hand-edited or corrupt log — comes out negative, which the
	 * odds' {@link DropOdds.Kills} reads as none.
	 */
	double[] sharedSince(@Nullable Rate rate, @Nullable double[] base)
	{
		double[] now = rate == null ? new double[2] : sharedNow(rate.item);
		return new double[] {now[0] - (base == null ? 0 : base[0]), now[1] - (base == null ? 0 : base[1])};
	}

	/**
	 * The kill the current wait for this item is counted from.
	 *
	 * <p>For a collection row, never before {@code collectionSince}: a kill the vocabulary could not
	 * judge is one where this item falling would not have been recorded, so the wait restarts there
	 * — in the arithmetic only, because moving {@code trackedSince} past the last drop would make the
	 * row inconsistent and drop it.
	 */
	int baseline(String item)
	{
		int base = Math.max(trackedSince.getOrDefault(item, 0), killsAtLast.getOrDefault(item, 0));
		return collection.contains(item) ? Math.max(base, collectionSince) : base;
	}

	int boosted(Rate rate)
	{
		return rate.boost == null ? 0 : boostedKills.getOrDefault(rate.boost.when, 0);
	}

	/** A rated row started again from now, a boosted item's two baselines with it, at the counter's current value. */
	void restart(Rate rate)
	{
		resetHistory(rate.item);
		if (rate.boost == null)
		{
			boostedAtLast.remove(rate.item);
			boostedAtStart.remove(rate.item);
			return;
		}
		int now = boosted(rate);
		boostedAtLast.put(rate.item, now);
		boostedAtStart.put(rate.item, now);
	}

	/**
	 * A rated drop counted: how long it was waited for, then its row moved on to now. A pet is told
	 * by its chat line rather than by a stack, so it comes with none: one of it, no item id to keep,
	 * and its kills priced at the one rate, never a boosted one.
	 */
	Notable rated(String npc, Rate rate, @Nullable ItemStack stack, String unit)
	{
		Boost boost = stack == null ? null : rate.boost;
		int wait = kills - baseline(rate.item);
		int waitBoosted = boost == null ? 0 : boosted(rate) - boostedAtLast.getOrDefault(rate.item, 0);
		var waitShared = sharedSince(rate, sharedAtLast.get(rate.item));
		var first = obtained.getOrDefault(rate.item, 0) == 0;
		count(rate.item, stack);
		if (boost != null)
		{
			boostedAtLast.put(rate.item, boosted(rate));
		}
		shareBaseline(sharedAtLast, rate.item);
		return new Notable(npc, rate.item, stack == null ? -1 : stack.getId(), stack == null ? 1 : stack.getQuantity(),
			rate.oneIn, wait, waitBoosted, boost == null ? null : boost.oneIn, boost == null ? null : boostLabel(boost.when),
			first, (int) waitShared[0], waitShared[1], unit);
	}

	void count(String item, @Nullable ItemStack stack)
	{
		obtained.put(item, (int) Math.min(MAX_COUNT, (long) obtained.getOrDefault(item, 0) + 1));
		killsAtLast.put(item, kills);
		if (stack != null)
		{
			itemIds.put(item, stack.getId());
		}
	}

	private void resetHistory(String item)
	{
		trackedSince.put(item, kills);
		obtained.put(item, 0);
		killsAtLast.remove(item);
		shareBaseline(sharedAtLast, item);
		shareBaseline(sharedAtStart, item);
	}

	/**
	 * Every rated row present and consistent; every other row a consistent record of a real drop.
	 *
	 * <p>The two are repaired differently on purpose. A rated row that does not add up is restarted
	 * from now — a drought claimed across a gap would be a number with nothing behind it. A
	 * collection row that does not add up is dropped: it was only ever a count of what was seen,
	 * and there is no zero to restart it at that would mean anything. A row that is neither — a
	 * rate that left the table — goes too, and a collection row that gains a rate starts again,
	 * because the kills it was not judged on were never watched the way a rate needs.
	 */
	void ensureTracked(List<Rate> watched)
	{
		var rated = new HashSet<String>();
		/* A piece of a watched set counts under the set now; its old row of sightings goes. */
		var pieces = new HashSet<String>();
		for (var rate : watched)
		{
			rated.add(rate.item);
			if (rate.pieces != null)
			{
				pieces.addAll(rate.pieces);
			}
		}
		for (var item : new ArrayList<>(collection))
		{
			if (rated.contains(item) || pieces.contains(item))
			{
				collection.remove(item);
				resetHistory(item);
			}
		}
		for (var item : new ArrayList<>(obtained.keySet()))
		{
			if (rated.contains(item))
			{
				continue;
			}
			Integer count = obtained.get(item);
			Integer at = killsAtLast.get(item);
			Integer since = trackedSince.get(item);
			if (!collection.contains(item) || count == null || count <= 0 || count > MAX_COUNT
				|| at == null || since == null || since < 0 || at < since || at > kills)
			{
				/* Its other rows go below, with every row that is neither obtained nor rated. */
				obtained.remove(item);
			}
		}
		collection.retainAll(obtained.keySet());
		var kept = new HashSet<String>(obtained.keySet());
		kept.addAll(rated);
		Arrays.asList(killsAtLast, trackedSince, itemIds).forEach(rows -> rows.keySet().retainAll(kept));
		Arrays.asList(boostedAtLast, boostedAtStart, sharedAtLast, sharedAtStart, weighted,
			atWindow).forEach(rows -> rows.keySet().retainAll(rated));
		for (var rate : watched)
		{
			Integer since = trackedSince.get(rate.item);
			Integer count = obtained.get(rate.item);
			Integer at = killsAtLast.get(rate.item);
			if (since == null || since < 0 || since > kills || count == null
				|| count < 0 || count > MAX_COUNT || (count == 0 && at != null)
				|| (count > 0 && (at == null || at < since || at > kills))
				|| !boostConsistent(rate))
			{
				restart(rate);
			}
		}
		/*
		 * Any unique's window is the kills since its newest row began. An older row's count at that
		 * kill can be read only at that kill, so it is taken as the window opens — a table update, a
		 * restart — and kept while the window stays where it was; otherwise it is not known.
		 */
		int window = -1;
		for (var rate : watched)
		{
			window = TRUE.equals(rate.unique) ? Math.max(window, trackedSince.get(rate.item)) : window;
		}
		for (var rate : watched)
		{
			var at = atWindow.get(rate.item);
			int count = obtained.get(rate.item);
			var older = TRUE.equals(rate.unique) && trackedSince.get(rate.item) < window;
			var taken = at != null && at.length == 2 && at[0] == window && at[1] >= 0 && at[1] <= count;
			if (older && !taken && kills == window)
			{
				atWindow.put(rate.item, new int[] {window, count});
			}
			else if (!older || !taken)
			{
				atWindow.remove(rate.item);
			}
		}
	}

	/**
	 * A boosted item's baselines exist and fit inside its counter; an unboosted item has none.
	 *
	 * <p>A rate gaining a boost lands here with no baselines, and restarts: its earlier kills were
	 * never sorted by condition, so they cannot be priced by two rates.
	 */
	private boolean boostConsistent(Rate rate)
	{
		Integer last = boostedAtLast.get(rate.item);
		Integer start = boostedAtStart.get(rate.item);
		if (rate.boost == null)
		{
			return last == null && start == null;
		}
		int now = boosted(rate);
		int watched = kills - trackedSince.getOrDefault(rate.item, 0);
		return last != null && start != null && start >= 0 && start <= last && last <= now && now - start <= watched;
	}

	/**
	 * Rated drops, then the other collection items most recently had first.
	 *
	 * <p>Rarest first on the wire, because the cap truncates from the end and a 1/32,000 history is
	 * the hardest to rebuild. Most common first on the card, because that is the drop a grind is
	 * usually about and the one whose odds mean something within a session.
	 */
	List<String> dropOrder(List<Rate> watched, boolean rarestFirst)
	{
		var rated = new ArrayList<Rate>(watched);
		rated.sort((a, b) -> rarestFirst ? Double.compare(b.oneIn, a.oneIn) : Double.compare(a.oneIn, b.oneIn));
		var order = new ArrayList<String>();
		rated.forEach(rate -> order.add(rate.item));
		var others = new ArrayList<>(obtained.keySet());
		others.removeIf(item -> rateFor(watched, item) != null);
		others.sort((a, b) -> Integer.compare(killsAtLast.getOrDefault(b, 0), killsAtLast.getOrDefault(a, 0)));
		order.addAll(others);
		return order;
	}
}
