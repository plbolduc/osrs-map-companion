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
import lombok.*;
import lombok.experimental.*;
import static com.pbolduc.mapcompanion.DropOdds.*;
import static com.pbolduc.mapcompanion.LootLog.Drop;
import static com.pbolduc.mapcompanion.LootLog.Monster;

/**
 * What the Drop luck card and list say, decided without Swing.
 *
 * <p>Every word and every choice of what to show is made here, so it can be tested as text; the
 * panel only lays the answers out. The map's {@code lib/drop-luck.ts} makes the same choices from
 * the same snapshot, and the rules below are written to be read side by side with it.
 *
 * <h2>Which monster the card shows</h2>
 *
 * <ol>
 * <li>One the reader opened from the list — browsing is never pulled away from under them.</li>
 * <li>Otherwise the one being killed now.</li>
 * <li>Otherwise the pinned drop's monster: pinning means "this is my grind".</li>
 * <li>Otherwise the last one killed: never a fight's name while a monster it is fought as is in the
 * log, since the fight and the titan looted share their last kill, as {@link LootLog#current} says.</li>
 * </ol>
 */
@UtilityClass
class DropLuckView
{
	enum Sort
	{
		RECENT("Recent"),
		KILLS("Most killed"),
		DRIEST("Driest");

		final String label;

		Sort(String label)
		{
			this.label = label;
		}
	}

	/** The monster the card shows when the reader has not chosen one. */
	@Nullable
	Monster defaultMonster(List<Monster> monsters, @Nullable String current, @Nullable String[] pin)
	{
		var now = find(monsters, current);
		if (now != null)
		{
			return now;
		}
		Monster pinned = pin == null ? null : find(monsters, pin[0]);
		if (pinned != null)
		{
			return pinned;
		}
		var fights = new HashSet<String>();
		monsters.forEach(monster -> fights.add(monster.whole));
		Monster recent = null;
		for (var monster : monsters)
		{
			if (!fights.contains(monster.npc) && (recent == null || monster.lastKillMs > recent.lastKillMs))
			{
				recent = monster;
			}
		}
		return recent;
	}

	@Nullable
	Monster find(List<Monster> monsters, @Nullable String npc)
	{
		if (npc == null)
		{
			return null;
		}
		for (var monster : monsters)
		{
			if (monster.npc.equalsIgnoreCase(npc))
			{
				return monster;
			}
		}
		return null;
	}

	/** The name of the row that adds a monster's rated drops up. No item is called this. */
	final String ANY = "Any unique";

	/**
	 * "Any unique": the monster's uniques as one drop — the rows the table marks {@code unique}, which
	 * a reviewed model names or the page lists under its own Unique(s) table. Nex's six add up to the
	 * wiki's own 1/43, so the row is the roll the page describes. Where the page lists no uniques there
	 * is none: the rows the rarity thresholds let in are not all uniques, and the Tormented demon's
	 * longbow, under "Other", made its row 1 in 126 against the page's 1 in 250. Three in 212 kills is
	 * dry while each item alone is normal, and only this row can say so.
	 *
	 * <p>Its rate is the sum, its count the sum, its wait the shortest. It abstains where those would
	 * not be one wait — rows whose kills split differently between two rates, a Doom run worth a
	 * different amount to each drop — and with fewer than two drops it would repeat the one row. Rows
	 * boosted under one condition, watched over the same kills and boosted kills, are one wait at two
	 * rates: a drake's four uniques, counted from one counter of task kills and restarted together.
	 * The map's {@code anyUnique}, rule for rule.
	 *
	 * <p>Rows watched over different kills are priced over the shortest window, the kills every row
	 * was watched for. A table gains a row with each update, and the new row's watching starts at the
	 * upgrade while the old ones keep theirs; refusing those for good took the row from every player
	 * who killed the monster before. Inside the window a longer-watched row had what it has now less
	 * {@code obtainedAtWindow}, its count as the window opened. A log from before that was kept still
	 * knows none if it never dropped or its last fell before, and one if it fell once, inside; more
	 * than once with the last inside is a count it did not keep, and the row abstains. A shared kill
	 * before the window shows as a longer row's larger shared count, which abstains as before.
	 */
	@Nullable
	Drop anyUnique(Monster monster)
	{
		var of = new ArrayList<Drop>();
		for (var drop : monster.drops)
		{
			if (adds(drop))
			{
				of.add(drop);
			}
		}
		if (of.size() < 2 || "run".equals(monster.unit))
		{
			return null;
		}
		var first = of.get(0);
		for (var drop : of)
		{
			first = drop.watched < first.watched ? drop : first;
		}
		Drop latest = first;
		int obtained = 0;
		double p = 0;
		double boosted = 0;
		for (var drop : of)
		{
			if ((drop.boostOneIn == null) != (first.boostOneIn == null) || !Objects.equals(drop.boostWhen, first.boostWhen)
				|| drop.boostOneIn != null && (drop.watched != first.watched || drop.boostedWatched != first.boostedWatched)
				|| drop.mvp != first.mvp || drop.sharedWatched != first.sharedWatched)
			{
				return null;
			}
			boosted += drop.boostOneIn == null ? 0 : 1 / drop.boostOneIn;
			if (drop.watched != first.watched && drop.obtainedAtWindow != null)
			{
				obtained += drop.obtained - drop.obtainedAtWindow;
			}
			else if (drop.watched != first.watched && drop.obtained > 0 && drop.sinceLast < first.watched)
			{
				if (drop.obtained > 1)
				{
					return null;
				}
				obtained += 1;
			}
			else if (drop.watched == first.watched)
			{
				obtained += drop.obtained;
			}
			p += 1 / drop.oneIn;
			latest = drop.sinceLast < latest.sinceLast ? drop : latest;
		}
		return new Drop(ANY, -1, obtained, latest.sinceLast, first.watched, latest.boostedSinceLast, first.boostedWatched, 1 / p,
			boosted > 0 ? 1 / boosted : null, first.boostWhen,
			latest.sharedSinceLast, latest.shareSinceLast, first.sharedWatched, first.shareWatched, first.mvp, false, null);
	}

