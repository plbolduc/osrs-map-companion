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

import com.google.gson.*;
import com.google.gson.reflect.*;
import java.io.*;
import java.lang.reflect.Type;
import java.nio.charset.*;
import java.util.*;
import java.util.Deque;
import java.util.function.*;
import javax.annotation.*;
import javax.inject.*;
import lombok.*;
import lombok.experimental.*;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.*;
import net.runelite.client.config.*;
import net.runelite.client.events.*;
import net.runelite.client.game.*;
import static com.pbolduc.mapcompanion.CompanionSnapshot.Loot;
import static java.lang.Boolean.TRUE;
import static java.util.Collections.*;

/**
 * Kill counts and notable drops, kept on this machine.
 *
 * <p>The log lives in the player's RuneScape character/save profile and never needs the map — which is
 * deliberate. Drop luck is the one thing here that is worth installing a plugin for on its own,
 * so it is built to work with no pairing code set, and the map is a place it can also be read
 * rather than the place it lives.
 *
 * <h2>Which event, and why it matters</h2>
 *
 * <p>{@link ServerNpcLoot} rather than {@code NpcLootReceived}. Both exist and both are posted by
 * the core {@code LootManager}, but they come from different paths: the server-authoritative script
 * path posts this one, while the older event is raised from inferring loot off ground items.
 * RuneLite's own loot tracker subscribes to this one and not the other, which settles it — taking
 * both would risk counting a kill twice, and taking the older one alone would trust an inference
 * where an authoritative answer was available.
 *
 * <h2>What is remembered</h2>
 *
 * <p>Every monster that drops loot, with when it was last killed. Two kinds of drop beside it:
 *
 * <ul>
 * <li><b>Rated drops</b> — the bundled table's. Every one is watched from the moment it is in the
 * table, zero included, because a drought needs its zeroes; these are the drops the card can call
 * lucky or dry.</li>
 * <li><b>Other collection-log items</b>, from any monster, read from the game's own collection
 * vocabulary ({@link CollectionItemCatalog}). Only what has actually fallen is kept: there is no
 * table to say what else a monster could have dropped, and a row of zeroes nobody can price is not
 * information. Pets are left out — their arrival does not reliably come through this event.</li>
 * </ul>
 *
 * <p>The bound is {@link #MAX_MONSTERS}, which keeps a config store that syncs from growing with how
 * long somebody has played. Nobody grinds three hundred different monsters they still care about, but
 * anyone can pass that many, so a monster with no odds and nothing had makes room first; see
 * {@link #evictBeyondCap}.
 *
 * <p>Nothing is backfilled. These are observed loot kills: core does not emit ServerNpcLoot for
 * every zero-loot outcome, so this is not a lifetime game KC. New catalog entries and unreadable
 * histories start a new per-item observation window. The old unscoped V1 blob remains untouched;
 * attaching it to whichever character happens to log in first would repeat the identity bug.
 * Special worlds are paused because a normal-world denominator is not evidence for a boosted mode.
 *
 * <h2>Two threads, so every door is locked</h2>
 *
 * <p>Kills arrive on the client thread and the sidebar reads the same maps from Swing's, once a
 * second, for as long as the panel is open. That is an unsynchronised iteration racing a write —
 * rare, invisible in testing, and eventually a {@code ConcurrentModificationException} thrown inside
 * a repaint. Every method that touches {@link #tallies} is synchronized rather than the maps being
 * swapped for concurrent ones, because the compound operations here (count a kill, then note the
 * count against a drop) have to be atomic together, which a thread-safe map alone would not give.
 */
@Slf4j
@Singleton
@FieldDefaults(level = AccessLevel.PRIVATE)
public class LootLog
{
	/** Where the tallies live between sessions, in the plugin's own config group. */
	static final String STORE_KEY = "lootLogV2";
	/** The drop the player pinned, beside the log and scoped to the same character. */
	static final String PIN_KEY = "dropLuckPin";
	/** The relay's integer ceiling; never overflow into a negative or silently rejected count. */
	static final int MAX_COUNT = 10_000_000;
	/** See "What is remembered". */
	static final int MAX_MONSTERS = 300;
	/**
	 * How recent the last kill must be to be "what you are killing now".
	 *
	 * <p>Ten minutes rather than one, because a slow kill and a bank trip in the middle of a task
	 * are both still the task. Past it the card says "Last killed 12 min ago" instead, which is the
	 * same monster with an honest age rather than a claim about the present.
	 */
	static final long CURRENT_MS = 10 * 60_000L;

	private static final Type STORE_TYPE = new TypeToken<Map<String, LootTally>>()
	{
	} .getType();

	/**
	 * Which items are notable when the rate table has nothing to say.
	 *
	 * <p>An interface rather than the catalog itself so a test can say "these ids are collection
	 * items" without building the cache enums the catalog reads.
	 */
	interface NotableItems
	{
		/*
		 * Each answers as a vocabulary that knows nothing would, which is all NONE is; the catalog's
		 * own, of(), answers every one.
		 */

		/** False until the vocabulary is whole; a half-read catalog must not decide anything. */
		default boolean ready()
		{
			return false;
		}

		default boolean notable(int itemId)
		{
			return false;
		}

		default boolean pet(int itemId)
		{
			return false;
		}

		/** An item's id from its exact name, for a picture of a drop that has not fallen yet. */
		@Nullable
		default Integer idFor(String name)
		{
			return null;
		}

		NotableItems NONE = new NotableItems()
		{
		};

		static NotableItems of(CollectionItemCatalog catalog)
		{
			return new NotableItems()
			{
				@Override
				public boolean ready()
				{
					return catalog.isComplete();
				}

				@Override
				public boolean notable(int itemId)
				{
					return catalog.contains(itemId);
				}

				@Override
				public boolean pet(int itemId)
				{
					return catalog.isPet(itemId);
				}

				@Override
				public Integer idFor(String name)
				{
					return catalog.isComplete() ? catalog.findItemId(name) : null;
				}
			};
		}
	}

	final Client client;
	final ConfigStore store;
	final Gson gson;
	final NotableItems notables;
	LongSupplier clock = System::currentTimeMillis;

	/**
	 * Monster name (lower case) to the drop names worth remembering for it.
	 *
	 * <p>Indexed by the name the game prints on a kill, not the wiki page title. The map's
	 * generator strips a trailing {@code (…)} disambiguator so {@code Skeleton (Melzar's Maze)}
	 * and {@code Skeleton (mage)} become {@code Skeleton}, which is what
	 * {@code getComposition().getName()} returns. A wiki variant whose rate disagrees with the
	 * others is absent by design — averaging two denominators would invent a dryness figure
	 * that is true of neither site.
	 */
	final Map<String, List<Rate>> tracked = new HashMap<>();
	/**
	 * Per in-game name whose rows are priced by version, each combat level's tally name. A name
	 * here is counted only at a level it lists: the quest's fight, at a third level, is not priced.
	 */
	final Map<String, Map<Integer, String>> versions = new HashMap<>();

	/** Monster name as the game spells it, to what we have seen. Insertion ordered for the panel. */
	Map<String, LootTally> tallies = new LinkedHashMap<>();
	/** A failed final write belongs to its original character, even after another one logs in. */
	final Map<String, Map<String, LootTally>> pending = new HashMap<>();
	boolean unreadable;
	String damaged, notice;
	long noticeUntil;

	private boolean refused(String message)
	{
		notice = message;
		noticeUntil = System.currentTimeMillis() + 10_000L;
		return false;
	}

	synchronized String warning()
	{
		return unreadable ? Words.of("luck.unreadable")
			: !pending.isEmpty() ? Words.of("luck.unsaved")
			: System.currentTimeMillis() < noticeUntil ? notice : null;
	}

	boolean loaded;
	String loadedScope;

	/**
	 * At most one full write of the log in this window. The log is up to {@link #MAX_MONSTERS}
	 * tallies of JSON in RuneScape-profile config, which RuneLite syncs and announces to every
	 * plugin's ConfigChanged; rewriting it on every kill meant several of those a tick when
	 * barraging or chinning. Kills inside the window are written by the next due kill, the next
	 * tick past it ({@link #saveIfDue}), or a boundary that would otherwise lose them
	 * ({@link #flush} at shutdown, a reload, a change of character).
	 */
	static final long SAVE_INTERVAL_MS = 30_000L;

	/**
	 * Reads a character's key in the separate Drop Luck plugin's settings, where it keeps the same log in
	 * the same format; see {@link #read}. It can only read: another plugin's settings are never written.
	 */
	BinaryOperator<String> dropLuck;
	/** Set for a character once that plugin's log has been looked for. */
	static final String LOOKED_KEY = "dropLuckLooked";
	/** A log was just copied from it, until the plugin has said so. */
	boolean copied;

	/** Tallies changed since the last write, for {@link #loadedScope}. */
	boolean unsaved;
	long savedAtMs, retryAt;
	/** Which monsters count towards the slayer task; see {@link TaskKills}. */
	final TaskKills tasks = new TaskKills();
	/** Where the last diary reading is kept for the character; see {@link #kourendEasy}. */
	static final String KOUREND_EASY_KEY = "dropLuckKourendEasy";

