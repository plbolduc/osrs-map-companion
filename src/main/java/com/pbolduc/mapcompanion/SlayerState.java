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

import com.google.inject.Singleton;
import java.util.Objects;
import javax.annotation.Nullable;
import lombok.AllArgsConstructor;
import com.pbolduc.mapcompanion.CompanionSnapshot.*;
import static com.pbolduc.mapcompanion.RelayResponse.SlayerOptions;

/**
 * One character's local counter and the server's ranked places. Counts never invalidate the list.
 * The relay epoch and revision order both receive channels; a character/task/preferences change
 * hides the previous answer immediately, before a request or its replacement answer can finish.
 *
 * <p>A new ranking choice for the same task keeps the places it hid as {@link View#previous}, so the
 * card can show them greyed under the controls just used until the new ones arrive. That copy is
 * for the eye only: {@link View#options} stays empty meanwhile, so nothing acts on places ranked
 * for another choice.
 *
 * <p>A world hop is the same kind of wait. For a moment after it every varbit reads zero, so the
 * reading is unsettled and goes out as no task, which is what a reader that cannot know yet must
 * send. The card meanwhile keeps the last settled reading ({@link View#shown}) and its places,
 * greyed, until a settled reading replaces them. A logout drops that copy and another character
 * clears everything, so a second character never sees the first one's task.
 */
@Singleton
final class SlayerState
{
	private final DirectiveEpoch epoch = new DirectiveEpoch();
	private String member;
	private String task;
	private String area;
	private String order = "best";
	private boolean hideWilderness = true;
	private Integer remaining;
	private long revision;
	private long seenRevision;
	private SlayerOptions options;
	/** The places the last choice change or hop hid, for the task the card shows; display only. */
	private SlayerOptions previous;
	private long receivedAt;
	/** Whether the reading in task, area and remaining was taken after the session settled. */
	private boolean settled;
	/** Through a hop's unsettled window, the last settled reading; display only. */
	private Reading kept;
	/** The task id the last tick read, and the one the settled reading was taken under; see {@link #count}. */
	private int target, readUnder;

	/** One reading of the assignment, as the card shows it. */
	@AllArgsConstructor
	static final class Reading
	{
		@Nullable
		final String task;
		@Nullable
		final String area;
		@Nullable
		final Integer remaining;
		/** Taken after the session settled; before that a missing task says nothing about the game. */
		final boolean settled;
	}

	@AllArgsConstructor
	static final class View
	{
		final String task;
		final String area;
		final Integer remaining;
		final SlayerOptions options;
		final boolean stale;
		/** Display only: the places kept from before a choice change or a hop, while {@link #options} waits. */
		final SlayerOptions previous;
		/** The choice the places are ranked, or being ranked, for. */
		final String order;
		final boolean hideWilderness;
		/** The reading the card shows: the last one taken or, through a hop's window, the last settled one. */
		final Reading shown;
	}

	/** A settled reading: the task the game holds, or null for none. */
	synchronized void local(@Nullable String incomingMember, @Nullable Slayer local, String incomingOrder, boolean hide)
	{
		read(incomingMember, local, incomingOrder, hide);
		/* The build reads the task in the tick that just gave its id to count. */
		readUnder = target;
		settled = true;
		kept = null;
		dropPlacesOfAnotherTask();
	}

	/**
	 * The task's id and count as the tick reads them, so the card's count follows each kill and not
	 * only each snapshot, which waits out a failing post and never comes under a refusal. Nothing
	 * else moves: no place is hidden and nothing is sent, so a count goes in only where the next
	 * build would read the same. That is a fall of the count the reading was taken under, in a
	 * settled session. A rise is a new assignment and another id another task, whose name only a
	 * build reads; for a moment after a login or hop every varp reads zero. Client thread.
	 */
	synchronized void count(int task, int kills, boolean settledNow)
	{
		target = task;
		if (settledNow && task == readUnder && remaining != null && kills >= 0 && kills < remaining)
		{
			remaining = kills;
		}
	}

	/**
	 * No reading the session can stand behind yet. What it leaves for the next post is exactly what
	 * a settled "no task" leaves; only the card goes on showing a reading a hop asked it to keep.
	 */
	synchronized void unread(@Nullable String incomingMember, String incomingOrder, boolean hide)
	{
		read(incomingMember, null, incomingOrder, hide);
		settled = false;
		dropPlacesOfAnotherTask();
	}