	/** Whether "Any unique" adds this drop up: a rated unique. */
	boolean adds(Drop drop)
	{
		return drop.oneIn != null && drop.unique;
	}

	/**
	 * The row the details open on: the reader's, else the pinned one here, else "Any unique" where
	 * there is one — the question a boss is farmed by — else the first.
	 */
	@Nullable
	Drop selected(Monster monster, @Nullable String chosen, @Nullable String[] pin)
	{
		var any = anyUnique(monster);
		var drop = byName(monster, any, chosen);
		if (drop == null && pin != null && monster.npc.equalsIgnoreCase(pin[0]))
		{
			drop = byName(monster, any, pin[1]);
		}
		return drop != null ? drop : any != null ? any : monster.drops.isEmpty() ? null : monster.drops.get(0);
	}

	@Nullable
	private Drop byName(Monster monster, @Nullable Drop any, @Nullable String item)
	{
		if (any != null && ANY.equalsIgnoreCase(item))
		{
			return any;
		}
		for (var drop : monster.drops)
		{
			if (drop.item.equalsIgnoreCase(item))
			{
				return drop;
			}
		}
		return null;
	}

	/**
	 * The small grey line over the monster's name: why this monster is the one showing, when that
	 * needs saying.
	 *
	 * <p>Nothing while it is the monster being killed or one opened from the list: the card's own
	 * line already says "Killing now" or "Last killed", and the sidebar heads the section "Drop
	 * luck", so saying that again here printed the section's name twice, one line apart.
	 */
	String eyebrow(Monster monster, boolean opened, boolean isNow, boolean pinnedHere)
	{
		if (opened || isNow)
		{
			return "";
		}
		return pinnedHere ? "Your pinned drop" : "kill".equals(monster.unit) ? "Last monster killed" : "Last activity";
	}

	/** "Slayer task · 143 left · 1,024 recorded kills", or the last kill's age. */
	String context(Monster monster, boolean isNow, @Nullable Integer taskLeft, long now)
	{
		String kills = count(monster.kills) + (monster.solo ? " solo " : " recorded ") + (monster.kills == 1 ? monster.unit : plural(monster.unit))
			+ (monster.shared > 0 ? ", " + count(monster.shared) + " shared" : "");
		if (isNow && taskLeft != null)
		{
			return "Slayer task · " + count(taskLeft) + " left · " + kills;
		}
		if (isNow && "kill".equals(monster.unit))
		{
			return "Killing now · " + kills;
		}
		String last = "chest".equals(monster.unit) ? "Last opened " : "run".equals(monster.unit) ? "Last claimed "
			: "search".equals(monster.unit) ? "Last searched " : "raid".equals(monster.unit) ? "Last completed " : "Last killed ";
		return monster.lastKillMs > 0 ? last + ago(now - monster.lastKillMs) + " · " + kills : kills;
	}