	/** One row of the bundled table. Gson fills these by field name. */
	static class Rate
	{
		String npc, item;
		/** Per kill. A table rolled twice is already folded in by the map's generator. */
		double oneIn;
		/** A better rate under a condition, or null; see {@link #condition}. */
		Boost boost;
		/**
		 * A set that falls a piece at a time — the brimstone ring, the noxious halberd — or null.
		 * {@code item} is then the set's name, and any of these pieces counts as one drop of it:
		 * no piece is its own chance, but "the next piece" is one constant chance a kill.
		 */
		List<String> pieces;
		/**
		 * A pet: never in the loot, so counted from the game's own chat line against the kill it came
		 * with ({@link #onPetMessage}).
		 */
		Boolean pet;
		/**
		 * A unique, which "Any unique" adds up: a row a reviewed model names, or one its wiki page lists
		 * under its own Unique(s) table. Never a pet or a tertiary.
		 */
		Boolean unique;
		/**
		 * Which kills count for this row, where not every one alone does. {@code "solo"}: only kills no
		 * other player hit. {@code "shared"}: a kill others hit too counts as the player's share of one,
		 * their damage over everyone's — the boss hands its drop out weighted by damage.
		 */
		String kills;
		/**
		 * The MVP's bonus the row's rate already holds, or null. Nex's uniques are priced for a player
		 * alone, who is always her MVP; a shared kill the player was not MVP of is worth its share
		 * divided by this.
		 */
		Double mvp;
		/**
		 * Other monsters whose damage counts towards this one's share: Nex's minions and reavers, the
		 * other Royal Titan. All of them and the row's own monster are one fight.
		 */
		List<String> fight;
		/**
		 * {@code "contract"}: a kill after a Yama contract left the inventory is not counted. A contract
		 * fight hands out a unique as its guaranteed reward, which is no drop at the listed rate.
		 */
		String unless;
		/** {@code "all-brothers"}: the Barrows chest, counted only when all six brothers died first. */
		String needs;
		/**
		 * The Doom of Mokhaiotl's chance at each delve from the second, null where the item does not
		 * drop yet; the row's own rate is the last. A claimed run is worth every delve it rolled.
		 */
		List<Double> delves;
		/** {@code "outside-instances"}: a name an instanced monster shares, whose kills there are not counted. */
		String where;
		/**
		 * The combat level of the version these odds are for, or null. One name and NPC id can be
		 * several fights — an ordinary and an awakened Vardorvis — and only the level tells them apart,
		 * so a kill of that name counts under the row's {@code npc} at its level and nowhere else.
		 */
		Integer level;
		/** The NPC's name in the game, where {@code npc} is one version of it; null where it is the name. */
		String game;
		/** Alias from the loot event and the unit used for a chest, search or raid. */
		String loot, unit;
		/**
		 * Where {@code npc} names a fight rather than an NPC, the monsters a kill of it is: "Royal Titans"
		 * is Branda and Eldric, either of whom is looted, and Bran is rolled once a fight.
		 */
		List<String> from;
	}

	/** The same name for a loot event, an old save, a pinned drop and the task counter. */
	private String lootName(String name)
	{
		return lootOf.getOrDefault(key(name), name);
	}

	/** A level-specific version may be absent, for instance the quest fight. */
	@Nullable
	private String versionOf(String game, NPCComposition npc)
	{
		var byLevel = versions.get(key(game));
		return byLevel == null ? game : byLevel.get(npc.getCombatLevel());
	}

	/** Whether any of a monster's rows says its kills count only under {@code value}. */
	private static boolean anyRow(List<Rate> watched, Function<Rate, String> field, String value)
	{
		return watched.stream().anyMatch(rate -> value.equals(field.apply(rate)));
	}

	/**
	 * How long a fight's damage is kept without a hit landing: a minute of ticks. Anyone's hit keeps
	 * it, the player's own included, so another player's damage stays in the fight it landed in
	 * however long the player fights on alone; only a minute with no hit at all starts a new fight.
	 */
	static final int SHARED_TICKS = 100;
	/**
	 * Per monster name — a boss's minions under the boss's — the fight going on: the player's
	 * damage, everyone else's, and the tick the last hit landed.
	 */
	final Map<String, long[]> fights = new HashMap<>();
	/** Per minion name, the boss whose share its damage counts towards; see {@link Rate#fight}. */
	final Map<String, String> fightOf = new HashMap<>();
	/** Per monster name, the fight a kill of it is also a kill of: a Royal Titan's "Royal Titans"; see {@link Rate#from}. */
	final Map<String, String> wholeOf = new HashMap<>(), lootOf = new HashMap<>();
	/** The tick the game last said the player was the MVP of a fight. */
	@Nullable
	Integer mvpAt;

	/**
	 * A hitsplat on a monster: whose it was and how much. The player's own and other players' hits
	 * are kept per fight, which is all a share is; a hit from neither (a poison, a thrall) is not.
	 */
	public synchronized void onHitsplat(@Nullable String npc, boolean mine, boolean others, int amount, int tick)
	{
		if (npc == null || (!mine && !others) || amount < 0)
		{
			return;
		}
		/* A stale fight is a new one; stale ones go as one starts, so the map holds a minute's at most. */
		fights.values().removeIf(f -> tick - f[2] > SHARED_TICKS);
		var fight = fights.computeIfAbsent(fightOf.getOrDefault(key(npc), key(npc)), k -> new long[3]);
		fight[mine ? 0 : 1] += amount;
		fight[2] = tick;
	}

	/**
	 * The game's "You were the MVP for this fight." The line and the loot come within a tick or two
	 * of each other in either order, so it is kept for the kill to come and, if the kill came first,
	 * credited to it.
	 */
	public synchronized void onMvpMessage(int tick)
	{
		LootTally tally = lastShared == null || tick - lastSharedTick > 2 ? null : tallies.get(lastShared);
		mvpAt = tally == null ? tick : null;
		if (tally != null)
		{
			lastSharedCredit.forEach((item, credit) ->
			{
				var now = tally.weighted.get(item);
				now[1] += credit;
				/*
				 * A baseline taken on that kill — the hilt fell on it — is behind the credit too, or the
				 * drop's wait would start with a share and no kill to hold it. A baseline holds as many
				 * shared kills as the counter only where it was taken since that kill, which was shared.
				 */
				for (var base : new double[][] {tally.sharedAtLast.get(item), tally.sharedAtStart.get(item)})
				{
					if (base != null && base[0] == now[0])
					{
						base[1] += credit;
					}
				}
			});
			lastShared = null;
			unsaved = true;
		}
	}

	/** Yama's contracts in the inventory at the last look, and whether one has gone since. */
	@Nullable
	Integer contracts;
	boolean contractSpent;

	/**
	 * The inventory, for Yama's contracts: one leaving it is spent on the next fight, which is then not
	 * counted. A contract banked or dropped skips one ordinary kill too, which errs the safe way.
	 */
	public synchronized void onInventory(@Nullable Item[] items)
	{
		int count = 0;
		for (var item : items == null ? new Item[0] : items)
		{
			var name = item.getId() > 0 ? itemName(item.getId()) : null;
			count += name != null && name.startsWith("Contract of ") ? item.getQuantity() : 0;
		}
		contractSpent |= contracts != null && count < contracts;
		contracts = count;
	}

	/** The last shared kill the player was not yet named MVP of, and what naming them would add. */
	@Nullable
	String lastShared;
	int lastSharedTick;
	Map<String, Double> lastSharedCredit = new HashMap<>();

	/**
	 * The kills a pet message may belong to: this tick's and the last's, oldest first. A chinchompa
	 * kills Kree'arra and a Flight Kilisa on one tick, in either order, so the message goes to the
	 * latest kill with a pet row rather than the latest kill. One the log saw and did not count is
	 * here too, counting no pet, so its pet is not handed to the kill beside it.
	 */
	final Deque<RecentKill> recentKills = new ArrayDeque<>();
	/** A pet message that came before its kill's loot, waiting a tick for it. */
	@Nullable
	Integer petPendingAt;

	@AllArgsConstructor
	private static final class RecentKill
	{
		final String npc;
		final int tick;
		final boolean petRow;
		/** The pet rows this kill counted towards, which a pet on it is counted under. */
		final Set<String> counts;
		boolean petted;
	}

	/**
	 * The game says a pet arrived: "You have a funny feeling like you're being followed.", or that
	 * one would have. Counted against the kill it came with, which is the one this tick or the last,
	 * or — where the message comes first — the next within a tick. A pet nobody killed for (a
	 * skilling pet) finds no kill and counts nothing.
	 */
	public synchronized List<Notable> onPetMessage(int tick)
	{
		recentKills.removeIf(kill -> tick - kill.tick > 1);
		for (var it = recentKills.descendingIterator(); it.hasNext();)
		{
			var kill = it.next();
			if (kill.petRow && !kill.petted)
			{
				kill.petted = true;
				return pet(kill);
			}
		}
		petPendingAt = tick;
		return emptyList();
	}

	/** A kill seen, counted or not, which a pet message waiting for its kill can now take. */
	private List<Notable> noteKill(String npc, List<Rate> watched, Set<String> counts, int tick)
	{
		var kill = new RecentKill(npc, tick, watched.stream().anyMatch(rate -> TRUE.equals(rate.pet)), counts, false);
		recentKills.removeIf(old -> tick - old.tick > 1);
		recentKills.add(kill);
		if (!kill.petRow || petPendingAt == null || tick - petPendingAt > 1)
		{
			return emptyList();
		}
		petPendingAt = null;
		kill.petted = true;
		return pet(kill);
	}

