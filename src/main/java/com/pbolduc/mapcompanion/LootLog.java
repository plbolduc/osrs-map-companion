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
import com.google.gson.reflect.TypeToken;
import java.io.*;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.Deque;
import java.util.function.LongSupplier;
import javax.annotation.Nullable;
import javax.inject.*;
import lombok.*;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.*;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ServerNpcLoot;
import net.runelite.client.game.ItemStack;
import static com.pbolduc.mapcompanion.CompanionSnapshot.Loot;
import static java.util.Collections.emptyList;
import static java.util.Collections.emptySet;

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
 * <p>The bound is {@link #MAX_MONSTERS}, least recently killed first out. That is what keeps a
 * config store that syncs from growing with how long somebody has played: a kill count is a few
 * bytes, and nobody grinds three hundred different monsters they still care about.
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

	private static final Type STORE_TYPE = new TypeToken<Map<String, Tally>>()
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

	private final Client client;
	private final ConfigStore store;
	private final Gson gson;
	private final NotableItems notables;
	private LongSupplier clock = System::currentTimeMillis;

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
	private final Map<String, List<Rate>> tracked = new HashMap<>();
	/**
	 * Per in-game name whose rows are priced by version, each combat level's tally name. A name
	 * here is counted only at a level it lists: the quest's fight, at a third level, is not priced.
	 */
	private final Map<String, Map<Integer, String>> versions = new HashMap<>();

	/** Monster name as the game spells it, to what we have seen. Insertion ordered for the panel. */
	private Map<String, Tally> tallies = new LinkedHashMap<>();
	/** A failed final write belongs to its original character, even after another one logs in. */
	private final Map<String, Map<String, Tally>> pending = new HashMap<>();
	private boolean unreadable;
	private String damaged;
	private String notice;
	private long noticeUntil;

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

	private boolean loaded = false;
	private String loadedScope;

	/**
	 * At most one full write of the log in this window. The log is up to {@link #MAX_MONSTERS}
	 * tallies of JSON in RuneScape-profile config, which RuneLite syncs and announces to every
	 * plugin's ConfigChanged; rewriting it on every kill meant several of those a tick when
	 * barraging or chinning. Kills inside the window are written by the next due kill, the next
	 * tick past it ({@link #saveIfDue}), or a boundary that would otherwise lose them
	 * ({@link #flush} at shutdown, a reload, a change of character).
	 */
	static final long SAVE_INTERVAL_MS = 30_000L;

	/** Tallies changed since the last write, for {@link #loadedScope}. */
	private boolean unsaved;
	private long savedAtMs, retryAt;
	/** Which monsters count towards the slayer task; see {@link TaskKills}. */
	private final TaskKills tasks = new TaskKills();
	/** Where the last diary reading is kept for the character; see {@link #kourendEasy}. */
	static final String KOUREND_EASY_KEY = "dropLuckKourendEasy";

	static class Tally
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
		Map<String, Integer> obtained = new LinkedHashMap<>();
		Map<String, Integer> killsAtLast = new LinkedHashMap<>();
		/** New rate-table entries start now; old kills cannot prove an item was being watched. */
		Map<String, Integer> trackedSince = new LinkedHashMap<>();
		/** Item name to the id it last fell as, for its picture. Rated zeroes look theirs up. */
		Map<String, Integer> itemIds = new LinkedHashMap<>();
		/**
		 * The rows kept as collection items rather than for a rate.
		 *
		 * <p>Provenance, because the two are watched differently: a rated row is watched on every
		 * kill, a collection row only on kills the vocabulary could judge. Without it a rate dropped
		 * from the table left its row looking like a collection item, and the rate coming back
		 * re-adopted a history nobody had watched in between.
		 */
		Set<String> collection = new LinkedHashSet<>();
		/**
		 * Kills under each boosting condition, ever: "slayer-task" to 412. A boosted drop's wait is
		 * priced by two rates, so its kills are counted apart — per condition rather than per item,
		 * because one kill is on a task for every item at once.
		 */
		Map<String, Integer> boostedKills = new LinkedHashMap<>();
		/** Per boosted item, {@link #boostedKills} under its condition at its last reset or drop. */
		Map<String, Integer> boostedAtLast = new LinkedHashMap<>();
		/** Per boosted item, the same counter where its watching began. */
		Map<String, Integer> boostedAtStart = new LinkedHashMap<>();
		/**
		 * Per rated item, the kills that were worth other than one whole kill of it, ever, and what
		 * they were worth summed: a kill shared with others is the player's share of one, a reward
		 * claimed deep in the Doom more than one. Absent is none.
		 */
		Map<String, double[]> weighted = new LinkedHashMap<>();
		/**
		 * Per rated item, {@link #weighted} at its last drop or reset, and where its watching began —
		 * as {@link #boostedAtLast} and {@link #boostedAtStart} are for a boost. Absent is zeroes.
		 */
		Map<String, double[]> sharedAtLast = new LinkedHashMap<>();
		Map<String, double[]> sharedAtStart = new LinkedHashMap<>();
		/**
		 * Per unique row watched for longer than the monster's newest unique row: the kill that row's
		 * watching began at, and this row's count then. Any unique is priced over the kills since,
		 * and an older row's drops inside them can only be told apart with its count as they began.
		 */
		Map<String, int[]> atWindow = new LinkedHashMap<>();
	}

	/** One row of the bundled table. Gson fills these by field name. */
	static class Rate
	{
		String npc;
		String item;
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
		/**
		 * Where {@code npc} names a fight rather than an NPC, the monsters a kill of it is: "Royal Titans"
		 * is Branda and Eldric, either of whom is looted, and Bran is rolled once a fight.
		 */
		List<String> from;
	}

	/**
	 * The name a kill is counted under: the game's, or for a monster priced by version the version
	 * at its combat level — null where the table prices none at that level. The level is read only
	 * for those, so every other monster is counted exactly as it was.
	 */
	@Nullable
	private String versionOf(String game, NPCComposition npc)
	{
		Map<Integer, String> byLevel = versions.get(key(game));
		return byLevel == null ? game : byLevel.get(npc.getCombatLevel());
	}

	/** Stored [count, worth] pairs, keeping only what is one: never a null map, a null pair or another length. */
	private static Map<String, double[]> pairs(@Nullable Map<String, double[]> stored)
	{
		Map<String, double[]> kept = new LinkedHashMap<>();
		if (stored != null)
		{
			stored.forEach((item, pair) ->
			{
				if (item != null && pair != null && pair.length == 2)
				{
					kept.put(item, pair);
				}
			});
		}
		return kept;
	}

	/** An item's weighted kills as they stand: [count, worth]. */
	/** A map an older blob may predate: empty rather than null, so nothing reading it dereferences null. */
	private static <V> Map<String, V> orEmpty(@Nullable Map<String, V> stored)
	{
		return stored == null ? new LinkedHashMap<>() : stored;
	}

	private static double[] sharedNow(Tally tally, String item)
	{
		return tally.weighted.getOrDefault(item, new double[2]).clone();
	}

	/**
	 * A shared baseline set to now, kept only where it is not zeroes, which absent already means: the
	 * log is rewritten into synced config while killing, and a pair per row was most of it. An old one
	 * is removed rather than left, or it would come back with the next load.
	 */
	private static void shareBaseline(Map<String, double[]> baselines, Tally tally, String item)
	{
		double[] now = sharedNow(tally, item);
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
	private static double[] sharedSince(Tally tally, @Nullable Rate rate, @Nullable double[] base)
	{
		double[] now = rate == null ? new double[2] : sharedNow(tally, rate.item);
		return new double[] {now[0] - (base == null ? 0 : base[0]), now[1] - (base == null ? 0 : base[1])};
	}

	/** Whether any of a monster's rows says its kills count only under {@code value}. */
	private static boolean anyRow(List<Rate> watched, String field, String value)
	{
		for (Rate rate : watched)
		{
			if (value.equals("kills".equals(field) ? rate.kills : "unless".equals(field) ? rate.unless
				: "needs".equals(field) ? rate.needs : rate.where))
			{
				return true;
			}
		}
		return false;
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
	private final Map<String, long[]> fights = new HashMap<>();
	/** Per minion name, the boss whose share its damage counts towards; see {@link Rate#fight}. */
	private final Map<String, String> fightOf = new HashMap<>();
	/** Per monster name, the fight a kill of it is also a kill of: a Royal Titan's "Royal Titans"; see {@link Rate#from}. */
	private final Map<String, String> wholeOf = new HashMap<>();
	/** The tick the game last said the player was the MVP of a fight. */
	@Nullable
	private Integer mvpAt;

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
		long[] fight = fights.computeIfAbsent(fightOf.getOrDefault(key(npc), key(npc)), k -> new long[3]);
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
		Tally tally = lastShared == null || tick - lastSharedTick > 2 ? null : tallies.get(lastShared);
		mvpAt = tally == null ? tick : null;
		if (tally != null)
		{
			lastSharedCredit.forEach((item, credit) ->
			{
				double[] now = tally.weighted.get(item);
				now[1] += credit;
				/*
				 * A baseline taken on that kill — the hilt fell on it — is behind the credit too, or the
				 * drop's wait would start with a share and no kill to hold it. A baseline holds as many
				 * shared kills as the counter only where it was taken since that kill, which was shared.
				 */
				for (double[] base : new double[][] {tally.sharedAtLast.get(item), tally.sharedAtStart.get(item)})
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
	private Integer contracts;
	private boolean contractSpent;

	/**
	 * The inventory, for Yama's contracts: one leaving it is spent on the next fight, which is then not
	 * counted. A contract banked or dropped skips one ordinary kill too, which errs the safe way.
	 */
	public synchronized void onInventory(@Nullable Item[] items)
	{
		int count = 0;
		for (Item item : items == null ? new Item[0] : items)
		{
			String name = item.getId() > 0 ? itemName(item.getId()) : null;
			count += name != null && name.startsWith("Contract of ") ? item.getQuantity() : 0;
		}
		contractSpent |= contracts != null && count < contracts;
		contracts = count;
	}

	/** The last shared kill the player was not yet named MVP of, and what naming them would add. */
	@Nullable
	private String lastShared;
	private int lastSharedTick;
	private Map<String, Double> lastSharedCredit = new HashMap<>();

	/**
	 * The kills a pet message may belong to: this tick's and the last's, oldest first. A chinchompa
	 * kills Kree'arra and a Flight Kilisa on one tick, in either order, so the message goes to the
	 * latest kill with a pet row rather than the latest kill. One the log saw and did not count is
	 * here too, counting no pet, so its pet is not handed to the kill beside it.
	 */
	private final Deque<RecentKill> recentKills = new ArrayDeque<>();
	/** A pet message that came before its kill's loot, waiting a tick for it. */
	@Nullable
	private Integer petPendingAt;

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
		for (Iterator<RecentKill> it = recentKills.descendingIterator(); it.hasNext();)
		{
			RecentKill kill = it.next();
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
		RecentKill kill = new RecentKill(npc, tick, watched.stream().anyMatch(rate -> Boolean.TRUE.equals(rate.pet)), counts, false);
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
		Tally tally = tallies.get(kill.npc);
		if (tally == null)
		{
			return emptyList();
		}
		for (Rate rate : rates(kill.npc))
		{
			if (Boolean.TRUE.equals(rate.pet) && kill.counts.contains(rate.item))
			{
				Notable pet = rated(tally, kill.npc, rate, null, unit(rates(kill.npc)));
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
			(InputStream in = getClass().getResourceAsStream("/unique-rates.json"))
		{
			if (in == null)
			{
				log.warn("no bundled drop rates; drop luck will have no odds");
				return;
			}
			RateFile file = gson.fromJson(
								new InputStreamReader(in, StandardCharsets.UTF_8), RateFile.class);
			if (file == null || file.rates == null)
			{
				return;
			}
			for (Rate rate : file.rates)
			{
				if (rate == null || rate.npc == null || rate.item == null || !Double.isFinite(rate.oneIn) || rate.oneIn < 1)
				{
					continue;
				}
				tracked.computeIfAbsent(key(rate.npc), k -> new ArrayList<>()).add(rate);
				/* One fight for the row's monster and every name in its fight, kept under the first of them by name. */
				List<String> pool = new ArrayList<>(rate.fight == null ? Collections.<String>emptyList() : rate.fight);
				pool.add(rate.npc);
				String at = pool.stream().map(LootLog::key).sorted().findFirst().orElse(key(rate.npc));
				pool.forEach(member -> fightOf.put(key(member), at));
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
	public static final class Notable
	{
		public final String npc;
		public final String item;
		public final int itemId;
		public final int quantity;
		/** The rate, or null for a collection item the table cannot price. */
		@Nullable
		public final Double oneIn;
		/**
		 * Kills this one took, counting the kill that dropped it: from the previous one, or from when
		 * watching began. Only meaningful with a rate; it is what the chat line compares.
		 */
		public final int wait;
		/** How many of {@link #wait} were boosted — on a task, with the diary — priced at {@link #boostOneIn}. */
		public final int waitBoosted;
		@Nullable
		public final Double boostOneIn;
		@Nullable
		public final String boostLabel;
		/**
		 * True where {@link #wait} runs from when watching began rather than from a previous drop. The
		 * kills before that were never seen, so the wait is the least it can have been.
		 */
		public final boolean first;
		/** How many of {@link #wait} were shared with other players, and the player's share of them. */
		public final int waitShared;
		public final double waitShare;
		/** What {@link #wait} counts, as {@link Monster#unit} does: "kill", "chest" or "run". */
		public final String unit;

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
		String game = event.getComposition().getName();
		if (game == null || game.trim().isEmpty() || "null".equalsIgnoreCase(game.trim()))
		{
			return emptyList();
		}
		ensureLoaded();
		tasks.onKill(game, client.getTickCount());
		/* The fight ends with the kill, counted or not: a duo's damage must not carry into the next one. */
		int tick = client.getTickCount();
		long[] fight = fights.remove(fightOf.getOrDefault(key(game), key(game)));
		boolean othersHit = fight != null && fight[1] > 0 && tick - fight[2] <= SHARED_TICKS;
		boolean mvp = mvpAt != null && tick - mvpAt <= 2;
		mvpAt = null;
		/*
		 * A fight's row — Bran, rolled once a Royal Titans fight at whichever titan was looted — counts
		 * the fight, its loot the titan's. "Take pages" still rolls the pet, so a receipt with a page
		 * counts; one with nothing but a clue may be a "Sacrifice", the pet at twice its rate, and counts
		 * nothing, nor does a fight others hit, the pet's rate not following damage. See Rate#from.
		 */
		String whole = wholeOf.get(key(game));
		List<Notable> notable = new ArrayList<>(whole == null ? emptyList() : othersHit || lootForfeited(whole, event.getItems())
			? noteKill(whole, tracked.get(key(whole)), emptySet(), tick)
			: countKill(whole, tracked.get(key(whole)), emptyList(), rate -> 1, null, tick));
		if (lootForfeited(game, event.getItems()))
		{
			return with(notable, noteKill(game, rates(game), emptySet(), tick));
		}
		String name = versionOf(game, event.getComposition());
		if (name == null)
		{
			/* A version of this monster the table does not price, such as the quest's fight. */
			return notable;
		}
		List<Rate> watched = rates(name);
		/* A Doom run is counted where it is claimed, worth every delve it went through: see recordEvent. */
		if (watched.stream().anyMatch(rate -> rate.delves != null))
		{
			return with(notable, noteKill(name, watched, emptySet(), tick));
		}
		if (anyRow(watched, "unless", "contract") && contractSpent)
		{
			/* The fight a contract was spent on: its reward was guaranteed, so the kill is not counted. */
			contractSpent = false;
			return with(notable, noteKill(name, watched, emptySet(), tick));
		}
		boolean sharedRows = anyRow(watched, "kills", "shared");
		if (othersHit && !sharedRows && anyRow(watched, "kills", "solo"))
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
		if (anyRow(watched, "where", "outside-instances") && WorldTiles.isInstance(client))
		{
			/* The Chambers of Xeric's shaman shares the name and not the table. */
			return with(notable, noteKill(name, watched, emptySet(), tick));
		}
		/* A row counted alone takes nothing of a shared kill; an MVP row not the player's, its share over the bonus. */
		lastSharedCredit = new HashMap<>();
		lastShared = share < 1 && !mvp ? name : null;
		lastSharedTick = tick;
		return with(notable, countKill(name, watched, event.getItems(), rate ->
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
		List<Rate> watched = name == null ? null : tracked.get(key(name));
		if (watched == null || items == null || !onOrdinaryWorld() || store.scopeKey() == null
			|| (anyRow(watched, "needs", "all-brothers") && !allBrothers))
		{
			return emptyList();
		}
		ensureLoaded();
		for (Rate rate : watched)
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
		java.util.function.ToDoubleFunction<Rate> worth, @Nullable Boolean kourendEasy, int tick)
	{
		/* Never start an empty replacement for a save we haven't read. */
		if (unreadable || loadedScope == null)
		{
			return emptyList();
		}
		Tally tally = tallies.get(name);
		if (tally == null)
		{
			tally = new Tally();
			tally.collectionSince = 0;
			tallies.put(name, tally);
			evictBeyondCap(name);
		}
		ensureTracked(tally, watched);
		if (tally.kills >= MAX_COUNT)
		{
			return emptyList();
		}
		tally.kills++;
		tally.lastKillMs = clock.getAsLong();
		Set<String> pets = new HashSet<>();
		Set<String> uncounted = new HashSet<>();
		for (Rate rate : watched)
		{
			double w = worth.applyAsDouble(rate);
			if (w == 0)
			{
				uncounted.add(rate.item);
			}
			else if (Boolean.TRUE.equals(rate.pet))
			{
				pets.add(rate.item);
			}
			if (w != 1)
			{
				double[] counted = tally.weighted.computeIfAbsent(rate.item, k -> new double[2]);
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
		for (String when : conditions(watched))
		{
			Boolean on = condition(when, name, kourendEasy, client.getTickCount());
			if (on == null)
			{
				for (Rate rate : watched)
				{
					if (rate.boost != null && when.equals(rate.boost.when))
					{
						restart(tally, rate);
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
		Map<Integer, String> names = new HashMap<>();
		boolean unreadable = false;
		for (ItemStack stack : items)
		{
			if (stack == null || stack.getId() <= 0 || stack.getQuantity() <= 0)
			{
				continue;
			}
			String item = itemName(stack.getId());
			names.put(stack.getId(), item);
			unreadable |= item == null;
		}
		if (unreadable)
		{
			/* A failed lookup may conceal a reset. Resume complete evidence from this receipt. */
			for (Rate rate : watched)
			{
				restart(tally, rate);
			}
		}
		/*
		 * A kill the collection vocabulary could not judge is a kill whose other drops nobody
		 * watched. The rows already kept stay — they are counts of what was seen, never the basis
		 * of a probability — but the window moves, so "since the last" cannot claim a kill that was
		 * never looked at.
		 */
		boolean judged = !unreadable && notables.ready();
		if (!judged)
		{
			tally.collectionSince = tally.kills;
		}
		List<Notable> notable = new ArrayList<>();
		/*
		 * A drop is a kill that dropped it, once — not the items in the stack. A dragon knife falls
		 * as 150, and counting those as 150 drops called one drop "very lucky"; the odds are per
		 * kill, so the count they are compared with is too. Two stacks of one item in one receipt
		 * (two rolls landing on it) are still one kill that dropped it.
		 */
		Set<String> counted = new HashSet<>();
		for (ItemStack stack : items)
		{
			if (stack == null || stack.getId() <= 0 || stack.getQuantity() <= 0)
			{
				continue;
			}
			String item = names.get(stack.getId());
			if (item == null)
			{
				continue;
			}
			Rate rate = rateFor(watched, item);
			if (rate != null)
			{
				/*
				 * A kill worth nothing to a row is one the row did not count, and what fell on it is not
				 * counted either: a drop against no kills reads as the luckiest there is, and stays so.
				 */
				if (!counted.add(rate.item) || uncounted.contains(rate.item))
				{
					continue;
				}
				notable.add(rated(tally, name, rate, stack, unit(watched)));
			}
			else if (judged && notables.notable(stack.getId()) && !notables.pet(stack.getId()))
			{
				if (!counted.add(item))
				{
					continue;
				}
				if (!tally.trackedSince.containsKey(item))
				{
					tally.trackedSince.put(item, tally.collectionSince == null ? 0 : tally.collectionSince);
				}
				int wait = tally.kills - baseline(tally, item);
				count(tally, item, stack);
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
	private static Rate rateFor(List<Rate> watched, String item)
	{
		for (Rate candidate : watched)
		{
			if (candidate.item.equalsIgnoreCase(item))
			{
				return candidate;
			}
			if (candidate.pieces != null)
			{
				for (String piece : candidate.pieces)
				{
					if (piece.equalsIgnoreCase(item))
					{
						return candidate;
					}
				}
			}
		}
		return null;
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
		for (String line : Resources.lines("/loot-forfeits.txt"))
		{
			String[] row = line.split("\\|");
			LOOT_FORFEITABLE.put(row[0], new HashSet<>(Arrays.asList(row[1].split(","))));
		}
	}

	/**
	 * Whether this receipt is a kill whose loot was given up: nothing in it but what falls anyway.
	 * An item that cannot be read answers no, so a harvest is never mistaken for a destroy.
	 */
	private boolean lootForfeited(String npc, Collection<ItemStack> items)
	{
		Set<String> anyway = LOOT_FORFEITABLE.get(key(npc));
		if (anyway == null)
		{
			return false;
		}
		for (ItemStack stack : items)
		{
			if (stack == null || stack.getId() <= 0 || stack.getQuantity() <= 0)
			{
				continue;
			}
			String item = itemName(stack.getId());
			if (item == null || !anyway.contains(item.toLowerCase(Locale.ROOT).trim()))
			{
				return false;
			}
		}
		return true;
	}

	/**
	 * The kill the current wait for this item is counted from.
	 *
	 * <p>For a collection row, never before {@code collectionSince}: a kill the vocabulary could not
	 * judge is one where this item falling would not have been recorded, so the wait restarts there
	 * — in the arithmetic only, because moving {@code trackedSince} past the last drop would make the
	 * row inconsistent and drop it.
	 */
	private static int baseline(Tally tally, String item)
	{
		Integer at = tally.killsAtLast.get(item);
		Integer since = tally.trackedSince.get(item);
		int base = Math.max(since == null ? 0 : since, at == null ? 0 : at);
		if (tally.collection.contains(item) && tally.collectionSince != null)
		{
			base = Math.max(base, tally.collectionSince);
		}
		return base;
	}

	/** The distinct conditions this monster's drops are boosted under. */
	private static Set<String> conditions(List<Rate> watched)
	{
		Set<String> out = new LinkedHashSet<>();
		for (Rate rate : watched)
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
		if (KOUREND_EASY_DIARY.equals(when))
		{
			return kourendEasy;
		}
		return null;
	}

	/** "on task", "with the diary": how a boosted rate is named beside the ordinary one. */
	@Nullable
	static String boostLabel(@Nullable String when)
	{
		if (SLAYER_TASK.equals(when))
		{
			return "on task";
		}
		if (KOUREND_EASY_DIARY.equals(when))
		{
			return "with the diary";
		}
		return null;
	}

	private static int boosted(Tally tally, Rate rate)
	{
		return rate.boost == null ? 0 : tally.boostedKills.getOrDefault(rate.boost.when, 0);
	}

	/** A rated row started again from now, a boosted item's two baselines with it, at the counter's current value. */
	private static void restart(Tally tally, Rate rate)
	{
		resetHistory(tally, rate.item);
		if (rate.boost == null)
		{
			tally.boostedAtLast.remove(rate.item);
			tally.boostedAtStart.remove(rate.item);
			return;
		}
		int now = boosted(tally, rate);
		tally.boostedAtLast.put(rate.item, now);
		tally.boostedAtStart.put(rate.item, now);
	}

	/**
	 * A rated drop counted: how long it was waited for, then its row moved on to now. A pet is told
	 * by its chat line rather than by a stack, so it comes with none: one of it, no item id to keep,
	 * and its kills priced at the one rate, never a boosted one.
	 */
	private static Notable rated(Tally tally, String npc, Rate rate, @Nullable ItemStack stack, String unit)
	{
		Boost boost = stack == null ? null : rate.boost;
		int wait = tally.kills - baseline(tally, rate.item);
		int waitBoosted = boost == null ? 0 : boosted(tally, rate) - tally.boostedAtLast.getOrDefault(rate.item, 0);
		double[] waitShared = sharedSince(tally, rate, tally.sharedAtLast.get(rate.item));
		boolean first = tally.obtained.getOrDefault(rate.item, 0) == 0;
		count(tally, rate.item, stack);
		if (boost != null)
		{
			tally.boostedAtLast.put(rate.item, boosted(tally, rate));
		}
		shareBaseline(tally.sharedAtLast, tally, rate.item);
		return new Notable(npc, rate.item, stack == null ? -1 : stack.getId(), stack == null ? 1 : stack.getQuantity(),
			rate.oneIn, wait, waitBoosted, boost == null ? null : boost.oneIn, boost == null ? null : boostLabel(boost.when),
			first, (int) waitShared[0], waitShared[1], unit);
	}

	private static void count(Tally tally, String item, @Nullable ItemStack stack)
	{
		tally.obtained.put(item, (int) Math.min(MAX_COUNT, (long) tally.obtained.getOrDefault(item, 0) + 1));
		tally.killsAtLast.put(item, tally.kills);
		if (stack != null)
		{
			tally.itemIds.put(item, stack.getId());
		}
	}

	/**
	 * Over the cap, the least recently killed monster goes — never the one just added, and never
	 * the one the player pinned, which is the grind they told us they care about.
	 */
	private void evictBeyondCap(String keep)
	{
		if (tallies.size() <= MAX_MONSTERS)
		{
			return;
		}
		String pinnedNpc = pinnedNpc();
		String oldest = null;
		long oldestMs = Long.MAX_VALUE;
		for (Map.Entry<String, Tally> entry : tallies.entrySet())
		{
			String name = entry.getKey();
			if (name.equals(keep) || name.equalsIgnoreCase(pinnedNpc))
			{
				continue;
			}
			if (entry.getValue().lastKillMs < oldestMs)
			{
				oldestMs = entry.getValue().lastKillMs;
				oldest = name;
			}
		}
		if (oldest != null)
		{
			tallies.remove(oldest);
		}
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
			ItemComposition composition = client.getItemDefinition(itemId);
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
		long now = clock.getAsLong();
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
		String pinnedNpc = pinnedNpc();
		for (Map.Entry<String, Tally> entry : ordered(pinnedNpc))
		{
			Tally tally = entry.getValue();
			List<Rate> watched = rates(entry.getKey());
			/* For every monster, since it repairs the tally it is given; the row is what can be spared. */
			ensureTracked(tally, watched);
			/*
			 * One row past the cap and no more. The trimmer keeps the first forty in this order and
			 * says the list was cut when there are more, which one more row tells it as well as all
			 * of them would; a long log has hundreds.
			 */
			if (loot.npcs.size() > SnapshotTrimmer.MAX_LOOT_NPCS)
			{
				continue;
			}
			CompanionSnapshot.Npc npc = new CompanionSnapshot.Npc();
			npc.npc = entry.getKey();
			npc.kills = tally.kills;
			npc.lastKillMsAgo = tally.lastKillMs > 0 ? Math.max(0L, now - tally.lastKillMs) : null;
			/*
			 * A pet the player has not chosen to share stays here, and so does whether there was one:
			 * every monster's pet row is left out alike, had or not, and from the fingerprint too. The
			 * map knows the fingerprint of its rows less their pets as this, and reads the pet alone as
			 * not shared; every other row goes exactly as it would with pets shared, defaults and all.
			 */
			List<Rate> sent = new ArrayList<>(watched);
			sent.removeIf(rate -> !pets && Boolean.TRUE.equals(rate.pet));
			npc.dropsComplete = true;
			npc.drops = new ArrayList<>();
			/* Sent even for no rated drops: a map whose table has some must learn this one had none. */
			npc.ratedKey = ratedKey(sent);
			for (String item : dropOrder(tally, watched, true))
			{
				int obtained = tally.obtained.getOrDefault(item, 0);
				Integer last = tally.killsAtLast.get(item);
				Integer since = tally.trackedSince.get(item);
				Rate rated = rateFor(watched, item);
				if (rated != null && !sent.contains(rated))
				{
					continue;
				}
				Integer boostedSinceLast = rated == null || rated.boost == null ? null
					: boosted(tally, rated) - tally.boostedAtLast.getOrDefault(item, 0);
				Integer boostedWatched = rated == null || rated.boost == null ? null
					: boosted(tally, rated) - tally.boostedAtStart.getOrDefault(item, 0);
				double[] sharedSinceLast = sharedSince(tally, rated, tally.sharedAtLast.get(item));
				double[] sharedWatched = sharedSince(tally, rated, tally.sharedAtStart.get(item));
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
				CompanionSnapshot.Drop d = new CompanionSnapshot.Drop();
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
				int[] at = tally.atWindow.get(item);
				d.obtainedAtWindow = at == null ? null : at[1];
				npc.drops.add(d);
			}
			loot.npcs.add(npc);
		}
		String current = current();
		if (current != null)
		{
			loot.current = current;
			loot.currentOnTask = tasks.onTask(current) ? Boolean.TRUE : null;
		}
		String[] pin = pin();
		if (pin != null)
		{
			CompanionSnapshot.Pin wire = new CompanionSnapshot.Pin();
			wire.npc = pin[0];
			wire.item = pin[1];
			loot.pinned = wire;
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
		List<String> lines = new ArrayList<>();
		for (Rate rate : watched)
		{
			lines.add(rate.item.toLowerCase(Locale.ROOT).trim() + "|" + (rate.boost == null || rate.boost.when == null ? "" : rate.boost.when));
		}
		Collections.sort(lines);
		int hash = 0x811c9dc5;
		for (byte b : String.join("\n", lines).getBytes(StandardCharsets.UTF_8))
		{
			hash ^= b & 0xff;
			hash *= 0x01000193;
		}
		return String.format(Locale.ROOT, "%08x", hash);
	}

	/** The pinned monster, then by last kill, then by kills — the order the wire and the list share. */
	private List<Map.Entry<String, Tally>> ordered(@Nullable String pinnedNpc)
	{
		List<Map.Entry<String, Tally>> ordered = new ArrayList<>(tallies.entrySet());
		ordered.sort((a, b) ->
		{
			boolean ap = a.getKey().equalsIgnoreCase(pinnedNpc);
			boolean bp = b.getKey().equalsIgnoreCase(pinnedNpc);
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
	 * Rated drops, then the other collection items most recently had first.
	 *
	 * <p>Rarest first on the wire, because the cap truncates from the end and a 1/32,000 history is
	 * the hardest to rebuild. Most common first on the card, because that is the drop a grind is
	 * usually about and the one whose odds mean something within a session.
	 */
	private static List<String> dropOrder(Tally tally, List<Rate> watched, boolean rarestFirst)
	{
		List<Rate> rated = new ArrayList<>(watched);
		rated.sort((a, b) -> rarestFirst ? Double.compare(b.oneIn, a.oneIn) : Double.compare(a.oneIn, b.oneIn));
		List<String> order = new ArrayList<>();
		for (Rate rate : rated)
		{
			order.add(rate.item);
		}
		List<String> others = new ArrayList<>();
		for (String item : tally.obtained.keySet())
		{
			if (rateFor(watched, item) == null)
			{
				others.add(item);
			}
		}
		others.sort((a, b) -> Integer.compare(tally.killsAtLast.getOrDefault(b, 0), tally.killsAtLast.getOrDefault(a, 0)));
		order.addAll(others);
		return order;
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
		for (Map.Entry<String, Tally> entry : tallies.entrySet())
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
	private volatile boolean ordinary;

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
		return KOUREND_EASY_DIARY.equals(when) && Boolean.TRUE.equals(kourendEasy(null));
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
		String kept = store.getScoped(loadedScope, KOUREND_EASY_KEY);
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
		List<Monster> out = new ArrayList<>();
		for (Map.Entry<String, Tally> entry : ordered(pinnedNpc()))
		{
			Tally tally = entry.getValue();
			List<Rate> watched = rates(entry.getKey());
			ensureTracked(tally, watched);
			List<Drop> drops = new ArrayList<>();
			for (String item : dropOrder(tally, watched, false))
			{
				Rate rate = rateFor(watched, item);
				/* A set has no picture of its own: the piece that fell, else the one that stands for it. */
				boolean set = rate != null && rate.pieces != null && !rate.pieces.isEmpty();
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
				boolean boost = rate != null && rate.boost != null;
				double[] sharedSinceLast = sharedSince(tally, rate, tally.sharedAtLast.get(item));
				double[] sharedWatched = sharedSince(tally, rate, tally.sharedAtStart.get(item));
				int[] at = tally.atWindow.get(item);
				drops.add(new Drop(item, id == null ? -1 : id, tally.obtained.getOrDefault(item, 0),
					tally.kills - baseline(tally, item), tally.kills - (since == null ? 0 : since),
					boost ? boosted(tally, rate) - tally.boostedAtLast.getOrDefault(item, 0) : 0,
					boost ? boosted(tally, rate) - tally.boostedAtStart.getOrDefault(item, 0) : 0,
					rate == null ? null : rate.oneIn,
					boost ? rate.boost.oneIn : null, boost ? rate.boost.when : null,
					(int) sharedSinceLast[0], sharedSinceLast[1], (int) sharedWatched[0], sharedWatched[1],
					rate == null || rate.mvp == null ? 1 : rate.mvp, rate != null && Boolean.TRUE.equals(rate.unique),
					at == null ? null : at[1]));
			}
			boolean shares = anyRow(watched, "kills", "shared");
			int shared = 0;
			for (Rate rate : shares ? watched : Collections.<Rate>emptyList())
			{
				/* Every rated row counts a shared kill, so the most any row saw is how many there were. */
				shared = Math.max(shared, (int) tally.weighted.getOrDefault(rate.item, new double[2])[0]);
			}
			out.add(new Monster(entry.getKey(), tally.kills, tally.lastKillMs, drops, anyRow(watched, "kills", "solo") && !shares,
				unit(watched), shared,
				wholeOf.get(key(entry.getKey()))));
		}
		return out;
	}

	/** What one of a monster's kills is: a Barrows "chest" opened, a Doom "run" claimed, else a "kill". */
	private static String unit(List<Rate> watched)
	{
		return anyRow(watched, "needs", "all-brothers") ? "chest" : watched.stream().anyMatch(rate -> rate.delves != null) ? "run" : "kill";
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
		String last = pieces.get(pieces.size() - 1);
		return item.toLowerCase(Locale.ROOT).startsWith(last.toLowerCase(Locale.ROOT) + " ") ? last : pieces.get(0);
	}

	/** One monster, for the sidebar. */
	public static final class Monster
	{
		public final String npc;
		public final int kills;
		/** Wall-clock ms of the last kill, or zero when the log predates keeping it. */
		public final long lastKillMs;
		public final List<Drop> drops;
		/** Its odds are for a player alone, and only kills alone are counted. */
		public final boolean solo;

		/** What one of its kills is: "kill", or a Barrows "chest" opened, a Doom "run" claimed. */
		public final String unit;
		/** Of {@link #kills}, how many were shared with other players, where its drops count a share. */
		public final int shared;
		/** The fight each of its kills is also a kill of, "Royal Titans" for a titan; null for most. */
		@Nullable
		public final String whole;

		Monster(String npc, int kills, long lastKillMs, List<Drop> drops, boolean solo, String unit, int shared,
			@Nullable String whole)
		{
			this.npc = npc;
			this.kills = kills;
			this.lastKillMs = lastKillMs;
			this.drops = Collections.unmodifiableList(drops);
			this.solo = solo;
			this.unit = unit;
			this.shared = shared;
			this.whole = whole;
		}
	}

	/** One drop's standing. {@code oneIn} null is a collection item with no rate to price it. */
	@AllArgsConstructor(access = AccessLevel.PACKAGE)
	public static final class Drop
	{
		public final String item;
		/** For its picture; -1 where neither a drop nor the collection vocabulary has named it. */
		public final int itemId;
		public final int obtained;
		/** Kills since the last one fell, or since watching began when none has. */
		public final int sinceLast;
		/**
		 * Kills since watching began. Overall luck is priced over these, not over every kill: a drop
		 * whose rate arrived at kill 500 has only been watched for the kills since, and dividing its
		 * count by all 1,024 would call it dry on kills nobody looked at.
		 */
		public final int watched;
		/** Of {@link #sinceLast} and {@link #watched}, the kills priced at the boosted rate. */
		public final int boostedSinceLast;
		public final int boostedWatched;
		@Nullable
		public final Double oneIn;
		@Nullable
		public final Double boostOneIn;
		/** "slayer-task", "kourend-easy-diary", or null. */
		@Nullable
		public final String boostWhen;
		/** Of {@link #sinceLast} and {@link #watched}, the kills shared with others, and the player's share of each. */
		public final int sharedSinceLast;
		public final double shareSinceLast;
		public final int sharedWatched;
		public final double shareWatched;
		/** The MVP's bonus its stored rate holds, where the wiki prints the rate without it: Nex's 1.1; else 1. */
		public final double mvp;
		/** A unique, as the table marks it: what "Any unique" adds up, and nothing else is. */
		public final boolean unique;
		/** Of {@link #obtained}, how many had fallen when Any unique's window opened; null where not kept. */
		@Nullable
		public final Integer obtainedAtWindow;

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
		String raw = store.getScoped(loadedScope, PIN_KEY);
		if (raw == null)
		{
			return null;
		}
		String[] parts = raw.split("\n", -1);
		return parts.length == 2 && !parts[0].isEmpty() && !parts[1].isEmpty() ? parts : null;
	}

	@Nullable
	private String pinnedNpc()
	{
		String[] pin = pin();
		return pin == null ? null : pin[0];
	}

	/** A one-line summary for the sidebar, or null when nothing is tracked yet. */
	@Nullable
	public synchronized String summary()
	{
		ensureLoaded();
		/**
		 * The character question comes before the world question, because the world type is empty at
		 * the login screen as well as on a special world. Asking the other way round told a
		 * logged-out player that dryness was paused on this world — the wrong reason — and, because
		 * that string is not null, stood up a Forget button whose scoped delete had no scope to
		 * address and so quietly did nothing.
		 */
		if (loadedScope == null)
		{
			return null;
		}
		if (!ordinary)
		{
			return PAUSED;
		}
		int monsters = tallies.size();
		if (monsters == 0)
		{
			return null;
		}
		long kills = 0;
		for (Tally tally : tallies.values())
		{
			kills += tally.kills;
		}
		return kills + (kills == 1 ? " observed loot kill" : " observed loot kills")
			   + " across " + monsters + (monsters == 1 ? " monster" : " monsters");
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
	boolean forget(java.util.function.BooleanSupplier confirm)
	{
		String scope = store.scopeKey();
		if (scope == null || !confirm.getAsBoolean())
		{
			return false;
		}
		synchronized (this)
		{
			if (!scope.equals(store.scopeKey()))
			{
				return refused(Words.of("luck.switched"));
			}
			return clear(scope);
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
		String scope = store.scopeKey();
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
				raw = store.getScoped(scope, STORE_KEY);
			}
			catch (RuntimeException transientFailure)
			{
				/* One immediate local retry keeps the triggering receipt. Longer outages pause counting. */
				raw = store.getScoped(scope, STORE_KEY);
			}
			if (raw == null || raw.isEmpty())
			{
				return;
			}
			Map<String, Tally> stored = gson.fromJson(raw, STORE_TYPE);
			Objects.requireNonNull(stored);
			String before = gson.toJson(stored, STORE_TYPE);
			stored.forEach((name, tally) ->
			{
				if (tally != null && name != null && !name.trim().isEmpty()
					&& tally.kills >= 0 && tally.kills <= MAX_COUNT)
				{
					/** An older blob may predate a field; empty maps beat null dereferences. */
					tally.obtained = orEmpty(tally.obtained);
					tally.killsAtLast = orEmpty(tally.killsAtLast);
					tally.trackedSince = orEmpty(tally.trackedSince);
					tally.itemIds = orEmpty(tally.itemIds);
					if (tally.collection == null)
					{
						tally.collection = new LinkedHashSet<>();
					}
					tally.boostedKills = orEmpty(tally.boostedKills);
					tally.boostedAtLast = orEmpty(tally.boostedAtLast);
					tally.boostedAtStart = orEmpty(tally.boostedAtStart);
					/* The shared counters too, and a pair that is not one: either would throw and lose every monster. */
					tally.weighted = pairs(tally.weighted);
					tally.sharedAtLast = pairs(tally.sharedAtLast);
					tally.sharedAtStart = pairs(tally.sharedAtStart);
					tally.atWindow = orEmpty(tally.atWindow);
					if (tally.lastKillMs < 0)
					{
						tally.lastKillMs = 0;
					}
					if (tally.collectionSince == null || tally.collectionSince < 0 || tally.collectionSince > tally.kills)
					{
						tally.collectionSince = tally.kills;
					}
					ensureTracked(tally, rates(name));
					tallies.put(name, tally);
				}
			});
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

	private boolean write(String scope, Map<String, Tally> value)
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

	private static void resetHistory(Tally tally, String item)
	{
		tally.trackedSince.put(item, tally.kills);
		tally.obtained.put(item, 0);
		tally.killsAtLast.remove(item);
		shareBaseline(tally.sharedAtLast, tally, item);
		shareBaseline(tally.sharedAtStart, tally, item);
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
	private static void ensureTracked(Tally tally, List<Rate> watched)
	{
		Set<String> rated = new HashSet<>();
		/* A piece of a watched set counts under the set now; its old row of sightings goes. */
		Set<String> pieces = new HashSet<>();
		for (Rate rate : watched)
		{
			rated.add(rate.item);
			if (rate.pieces != null)
			{
				pieces.addAll(rate.pieces);
			}
		}
		for (String item : new ArrayList<>(tally.collection))
		{
			if (rated.contains(item) || pieces.contains(item))
			{
				tally.collection.remove(item);
				resetHistory(tally, item);
			}
		}
		for (String item : new ArrayList<>(tally.obtained.keySet()))
		{
			if (rated.contains(item))
			{
				continue;
			}
			Integer obtained = tally.obtained.get(item);
			Integer at = tally.killsAtLast.get(item);
			Integer since = tally.trackedSince.get(item);
			if (!tally.collection.contains(item) || obtained == null || obtained <= 0 || obtained > MAX_COUNT
				|| at == null || since == null || since < 0 || at < since || at > tally.kills)
			{
				/* Its other rows go below, with every row that is neither obtained nor rated. */
				tally.obtained.remove(item);
			}
		}
		tally.collection.retainAll(tally.obtained.keySet());
		Set<String> kept = new HashSet<>(tally.obtained.keySet());
		kept.addAll(rated);
		Arrays.asList(tally.killsAtLast, tally.trackedSince, tally.itemIds).forEach(rows -> rows.keySet().retainAll(kept));
		Arrays.asList(tally.boostedAtLast, tally.boostedAtStart, tally.sharedAtLast, tally.sharedAtStart, tally.weighted,
			tally.atWindow).forEach(rows -> rows.keySet().retainAll(rated));
		for (Rate rate : watched)
		{
			Integer since = tally.trackedSince.get(rate.item);
			Integer obtained = tally.obtained.get(rate.item);
			Integer at = tally.killsAtLast.get(rate.item);
			if (since == null || since < 0 || since > tally.kills || obtained == null
				|| obtained < 0 || obtained > MAX_COUNT || (obtained == 0 && at != null)
				|| (obtained > 0 && (at == null || at < since || at > tally.kills))
				|| !boostConsistent(tally, rate))
			{
				restart(tally, rate);
			}
		}
		/*
		 * Any unique's window is the kills since its newest row began. An older row's count at that
		 * kill can be read only at that kill, so it is taken as the window opens — a table update, a
		 * restart — and kept while the window stays where it was; otherwise it is not known.
		 */
		int window = -1;
		for (Rate rate : watched)
		{
			window = Boolean.TRUE.equals(rate.unique) ? Math.max(window, tally.trackedSince.get(rate.item)) : window;
		}
		for (Rate rate : watched)
		{
			int[] at = tally.atWindow.get(rate.item);
			int obtained = tally.obtained.get(rate.item);
			boolean older = Boolean.TRUE.equals(rate.unique) && tally.trackedSince.get(rate.item) < window;
			boolean taken = at != null && at.length == 2 && at[0] == window && at[1] >= 0 && at[1] <= obtained;
			if (older && !taken && tally.kills == window)
			{
				tally.atWindow.put(rate.item, new int[] {window, obtained});
			}
			else if (!older || !taken)
			{
				tally.atWindow.remove(rate.item);
			}
		}
	}

	/**
	 * A boosted item's baselines exist and fit inside its counter; an unboosted item has none.
	 *
	 * <p>A rate gaining a boost lands here with no baselines, and restarts: its earlier kills were
	 * never sorted by condition, so they cannot be priced by two rates.
	 */
	private static boolean boostConsistent(Tally tally, Rate rate)
	{
		Integer last = tally.boostedAtLast.get(rate.item);
		Integer start = tally.boostedAtStart.get(rate.item);
		if (rate.boost == null)
		{
			return last == null && start == null;
		}
		int now = boosted(tally, rate);
		int kills = tally.kills - tally.trackedSince.getOrDefault(rate.item, 0);
		return last != null && start != null && start >= 0 && start <= last && last <= now && now - start <= kills;
	}

	/** This table describes ordinary members worlds; F2P cannot roll every listed member item. */
	static boolean ordinaryWorld(EnumSet<WorldType> types)
	{
		return types != null && types.contains(WorldType.MEMBERS)
			   && EnumSet.of(WorldType.MEMBERS, WorldType.PVP, WorldType.BOUNTY,
							 WorldType.SKILL_TOTAL, WorldType.HIGH_RISK).containsAll(types);
	}
}