	/**
	 * A drop row's second line: its rate as the wiki prints it, knowing whether the next kill gets
	 * the better one. "Any unique" names the MVP's bonus the one time: "1 in 43, +10% as MVP".
	 */
	String rowDetail(Monster monster, Drop drop, boolean boostedNow)
	{
		if (drop.oneIn == null)
		{
			return drop.obtained == 0 ? "Not had yet" : units(monster, drop.sinceLast) + " since the last";
		}
		if ("raid".equals(monster.unit))
		{
			return drop.sharedWatched == 0 || drop.shareWatched == 0 ? "Depends on points"
				: rateLine(Rate.of(-1 / Math.expm1(worthPerKill(drop) * Math.log1p(-1 / drop.oneIn))), false, 1);
		}
		String line = rateLine(drop.rate(), boostedNow, drop.mvp);
		return ANY.equals(drop.item) && drop.mvp > 1 ? line + ", +" + Math.round((drop.mvp - 1) * 100) + "% as MVP" : line;
	}

	/** The chip beside a drop's count, or NONE where there is no rate or nothing to say yet. */
	Luck rowLuck(Monster monster, Drop drop)
	{
		/* Over the kills this drop was watched for, never every kill: see LootLog.Drop#watched. */
		return drop.oneIn == null ? Luck.NONE : luck(drop.obtained, drop.watchedKills(), drop.rate());
	}

	/** The details under the rows, for one drop. */
	@AllArgsConstructor
	final class Detail
	{
		final String verdict, sinceLabel, sinceValue;
		/** "drier than 75% of players", "it came with the last kill" with no wait yet, or null with no rate. */
		@Nullable
		final String sinceComparison;
		/** Where the strip's dot sits, 0–1; negative with no rate or no wait yet, and the strip is not drawn. */
		final double drierThan;
		@Nullable
		final String aheadLabel, aheadValue;
		/** "3 (usual ~5.4)": the count beside how many players usually have by now; null with no rate. */
		@Nullable
		final String had;
	}

	/**
	 * What one of this player's kills has been worth to a drop, on average, in kills at its rate: a
	 * shared kill its share, a Nex kill without the MVP its share over 1.1, a Doom run every delve it
	 * rolled. 1 where every kill was whole, or where nothing says otherwise. The map's {@code worthPerKill}.
	 */
	double worthPerKill(Drop drop)
	{
		var watched = drop.watchedKills();
		long kills = watched.ordinary + watched.shared;
		return kills > 0 ? (watched.ordinary + watched.share) / kills : 1;
	}

	/**
	 * The details for one drop.
	 *
	 * <p>The forward line is the rest of the slayer task where the monster is on it — the number a
	 * reader decides "keep going or not" by — and the next hundred kills otherwise, which is a size
	 * of session rather than a promise. Each fact is said once: the median wait answered the forward
	 * line's question a second way, and went.
	 *
	 * <p>The next hundred are the player's own, fought the way the watched ones were: each worth
	 * {@link #worthPerKill}. Priced as whole solo kills, a team Nex player at a quarter of the damage
	 * would read 93% where their own kills make it 57%, and a Doom run claimed at delve 9, worth
	 * several delve-9 kills, would count as one. A task's kills are whole, at the task's own rate.
	 *
	 * @param boostedNow whether the drop's better rate applies to the next kill — on the task, with
	 *     the diary — which is the rate the forward line is priced at
	 */
	Detail detail(Monster monster, Drop drop, @Nullable Integer taskLeft, boolean boostedNow)
	{
		String sinceLabel = drop.obtained > 0 ? "Since last drop" : "No drop recorded yet";
		String sinceValue = units(monster, drop.sinceLast);
		if (drop.oneIn == null)
		{
			return new Detail((drop.obtained > 0 ? count(drop.obtained) + " recorded. " : "") + Words.of("luck.noRate"),
				sinceLabel, sinceValue, null, -1, null, null, null);
		}
		Rate rate = drop.rate();
		/* The rest of a task is task kills by definition; otherwise the rate that applies next. */
		boolean taskAhead = taskLeft != null && taskLeft > 0;
		boolean boostAhead = LootLog.SLAYER_TASK.equals(drop.boostWhen) ? taskAhead || boostedNow : boostedNow;
		double ahead = boostAhead ? rate.boosted() : rate.oneIn;
		/*
		 * A wait of none — the drop came on the last kill — has nothing to compare: "100% of players
		 * would still be waiting too" is true of every wait at zero, and the strip's dot would sit on
		 * Lucky. The line says what happened instead, and the strip comes back with the next kill.
		 */
		boolean noWait = drop.sinceLast == 0;
		double drierThan = noWait ? -1 : within(rate, drop.sinceKills());
		String comparison = !noWait ? waitSoFar(drop.sinceKills(), rate)
			: drop.obtained > 0 ? "it came with the last " + monster.unit : "no " + plural(monster.unit) + " counted for it yet";
		String boost = ahead != rate.oneIn ? " " + rate.boostLabel : "";
		String aheadLabel = taskAhead ? "Rest of this Slayer task (" + count(taskLeft) + " kills)"
			: "Next " + units(monster, 100) + boost;
		String aheadValue = percent(taskAhead ? within(ahead, taskLeft)
			: within(Rate.of(ahead), new Kills(0, 0, 100, 100 * worthPerKill(drop)))) + "% chance";
		return new Detail(
			verdict(drop.obtained, drop.watchedKills(), drop.sinceKills(), rate),
			sinceLabel, sinceValue, comparison,
			drierThan, aheadLabel, aheadValue,
			count(drop.obtained) + " (usual " + usual(drop.watchedKills(), rate) + ")");
	}