	private List<Notable> pet(RecentKill kill)
	{
		var tally = tallies.get(kill.npc);
		if (tally == null)
		{
			return emptyList();
		}
		for (var rate : rates(kill.npc))
		{
			if (TRUE.equals(rate.pet) && kill.counts.contains(rate.item))
			{
				var pet = tally.rated(kill.npc, rate, null, unit(rates(kill.npc)));
				unsaved = true;
				saveIfDue();
				return Collections.singletonList(pet);
			}
		}
		return emptyList();
	}

	/** Gson fills this from the table's {@code boost: { when, oneIn }}. */
	static class Boost
	{
		String when;
		double oneIn;
	}

	/** On a slayer task: the plugin learns which monsters count from the task's own counter. */
	static final String SLAYER_TASK = "slayer-task";
	/** With the easy Kourend &amp; Kebos diary done, read from the game at the kill. */
	static final String KOUREND_EASY_DIARY = "kourend-easy-diary";

	private static class RateFile
	{
		List<Rate> rates;
	}

	@Inject
	private LootLog(Client client, ConfigManager configManager, Gson gson, CollectionItemCatalog catalog)
	{
		this(client, ConfigStore.forRuneScapeProfile(configManager), gson, NotableItems.of(catalog));
		dropLuck = (scope, key) -> configManager.getConfiguration("mapdropluck", scope, key);
	}

	/**
	 * The same object, keeping its own state somewhere a test or the integration harness can hold
	 * — see {@link ConfigStore}. Package-private, because a seam is not an API. With
	 * {@link NotableItems#NONE} for a vocabulary it watches the rated drops only, which is what every
	 * test written before the vocabulary existed is about.
	 */
	LootLog(Client client, ConfigStore store, Gson gson, NotableItems notables)
	{
		this.client = client;
		this.store = store;
		this.gson = gson;
		this.notables = notables;
		loadRates();
	}

	/** For tests that need "ten minutes ago" without waiting ten minutes. */
	void clock(LongSupplier clock)
	{
		this.clock = clock;
	}

	/**
	 * Read the bundled table.
	 *
	 * <p>Guarded end to end. A plugin that throws while loading a resource fails to start at all,
	 * and the honest degradation for a missing table is a plugin that tracks nothing rather than one
	 * that does not run.
	 */
	private void loadRates()
	{
		try
			(var in = getClass().getResourceAsStream("/unique-rates.json"))
		{
			if (in == null)
			{
				log.warn("no bundled drop rates; drop luck will have no odds");
				return;
			}
			var file = gson.fromJson(
								new InputStreamReader(in, StandardCharsets.UTF_8), RateFile.class);
			if (file == null || file.rates == null)
			{
				return;
			}
			for (var rate : file.rates)
			{
				if (rate == null || rate.npc == null || rate.item == null || !Double.isFinite(rate.oneIn) || rate.oneIn < 1)
				{
					continue;
				}
				tracked.computeIfAbsent(key(rate.npc), k -> new ArrayList<>()).add(rate);
				/* One fight for the row's monster and every name in its fight, kept under the first of them by name. */
				var pool = new ArrayList<String>(rate.fight == null ? Collections.<String>emptyList() : rate.fight);
				pool.add(rate.npc);
				String at = pool.stream().map(LootLog::key).sorted().findFirst().orElse(key(rate.npc));
				pool.forEach(member -> fightOf.put(key(member), at));
				if (rate.loot != null)
				{
					lootOf.put(key(rate.loot), rate.npc);
				}
				if (rate.from != null)
				{
					rate.from.forEach(member -> wholeOf.put(key(member), rate.npc));
				}
				if (rate.level != null)
				{
					versions.computeIfAbsent(key(rate.game != null ? rate.game : rate.npc), k -> new HashMap<>())
						.put(rate.level, rate.npc);
				}
			}
		}
		catch (IOException | RuntimeException e)
		{
			log.warn("could not read the bundled drop rates", e);
		}
	}

	/**
	 * One notable drop, as it fell: what it was, off what, and how many.
	 *
	 * <p>Returned rather than kept, because the two things done with a drop are different jobs. The
	 * tally is an observed total that lives on this machine and answers "how lucky am I"; an
	 * announcement is a thing that happened at a moment and is worth telling a group about once —
	 * see {@link MilestoneOutbox}. This class owns the first and knows nothing about the second.
	 */
	@AllArgsConstructor(access = AccessLevel.PACKAGE)
	@FieldDefaults(level = AccessLevel.PUBLIC, makeFinal = true)
	public static final class Notable
	{
		String npc, item;
		int itemId, quantity;
		/** The rate, or null for a collection item the table cannot price. */
		@Nullable
		Double oneIn;
		/**
		 * Kills this one took, counting the kill that dropped it: from the previous one, or from when
		 * watching began. Only meaningful with a rate; it is what the chat line compares.
		 */
		int wait;
		/** How many of {@link #wait} were boosted — on a task, with the diary — priced at {@link #boostOneIn}. */
		int waitBoosted;
		@Nullable
		Double boostOneIn;
		@Nullable
		String boostLabel;
		/**
		 * True where {@link #wait} runs from when watching began rather than from a previous drop. The
		 * kills before that were never seen, so the wait is the least it can have been.
		 */
		boolean first;
		/** How many of {@link #wait} were shared with other players, and the player's share of them. */
		int waitShared;
		double waitShare;
		/** What {@link #wait} counts, as {@link Monster#unit} does: "kill", "chest" or "run". */
		String unit;

		/** The rate this drop is priced by, or null with none. */
		@Nullable
		DropOdds.Rate rate()
		{
			return oneIn == null ? null : new DropOdds.Rate(oneIn, boostOneIn, boostLabel);
		}

		/** {@link #wait}, split by how each kill was priced. */
		DropOdds.Kills waitKills()
		{
			return new DropOdds.Kills(wait - waitBoosted - waitShared, waitBoosted, waitShared, waitShare);
		}
	}

	/**
	 * Record one kill, and say which notable drops it produced.
	 *
	 * <p>Called from the plugin rather than subscribed here: RuneLite registers the plugin object
	 * on the event bus and nothing else, so an @Subscribe on an injected singleton is a method that
	 * compiles, reads correctly, and never runs. Keeping every subscription in one file is what makes
	 * that impossible to get wrong twice.
	 *
	 * @param kourendEasy whether the easy Kourend &amp; Kebos diary is done — null where it could not
	 *     be read, which restarts the window of every drop that diary boosts rather than guessing
	 * @return the notable drops from this kill, oldest caller's problem what to do with them. Empty
	 *     for the overwhelmingly common case of a kill that dropped nothing worth naming.
	 */
	public synchronized List<Notable> record(ServerNpcLoot event, @Nullable Boolean kourendEasy)
	{
		if (!onOrdinaryWorld() || store.scopeKey() == null || event == null
			|| event.getComposition() == null || event.getItems() == null)
		{
			return emptyList();
		}
		var items = event.getItems();
		var game = event.getComposition().getName();
		if (Words.blank(game) || "null".equalsIgnoreCase(game.trim()))
		{
			return emptyList();
		}
		ensureLoaded();
		int tick = client.getTickCount();
		var source = lootName(game);
		tasks.onKill(source, tick);
		/* The fight ends with the kill, counted or not: a duo's damage must not carry into the next one. */
		var gameKey = key(game);
		var fight = fights.remove(fightOf.getOrDefault(gameKey, gameKey));
		var othersHit = fight != null && fight[1] > 0 && tick - fight[2] <= SHARED_TICKS;
		var mvp = mvpAt != null && tick - mvpAt <= 2;
		mvpAt = null;
		/*
		 * A fight's row — Bran, rolled once a Royal Titans fight at whichever titan was looted — counts
		 * the fight, its loot the titan's. "Take pages" still rolls the pet, so a receipt with a page
		 * counts; one with nothing but a clue may be a "Sacrifice", the pet at twice its rate, and counts
		 * nothing, nor does a fight others hit, the pet's rate not following damage. See Rate#from.
		 */
		var whole = wholeOf.get(gameKey);
		var notable = new ArrayList<Notable>(whole == null ? emptyList() : othersHit || lootForfeited(whole, items)
			? noteKill(whole, tracked.get(key(whole)), emptySet(), tick)
			: countKill(whole, tracked.get(key(whole)), emptyList(), rate -> 1, null, tick));
		if (lootForfeited(game, items))
		{
			return with(notable, noteKill(game, rates(game), emptySet(), tick));
		}
		var name = versionOf(source, event.getComposition());
		if (name == null)
		{
			/* A version of this monster the table does not price, such as the quest's fight. */
			return notable;
		}
		var watched = rates(name);
		/* Count runs, searches and raids at the reward, never again at the NPC. */
		if (watched.stream().anyMatch(rate -> rate.delves != null || rate.unit != null))
		{
			return with(notable, noteKill(name, watched, emptySet(), tick));
		}
		if (anyRow(watched, row -> row.unless, "contract") && contractSpent)
		{
			/* The fight a contract was spent on: its reward was guaranteed, so the kill is not counted. */
			contractSpent = false;
			return with(notable, noteKill(name, watched, emptySet(), tick));
		}
		boolean sharedRows = anyRow(watched, row -> row.kills, "shared");
		if (othersHit && !sharedRows && anyRow(watched, row -> row.kills, "solo"))
		{
			/* Shared by damage, on a boss whose odds are a player's alone: not counted at all. */
			return with(notable, noteKill(name, watched, emptySet(), tick));
		}
		/*
		 * Shared by damage, on a boss that hands its drops out by it: the player's share of a kill.
		 * A fight with none of the player's hits seen has a share of nothing, as far as can be told:
		 * it adds a kill to the monster and none to its shared rows, and what fell on it is not
		 * counted for them, rather than a share guessed from the loot.
		 */
		double share = !othersHit || !sharedRows ? 1 : (double) fight[0] / (fight[0] + fight[1]);
		if (anyRow(watched, row -> row.where, "outside-instances") && WorldTiles.isInstance(client))
		{
			/* The Chambers of Xeric's shaman shares the name and not the table. */
			return with(notable, noteKill(name, watched, emptySet(), tick));
		}
		/* A row counted alone takes nothing of a shared kill; an MVP row not the player's, its share over the bonus. */
		lastSharedCredit = new HashMap<>();
		lastShared = share < 1 && !mvp ? name : null;
		lastSharedTick = tick;
		return with(notable, countKill(name, watched, items, rate ->
		{
			double worth = share == 1 ? 1 : "solo".equals(rate.kills) ? 0 : rate.mvp != null && !mvp ? share / rate.mvp : share;
			if (worth != share && rate.mvp != null && share < 1 && !"solo".equals(rate.kills))
			{
				lastSharedCredit.put(rate.item, share - worth);
			}
			return worth;
		}, kourendEasy, tick));
	}