	private void read(@Nullable String incomingMember, @Nullable Slayer local, String incomingOrder, boolean hide)
	{
		if (!Objects.equals(member, incomingMember))
		{
			clear();
			member = incomingMember;
		}
		String nextTask = local == null ? null : local.taskName;
		String nextArea = local == null ? null : local.areaName;
		if (!Objects.equals(task, nextTask) || !Objects.equals(area, nextArea))
		{
			options = null;
			seenRevision = 0;
		}
		else if (!Objects.equals(order, incomingOrder) || hideWilderness != hide)
		{
			rankAgain();
		}
		task = nextTask;
		area = nextArea;
		remaining = local == null ? null : local.remaining;
		order = "single".equals(incomingOrder) ? "single" : "best";
		hideWilderness = hide;
	}

	/**
	 * A world hop: the readings after it are unsettled for a moment. The card keeps the last settled
	 * one, and its places to show greyed, until a settled reading replaces it. Client thread.
	 */
	synchronized void hop()
	{
		if (settled && kept == null)
		{
			kept = new Reading(task, area, remaining, true);
		}
		if (options != null)
		{
			previous = options;
		}
	}

	/** Logged out: a reading kept through a hop does not outlive the session that read it. */
	synchronized void loggedOut()
	{
		kept = null;
		dropPlacesOfAnotherTask();
	}

	/** Places kept to show stay only while they are for the task the card shows: never another task's. */
	private void dropPlacesOfAnotherTask()
	{
		Reading shown = shown();
		if (previous != null && !(Objects.equals(previous.taskName, shown.task) && Objects.equals(previous.areaName, shown.area)))
		{
			previous = null;
		}
	}

	private Reading shown()
	{
		return kept != null ? kept : new Reading(task, area, remaining, settled);
	}

	synchronized void choices(String incomingOrder, boolean hide)
	{
		if (!Objects.equals(order, incomingOrder) || hideWilderness != hide)
		{
			rankAgain();
		}
		order = "single".equals(incomingOrder) ? "single" : "best";
		hideWilderness = hide;
	}

	/** A new choice for the same task: its answer is asked for again, and the old places kept to show. */
	private void rankAgain()
	{
		if (options != null)
		{
			previous = options;
		}
		options = null;
		seenRevision = 0;
	}

	synchronized SlayerPreferences preferences()
	{
		SlayerPreferences preferences = new SlayerPreferences();
		preferences.order = order;
		preferences.hideWilderness = hideWilderness;
		preferences.seenRevision = seenRevision;
		return preferences;
	}

	synchronized void accept(@Nullable String incomingMember, @Nullable RelayResponse.Directive directive, long now)
	{
		if (member == null || !member.equals(incomingMember) || directive == null)
		{
			return;
		}
		DirectiveEpoch.Seen scope = epoch.accept(directive.relayEpoch);
		if (scope == DirectiveEpoch.Seen.INVALID)
		{
			return;
		}
		if (scope == DirectiveEpoch.Seen.NEW)
		{
			options = null;
			revision = 0;
			seenRevision = 0;
		}
		receivedAt = now;
		if (directive.slayerRevision <= 0 || directive.slayerRevision < revision)
		{
			return;
		}
		SlayerOptions incoming = directive.slayerOptions;
		if (incoming != null && (!Objects.equals(task, incoming.taskName) || !Objects.equals(area, incoming.areaName)
								 || !Objects.equals(order, incoming.order) || hideWilderness != incoming.hideWilderness))
		{
			return;
		}
		// An absent field without a revision means "unchanged"; a newer removal means "no task".
		if (incoming == null && task != null)
		{
			return;
		}
		options = incoming;
		if (incoming != null)
		{
			previous = null;
		}
		// The map answers a hop's unsettled reading with a removal; a kept reading's places outlast it.
		dropPlacesOfAnotherTask();
		revision = directive.slayerRevision;
		seenRevision = revision;
		receivedAt = now;
	}

	synchronized View view(long now)
	{
		return new View(task, area, remaining, options, receivedAt > 0 && now - receivedAt > 120_000,
			previous, order, hideWilderness, shown());
	}
	synchronized void clear()
	{
		member = null;
		task = null;
		area = null;
		remaining = null;
		options = null;
		previous = null;
		settled = false;
		kept = null;
		revision = 0;
		seenRevision = 0;
		receivedAt = 0;
		epoch.clear();
	}
}