	/**
	 * The list, filtered by a query on a monster's name or any of its drops, in the chosen order.
	 * The pin decides which drop a monster is dry on; see {@link #standing}.
	 */
	List<Monster> list(List<Monster> monsters, String query, Sort sort, @Nullable String[] pin)
	{
		var q = Words.trim(query).toLowerCase(Locale.ROOT);
		var out = new ArrayList<Monster>();
		for (var monster : monsters)
		{
			if (q.isEmpty() || monster.npc.toLowerCase(Locale.ROOT).contains(q)
				|| monster.drops.stream().anyMatch(drop -> drop.item.toLowerCase(Locale.ROOT).contains(q)))
			{
				out.add(monster);
			}
		}
		Comparator<Monster> order;
		switch (sort)
		{
			case KILLS:
				order = Comparator.comparingInt((Monster m) -> m.kills).reversed();
				break;
			case DRIEST:
				order = Comparator.comparingDouble((Monster m) -> driest(m, pin)).reversed();
				break;
			default:
				order = Comparator.comparingLong((Monster m) -> m.lastKillMs).reversed();
		}
		out.sort(order.thenComparing(m -> m.npc));
		return out;
	}

	/** The drop a monster's list row speaks for, and the share of players that wait is drier than. */
	@AllArgsConstructor
	final class Standing
	{
		final Drop drop;
		final double drierThan;
	}

	/**
	 * How dry a monster is right now, and on which drop; null with no rated drop.
	 *
	 * <p>A pinned drop is judged on its own wait: the reader chose it before looking. Otherwise the
	 * row speaks for the driest drop, and the driest of several is not judged alone. With six drops
	 * watched, one of them being drier than 83% of players is what most players see, and a chip
	 * that says "Dry" for it says nothing. So the worst wait {@code q} is weighed as the share of
	 * players none of whose {@code m} drops would be that dry: {@code q^m}.
	 *
	 * <p>A drop counts towards {@code m} only where the kills it was watched for could have carried
	 * it that far. An abyssal dagger at 1 in 32,000 cannot be dry after a thousand kills, so it
	 * does not dilute the whip's wait; four crystals at one rate dilute each other.
	 *
	 * <p>Any unique, where there is one, is judged on its own wait, as a pinned drop is: it too is a
	 * row chosen by rule before the wait is read, and the card and Home lead with it. The drier of it
	 * and the pieces speaks, and it is not one more piece in their {@code m}: Barrows' 24 pieces at one
	 * rate can never earn the chip alone, and a Nex log dry on its vambraces would lose its chip. A
	 * raid's comes as a row of its table rather than added up, and is judged the same way.
	 */
	@Nullable
	Standing standing(Monster monster, @Nullable String[] pin)
	{
		Drop worst = null;
		double q = -1;
		var any = anyUnique(monster);
		for (var drop : monster.drops)
		{
			if (drop.oneIn == null)
			{
				continue;
			}
			double wait = within(drop.rate(), drop.sinceKills());
			if (pin != null && monster.npc.equalsIgnoreCase(pin[0]) && drop.item.equalsIgnoreCase(pin[1]))
			{
				return new Standing(drop, wait);
			}
			if (ANY.equals(drop.item))
			{
				any = drop;
			}
			else if (wait > q)
			{
				worst = drop;
				q = wait;
			}
		}
		int could = 0;
		for (var drop : monster.drops)
		{
			if (drop.oneIn != null && !ANY.equals(drop.item) && within(drop.rate(), drop.watchedKills()) >= q)
			{
				could++;
			}
		}
		double pieces = worst == null ? -1 : Math.pow(q, Math.max(1, could));
		double wait = any == null ? -1 : within(any.rate(), any.sinceKills());
		return wait > pieces ? new Standing(any, wait) : worst == null ? null : new Standing(worst, pieces);
	}