	/** The fight's notables, then the kill's own: the list a receipt says. */
	private static List<Notable> with(List<Notable> fight, List<Notable> own)
	{
		fight.addAll(own);
		return fight;
	}

	/**
	 * A reward event the table prices: the Barrows chest, counted only with all six brothers dead;
	 * the Doom of Mokhaiotl's claimed run, worth every delve it rolled.
	 *
	 * @param level the delve the Doom's run was claimed at, or null for any other event
	 */
	public synchronized List<Notable> recordEvent(@Nullable String name, @Nullable Collection<ItemStack> items,
		@Nullable Integer level, boolean allBrothers)
	{
		var watched = name == null ? null : tracked.get(key(name));
		if (watched == null || items == null || !onOrdinaryWorld() || store.scopeKey() == null
			|| (anyRow(watched, row -> row.needs, "all-brothers") && !allBrothers))
		{
			return emptyList();
		}
		ensureLoaded();
		for (var rate : watched)
		{
			if (rate.delves != null && (level == null || level < 2))
			{
				return emptyList();
			}
		}
		return countKill(name, watched, items, rate -> rate.delves == null ? 1 : delveWorth(rate.delves, level), null,
			client.getTickCount());
	}

	/**
	 * Searches of a reward pool, each one roll at the table's rate per search: Tempoross's pool, the
	 * Wintertodt cart. A Big-search is five in one receipt, which the game's own counter of rewards
	 * left tells apart ({@link RewardReaders}); its loot comes with the last of them.
	 *
	 * @param searches how many searches the receipt covers, at least one
	 */
	public synchronized List<Notable> recordSearches(String name, Collection<ItemStack> items, int searches)
	{
		var watched = tracked.get(key(name));
		if (watched == null || items == null || searches < 1 || !anyRow(watched, row -> row.unit, "search")
			|| !onOrdinaryWorld() || store.scopeKey() == null)
		{
			return emptyList();
		}
		ensureLoaded();
		int tick = client.getTickCount();
		for (int search = 1; search < Math.min(searches, MAX_SEARCHES); search++)
		{
			countKill(name, watched, emptyList(), rate -> 1, null, tick);
		}
		return countKill(name, watched, items, rate -> 1, null, tick);
	}

	/** The most searches one receipt is taken for: a Big-search is five, and a counter that leapt is not a receipt. */
	static final int MAX_SEARCHES = 5;

	/**
	 * One raid, each row worth what this raid's chance at it was in reference raids — see
	 * {@link RaidOdds#worth}. A chance of nothing, an item the raid could not give, is not counted for it.
	 *
	 * @param chance this raid's chance at a row's item, for the player; "Any unique" for any of them
	 */
	public synchronized List<Notable> recordRaid(String name, Collection<ItemStack> items,
		ToDoubleFunction<String> chance)
	{
		var watched = tracked.get(key(name));
		if (watched == null || items == null || !anyRow(watched, row -> row.unit, "raid")
			|| !onOrdinaryWorld() || store.scopeKey() == null)
		{
			return emptyList();
		}
		ensureLoaded();
		var drops = countKill(name, watched, items, rate -> RaidOdds.worth(chance.applyAsDouble(rate.item), rate.oneIn), null,
			client.getTickCount());
		/* A unique is counted twice, as itself and as any unique, and said once, as itself. */
		if (drops.stream().anyMatch(drop -> drop.oneIn != null && !DropLuckView.ANY.equals(drop.item)))
		{
			drops.removeIf(drop -> DropLuckView.ANY.equals(drop.item));
		}
		return drops;
	}

	/**
	 * A raid or a search seen without what pricing it needs — its points, how many searches — noted,
	 * so a pet line has its kill, and not counted, as a shared kill of a boss priced for a player alone
	 * is not.
	 */
	public synchronized List<Notable> noteEvent(String name)
	{
		var watched = tracked.get(key(name));
		return watched == null ? emptyList() : noteKill(name, watched, emptySet(), client.getTickCount());
	}

	/**
	 * A run claimed at {@code level}, in kills at the row's rate: each delve from the second rolls
	 * once, at that delve's chance, and every delve past the last listed at the last's. Exact for the
	 * share still waiting, which is the product of each delve's miss.
	 */
	static double delveWorth(List<Double> delves, int level)
	{
		double last = delves.get(delves.size() - 1);
		double worth = 0;
		for (int delve = 2; delve <= level; delve++)
		{
			Double oneIn = delve - 2 < delves.size() ? delves.get(delve - 2) : Double.valueOf(last);
			worth += oneIn == null ? 0 : Math.log1p(-1 / oneIn) / Math.log1p(-1 / last);
		}
		return worth;
	}

	/** One kill or reward of {@code name}, each rated row worth {@code worth} kills of it. */
	private List<Notable> countKill(String name, List<Rate> watched, Collection<ItemStack> items,
		ToDoubleFunction<Rate> worth, @Nullable Boolean kourendEasy, int tick)
	{
		/* Never start an empty replacement for a save we haven't read. */
		if (unreadable || loadedScope == null)
		{
			return emptyList();
		}
		var tally = tallies.get(name);
		if (tally == null)
		{
			tally = new LootTally().initialize();
			tallies.put(name, tally);
			evictBeyondCap(name);
		}
		tally.ensureTracked(watched);
		if (tally.kills >= MAX_COUNT)
		{
			return emptyList();
		}
		tally.kills++;
		tally.lastKillMs = clock.getAsLong();
		var pets = new HashSet<String>();
		var uncounted = new HashSet<String>();
		for (var rate : watched)
		{
			double w = worth.applyAsDouble(rate);
			if (w == 0)
			{
				uncounted.add(rate.item);
			}
			else if (TRUE.equals(rate.pet))
			{
				pets.add(rate.item);
			}
			if (w != 1)
			{
				var counted = tally.weighted.computeIfAbsent(rate.item, k -> new double[2]);
				counted[0]++;
				counted[1] += w;
			}
		}
		kourendEasy = kourendEasy(kourendEasy);
		/*
		 * Which rate priced this kill, per condition its drops are boosted under. Counted before the
		 * drops so a drop on this kill takes this kill's count as its baseline, the same way
		 * killsAtLast takes this kill's number. A condition nobody could read restarts the drops it
		 * boosts: a wait that may or may not have been boosted has no price.
		 */
		for (var when : conditions(watched))
		{
			Boolean on = condition(when, name, kourendEasy, tick);
			if (on == null)
			{
				for (var rate : watched)
				{
					if (rate.boost != null && when.equals(rate.boost.when))
					{
						tally.restart(rate);
					}
				}
			}
			else if (on)
			{
				tally.boostedKills.merge(when, 1, Integer::sum);
			}
		}

		/* Resolve before applying known drops: an unknown stack cannot erase a known reset later
		 * in this same receipt merely because RuneLite supplied its item list in a different order. */
		var names = new HashMap<Integer, String>();
		var unreadable = false;
		for (var stack : items)
		{
			if (emptyStack(stack))
			{
				continue;
			}
			var item = itemName(stack.getId());
			names.put(stack.getId(), item);
			unreadable |= item == null;
		}
		if (unreadable)
		{
			/* A failed lookup may conceal a reset. Resume complete evidence from this receipt. */
			for (var rate : watched)
			{
				tally.restart(rate);
			}
		}
		/*
		 * A kill the collection vocabulary could not judge is a kill whose other drops nobody
		 * watched. The rows already kept stay — they are counts of what was seen, never the basis
		 * of a probability — but the window moves, so "since the last" cannot claim a kill that was
		 * never looked at.
		 */
		var judged = !unreadable && notables.ready();
		if (!judged)
		{
			tally.collectionSince = tally.kills;
		}
		var notable = new ArrayList<Notable>();
		/*
		 * A drop is a kill that dropped it, once — not the items in the stack. A dragon knife falls
		 * as 150, and counting those as 150 drops called one drop "very lucky"; the odds are per
		 * kill, so the count they are compared with is too. Two stacks of one item in one receipt
		 * (two rolls landing on it) are still one kill that dropped it.
		 */
		var counted = new HashSet<String>();
		for (var stack : items)
		{
			if (emptyStack(stack))
			{
				continue;
			}
			var item = names.get(stack.getId());
			if (item == null)
			{
				continue;
			}
			var rows = ratesFor(watched, item);
			if (!rows.isEmpty())
			{
				/*
				 * A kill worth nothing to a row is one the row did not count, and what fell on it is not
				 * counted either: a drop against no kills reads as the luckiest there is, and stays so.
				 */
				for (var rate : rows)
				{
					if (counted.add(rate.item) && !uncounted.contains(rate.item))
					{
						notable.add(tally.rated(name, rate, stack, unit(watched)));
					}
				}
			}
			else if (judged && notables.notable(stack.getId()) && !notables.pet(stack.getId()))
			{
				if (!counted.add(item))
				{
					continue;
				}
				tally.trackedSince.putIfAbsent(item, tally.collectionSince);
				int wait = tally.kills - tally.baseline(item);
				tally.count(item, stack);
				tally.collection.add(item);
				notable.add(new Notable(name, item, stack.getId(), stack.getQuantity(), null, wait, 0, null, null, false, 0, 0,
					unit(watched)));
			}
		}
		notable.addAll(noteKill(name, watched, pets, tick));
		unsaved = true;
		saveIfDue();
		return notable;
	}

