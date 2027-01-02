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

import com.pbolduc.mapcompanion.RelayResponse.ClanOpen;
import java.awt.Color;
import java.util.*;
import java.util.function.*;
import javax.annotation.*;
import javax.swing.*;
import lombok.*;
import lombok.experimental.*;
import net.runelite.api.clan.ClanRank;
import static com.pbolduc.mapcompanion.MapCompanionPanel.*;
import static javax.swing.SwingUtilities.invokeLater;
import static net.runelite.client.ui.ColorScheme.*;

/**
 * A clan's way into a group, in the two places the sidebar shows it.
 *
 * <ul>
 *   <li>{@link #line}: the clan by name, with <i>Join</i>, in {@link ConnectCard}'s list of ways into a
 *       group, and for a character in no clan what it takes, so that they hear of it. Gone while the group
 *       is the clan's already. While the map says the clan no longer lets this player in, what to do about it.
 *   <li>{@link #leader}: over the friends. <i>Open to my clan…</i> for whoever runs the group and leads the
 *       clan, and then, for everybody in the group, which clan it is open to and from which rank.
 * </ul>
 *
 * <p>Nothing is asked before a press, and a press sends the clan's name and this character's name, with
 * its world to join. Who is in the clan is answered by the game, in the RuneLite of somebody who pressed
 * one of these themself: {@link ClanWatch}. EDT, but for {@code onClient}, which reads the game.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
final class ClanCard
{
	/** How many groups a press may turn down for not being the clan's own before it says so. */
	private static final int TRIES = 5;

	ConnectCard connect;
	ConnectClient client;
	ClanWatch watch;
	DestinationState destinations;
	Pairing pairing;
	MemberIdentity identity;
	IntSupplier world;
	Consumer<Runnable> onClient;
	Runnable refresh;

	@PackagePrivate
	JPanel line = column(SURFACE), leader = column();
	JLabel name = label(Color.WHITE), whose = label(SUBTLE);
	JButton join = tag("clan.join", smallButton("Join"));
	ConnectCard.Said said = new ConnectCard.Said("clan.said", CARD_WIDTH);
	/** What to do once the clan no longer lets this player in, over the button that does it. */
	JLabel step = label(SUBTLE);
	JPanel press = column(SURFACE);

	JButton open = tag("clan.open", linkButton("Open to my clan…")), change = tag("clan.change", linkButton("Change…"));
	JLabel openTo = label(Color.WHITE), from = label(SUBTLE), head = label(Color.WHITE);
	JPanel strip = column(), form = card(6, 8);
	JComboBox<ClanWatch.Rank> rank = small(new JComboBox<>());
	JButton save = tag("clan.save", smallButton("Open")), close = tag("clan.close", linkButton("Close to the clan"));
	ConnectCard.Said formSaid = new ConnectCard.Said("clan.formSaid", CARD_WIDTH);
	@NonFinal
	boolean formOpen, built;

	private void build()
	{
		built = true;
		hint(join, phrase("clan.joinTip"));
		onClick(join, this::join);
		pad(said, 4, 0, 0, 0);
		pad(formSaid, 4, 0, 0, 0);
		pad(step, 0, 0, 4, 0);
		press.add(ConnectCard.way(ConnectCard.lines(name, whose), join));
		stack(ConnectCard.underlined(line), step, press, said);

		open.setForeground(BRAND_ORANGE);
		hint(open, phrase("clan.openTip"));
		onClick(open, this::openForm);
		change.setForeground(BRAND_ORANGE);
		onClick(change, this::openForm);
		var words = column();
		stack(words, openTo, from);
		strip.add(left(bar(4, PANEL, null, words, change)));
		pad(strip, 2, 0, 6, 0);

		var who = label("Who can join");
		pad(who, 6, 0, 3, 0);
		var cancel = smallButton("Cancel");
		onClick(cancel, () -> showForm(false));
		onClick(save, () -> send(watch.getMine(), false));
		onClick(close, () -> send(null, false));
		stack(form, head, who, fill(rank, SURFACE), gap(4, SURFACE), wrapped(phrase("clan.openMeans"), SUBTLE, CARD_WIDTH), gap(6, SURFACE),
			fill(row(SURFACE, save, cancel), SURFACE), close, formSaid);
		stack(leader, open, strip, slot(form));
	}

	/** As of now: {@code refused} is what the map holds to, and {@code runs} whether this player runs the group. */
	void refresh(boolean ready, boolean runs, @Nullable RelayClient.Refused refused)
	{
		if (!built)
		{
			build();
		}
		var mine = connect.loggedIn ? watch.getMine() : null;
		var clan = ready ? destinations.getClan() : null;
		var out = refused != null && refused.clans();
		visible(out || mine == null || clan == null || !mine.clan.equalsIgnoreCase(clan.name), line);
		showKeeping(step, !out ? null : !connect.loggedIn ? phrase("clan.logIn") : mine == null ? phrase("clan.none") : phrase("clan.step"), CARD_WIDTH);
		visible(mine != null || !out, press);
		visible(mine != null, join);
		int room = CARD_WIDTH - (mine == null ? 6 : 64);
		setWrapped(name, mine == null ? "Your clan" : mine.clan, room);
		setWrapped(whose, mine != null ? "Your clan" : connect.loggedIn ? phrase("clan.toJoin") : phrase("clan.logIn"), room);
		join.setEnabled(!connect.asking);
		/* What a press said goes with the list it was pressed in. */
		if (!connect.list.isVisible())
		{
			visible(false, said);
		}

		var leads = ready && runs && mine != null && !mine.ranks.isEmpty();
		formOpen &= leads;
		visible(leads && clan == null && !formOpen, open);
		visible(clan != null && !formOpen, strip);
		visible(leads, change);
		visible(formOpen, form, form.getParent());
		visible(clan != null, close);
		if (clan != null)
		{
			int width = TEXT_WIDTH - widthOf(change) - 4;
			setWrapped(openTo, "Open to " + clan.name, width);
			setWrapped(from, phrase("clan.andUp", clan.rankName), width);
		}
	}

	/** The form, on the rank the group is open from, or the highest the clan made itself: the fewest people short of its leaders. */
	private void openForm()
	{
		var mine = watch.getMine();
		if (mine == null)
		{
			return;
		}
		var clan = destinations.getClan();
		rank.removeAllItems();
		for (var choice : mine.ranks)
		{
			rank.addItem(choice);
			if (clan == null ? choice.rank < ClanRank.ADMINISTRATOR.getRank() : choice.rank <= clan.minRank)
			{
				rank.setSelectedItem(choice);
			}
		}
		setWrapped(head, clan == null ? phrase("clan.openHead", mine.clan) : "Open to " + mine.clan, CARD_WIDTH);
		save.setText(clan == null ? "Open" : "Save");
		visible(false, formSaid);
		showForm(true);
	}

	private void showForm(boolean shown)
	{
		formOpen = shown;
		refresh.run();
	}

	/** Open the group to the clan from the rank picked, or close it again when {@code mine} is null. */
	private void send(@Nullable ClanWatch.Mine mine, boolean beside)
	{
		var as = pairing.signed(identity.id());
		var chosen = (ClanWatch.Rank) rank.getSelectedItem();
		if (as == null || chosen == null)
		{
			formSaid.refuse(ConnectClient.FAILED);
			return;
		}
		ConnectClient.ClanAsk ask = null;
		if (mine != null)
		{
			ask = new ConnectClient.ClanAsk(mine.clan, mine.player);
			ask.minRank = chosen.rank;
			ask.rankName = chosen.name;
			ask.beside = beside;
		}
		formSaid.say(mine == null ? "Closing…" : "Opening…", false, false);
		client.openClan(as, ask, outcome -> onClient.accept(() ->
		{
			/* Somebody had a group open to this clan already. It stands in the way only if the clan says they lead it. */
			boolean again = mine != null && !beside && outcome.said.openedBy != null && !watch.mayOpen(mine.clan, outcome.said.openedBy);
			invokeLater(() ->
			{
				if (again)
				{
					send(mine, true);
				}
				else if (outcome.message != null)
				{
					formSaid.refuse(outcome.message);
				}
				else
				{
					taken(as, mine == null ? null : chosen, mine);
				}
			});
		}));
	}

	/** The map took it: said here at once, and by the map to everybody in the group on its next word. */
	private void taken(Pairing.Signed as, @Nullable ClanWatch.Rank chosen, @Nullable ClanWatch.Mine mine)
	{
		ClanOpen now = null;
		if (chosen != null)
		{
			now = new ClanOpen();
			now.name = mine.clan;
			now.rankName = chosen.name;
			now.minRank = chosen.rank;
			pairing.vouch(as.server, as.code);
		}
		destinations.setClan(now);
		showForm(false);
	}

	private void join()
	{
		var mine = watch.getMine();
		if (mine == null || !mine.chatting)
		{
			said.refuse(mine == null ? phrase("clan.none") : phrase("clan.chat"));
			return;
		}
		var server = connect.begin(said::refuse);
		if (server != null)
		{
			said.say("Asking " + mine.clan + "…", false, false);
			ask(server, mine, new ArrayList<>());
		}
	}

	private void ask(String server, ClanWatch.Mine mine, List<String> skip)
	{
		var ask = new ConnectClient.ClanAsk(mine.clan, mine.player);
		ask.world = world.getAsInt();
		ask.skip = skip;
		client.joinClan(server, identity.installationKey(), ask, outcome -> onClient.accept(() ->
		{
			/* None to check for a group this RuneLite is in already. */
			if (outcome.said.clan == null || watch.proves(outcome.said.clan))
			{
				invokeLater(() -> joined(server, mine, outcome));
				return;
			}
			skip.add(outcome.joined.code);
			if (skip.size() < TRIES)
			{
				ask(server, mine, skip);
				return;
			}
			invokeLater(() -> joined(server, mine, ConnectClient.Outcome.refused(phrase("clan.unproven"))));
		}));
	}

	private void joined(String server, ClanWatch.Mine mine, ConnectClient.Outcome outcome)
	{
		var rank = "clan_rank".equals(outcome.said.reason) && !mine.rankName.isEmpty() ? " " + phrase("clan.yourRank", mine.rankName) : "";
		/* No group yet is nobody's refusal, so it is the line's grey. */
		if (connect.finishConnect(server, outcome, message -> said.say(message + rank, !"clan_none".equals(outcome.said.reason), false)))
		{
			pairing.vouch(server, outcome.joined.code);
			refresh.run();
		}
	}
}