	/** Raids have a separate weighted Any unique row. Picture its named rewards without adding up their odds again. */
	boolean uniquePicture(Monster monster, Drop drop)
	{
		return "raid".equals(monster.unit) ? drop.oneIn != null && !ANY.equals(drop.item) : adds(drop);
	}

	/** The drop whose picture stands for a row: itself, or for Any unique the commonest it adds up. */
	Drop pictured(Monster monster, Drop drop)
	{
		for (var piece : monster.drops)
		{
			if (ANY.equals(drop.item) && uniquePicture(monster, piece))
			{
				return piece;
			}
		}
		return drop;
	}

	/** {@link #standing} as a number to sort by; 0 with no rated drop. */
	double driest(Monster monster, @Nullable String[] pin)
	{
		var standing = standing(monster, pin);
		return standing == null ? 0 : standing.drierThan;
	}

	/**
	 * The list chip's words, which say "now" where the card's chips do not: the website's
	 * {@code NOW_WORD}. The card's chips are overall luck and the list's is the current wait, in the
	 * same colours, so four whips in a thousand kills read "Lucky" on the card and, 700 kills into
	 * the next, "Dry" on the list: both true, and with the difference only in a tooltip, the two
	 * looked to disagree. Null where {@link #dryNow} draws no chip.
	 */
	@Nullable
	String nowWord(Luck luck)
	{
		return luck == Luck.VERY_DRY ? "Very dry now" : luck == Luck.DRY ? "Dry now" : null;
	}

	/** The list row's chip, worded by {@link #nowWord}: dry or very dry when the monster's standing earns it. */
	Luck dryNow(@Nullable Standing standing)
	{
		int shown = standing == null ? 0 : shown(standing.drierThan);
		return shown >= VERY ? Luck.VERY_DRY : shown >= NOTABLE ? Luck.DRY : Luck.NONE;
	}

	/**
	 * Which drop a row's chip is about, for its tooltip: "Primordial crystal: 2,600 kills since the
	 * last", or chests and runs where those are what the monster counts, as the card says.
	 */
	String standingNote(Standing standing, Monster monster)
	{
		Drop drop = standing.drop;
		return drop.item + ": " + units(monster, drop.sinceLast) + (drop.obtained > 0 ? " since the last" : " without one");
	}

	/** "1 kill", "12 chests", "3 runs": a count of what the monster's tally counts. */
	String units(Monster monster, long n)
	{
		return count(n) + " " + (n == 1 ? monster.unit : plural(monster.unit));
	}

	String plural(String unit)
	{
		return "search".equals(unit) ? "searches" : unit + "s";
	}

	/** "1,024 kills · 2 h ago". */
	String listMeta(Monster monster, long now)
	{
		var kills = units(monster, monster.kills);
		return monster.lastKillMs > 0 ? kills + " · " + ago(now - monster.lastKillMs) : kills;
	}

	/** "just now", "12 min ago", "2 h ago", "yesterday", "3 days ago", "5 weeks ago", "4 months ago". */
	String ago(long ms)
	{
		long minutes = Math.max(0, ms) / 60_000L;
		if (minutes < 1)
		{
			return "just now";
		}
		if (minutes < 60)
		{
			return minutes + " min ago";
		}
		long hours = Math.round(minutes / 60.0);
		if (hours < 24)
		{
			return hours + " h ago";
		}
		long days = Math.round(minutes / 1440.0);
		if (days < 2)
		{
			return "yesterday";
		}
		if (days < 14)
		{
			return days + " days ago";
		}
		return days < 60 ? Math.round(days / 7.0) + " weeks ago" : Math.round(days / 30.0) + " months ago";
	}

	/**
	 * The chat line for a rated drop: "Abyssal whip after 780 kills — drier than 78% of players", or
	 * chests and runs where those are what the monster counts, as the card says.
	 *
	 * <p>Null for a drop with no rate: the game prints its own collection-log line for those, and a
	 * second line with no number in it would only repeat it.
	 *
	 * <p>The first one the log has seen says "recorded kills". Its wait runs from when watching
	 * began, and a player 2,000 kills dry before installing is not "luckier than 86% of players"
	 * for getting it 80 kills later; "recorded" says whose count the comparison is made on.
	 */
	@Nullable
	String chatLine(LootLog.Notable drop)
	{
		if (drop.oneIn == null || drop.wait <= 0)
		{
			return null;
		}
		return drop.item + " after " + count(drop.wait) + (drop.first ? " recorded " : " ") + (drop.wait == 1 ? drop.unit : plural(drop.unit))
			+ " — " + waitComparison(drop.waitKills(), drop.rate()) + ".";
	}
}