	/** The row an item counts under: its own, or the set it is a piece of. */
	@Nullable
	static Rate rateFor(List<Rate> watched, String item)
	{
		/* The sidebar asks for every row on each refresh. Most have their own names. */
		for (var row : watched)
		{
			if (row.item.equalsIgnoreCase(item))
			{
				return row;
			}
		}
		var rows = ratesFor(watched, item);
		return rows.isEmpty() ? null : rows.get(0);
	}

	private static List<Rate> ratesFor(List<Rate> watched, String item)
	{
		List<Rate> rows = new ArrayList<>(2);
		for (Rate candidate : watched)
		{
			if (candidate.item.equalsIgnoreCase(item))
			{
				rows.add(0, candidate);
			}
			else if (candidate.pieces != null && candidate.pieces.stream().anyMatch(item::equalsIgnoreCase))
			{
				rows.add(candidate);
			}
		}
		return rows;
	}

	/**
	 * Monsters whose loot can be given up at the kill, and what still falls when it is, from
	 * loot-forfeits.txt. Araxxor's corpse is harvested for its loot or destroyed for a better chance at
	 * the pet; destroyed, it rolls none of the drops this log prices, and a kill counted then would be a
	 * kill nothing could have dropped on. The file says what each monster keeps.
	 */
	private static final Map<String, Set<String>> LOOT_FORFEITABLE = new HashMap<>();

	static
	{
		for (var line : Resources.lines("/loot-forfeits.txt"))
		{
			var row = line.split("\\|");
			LOOT_FORFEITABLE.put(row[0], new HashSet<>(Arrays.asList(row[1].split(","))));
		}
	}

	/**
	 * Whether this receipt is a kill whose loot was given up: nothing in it but what falls anyway.
	 * An item that cannot be read answers no, so a harvest is never mistaken for a destroy.
	 */
	private boolean lootForfeited(String npc, Collection<ItemStack> items)
	{
		var anyway = LOOT_FORFEITABLE.get(key(npc));
		if (anyway == null)
		{
			return false;
		}
		for (var stack : items)
		{
			if (emptyStack(stack))
			{
				continue;
			}
			var item = itemName(stack.getId());
			if (item == null || !anyway.contains(item.toLowerCase(Locale.ROOT).trim()))
			{
				return false;
			}
		}
		return true;
	}

	/** The distinct conditions this monster's drops are boosted under. */
	private static Set<String> conditions(List<Rate> watched)
	{
		var out = new LinkedHashSet<String>();
		for (var rate : watched)
		{
			if (rate.boost != null && rate.boost.when != null)
			{
				out.add(rate.boost.when);
			}
		}
		return out;
	}

	/**
	 * Whether a condition held on this kill; null where it cannot be known.
	 *
	 * <p>A condition this plugin does not know — a table newer than the plugin — is null too, so its
	 * drops restart rather than being priced at a rate that may never apply.
	 */
	@Nullable
	private Boolean condition(String when, String npc, @Nullable Boolean kourendEasy, int tick)
	{
		if (SLAYER_TASK.equals(when))
		{
			return tasks.onTaskAt(npc, tick);
		}
		return KOUREND_EASY_DIARY.equals(when) ? kourendEasy : null;
	}

	/** "on task", "with the diary": how a boosted rate is named beside the ordinary one. */
	@Nullable
	static String boostLabel(@Nullable String when)
	{
		if (SLAYER_TASK.equals(when))
		{
			return "on task";
		}
		return KOUREND_EASY_DIARY.equals(when) ? "with the diary" : null;
	}

	/**
	 * Over the cap, the least recently killed monster with nothing to lose goes, or the least recently
	 * killed of all where every one has something; of two last killed together, the one killed less.
	 * A rated drop keeps a row from zero, so a tally without rows holds no wait and nothing that fell.
	 * Never the one just added, and never the one the player pinned, which is the grind they told us
	 * they care about.
	 */
	private void evictBeyondCap(String keep)
	{
		if (tallies.size() <= MAX_MONSTERS)
		{
			return;
		}
		var pinnedNpc = pinnedNpc();
		tallies.entrySet().stream()
			.filter(e -> !e.getKey().equals(keep) && !e.getKey().equalsIgnoreCase(pinnedNpc))
			.min(Comparator.comparing((Map.Entry<String, LootTally> e) -> !e.getValue().obtained.isEmpty())
				.thenComparingLong(e -> e.getValue().lastKillMs)
				.thenComparingInt(e -> e.getValue().kills))
			.ifPresent(e -> tallies.remove(e.getKey()));
	}

	/**
	 * The item's name, or null.
	 *
	 * <p>Guarded because a composition lookup for an id the client has not cached can throw, and a
	 * plugin that throws inside an event callback takes more than itself down. The cost of a failure
	 * is one drop not recognised, which the counter survives.
	 */
	@Nullable
	private String itemName(int itemId)
	{
		try
		{
			var composition = client.getItemDefinition(itemId);
			return composition == null ? null : composition.getName();
		}
		catch (RuntimeException e)
		{
			return null;
		}
	}

