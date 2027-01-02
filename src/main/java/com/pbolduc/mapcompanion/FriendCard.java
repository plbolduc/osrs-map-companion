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

import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.function.*;
import javax.annotation.*;
import javax.swing.*;
import lombok.*;
import lombok.experimental.*;
import okhttp3.Call;
import static com.pbolduc.mapcompanion.MapCompanionPanel.*;
import static javax.swing.SwingUtilities.invokeLater;
import static net.runelite.client.ui.ColorScheme.*;

/**
 * A friend's way into a group: they pick a name, and the player whose name it is lets them in.
 *
 * <ul>
 *   <li>{@link #line}, in {@link ConnectCard}'s list of ways into a group: how many friends are on, and
 *       <i>Ask ▾</i>, which opens their names with the world each is on. A press of one asks that friend.
 *       The map is asked again every few seconds until the friend answers, five minutes pass, or the
 *       button, which says Cancel meanwhile, is pressed.
 *   <li>{@link #door}, over everything else in the sidebar: who is asking, <i>Let in</i> and <i>No</i>.
 * </ul>
 *
 * <p><b>Names are picked, not typed.</b> Only a friend who looks online can be asked, and the game's list
 * has every one of them, so a box could only add names that are refused. A long list scrolls.
 *
 * <p><b>Being a friend only lets somebody ask.</b> A friends list holds people met once, and a group
 * shows its members where everybody is, so a person presses. A question is shown once the game's own
 * list has the asker on the world the map was told ({@link ClanWatch#knocks}), and an answer is taken
 * only from a friend it has where the answer says. That checks a name and does not prove it: somebody with
 * another client, who knows a friend's name and world, could give both, so Let in says to ask a friend who was
 * not expected. The list is never sent. EDT.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
final class FriendCard
{
	static final long WAIT_MS = 300_000L;
	/** The names before the list scrolls. It then shows half of one more, which says there are others. */
	private static final int ROWS = 6, ROW = 18;
	/** The game's own two colours for a friend's world: the player's, and any other. */
	static final Color SAME_WORLD = new Color(13, 193, 13), OTHER_WORLD = new Color(240, 220, 40);

	ConnectCard connect;
	ConnectClient client;
	ClanWatch watch;
	Pairing pairing;
	MemberIdentity identity;
	IntSupplier world;
	Runnable refresh;

	@PackagePrivate
	JPanel door = column(), line = column(SURFACE), names = column(SURFACE);
	JLabel head = label(Color.WHITE), about = label(SUBTLE);
	JButton press = tag("friend.ask", smallButton("Ask"));
	JScrollPane scroll = left(new JScrollPane(names));
	ConnectCard.Said said = new ConnectCard.Said("friend.asked", CARD_WIDTH);
	@NonFinal
	boolean open;
	/** The request the map is holding, or null while nobody is asked. */
	@NonFinal
	@Nullable
	Call held;
	/** Who is asked, as the game spells them, which map was approved, and the group the player was in then. */
	@NonFinal
	String friend = "", server = "", from = "";
	@NonFinal
	long until;
	/** The last world the player was on, and the name they ask by: a hop has neither, and the question outlives one. */
	@NonFinal
	int on;
	@NonFinal
	String me = "";
	/** How long an answer waits for the game's list to agree with it. */
	@NonFinal
	@PackagePrivate
	long settleMs = 6_000L;

	private void build()
	{
		scroll.setBorder(null);
		scroll.getVerticalScrollBar().setUnitIncrement(16);
		pad(said, 4, 0, 0, 0);
		pad(line, 6, 0, 0, 0);
		stack(line, ConnectCard.way(ConnectCard.lines(head, about), press), scroll, said);
		onClick(press, () ->
		{
			open = held == null && !open;
			visible(false, said);
			stop();
			refresh.run();
		});
	}

	/** One press of a name, and that friend is asked. */
	private void pick(String name)
	{
		server = connect.approved(said::refuse);
		if (server != null)
		{
			friend = name;
			from = pairing.code();
			until = nowMs() + WAIT_MS;
			said.say(phrase("friend.waiting"), false, false);
			ask();
		}
		refresh.run();
	}

	private void ask()
	{
		int now = world.getAsInt();
		on = now > 0 ? now : on;
		var player = watch.getPlayer();
		me = player == null ? me : player;
		held = client.askFriend(server, identity.installationKey(), Map.of("to", friend, "name", me, "world", on),
			(call, outcome) -> invokeLater(() -> answered(call, outcome, nowMs() + settleMs)));
	}

	/**
	 * What the map said. A yes waits, still asking, while Connect is on its way, whose group would take its
	 * place as it lands; and for a few seconds while the friend is on another world here than they said, since
	 * a friend who hops and presses at once is heard of from the map before the game's list has them there.
	 */
	private void answered(Call call, ConnectClient.Outcome outcome, long settled)
	{
		var one = watch.friend(friend);
		if (call != held || moved() || one == null)
		{
			return;
		}
		var by = outcome.said.friend;
		var named = by == null || ClanWatch.same(by.name, friend);
		var proven = named && (by == null || one.getValue().equals(by.world));
		if (outcome.joined != null && (connect.asking || named && !proven && nowMs() < settled))
		{
			var again = new javax.swing.Timer(500, e -> answered(call, outcome, settled));
			again.setRepeats(false);
			again.start();
			return;
		}
		held = null;
		var waits = outcome.joined == null && outcome.message == null;
		if (waits && nowMs() < until)
		{
			ask();
			return;
		}
		var wrong = waits ? phrase("friend.noAnswer", friend)
			: proven ? null : phrase("friend.unproven", friend);
		connect.finishConnect(server, wrong == null ? outcome : ConnectClient.Outcome.refused(wrong), said::refuse);
	}

	/** True with nobody asked any more: the player has gone to another group or map, or logged out. */
	private boolean moved()
	{
		if (!(from + server).equals(pairing.code() + pairing.serverUrl()) || watch.friend(friend) == null)
		{
			stop();
		}
		return held == null;
	}

	/** Nobody is asked any more, and the map takes the question off the friend's sidebar. */
	void stop()
	{
		if (held != null)
		{
			held.cancel();
			held = null;
			visible(false, said);
		}
	}

	void refresh()
	{
		if (line.getComponentCount() == 0)
		{
			build();
		}
		/* By name, since a long list is looked through. Another world than the player's is below zero, so a hop redraws. */
		var online = new TreeMap<String, Integer>(String.CASE_INSENSITIVE_ORDER);
		watch.getFriends().forEach((name, where) ->
		{
			if (where > 0)
			{
				online.put(name, where == world.getAsInt() ? where : -where);
			}
		});
		var asking = !moved();
		var none = online.isEmpty() && !asking;
		/* While Connect is on its way a question would be dropped as it lands. */
		press.setEnabled(!connect.asking);
		open &= !asking && !none && press.isEnabled() && connect.list.isVisible();
		int room = CARD_WIDTH - (none ? 6 : 64);
		setWrapped(head, asking ? "Asking " + friend + "…" : "A friend's group", room);
		setWrapped(about, asking ? "They press Let in" : watch.getPlayer() == null ? phrase("friend.logIn")
			: none ? phrase("friend.none") : online.size() + " online", room);
		press.setText(asking ? "Cancel" : open ? "Ask ▴" : "Ask ▾");
		visible(!none, press);
		if (!connect.list.isVisible())
		{
			visible(false, said);
		}
		redraw(names, open ? online.entrySet() : List.<Map.Entry<String, Integer>>of(), one -> name(one, online.size() > ROWS ? 6 : 0));
		scroll.setPreferredSize(new Dimension(CARD_WIDTH, Math.min(ROWS * ROW + ROW / 2, names.getPreferredSize().height)));
		visible(open, capped(scroll));
		redraw(door, watch.getWaiting().entrySet(), this::knock);
	}

	/** One friend: a button the width of the card, with their world at its end as the game colours it, {@code clear} of a scroll bar. */
	private void name(Map.Entry<String, Integer> one, int clear)
	{
		int where = one.getValue();
		var pick = tag("friend.pick", linkButton(one.getKey()));
		pick.setForeground(Color.WHITE);
		pick.setLayout(new BorderLayout());
		var on = label("W" + Math.abs(where), where > 0 ? SAME_WORLD : OTHER_WORLD);
		pad(on, 0, 0, 0, clear);
		pick.add(on, BorderLayout.EAST);
		hint(pick, phrase("friend.askTip", one.getKey()));
		onClick(pick, () -> pick(one.getKey()));
		names.add(pick);
	}

	private void knock(Map.Entry<String, String> ask)
	{
		var card = card(6, 8);
		var said = new ConnectCard.Said("friend.said", CARD_WIDTH);
		var letIn = tag("friend.letIn", smallButton("Let in"));
		var no = tag("friend.no", smallButton("No"));
		hint(letIn, phrase("friend.letInTip"));
		hint(no, phrase("friend.noTip"));
		stack(card, wrapped(phrase("friend.wants", ask.getValue()), Color.WHITE, CARD_WIDTH), gap(4, SURFACE),
			fill(row(SURFACE, letIn, no), SURFACE), said);
		for (var press : List.of(letIn, no))
		{
			onClick(press, () ->
			{
				/* Answered at once; the map's next word takes it out of the list, and a press it refused comes back. */
				visible(false, card);
				client.answerFriend(pairing.signed(identity.id()), Map.of("id", ask.getKey(), "letIn", press == letIn, "world", world.getAsInt()),
					outcome -> invokeLater(() ->
					{
						if (outcome.message != null)
						{
							said.refuse(outcome.message);
							visible(true, card);
						}
					}));
			});
		}
		stack(door, slot(card, 6));
	}
}