	/**
	 * What goes on the wire, or null when there is nothing worth sending.
	 *
	 * @param pets whether pets go out: they ride on Notable drops and levels and Include pet rewards,
	 *     as the announcements do ({@link SharingSummary}), not on this log's own switch alone
	 */
	@Nullable
	public synchronized Loot snapshot(boolean pets)
	{
		if (!onOrdinaryWorld())
		{
			return null;
		}
		ensureLoaded();
		if (tallies.isEmpty())
		{
			return null;
		}
		var now = clock.getAsLong();
		Loot loot = new Loot();
		loot.npcs = new ArrayList<>();
		/*
		 * The pinned monster, then most recently killed first, then the rest by kills.
		 *
		 * The wire format caps this at forty monsters and thirty-two drops each, and the cap truncates —
		 * so the order here decides what survives it. Most-killed first kept a monster ground for a
		 * week last year above the one started this morning, which is the one the map's list is
		 * asked about; the pinned one survives either way, because the player said it matters.
		 */
		/* A hidden pet must not reappear in the pin or promote its monster above recent kills. */
		var pin = pin();
		if (!pets && pin != null)
		{
			var row = rateFor(rates(pin[0]), pin[1]);
			if (row != null && TRUE.equals(row.pet))
			{
				pin = null;
			}
		}
		for (var entry : ordered(pin == null ? null : pin[0]))
		{
			var tally = entry.getValue();
			var watched = rates(entry.getKey());
			/* For every monster, since it repairs the tally it is given; the row is what can be spared. */
			tally.ensureTracked(watched);
			/*
			 * One row past the cap and no more. The trimmer keeps the first forty in this order and
			 * says the list was cut when there are more, which one more row tells it as well as all
			 * of them would; a long log has hundreds.
			 */
			if (loot.npcs.size() > SnapshotTrimmer.MAX_LOOT_NPCS)
			{
				continue;
			}
			var npc = new CompanionSnapshot.Npc();
			npc.npc = entry.getKey();
			npc.kills = tally.kills;
			npc.lastKillMsAgo = tally.lastKillMs > 0 ? Math.max(0L, now - tally.lastKillMs) : null;
			/*
			 * A pet the player has not chosen to share stays here, and so does whether there was one:
			 * every monster's pet row is left out alike, had or not, and from the fingerprint too. The
			 * map knows the fingerprint of its rows less their pets as this, and reads the pet alone as
			 * not shared; every other row goes exactly as it would with pets shared, defaults and all.
			 */
			var sent = new ArrayList<Rate>(watched);
			sent.removeIf(rate -> !pets && TRUE.equals(rate.pet));
			npc.dropsComplete = true;
			npc.drops = new ArrayList<>();
			/* Sent even for no rated drops: a map whose table has some must learn this one had none. */
			npc.ratedKey = ratedKey(sent);
			for (var item : tally.dropOrder(watched, true))
			{
				int obtained = tally.obtained.getOrDefault(item, 0);
				Integer last = tally.killsAtLast.get(item);
				Integer since = tally.trackedSince.get(item);
				var rated = rateFor(watched, item);
				if (rated != null && !sent.contains(rated))
				{
					continue;
				}
				Integer boostedSinceLast = rated == null || rated.boost == null ? null
					: tally.boosted(rated) - tally.boostedAtLast.getOrDefault(item, 0);
				Integer boostedWatched = rated == null || rated.boost == null ? null
					: tally.boosted(rated) - tally.boostedAtStart.getOrDefault(item, 0);
				var sharedSinceLast = tally.sharedSince(rated, tally.sharedAtLast.get(item));
				var sharedWatched = tally.sharedSince(rated, tally.sharedAtStart.get(item));
				/**
				 * "Never dropped, watched from the first kill" is the default this monster's rates
				 * already imply, and it is most of the rows. Sending it cost more than the whole
				 * snapshot is allowed: the forty rate-heaviest monsters in the bundled table came to
				 * 16,456 bytes of loot against a 15,872-byte budget for everything, so the readers who
				 * used this feature most were the ones permanently told part of their log was missing.
				 *
				 * <p>{@code dropsComplete} is what makes leaving it out safe: it already says nothing
				 * was lost on the way, which turns an absent row into the default rather than an
				 * unknown. Where it is false the map abstains, exactly as it did before any of this
				 * travelled. A baseline other than zero is a real fact about when tracking began, and
				 * always travels.
				 */
				if (obtained == 0 && last == null && since != null && since == 0
					&& (boostedWatched == null || boostedWatched == 0) && sharedWatched[0] == 0)
				{
					continue;
				}
				var d = new CompanionSnapshot.Drop();
				d.collection = rated == null;
				d.item = item;
				d.obtained = obtained;
				d.killsAtLast = last;
				d.trackedSinceKill = since;
				d.boostedSinceLast = boostedSinceLast;
				d.boostedWatched = boostedWatched;
				/* Only where there were any: a monster nobody fought in a group sends what it always did. */
				if (sharedWatched[0] > 0)
				{
					d.sharedSinceLast = (int) sharedSinceLast[0];
					/* To the thousandth: finer than any percent the map prints, and the snapshot stays short. */
					d.shareSinceLast = Math.round(sharedSinceLast[1] * 1000) / 1000.0;
					d.sharedWatched = (int) sharedWatched[0];
					d.shareWatched = Math.round(sharedWatched[1] * 1000) / 1000.0;
				}
				var at = tally.atWindow.get(item);
				d.obtainedAtWindow = at == null ? null : at[1];
				npc.drops.add(d);
			}
			loot.npcs.add(npc);
		}
		var current = current();
		if (current != null)
		{
			loot.current = current;
			loot.currentOnTask = tasks.onTask(current) ? TRUE : null;
		}
		if (pin != null)
		{
			loot.pinned = new CompanionSnapshot.Pin(pin[0], pin[1]);
		}
		return loot;
	}

	/**
	 * Which rated drops this plugin watches for a monster, as eight hex digits.
	 *
	 * <p>The map reads an absent row as "watched from the first kill, never dropped", which is only
	 * true of a drop this plugin was watching. A map whose rate table is newer than the one bundled
	 * here would otherwise tell a player with two visages they have had none. So each monster carries
	 * a fingerprint of the table this plugin used — the drops' names and boosts, lower case, sorted,
	 * one per line, FNV-1a — and the map, which computes the same over its own rows, treats a
	 * mismatch as an incomplete list. {@code lib/drop-luck.ts} has the twin; both pin the same value.
	 */
	static String ratedKey(List<Rate> watched)
	{
		var lines = new ArrayList<String>();
		for (var rate : watched)
		{
			lines.add(rate.item.toLowerCase(Locale.ROOT).trim() + "|" + (rate.boost == null || rate.boost.when == null ? "" : rate.boost.when));
		}
		Collections.sort(lines);
		int hash = 0x811c9dc5;
		for (var b : String.join("\n", lines).getBytes(StandardCharsets.UTF_8))
		{
			hash ^= b & 0xff;
			hash *= 0x01000193;
		}
		return String.format(Locale.ROOT, "%08x", hash);
	}

	/** The pinned monster, then by last kill, then by kills — the order the wire and the list share. */
	private List<Map.Entry<String, LootTally>> ordered(@Nullable String pinnedNpc)
	{
		List<Map.Entry<String, LootTally>> ordered = new ArrayList<>(tallies.entrySet());
		ordered.sort((a, b) ->
		{
			var ap = a.getKey().equalsIgnoreCase(pinnedNpc);
			var bp = b.getKey().equalsIgnoreCase(pinnedNpc);
			if (ap != bp)
			{
				return ap ? -1 : 1;
			}
			int recent = Long.compare(b.getValue().lastKillMs, a.getValue().lastKillMs);
			return recent != 0 ? recent : Integer.compare(b.getValue().kills, a.getValue().kills);
		});
		return ordered;
	}

	/**
	 * The monster being killed now: the last one killed, if that was within {@link #CURRENT_MS}. Never
	 * a fight's name, which is killed with the titan beside it at the same moment: the titan is.
	 */
	@Nullable
	public synchronized String current()
	{
		ensureLoaded();
		String best = null;
		long bestMs = 0;
		for (var entry : tallies.entrySet())
		{
			if (entry.getValue().lastKillMs > bestMs && !wholeOf.containsValue(entry.getKey()))
			{
				bestMs = entry.getValue().lastKillMs;
				best = entry.getKey();
			}
		}
		return best != null && clock.getAsLong() - bestMs <= CURRENT_MS ? best : null;
	}

	/** The task's varps, every tick, so a kill can be matched to the counter it moved. */
	public void onTick(int tick, int task, int remaining)
	{
		tasks.onTick(tick, task, remaining);
		onOrdinaryWorld();
	}

	/**
	 * Whether the world being played is one the drop table describes, as the client thread last
	 * read it: each game tick, each kill and each snapshot. The sidebar's list and its one-line
	 * summary are asked for on Swing's thread, where the client is not read, so they go by this.
	 */
	volatile boolean ordinary;

	/** Read the world and keep the answer for Swing's thread. Client thread. */
	private boolean onOrdinaryWorld()
	{
		ordinary = ordinaryWorld(client.getWorldType());
		return ordinary;
	}

	/** Whether any of this monster's rated drops is boosted under {@code when}. */
	public boolean boosts(String npc, String when)
	{
		return conditions(rates(npc)).contains(when);
	}

	/** Whether a drop's boost applies to the next kill of this monster, as far as is known now. */
	public synchronized boolean boostedNow(String npc, @Nullable String when)
	{
		if (SLAYER_TASK.equals(when))
		{
			/*
			 * The monster being killed now, on the task — the map's rule, which has only the current
			 * monster's task flag. A drake pinned and banked between task kills reads the same on both.
			 */
			return npc.equalsIgnoreCase(current()) && tasks.onTask(npc);
		}
		return KOUREND_EASY_DIARY.equals(when) && TRUE.equals(kourendEasy(null));
	}

	/**
	 * The diary reading to use: this one where the game gave one, else the last one kept for this
	 * character, else null.
	 *
	 * <p>The game answers nothing for fifteen seconds after every login and hop, and a reading of
	 * "unknown" restarts the drops a diary boosts — so taking each kill's reading at its word wiped
	 * the talisman's count whenever a lizardman died in that window, which near the canyon is most
	 * hops. A diary cannot be undone, so the last real answer stands in. It is kept with the
	 * character's log rather than in memory, because the window it covers starts at a login, which
	 * is exactly when memory has just been cleared. A kept "not done" can be one completion stale
	 * for the seconds before the game answers again; that kill is priced at the ordinary rate.
	 */
	@Nullable
	private Boolean kourendEasy(@Nullable Boolean read)
	{
		ensureLoaded();
		if (loadedScope == null)
		{
			return read;
		}
		var kept = store.getScoped(loadedScope, KOUREND_EASY_KEY);
		if (read != null)
		{
			if (!read.toString().equals(kept))
			{
				store.setScoped(loadedScope, KOUREND_EASY_KEY, read.toString());
			}
			return read;
		}
		return kept == null ? null : Boolean.valueOf(kept);
	}

	/** Kills left on the slayer task, for a monster seen to count towards it; otherwise null. */
	@Nullable
	public Integer taskRemaining(String npc)
	{
		return tasks.remaining(npc);
	}

	/**
	 * Everything the sidebar draws, as values.
	 *
	 * <p>Copies rather than the live maps, so Swing can lay it out at leisure while the client thread
	 * goes on counting. Pinned first, then most recent, the same order the wire uses.
	 */
	public synchronized List<Monster> monsters()
	{
		if (!ordinary)
		{
			return emptyList();
		}
		ensureLoaded();
		var out = new ArrayList<Monster>();
		for (var entry : ordered(pinnedNpc()))
		{
			out.add(monster(entry.getKey(), entry.getValue()));
		}
		return out;
	}

	/** The infobox needs only the last opponent, even with a full history. */
	@Nullable
	synchronized DropLuckInfoBox.Glance glance()
	{
		var npc = ordinary ? current() : null;
		return npc == null ? null : DropLuckInfoBox.glance(monster(npc, tallies.get(npc)), pin());
	}

	private Monster monster(String npc, LootTally tally)
	{
		var watched = rates(npc);
		tally.ensureTracked(watched);
		var drops = new ArrayList<Drop>();
		for (var item : tally.dropOrder(watched, false))
		{
			var rate = rateFor(watched, item);
			/* A set has no picture of its own: the piece that fell, else the one that stands for it. */
			var set = rate != null && rate.pieces != null && !rate.pieces.isEmpty();
			String stands = set ? setPicture(item, rate.pieces) : item;
			/* Progress towards a piece is always that piece, never a step that fell on the way. */
			Integer id = set && !stands.equals(rate.pieces.get(0)) ? notables.idFor(stands) : null;
			if (id == null)
			{
				id = tally.itemIds.get(item);
			}
			if (id == null)
			{
				id = notables.idFor(stands);
			}
			Integer since = tally.trackedSince.get(item);
			var boost = rate != null && rate.boost != null;
			var sharedSinceLast = tally.sharedSince(rate, tally.sharedAtLast.get(item));
			var sharedWatched = tally.sharedSince(rate, tally.sharedAtStart.get(item));
			var at = tally.atWindow.get(item);
			drops.add(new Drop(item, id == null ? -1 : id, tally.obtained.getOrDefault(item, 0),
				tally.kills - tally.baseline(item), tally.kills - (since == null ? 0 : since),
				boost ? tally.boosted(rate) - tally.boostedAtLast.getOrDefault(item, 0) : 0,
				boost ? tally.boosted(rate) - tally.boostedAtStart.getOrDefault(item, 0) : 0,
				rate == null ? null : rate.oneIn,
				boost ? rate.boost.oneIn : null, boost ? rate.boost.when : null,
				(int) sharedSinceLast[0], sharedSinceLast[1], (int) sharedWatched[0], sharedWatched[1],
				rate == null || rate.mvp == null ? 1 : rate.mvp, rate != null && TRUE.equals(rate.unique),
				at == null ? null : at[1]));
		}
		boolean shares = anyRow(watched, row -> row.kills, "shared");
		int shared = 0;
		for (var rate : shares ? watched : Collections.<Rate>emptyList())
		{
			/* Every rated row counts a shared kill, so the most any row saw is how many there were. */
			shared = Math.max(shared, (int) tally.weighted.getOrDefault(rate.item, new double[2])[0]);
		}
		return new Monster(npc, tally.kills, tally.lastKillMs, unmodifiableList(drops),
			anyRow(watched, row -> row.kills, "solo") && !shares, unit(watched),
			Math.min(shared, tally.kills), wholeOf.get(key(npc)));
	}

	/** What the log counts for a source, including searches and raids. */
	private static String unit(List<Rate> watched)
	{
		for (var rate : watched)
		{
			if (rate.unit != null)
			{
				return rate.unit;
			}
		}
		return anyRow(watched, row -> row.needs, "all-brothers") ? "chest"
			: watched.stream().anyMatch(rate -> rate.delves != null) ? "run" : "kill";
	}

	/**
	 * The piece whose picture stands for a set. The first, where no piece is the point of the set —
	 * the brimstone ring's eye, the halberd's pommel — but the last where the set is progress towards
	 * that piece and named for it: a vestige's gold rings are steps to the vestige, and a gold ring
	 * with a count on it, alone on a list tile, reads as a gold ring drop. The map's {@code
	 * setPicture}, rule for rule.
	 */
	static String setPicture(String item, List<String> pieces)
	{
		var last = pieces.get(pieces.size() - 1);
		return item.toLowerCase(Locale.ROOT).startsWith(last.toLowerCase(Locale.ROOT) + " ") ? last : pieces.get(0);
	}

	/** One monster, for the sidebar. */
	@FieldDefaults(level = AccessLevel.PUBLIC, makeFinal = true)
	@AllArgsConstructor(access = AccessLevel.PACKAGE)
	public static final class Monster
	{
		String npc;
		int kills;
		/** Wall-clock ms of the last kill, or zero when the log predates keeping it. */
		long lastKillMs;
		List<Drop> drops;
		/** Its odds are for a player alone, and only kills alone are counted. */
		boolean solo;

		/** The unit for this source, such as kill, chest, run, search or raid. */
		String unit;
		/** Of {@link #kills}, how many were shared with other players, where its drops count a share. */
		int shared;
		/** The fight each of its kills is also a kill of, "Royal Titans" for a titan; null for most. */
		@Nullable
		String whole;
	}

	/** One drop's standing. {@code oneIn} null is a collection item with no rate to price it. */
	@AllArgsConstructor(access = AccessLevel.PACKAGE)
	@FieldDefaults(level = AccessLevel.PUBLIC, makeFinal = true)
	public static final class Drop
	{
		String item;
		/** For its picture; -1 where neither a drop nor the collection vocabulary has named it. */
		int itemId, obtained;
		/** Kills since the last one fell, or since watching began when none has. */
		int sinceLast;
		/**
		 * Kills since watching began. Overall luck is priced over these, not over every kill: a drop
		 * whose rate arrived at kill 500 has only been watched for the kills since, and dividing its
		 * count by all 1,024 would call it dry on kills nobody looked at.
		 */
		int watched;
		/** Of {@link #sinceLast} and {@link #watched}, the kills priced at the boosted rate. */
		int boostedSinceLast, boostedWatched;
		@Nullable
		Double oneIn, boostOneIn;
		/** "slayer-task", "kourend-easy-diary", or null. */
		@Nullable
		String boostWhen;
		/** Of {@link #sinceLast} and {@link #watched}, the kills shared with others, and the player's share of each. */
		int sharedSinceLast;
		double shareSinceLast;
		int sharedWatched;
		double shareWatched;
		/** The MVP's bonus its stored rate holds, where the wiki prints the rate without it: Nex's 1.1; else 1. */
		double mvp;
		/** A unique, as the table marks it: what "Any unique" adds up, and nothing else is. */
		boolean unique;
		/** Of {@link #obtained}, how many had fallen when Any unique's window opened; null where not kept. */
		@Nullable
		Integer obtainedAtWindow;

		/** The rate pair, or null for a collection item with no rate. */
		@Nullable
		DropOdds.Rate rate()
		{
			return oneIn == null ? null : new DropOdds.Rate(oneIn, boostOneIn, boostLabel(boostWhen));
		}

		DropOdds.Kills sinceKills()
		{
			return new DropOdds.Kills(sinceLast - boostedSinceLast - sharedSinceLast, boostedSinceLast, sharedSinceLast, shareSinceLast);
		}

		DropOdds.Kills watchedKills()
		{
			return new DropOdds.Kills(watched - boostedWatched - sharedWatched, boostedWatched, sharedWatched, shareWatched);
		}
	}

	/**
	 * Pin a drop, or unpin it with nulls.
	 *
	 * <p>Pinned is "this is my grind": the card shows it when nothing is being killed, the list puts
	 * it on top, the wire keeps its monster past the cap and the map shows the same one.
	 */
	public synchronized void pin(@Nullable String npc, @Nullable String item)
	{
		ensureLoaded();
		if (loadedScope == null || unreadable)
		{
			return;
		}
		if (npc == null || item == null)
		{
			store.unsetScoped(loadedScope, PIN_KEY);
		}
		else
		{
			store.setScoped(loadedScope, PIN_KEY, npc + "\n" + item);
		}
	}

	/** {npc, item}, or null. Read each time: it is one short string and a relog may change it. */
	@Nullable
	public synchronized String[] pin()
	{
		ensureLoaded();
		if (loadedScope == null || unreadable)
		{
			return null;
		}
		var raw = store.getScoped(loadedScope, PIN_KEY);
		if (raw == null)
		{
			return null;
		}
		var parts = raw.split("\n", -1);
		if (parts.length != 2 || parts[0].isEmpty() || parts[1].isEmpty())
		{
			return null;
		}
		parts[0] = lootName(parts[0]);
		return parts;
	}

	@Nullable
	private String pinnedNpc()
	{
		var pin = pin();
		return pin == null ? null : pin[0];
	}

	/**
	 * A solo titan kill also appears in the fight's pet row. Page-only fights are in that
	 * row alone and shared kills are in the titan's alone. Subtract just the overlap,
	 * bounded by the rows still present when an old monster has left the log.
	 */
	static long attempts(List<Monster> monsters)
	{
		var solo = new HashMap<String, Integer>();
		for (var monster : monsters)
		{
			if (monster.whole != null)
			{
				solo.merge(monster.whole, monster.kills - monster.shared, Integer::sum);
			}
		}
		long total = 0;
		for (var monster : monsters)
		{
			total += Math.max(0, monster.kills - solo.getOrDefault(monster.npc, 0));
		}
		return total;
	}

	/** The login screen has no character whose counting could be paused. */
	synchronized boolean paused()
	{
		ensureLoaded();
		return loadedScope != null && !ordinary;
	}

	/** A one-line summary for the sidebar, or null when nothing is tracked yet. */
	@Nullable
	public synchronized String summary()
	{
		if (paused())
		{
			return PAUSED;
		}
		var rows = monsters();
		return rows.isEmpty() ? null : Words.count(attempts(rows), "observed loot kill")
			+ " across " + Words.count(rows.size(), "monster");
	}

	/**
	 * What {@link #summary()} says on a world whose kills are not counted, with the reason: a player who
	 * hops to a free world should not read it as their kill log stopping for good.
	 */
	static final String PAUSED = Words.of("luck.paused");

	/**
	 * Whether there is anything to forget.
	 *
	 * <p>The button's question, which is not the sidebar's: {@link #summary()} answers with a line
	 * to print, and one of its answers is a note about the world that says nothing about whether a
	 * log exists. Deriving the button from "is that line non-null" offered Forget to a player who
	 * had never tracked a kill.
	 */
	public synchronized boolean hasLog()
	{
		ensureLoaded();
		return loadedScope != null && (!tallies.isEmpty() || damaged != null);
	}

	/** Never hold the store lock across a Swing dialog. A subsequent lookup can name somebody else. */
	boolean forget(BooleanSupplier confirm)
	{
		var scope = store.scopeKey();
		if (scope == null || !confirm.getAsBoolean())
		{
			return false;
		}
		synchronized (this)
		{
			return !scope.equals(store.scopeKey()) ? refused(Words.of("luck.switched")) : clear(scope);
		}
	}

	synchronized void clear()
	{
		clear(store.scopeKey());
	}

	private boolean clear(String scope)
	{
		ensureLoaded();
		if (scope == null || !scope.equals(loadedScope) || unreadable && damaged == null)
		{
			return false;
		}
		try
		{
			if (damaged != null)
			{
				/* A recovery copy is scoped like the original. A changed value needs a fresh review. */
				if (!damaged.equals(store.getScoped(scope, STORE_KEY)))
				{
					reload();
					return false;
				}
				store.setScoped(scope, STORE_KEY + "Recovery", damaged);
			}
			store.unsetScoped(scope, PIN_KEY);
			store.unsetScoped(scope, KOUREND_EASY_KEY);
			store.unsetScoped(scope, STORE_KEY);
		}
		catch (RuntimeException failure)
		{
			return refused(Words.of("luck.clearFailed"));
		}
		pending.remove(scope);
		tallies.clear();
		unsaved = unreadable = false;
		damaged = notice = null;
		noticeUntil = 0;
		return true;
	}

	private synchronized void ensureLoaded()
	{
		var scope = store.scopeKey();
		if (!Objects.equals(scope, loadedScope))
		{
			/* Still the old character's: write it there before it is dropped, and start a new window. */
			dropTallies();
			loadedScope = scope;
		}
		if (scope == null || loaded)
		{
			return;
		}
		loaded = true;
		if (pending.containsKey(scope))
		{
			tallies = pending.get(scope);
			unsaved = true;
			return;
		}
		String raw = null;
		try
		{
			try
			{
				raw = read(scope);
			}
			catch (RuntimeException transientFailure)
			{
				/* One immediate local retry keeps the triggering receipt. Longer outages pause counting. */
				raw = read(scope);
			}
			if (Words.empty(raw))
			{
				return;
			}
			Map<String, LootTally> stored = gson.fromJson(raw, STORE_TYPE);
			Objects.requireNonNull(stored);
			var before = gson.toJson(stored, STORE_TYPE);
			stored.forEach((name, tally) ->
			{
				if (tally != null && !Words.blank(name)
					&& tally.kills >= 0 && tally.kills <= MAX_COUNT)
				{
					tally.initialize().ensureTracked(rates(lootName(name)));
					tallies.put(name, tally);
				}
			});
			/* Both names can already exist in either order. Normalize both before joining them. */
			for (String name : new ArrayList<>(tallies.keySet()))
			{
				var boss = lootName(name);
				if (!boss.equals(name))
				{
					var earlier = tallies.remove(name);
					tallies.merge(boss, earlier, LootTally::prepend);
				}
			}
			/* Retired rows cannot survive an unobserved catalog hiatus and later reappear as a
			 * continuous drought. Store the normalized windows, still only in this character. */
			if (!before.equals(gson.toJson(tallies, STORE_TYPE)))
			{
				save();
			}
		}
		catch (RuntimeException e)
		{
			/* Parsing can fail partway through normalization. Never publish the partial map. */
			tallies.clear();
			unreadable = true;
			damaged = raw;
			savedAtMs = System.currentTimeMillis();
			log.warn("Kill log unavailable. Counting paused.");
		}
	}

	/**
	 * The character's stored log. With none here, it starts from a copy of the one the separate Drop Luck
	 * plugin kept, its pin and diary reading with it: a player who moves between the two has months of
	 * kills there, and a card that starts again at nothing says they never had a drop they had.
	 *
	 * <p>Looked for once a character and marked so, rather than whenever the log here is empty, because
	 * forgetting empties it on purpose. From then on each plugin counts for itself. The log is copied
	 * last, so a copy cut short is made again whole.
	 */
	private String read(String scope)
	{
		var raw = store.getScoped(scope, STORE_KEY);
		if (dropLuck != null && store.getScoped(scope, LOOKED_KEY) == null)
		{
			if (raw == null && dropLuck.apply(scope, STORE_KEY) != null)
			{
				for (var key : List.of(PIN_KEY, KOUREND_EASY_KEY, STORE_KEY))
				{
					raw = dropLuck.apply(scope, key);
					if (raw != null)
					{
						store.setScoped(scope, key, raw);
					}
				}
				copied = true;
			}
			store.setScoped(scope, LOOKED_KEY, "true");
		}
		return raw;
	}

	/** Whether a log was copied since this was last asked: a copy nobody mentions looks like kills made up. */
	synchronized boolean takeCopied()
	{
		var was = copied;
		copied = false;
		return was;
	}

	public void saveIfDue()
	{
		saveIfDue(System.currentTimeMillis());
	}

	synchronized void saveIfDue(long now)
	{
		if (!pending.isEmpty() && now >= retryAt)
		{
			retryInactive();
		}
		if (now - savedAtMs >= SAVE_INTERVAL_MS)
		{
			if (unreadable)
			{
				loaded = unreadable = false;
				damaged = null;
				ensureLoaded();
			}
			else if (unsaved)
			{
				save();
			}
		}
	}

	/** Keep trying the previous character even if this character never records a kill. */
	private void retryInactive()
	{
		retryAt = System.currentTimeMillis() + SAVE_INTERVAL_MS;
		pending.entrySet().removeIf(e -> !e.getKey().equals(loadedScope) && write(e.getKey(), e.getValue()));
	}

	public synchronized void flush()
	{
		retryInactive();
		if (unsaved)
		{
			save();
		}
	}

	private void save()
	{
		if (loadedScope == null || unreadable)
		{
			return;
		}
		savedAtMs = System.currentTimeMillis();
		unsaved = !write(loadedScope, tallies);
		if (unsaved)
		{
			pending.put(loadedScope, tallies);
		}
		else
		{
			pending.remove(loadedScope);
		}
	}

	private boolean write(String scope, Map<String, LootTally> value)
	{
		try
		{
			store.setScoped(scope, STORE_KEY, gson.toJson(value, STORE_TYPE));
			return true;
		}
		catch (RuntimeException failure)
		{
			log.warn("Kill log save pending.");
			return false;
		}
	}

	/**
	 * Invalidate the cache on login/logout too; another character may use the same settings. What
	 * the last session saw happening goes with it, or B logging in with no contracts after A held two
	 * would read as a contract spent, and B's first Yama kill would go uncounted.
	 */
	public synchronized void reload()
	{
		dropTallies();
		contracts = null;
		contractSpent = false;
		fights.clear();
		mvpAt = null;
		lastShared = null;
		recentKills.clear();
		petPendingAt = null;
	}

	/**
	 * The tallies alone, where the character's save changes under a kill. Not the session's state: the
	 * first kill after a login lands here, and a contract spent since the login belongs to that kill.
	 */
	private void dropTallies()
	{
		/* A relog lands here, and a kill still inside the save window belongs to the log it re-reads. */
		flush();
		savedAtMs = 0L;
		tallies = new LinkedHashMap<>();
		loadedScope = damaged = null;
		loaded = unreadable = unsaved = false;
	}

	/** The rated rows a monster has, none for one the table does not rate. */
	private List<Rate> rates(String npc)
	{
		return tracked.getOrDefault(key(npc), emptyList());
	}

	private static String key(String npc)
	{
		return npc.toLowerCase().trim();
	}

	/** This table describes ordinary members worlds; F2P cannot roll every listed member item. */
	static boolean ordinaryWorld(EnumSet<WorldType> types)
	{
		return types != null && types.contains(WorldType.MEMBERS)
			   && EnumSet.of(WorldType.MEMBERS, WorldType.PVP, WorldType.BOUNTY,
							 WorldType.SKILL_TOTAL, WorldType.HIGH_RISK).containsAll(types);
	}

	private static boolean emptyStack(@Nullable ItemStack stack)
	{
		return stack == null || stack.getId() <= 0 || stack.getQuantity() <= 0;
	}
}
