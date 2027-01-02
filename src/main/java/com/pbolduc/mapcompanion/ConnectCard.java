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
import java.awt.datatransfer.*;
import java.io.*;
import java.util.*;
import java.util.List;
import java.util.function.*;
import javax.annotation.*;
import javax.swing.*;
import javax.swing.Timer;
import javax.swing.text.*;
import lombok.*;
import lombok.experimental.*;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.ui.FontManager;
import net.runelite.client.util.*;
import static com.pbolduc.mapcompanion.JoinCode.*;
import static com.pbolduc.mapcompanion.MapCompanionPanel.*;
import static javax.swing.SwingUtilities.invokeLater;
import static net.runelite.client.ui.ColorScheme.*;

/**
 * The connection, at the top of the daily page: the status card with its dot and the gear, the one
 * orange button, and the one list of ways into a group: the groups the player has been in, each with
 * Switch, one of their own with Connect, their clan's with Join ({@link ClanCard}), the box for an
 * invite or a code, and a friend's with Ask ({@link FriendCard}). Also the group's own buttons, Invite
 * friends and Join or switch ▾, which sit over the tabs, and every dialog and message those presses open.
 *
 * <p>A class of its own because all of it is one conversation with the map — Connect, Join, Open the
 * map, Rename, an invite — and the state that conversation keeps, whether a press is waiting, why
 * the last Connect made no group, whether the field is open, belongs to nothing else in the sidebar.
 * {@link MapCompanionPanel} places it and calls its two refreshes: the status card's first, and its
 * buttons' after the Group tab's own refresh, which decides where Invite friends goes.
 *
 * <p><b>Switch and Join are two words for two things.</b> A group in the first part of the list is one
 * this RuneLite is in already, so a press goes there and asks nobody. A group in the second is not, and
 * takes an invite or the clan's word. They were a menu, a field under it, and a button of the clan's
 * own, and nothing said which of the three a friend's message was for.
 *
 * <p><b>The plugin is enough on its own.</b> Before a group the list is in the status card, and the orange
 * button is <i>Connect</i> on its first line, which makes a group for the player ({@link ConnectClient}).
 * Every line is the same shape, so none of them has to be found. A way that cannot be used now keeps its
 * line and says what it needs, where a hidden one would be a way nobody hears of. Once connected the
 * button is <i>Open the map</i>, which opens the website already in the group as this player, and the list
 * folds away until Join or switch ▾ or a refusal needs it.
 *
 * <p><b>Reading the clipboard is a button, never a background job.</b> Nothing here looks at the
 * clipboard unless somebody pressed <i>Join</i> with nothing in the box, which is the same standard the
 * invite button has always held to in the other direction — copying, not typing into the game.
 */
@Slf4j
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
final class ConnectCard extends JPanel implements GroupPanel.Remover
{
	MapCompanionConfig config;
	MapCompanionPlugin plugin;
	MemberIdentity identity;
	Pairing pairing;
	RelayClient relay;
	DirectiveStream directiveStream;
	/** The whole sidebar, which this card's dialogs are centred on rather than the card itself. */
	Component sidebar;
	/** The sidebar's refresh, run after a press has changed what it should say. */
	Runnable refresh;
	/** Settings in place of the daily page, or the daily page back. See {@link SidebarPages}. */
	Consumer<Boolean> settingsOpen;
	/** The address typed in Settings, applied before Connect or Join asks; false when it is not one. */
	Supplier<String> mapUrl;

	/* The status card: connection, group and a short summary. */
	JLabel dot = new JLabel("●"), statusLabel = new JLabel();
	/**
	 * The first line's own colour, for every line that is not a refusal. While the map refuses this
	 * member it is {@link MapCompanionPanel#REFUSED}, the pink the sidebar gives what cannot be done.
	 */
	Color statusInk = statusLabel.getForeground();
	/** What the map holds to refusing, from the status card's refresh for the buttons' just after it. */
	@NonFinal
	@Nullable
	@PackagePrivate
	RelayClient.Refused refused;
	JLabel groupLabel = new JLabel();
	/**
	 * Rename group…, in the status card, for whoever runs a group still called what the map named it: one
	 * made by an older version, or on the login screen with no character to call it after. Renaming lives
	 * in Settings; such a group is when a name is most wanted, so the card says so beside the name, and
	 * the link goes once the group has one. A link, as Meet here… is.
	 */
	JButton nameLink = tag("companion.rename", linkButton(RENAME));
	JLabel sharingLabel = tag("companion.sharing", label(SUBTLE));
	/** Settings, as a page in place of this one. See {@link SidebarPages}. */
	JButton gearButton = tag("companion.settings", new JButton(SidebarIcons.gear()));

	/**
	 * The one filled button. See the constructor for why it is filled and nothing else is.
	 *
	 * <p><i>Connect</i> until the plugin is in a group, and <i>Open the map</i> after: the one thing
	 * to press is a different thing before and after, and two orange buttons would answer "what do I
	 * press" with two answers. Before a group it is the small one, on the line for a group of the player's
	 * own, and after it the one under the status card.
	 */
	JButton openMapButton = tag("companion.orange", new JButton(OPEN_MAP)),
		connectButton = tag("companion.connect", smallButton(CONNECT));
	/** The large one with the gap under it, and the line the small one is on. */
	JPanel large = column(), own = underlined(column(SURFACE));
	static final String CONNECT = "Connect";
	static final String OPEN_MAP = "Open the map";
	/** Asks for groups and links; see {@link ConnectClient}. */
	ConnectClient connectClient;
	/** True while Connect, Join or Open the map waits on the map, so a second press sends nothing. */
	@NonFinal
	@PackagePrivate
	boolean asking;
	/**
	 * Why the last Connect made no group, until the next Connect or Join. The status card's first
	 * line says it: printed under the invite field, it read as being about the invite.
	 */
	@NonFinal
	@Nullable
	String connectFailed;

	/**
	 * Under the orange button, over the tabs: Invite friends and Join or switch ▾, the line that answers
	 * them, the code for the game's chat, and the list while it is open. Over the tabs because an
	 * invite is wanted from any of them, and under a list of friends and meetups the row had no fixed
	 * place. Each press is answered under itself, where the player is looking.
	 */
	@PackagePrivate
	JPanel groupActions = column();
	JPanel groupButtons = row(PANEL);
	/** What Invite friends and Remove from group… said, under the row of buttons. */
	Said groupMessage = new Said("group.message", TEXT_WIDTH);
	/** What the status card's own Rename group… and Open the map said, in the card. */
	Said cardMessage = new Said("companion.cardMessage", CARD_WIDTH);
	/** What Rename group said, under it in Settings: see {@link SettingsPage}. */
	@PackagePrivate
	Said renamed = new Said("settings.renamed", TEXT_WIDTH);
	/** Whether a character was logged in at the last refresh. */
	@NonFinal
	@PackagePrivate
	boolean loggedIn;
	/** Where Open the map sends its link: the browser, or a test's list. */
	@NonFinal
	@PackagePrivate
	Consumer<String> browse = LinkBrowser::browse;
	/** What is on the clipboard, asked only by a press: the system's, or a test's. */
	@NonFinal
	@PackagePrivate
	Supplier<String> clipboard = ConnectCard::readClipboard;
	/** Puts an invite there, after the press that asked for one. */
	@NonFinal
	@PackagePrivate
	Consumer<String> copy = text -> Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
	/** The character logged in, which the group Connect makes is called after. */
	@NonFinal
	@PackagePrivate
	Supplier<String> player = () -> null;
	/** A group Connect made on the login screen, waiting for a character to be called after: {@link #nameIt}. */
	@NonFinal
	@Nullable
	String unnamed;
	/** The group the lines above were said about: a line about one group is not news in the next. */
	@NonFinal
	String saidFor = "";
	/**
	 * Invite friends says Copied for a moment when the clipboard has the invite, on the button itself
	 * as well as under the row.
	 */
	Timer copiedFlash = new Timer(2000, e -> showCopied(false));
	static final String COPIED = "Copied", INVITE = "Invite friends";
	/**
	 * A size down, like every other button that is not <i>Open the map</i>. At the default size
	 * these two were as large as the one filled button, so its colour was the only thing marking
	 * which of the three was the one to press.
	 */
	@PackagePrivate
	JButton copyInviteButton = tag("group.copy", smallButton(INVITE));
	/**
	 * Under Invite friends: that the link is on the clipboard, and what to tell a friend in the game, where
	 * a link cannot go: eight characters for the same invite, which the map keeps for ten minutes. Shown
	 * until they run out rather than for a confirmation's ten seconds, because it is read while typing in
	 * another window, and put away by Done or by opening the list. Away, the code still works, and another
	 * press of Invite friends brings the same one back rather than asking the map for a second.
	 */
	JPanel chatCard = tag("group.chatCode", card(6, 8)), chatSlot = column();
	JLabel inviteCopied = wrapped(phrase("connect.inviteCopied"), Color.WHITE, CARD_WIDTH), chatCode = label(Color.WHITE), chatLeft = label(SUBTLE);
	JButton doneButton = tag("group.inviteDone", smallButton("Done"));
	@NonFinal
	long chatUntil;
	/** The message the code is for, and whether its card is in sight. Never together with the open list. */
	@NonFinal
	String inviteMade = "";
	@NonFinal
	boolean inviteOpen;

	/** Opens and folds the list, whose two halves it names. */
	JButton switchButton = tag("group.switch", smallButton(""));
	@NonFinal
	@PackagePrivate
	boolean joinOpen;
	/**
	 * The list, as one piece that sits in one of two places: in the status card before a group, after a
	 * new map address and while the map refuses the group, where nothing else offers a way in; and in a
	 * card of its own under Invite friends and Join or switch ▾, over the tabs, while that button has it open.
	 */
	@PackagePrivate
	JPanel list = column(SURFACE);
	JPanel listAbove = column(SURFACE), listBelow = column(), belowCard = card(1, 7);

	/** The remembered groups but the one in use, most recent first, as the map last named them. */
	JPanel othersBlock = underlined(column(SURFACE)), others = tag("join.others", column(SURFACE));
	JLabel othersHeading = label(SUBTLE);

	/**
	 * The ways into somebody else's group: {@link ClanCard}'s line, put over the box once it exists, the box,
	 * and {@link FriendCard}'s line, last because its names open under it and would push the others down.
	 */
	@PackagePrivate
	JPanel ways = column(SURFACE);
	/**
	 * The box for an invite or a code, and what it says back.
	 *
	 * <p>One line of text and one button, which says Join whatever is in the box. It was Paste and Join:
	 * a friend who copied an invite had to know which, and one reading a code in the game's chat had
	 * nothing to paste. Ctrl+V works in the box, and Join with the box empty reads the clipboard.
	 */
	@PackagePrivate
	JTextField joinField = tag("join.field", new JTextField());
	static final String JOIN_PLACEHOLDER = "Invite or code";
	JButton joinButton = tag("join.button", smallButton("Join"));
	Said joinMessage = new Said(null, CARD_WIDTH);
	/** Under the box while the map refuses the group: what to put in it. See {@link #refusedNextStep}. */
	JLabel nextStep = label(SUBTLE);

	/**
	 * True while the map is being asked for an invite link.
	 *
	 * <p>The once-a-second refresh would otherwise re-enable the button under the cursor while the
	 * request it started is still in flight, which is an invitation to send three of them.
	 */
	@NonFinal
	boolean copyingInvite;

	ConnectCard(Component sidebar, MapCompanionConfig config, MapCompanionPlugin plugin, MemberIdentity identity,
		Pairing pairing, RelayClient relay, DirectiveStream directiveStream, ConnectClient connectClient,
		Runnable refresh, Consumer<Boolean> settingsOpen,
		Supplier<String> mapUrl)
	{
		this.sidebar = sidebar;
		this.config = config;
		this.connectClient = connectClient;
		this.plugin = plugin;
		this.identity = identity;
		this.pairing = pairing;
		this.relay = relay;
		this.directiveStream = directiveStream;
		this.refresh = refresh;
		this.settingsOpen = settingsOpen;
		this.mapUrl = mapUrl;
		column(this, PANEL);

		/* The status card. Dot beside the sentence, so the state reads at a glance and again in words. */
		var status = card();
		small(dot);
		small(statusLabel);
		/*
		 * The dot, the words and the gear keep to the first line, so a sentence that wraps does not
		 * draw the other two beside its middle, where they read as belonging to the group's name. The
		 * gear is the tallest of the three, so the dot and the first line drop to where Swing centres
		 * a line of their height beside it, and a line on its own sits as centred as a label would.
		 */
		int line = statusLabel.getFontMetrics(statusLabel.getFont()).getHeight();
		int drop = Math.max(0, SidebarIcons.SIZE / 2 - line / 2);
		top(dot);
		pad(dot, drop, 0, 0, 0);
		top(statusLabel);
		pad(statusLabel, drop, 0, 0, 0);
		hint(gearButton, phrase("connect.settingsTip"));
		gearButton.getAccessibleContext().setAccessibleName("Settings");
		bare(gearButton, 0, 4, 0).setFocusPainted(false);
		gearButton.setVerticalAlignment(JButton.TOP);
		status.add(left(bar(6, SURFACE, dot, statusLabel, gearButton)));
		small(groupLabel);
		stack(status, groupLabel, sharingLabel);
		nameLink.setForeground(BRAND_ORANGE);
		hint(nameLink, phrase("connect.renameTip"));
		onClick(nameLink, () -> renameGroup(cardMessage));
		visible(false, nameLink);
		ruled(listAbove, 7, 0);
		stack(status, nameLink, cardMessage, listAbove);
		stack(this, status, gap(6), large);

		/*
		 * The one button that matters, in the brand's colour, and the only filled one. It was the
		 * first of seven identical grey buttons, and a panel where everything is a button of the same
		 * weight is a panel with no answer to "what do I press".
		 */
		for (var orange : new JButton[] {openMapButton, connectButton})
		{
			orange.setBackground(BRAND_ORANGE);
			orange.setForeground(Color.WHITE);
			onClick(orange, this::pressOrange);
		}
		stack(large, fill(openMapButton, PANEL), gap(10));
		buildList();

		/* Twice the face's own size, so each of its pixels is four: read across a room of windows, and typed. */
		chatCode.setFont(FontManager.getRunescapeBoldFont().deriveFont(32f));
		pad(inviteCopied, 0, 0, 8, 0);
		stack(chatCard, inviteCopied, wrapped(phrase("connect.chatCode"), SUBTLE, CARD_WIDTH), gap(4, SURFACE), chatCode, gap(4, SURFACE), way(chatLeft, doneButton));
		stack(chatSlot, gap(6), slot(chatCard));
		pad(listBelow, 8, 0, 0, 0);
		listBelow.add(slot(belowCard));
		visible(false, chatSlot, listBelow);
		stack(groupActions, left(groupButtons), groupMessage, chatSlot, listBelow);
		copiedFlash.setRepeats(false);

		onClick(joinButton, this::pressJoin);
		onClick(copyInviteButton, this::copyInvite);
		onClick(switchButton, () -> openList(!joinOpen));
		onClick(doneButton, () -> openList(false));
		onClick(gearButton, () -> settingsOpen.accept(true));
	}

	/** The groups to go back to, then the ways into another: the player's own, the clan's, the box with its Join, and a friend's. */
	private void buildList()
	{
		hint(joinField, phrase("connect.joinFieldTip"));
		hint(joinButton, phrase("connect.joinTip"));
		joinField.putClientProperty("JTextField.placeholderText", JOIN_PLACEHOLDER);
		/* Enter is Join for what was typed. In an empty box it is nothing: only the button reads the clipboard. */
		joinField.addActionListener(e ->
		{
			if (!Words.blank(joinField.getText()))
			{
				pressJoin();
			}
		});
		pad(joinMessage, 4, 0, 0, 0);
		pad(nextStep, 4, 0, 0, 0);
		visible(false, nextStep, othersBlock);
		stack(othersBlock, othersHeading, gap(3, SURFACE), others);
		own.add(way(lines(label("Your own group", Color.WHITE), label("Alone, or invite friends")), connectButton));
		var box = underlined(column(SURFACE));
		stack(box, left(capped(bar(6, SURFACE, null, joinField, narrow(joinButton)))), joinMessage, nextStep);
		ways.add(box);
		stack(list, othersBlock, own, ways);
	}

	/** A part of the list, with a hairline between it and the next. A hidden part takes its line with it. */
	static <T extends JComponent> T underlined(T part)
	{
		frame(part, BorderFactory.createMatteBorder(0, 0, 1, 0, MEDIUM_GRAY_COLOR), 6, 0, 6, 0);
		return part;
	}

	/** A way in, by what it is called and what it is or needs. */
	static JPanel lines(JLabel... words)
	{
		var lines = column(SURFACE);
		stack(lines, words);
		return lines;
	}

	/** Join and Switch at one width, so every line of the list ends on the same edge. */
	private static JButton narrow(JButton press)
	{
		press.setPreferredSize(new Dimension(58, press.getPreferredSize().height));
		return press;
	}

	/** A group in the list, and the one press that goes there. */
	static JPanel way(JComponent words, JButton press)
	{
		/* In its middle, at its own height, where a strip would stretch it beside two lines of words. */
		var side = new JPanel(new GridBagLayout());
		side.setBackground(SURFACE);
		side.add(narrow(press));
		pad(side, 0, 6, 0, 0);
		var row = new Fitted();
		row.setBackground(SURFACE);
		row.add(words, BorderLayout.CENTER);
		row.add(side, BorderLayout.EAST);
		return left(row);
	}

	/**
	 * The list under its button, or folded away. Either way what it last answered is not news, and the
	 * invite's card goes: a code to give away over a box to type one in read as one thing.
	 */
	private void openList(boolean open)
	{
		joinOpen = open;
		inviteOpen = false;
		quiet();
		refresh.run();
	}

	/**
	 * The groups to switch to, drawn again only when one of them changed, so that a line never moves
	 * under the cursor. Each by the name the map last sent for it: see {@link #groupLabel}.
	 */
	private void showOthers(List<String> known)
	{
		var names = new LinkedHashMap<String, String>();
		for (var code : known)
		{
			names.put(code, statusGroup(code, pairing.name(code)));
		}
		var labels = new LinkedHashMap<String, String>();
		names.forEach((code, name) -> labels.put(code, groupLabel(code, name, names.values())));
		labels.keySet().removeIf(pairingCode()::equalsIgnoreCase);
		visible(!labels.isEmpty(), othersBlock);
		redraw(others, labels.entrySet(), one ->
		{
			var go = tag("join.switch", smallButton("Switch"));
			hint(go, phrase("connect.switchTip"));
			onClick(go, () ->
			{
				if (connect(parse(one.getKey())))
				{
					openList(false);
				}
			});
			stack(others, gap(others.getComponentCount() > 0 ? 5 : 0, SURFACE), way(wrapped(one.getValue(), Color.WHITE, CARD_WIDTH - 64), go));
		});
	}

	/**
	 * The one question before anything leaves for a map, asked only of a map that is not osrs-map.com.
	 *
	 * <p>The warning RuneLite requires is shown at install, from the Hub's manifest: what this plugin
	 * sends, and that the server is a third party's. Pressing Connect or Join on the map the plugin
	 * was installed for is the choice that warning was about, so nothing more is asked. A different
	 * map address is a different server, and no install warning could have named it: a player told
	 * to paste some address into Settings would be sending their position somewhere they never saw
	 * named. So that map is asked about by name, once — {@link Pairing} remembers the answer per map
	 * — and cancelling sends nothing.
	 */
	private boolean confirmMap()
	{
		var server = pairing.serverUrl();
		return isDefaultMap(server) || server != null && MapCompanionPanel.confirm(sidebar, otherMapQuestion(pairing.serverLabel()), "Connect to another map", "Connect");
	}

	/**
	 * The question {@link #confirmMap} asks, a paragraph to a line. RuneLite's look and feel wraps a
	 * dialog's line at 80 characters itself, so a break written in here as well would leave two words
	 * of a sentence on a line of their own.
	 */
	static String otherMapQuestion(String server)
	{
		return phrase("connect.otherMap", server);
	}

	/** The map the plugin is installed for, whose install warning already said all of this. */
	static boolean isDefaultMap(@Nullable String server)
	{
		return server != null && server.equals(Pairing.normalizeServer(MapCompanionConfig.DEFAULT_MAP_URL));
	}

	/**
	 * The orange button: Connect before a group, Open the map after.
	 *
	 * <p>Connect with a code already set — a changed map address, say — connects to that code again
	 * rather than making another group: "Connect" always means "connect me", and only a player with
	 * no group at all is given a new one.
	 *
	 * <p>With no group, a friend's invite in the field is joined rather than left behind. Pasting it
	 * and pressing the loudest button on the page is the likeliest thing an invited friend does, and
	 * making a group then would put them alone in a new one and empty the field the invite was in.
	 * The button keeps the word Connect, which says what it does for every other player.
	 */
	private void pressOrange()
	{
		/*
		 * A closed, lost or gone group has nothing to open or reconnect: it goes, alone, and the press
		 * makes the player a new group, or joins the invite in the field, as Connect with no group does.
		 */
		if (refused != null && refused.over())
		{
			pairing.drop();
		}
		var code = pairingCode();
		if (!code.isEmpty() && pairing.hasServerConsent())
		{
			openMap();
		}
		else if (!code.isEmpty() || joinsInstead(joinField.getText()) != null)
		{
			joinFromField();
		}
		else
		{
			startGroup();
		}
	}

	/**
	 * What Connect joins rather than making a group beside: an invite, a friend's code from the game, or
	 * a RuneLite code with its suffix, or null.
	 *
	 * <p>Never a group's code alone, though Join takes one. Its alphabet admits ordinary words — see
	 * {@link JoinCode} — so a word left in the field would send this press to whatever group it
	 * spells instead of making the player's own; Join is the press that says a code is meant.
	 */
	@Nullable
	static JoinCode joinsInstead(@Nullable String field)
	{
		var found = parse(field);
		return found != null && (found.invite != null || found.suffix != null || found.chatCode != null) ? found : null;
	}

	/**
	 * Connect with no group: one press, and the map makes the group.
	 *
	 * <p>Nothing is asked. The group is called after the character who made it, so that two friends'
	 * groups do not both read "Our group" in one list, and its maker can rename it; a player who plays
	 * alone never has to think of a name at all. What it shares is said over the button. On the login
	 * screen there is no character yet, and {@link #nameIt} does it at the first login.
	 */
	private void startGroup()
	{
		/* Connect's answer goes on the card beside it, rather than under the field. */
		Consumer<String> failed = message -> connectFailed = message;
		var server = begin(failed);
		if (server != null)
		{
			var name = startingName();
			connectClient.start(server, identity.installationKey(), name, outcome -> invokeLater(() ->
			{
				if (finishConnect(server, outcome, failed) && name == null)
				{
					unnamed = outcome.joined.code;
				}
			}));
		}
	}

	/** "Bob's group", for the character logged in, or null with none to name it after. */
	@Nullable
	private String startingName()
	{
		var maker = player.get();
		return maker == null ? null : phrase("connect.groupOf", maker);
	}

	/**
	 * Name a group made on the login screen after the first character to log in, once the map has said
	 * they run it, unless somebody has named it already. It is the press of Connect finishing, so it
	 * says nothing, and a map that would not take it leaves the card's Rename group… to offer.
	 */
	private void nameIt()
	{
		var name = startingName();
		if (unnamed == null || name == null || !loggedIn || asking)
		{
			return;
		}
		var as = asPlayer();
		if (!unnamed.equals(pairingCode()) || !STARTING_NAME.equals(pairing.name(unnamed)))
		{
			unnamed = null;
		}
		else if (as != null && plugin.runsGroup(as.server, as.code))
		{
			unnamed = null;
			rename(as, name, null);
		}
	}

	/** Start the one press the map is asked at a time, or null where {@link #approved} says null. */
	@Nullable
	String begin(Consumer<String> failed)
	{
		var server = approved(failed);
		if (server != null)
		{
			ask();
		}
		return server;
	}

	/** The map a press may ask, or null: another press is waiting, or the player declined that map. */
	@Nullable
	String approved(Consumer<String> failed)
	{
		if (asking)
		{
			return null;
		}
		connectFailed = null;
		var server = pairing.serverUrl();
		if (!pairing.approvedMap(server) && !confirmMap())
		{
			failed.accept("Connection cancelled.");
			refresh.run();
			return null;
		}
		return server;
	}

	/**
	 * While the map is asked: the button says so, the status card says Connecting…, and the line
	 * under the field is quiet rather than saying it a second time.
	 */
	private void ask()
	{
		asking = true;
		quiet();
		refresh.run();
	}

	/**
	 * The map's answer to Connect or Join, on Swing's thread: keep the code as if it had been pasted,
	 * or say why not.
	 *
	 * <p>The map was approved before anything was sent, so the code is connected with an approval
	 * that answers yes. An answer that arrives after the map address has
	 * changed is for a map the player has left, and is dropped.
	 *
	 * <p>Why a press made no group or joined none goes where {@code failed} puts it, until the next press:
	 * Connect's on the status card, because it is about the connection, Join's under the field, because an
	 * expired or used-up invite is news about it, and the clan's under its button. True once in the group.
	 */
	boolean finishConnect(String server, ConnectClient.Outcome outcome, Consumer<String> failed)
	{
		asking = false;
		quiet();
		if (!server.equals(pairing.serverUrl()))
		{
			refresh.run();
			return false;
		}
		if (outcome.joined == null || !pairing.connect(outcome.joined, () -> true))
		{
			failed.accept(outcome.message != null ? outcome.message : ConnectClient.FAILED);
			refresh.run();
			return false;
		}
		pairing.rememberName(outcome.joined.code, outcome.name);
		/* The map has just taken this installation in, which answers whatever it was refusing. */
		relay.clearRefusal();
		joinField.setText("");
		settingsOpen.accept(false);
		openList(false);
		return true;
	}

	/**
	 * What a press that acts as the player is signed with: a member of this RuneLite the group has
	 * issued a secret to, preferring the one logged in ({@link Pairing#memberWithSecret}), or null
	 * when it holds none, which is also the answer with no map address.
	 */
	@Nullable
	private Pairing.Signed asPlayer()
	{
		var server = pairing.serverUrl();
		var code = pairingCode();
		var member = pairing.memberWithSecret(server, code, identity.id());
		var secret = pairing.secret(server, code, member);
		return secret == null ? null : new Pairing.Signed(server, code, member, secret);
	}

	/**
	 * Open the map: the website, already in the group as this player.
	 *
	 * <p>The map is asked for a one-time link ({@link ConnectClient#link}) and the browser opens it;
	 * anything short of a link — no secret yet, a legacy group, the map unreachable — opens the
	 * plain map, which is what this button always did. On the login screen no character is logged in
	 * to ask as, so it asks as one this RuneLite has already been in the group as
	 * ({@link Pairing#memberWithSecret}): the link puts the player in the group, whichever account.
	 */
	private void openMap()
	{
		var as = asPlayer();
		if (asking || as == null)
		{
			/* No secret before the first login after Connect: the plain map opens, and this says why. */
			if (as == null && !loggedIn)
			{
				under(cardMessage, phrase("connect.openLogIn", OPEN_MAP), true, false);
			}
			browse.accept(mapUrl.get() + "/map?task=companion");
			return;
		}
		asking = true;
		refresh.run();
		connectClient.link(as, url -> invokeLater(() ->
		{
			asking = false;
			browse.accept(url != null ? url : mapUrl.get() + "/map?task=companion");
			refresh.run();
		}));
	}

	/** The clipboard's words, or null: none, a file, or one held by another application. */
	@Nullable
	private static String readClipboard()
	{
		try
		{
			return (String) Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
		}
		catch (IOException | UnsupportedFlavorException | RuntimeException e)
		{
			/* Not worth a stack trace. */
			log.debug("could not read the clipboard", e);
			return null;
		}
	}

	/**
	 * Join: what the box holds, or, with nothing in it, the invite on the clipboard, read this once
	 * because the button was pressed.
	 *
	 * <p>What was read goes in the box first, so a refusal is about something the player can see. A
	 * group's code alone is only put there, for a second press: its alphabet spells ordinary words, and
	 * a word copied for something else must not send anybody to the group it spells.
	 */
	private void pressJoin()
	{
		if (Words.blank(joinField.getText()))
		{
			var copied = clipboard.get();
			if (parse(copied) == null)
			{
				refuse(phrase("connect.nothingToJoin"));
				return;
			}
			joinField.setText(copied.trim());
			/* The start of the message, which says what it is, rather than the tail of a link's token. */
			joinField.setCaretPosition(0);
			if (joinsInstead(copied) == null)
			{
				say(phrase("connect.foundCode"));
				return;
			}
		}
		joinFromField();
	}

	/**
	 * Join whatever is in the box, or, from the orange button with nothing in it, the code already set.
	 *
	 * <p>Everything that makes this work is in {@link JoinCode}; this is the half that has to be
	 * honest when it fails. One sentence, naming what is accepted, because "invalid input" tells
	 * somebody holding a Discord message nothing at all. An invite and a friend's code from the game go
	 * to the map to be spent, after the one question for another map; a RuneLite code or an old code is kept as it is.
	 */
	private void joinFromField()
	{
		connectFailed = null;
		var entered = joinField.getText().trim();
		var joined = parse(entered.isEmpty() ? pairingCode() : entered);
		if (joined == null)
		{
			refuse(phrase("connect.noInvite"));
			return;
		}
		/* The player's own invite, still on the clipboard from Invite friends: the map would spend a use and nothing would change. */
		if (joined.invite != null && refused == null && pairing.hasServerConsent() && joined.code.equalsIgnoreCase(pairingCode()))
		{
			refuse(phrase("connect.sameGroup"));
			return;
		}
		if (joined.invite != null || joined.chatCode != null)
		{
			var server = begin(this::refuse);
			if (server != null)
			{
				connectClient.join(server, identity.installationKey(), joined,
					outcome -> invokeLater(() -> finishConnect(server, outcome, this::refuse)));
			}
			return;
		}
		if (!connect(joined))
		{
			refuse("Connection cancelled.");
			return;
		}
		joinField.setText("");
		openList(false);
	}

	private boolean connect(JoinCode joined)
	{
		return pairing.connect(joined, this::confirmMap);
	}

	/** Tells each map a forgotten secret came from that this member left; see {@link ConnectClient#leave}. */
	void leaving(Iterable<Pairing.Signed> held)
	{
		connectClient.leave(held);
	}

	/** One line under the join field, hidden when there is nothing to say: here, a step on the way. */
	void say(String message)
	{
		joinMessage.say(message, false, false);
	}

	/** The same line, for a press there that did not happen: in the refusal pink until the next press. */
	void refuse(String message)
	{
		joinMessage.refuse(message);
	}

	/** The same line, for a press that did what it asked: news for a moment, then gone. */
	void confirm(String message)
	{
		joinMessage.say(message, false, true);
	}

	/**
	 * Nothing to say under the field. A Connect used to say "Connecting to … Waiting for the map."
	 * here while the status card said the same beside its dot; the card says it, once.
	 */
	void quiet()
	{
		visible(false, joinMessage);
	}

	/** One line under Invite friends and Join or switch ▾, for what was pressed there: here, a press that did not happen. */
	void refuseUnderGroup(String message)
	{
		under(groupMessage, message, true, false);
	}

	/** The same line, for a press that did what it asked: news for a moment, then gone. */
	void confirmUnderGroup(String message)
	{
		under(groupMessage, message, false, true);
	}

	/**
	 * A line about the group in use: under Invite friends and Join or switch ▾ for a press there, or in the status
	 * card under the Rename group… link that was pressed. Either is said for this group only; see
	 * {@link #saidFor}.
	 */
	private void under(Said line, String message, boolean refused, boolean confirmed)
	{
		saidFor = pairingCode();
		line.say(message, refused, confirmed);
	}

	/**
	 * One of the card's three answer lines: under the join field, under the group's buttons, or in the
	 * status card. Small and grey, and hidden until a press has something to say.
	 */
	static final class Said extends JLabel
	{
		private final int width;
		/** When this line last said a confirmation, or zero while it says anything else: see {@link #letGo}. */
		private long confirmedAtMs;

		Said(@Nullable String name, int width)
		{
			this.width = width;
			setName(name);
			small(this);
			setForeground(SUBTLE);
			setVisible(false);
		}

		/** Say a step on the way, or a press that did not happen in the refusal pink, or one that worked. */
		void say(String message, boolean refused, boolean confirmed)
		{
			confirmedAtMs = confirmed ? nowMs() : 0L;
			setWrapped(this, message, width);
			tone(this, refused);
			setVisible(true);
		}

		void refuse(String message)
		{
			say(message, true, false);
		}

		/**
		 * A confirmation is news for the ten seconds a run's card gives one
		 * ({@link FarmRunClient.Said#CONFIRMATION_MS}) and then gives its line back, on the sidebar's
		 * one-second refresh. Anything else a press said stays until the next press says something else.
		 */
		void letGo(long now)
		{
			if (confirmedAtMs > 0L && now - confirmedAtMs >= FarmRunClient.Said.CONFIRMATION_MS)
			{
				setVisible(false);
			}
		}
	}

	/**
	 * The button's own words for a moment, while the clipboard has the invite, or its name back.
	 * Only its own Copied is put back: a press since has the button saying something else.
	 */
	private void showCopied(boolean copied)
	{
		if (copied)
		{
			copyInviteButton.setText(COPIED);
			copiedFlash.restart();
		}
		else if (COPIED.equals(copyInviteButton.getText()))
		{
			copyInviteButton.setText(INVITE);
		}
	}

	static final String RENAME = "Rename group…";

	/**
	 * What the map calls a group made with no name sent: the map's {@code DEFAULT_RUNELITE_GROUP_NAME}.
	 * If the two ever differ, the status card's link simply stops showing; the list still renames.
	 */
	static final String STARTING_NAME = "Our group";

	/** Whether the status card offers Rename group…: to whoever runs the group, while it has its starting name. */
	static boolean offersRename(boolean paired, boolean runs, @Nullable String name)
	{
		return paired && runs && STARTING_NAME.equals(name);
	}

	/**
	 * Rename the group: a name typed in a small dialog that starts on the current one, sent to the map,
	 * and kept here only once the map has taken it.
	 *
	 * <p>A group made by Connect is called after its maker until somebody names it, and this is where
	 * they do, without opening the map. Settings offers it only to a member the map said may, and asks
	 * as one of this RuneLite's members of the group even on the login screen.
	 *
	 * <p>The dialog's own button says Rename, and its field holds no more than the map takes
	 * ({@link #nameField}): a limit kept while typing has nothing to explain afterwards, where a
	 * refusal would close the dialog on what was typed and say why somewhere else. An empty name
	 * sends nothing, as Cancel does.
	 *
	 * <p>What it says is said where it was pressed: in the status card for the card's own link, and
	 * under the button for the one in Settings.
	 */
	void renameGroup(Said line)
	{
		var as = asPlayer();
		if (as == null)
		{
			under(line, phrase("connect.renameLogIn"), true, false);
			return;
		}
		var typed = nameField(pairing.name(as.code));
		Object[] choices = {"Rename", "Cancel"};
		var question = new JOptionPane(new Object[]{RENAME_PROMPT, typed}, JOptionPane.PLAIN_MESSAGE,
			JOptionPane.OK_CANCEL_OPTION, null, choices, choices[0])
		{
			/* Into the field, as an input dialog's own is, rather than onto the button. Enter still renames. */
			@Override
			public void selectInitialValue()
			{
				typed.requestFocusInWindow();
			}
		};
		var dialog = question.createDialog(sidebar, "Rename group");
		visible(true, dialog);
		dialog.dispose();
		if (!choices[0].equals(question.getValue()))
		{
			return;
		}
		var name = typed.getText().replaceAll("\\s+", " ").trim();
		if (name.isEmpty())
		{
			return;
		}
		under(line, "Renaming…", false, false);
		rename(as, name, line);
	}

	/** Ask the map, and say how it went on {@code line}, or nothing with none. */
	private void rename(Pairing.Signed as, String name, @Nullable Said line)
	{
		connectClient.rename(as, name, outcome -> invokeLater(() ->
		{
			var taken = outcome.name != null && as.server.equals(pairing.serverUrl()) && as.code.equalsIgnoreCase(pairingCode());
			if (taken)
			{
				pairing.rememberName(as.code, outcome.name);
			}
			if (line != null)
			{
				under(line, taken ? "Renamed to " + outcome.name + "." : outcome.message != null ? outcome.message : ConnectClient.FAILED,
					!taken, taken);
			}
			refresh.run();
		}));
	}

	/**
	 * Whether a friend's card offers Remove from group…: to whoever the map said runs the group, as
	 * Rename group… is, so nobody is offered a press it would refuse.
	 */
	@Override
	public boolean offersRemove()
	{
		var code = pairingCode();
		return !code.isEmpty() && plugin.runsGroup(pairing.serverUrl(), code);
	}

	/** Whether Settings offers Rename group: not while the map refuses the player, when it would refuse that too. */
	boolean mayRename()
	{
		return refused == null && pairing.hasServerConsent() && offersRemove();
	}

	/**
	 * Remove a friend from the group: asked first, in a dialog that says what follows, then sent to the
	 * map as one of this RuneLite's members of the group, as Rename is.
	 *
	 * <p>A group made by Connect may never have a browser, and its maker should not need one to take
	 * somebody out of it. The map takes what the website's Remove takes, and the friend's dot goes when
	 * the stream next says who is in the group; nothing here edits the roster ahead of it. The old
	 * invite does not bring them back, so the dialog promises only what holds: a new one would.
	 *
	 * <p>What it says is said under Invite friends and Join or switch ▾.
	 */
	@Override
	public void removeMember(String friendId, String friendName)
	{
		var as = asPlayer();
		if (as == null)
		{
			under(groupMessage, phrase("connect.removeLogIn"), true, false);
			return;
		}
		var name = MapPin.safe(friendName);
		if (!MapCompanionPanel.confirm(sidebar, removeQuestion(name, MapPin.safe(pairing.name(as.code))), "Remove from group",
			"Remove"))
		{
			return;
		}
		under(groupMessage, "Removing " + name + "…", false, false);
		connectClient.remove(as, friendId, outcome -> invokeLater(() ->
		{
			if (!as.server.equals(pairing.serverUrl()) || !as.code.equalsIgnoreCase(pairingCode()))
			{
				return;
			}
			var gone = outcome.message == null;
			if (gone)
			{
				/* The map ended the invites made so far, so the next press asks for one that works. */
				chatUntil = 0L;
			}
			under(groupMessage, gone ? "Removed " + name + "." : outcome.message, !gone, gone);
			refresh.run();
		}));
	}

	/**
	 * What Remove asks: who, from which group, and the two things that follow. Both names were typed by
	 * somebody in the group, so the caller hands them in as words ({@link MapPin#safe}); a dialog's
	 * message starting {@code <html>} would otherwise be drawn as markup.
	 */
	static String removeQuestion(String name, String group)
	{
		return phrase("connect.removeFollows", name, group.isEmpty() ? "the group" : group);
	}

	/** What Rename asks, with the one rule a name has. */
	static final String RENAME_PROMPT = phrase("connect.renamePrompt", Pairing.MAX_GROUP_NAME);

	/**
	 * Rename's field: the current name, and never more characters than the map takes for one. A paste
	 * that would run past the limit keeps what fits, so the dialog has no refusal to give.
	 */
	static JTextField nameField(@Nullable String current)
	{
		var field = new JTextField();
		((AbstractDocument) field.getDocument()).setDocumentFilter(new DocumentFilter()
		{
			@Override
			public void replace(FilterBypass bypass, int offset, int length, String text, AttributeSet attributes)
				throws BadLocationException
			{
				var added = text == null ? "" : text;
				int room = Pairing.MAX_GROUP_NAME - (bypass.getDocument().getLength() - length);
				super.replace(bypass, offset, length, added.substring(0, Math.max(0, Math.min(added.length(), room))),
					attributes);
			}
		});
		field.setText(current);
		return field;
	}

	/**
	 * One group as the list says it: its name, and its code beside it only when another remembered
	 * group, the one in use included, has the same name.
	 *
	 * <p>The code was beside every name, and read as something to send a friend, which admits nobody
	 * new to a group somebody runs. Between two groups of one name it is all that tells them apart.
	 */
	static String groupLabel(String code, String name, Collection<String> names)
	{
		return Collections.frequency(names, name) > 1 ? name + " · " + forDisplay(code) : name;
	}

	/**
	 * The group as the status line says it: the name alone once the map has sent one, else the code.
	 *
	 * <p>The code is what nobody recognises, so on this line it is the tooltip. A name that is only the
	 * code — an adopted legacy group's, until its owner renames it — is printed as the code.
	 */
	static String statusGroup(String code, @Nullable String name)
	{
		if (Words.blank(name)
			|| name.replace(" ", "").equalsIgnoreCase(code.replace(" ", "")))
		{
			return forDisplay(code);
		}
		return name;
	}

	/**
	 * The status card's first line, beside the dot: the group's name while the map is being fed,
	 * and otherwise what the connection is doing. "Not connected" before a group, where the plugin's
	 * own word was "Not paired": pairing is this code's word for it, and nobody joins a map to be
	 * paired. "Connected" is the dot's colour and tooltip rather than a line of its own.
	 *
	 * <p>Before a group it is also where Connect and Join are answered: "Connecting…" while the map
	 * is asked, rather than "Not connected" beside a button that says otherwise, and why the last
	 * Connect made no group ({@code failed}) until the next press.
	 */
	static String statusWords(boolean paired, boolean ready, boolean asking, @Nullable String failed, Health health,
		String status, @Nullable String group)
	{
		if (asking && !ready)
		{
			return "Connecting…";
		}
		if (!paired)
		{
			return failed != null ? failed : "Not connected";
		}
		if (!ready)
		{
			return "Press Connect";
		}
		return health == Health.LIVE && group != null ? group : status;
	}

	/**
	 * The dot's colour. Before a group it is grey, whatever the connection's own state, which is
	 * amber at the login screen and grey in game and would colour the same "Not connected" two ways;
	 * and amber while Connect or Join is asked, as every "Connecting…" is.
	 */
	static Health dotHealth(boolean paired, boolean asking, Health health)
	{
		if (paired)
		{
			return health;
		}
		return asking ? Health.WAITING : Health.IDLE;
	}

	/**
	 * What to do about a refusal, under the field it is done in, or null when the field cannot answer
	 * it — a plugin the map cannot read, whose step {@link #refreshStatus} says, a clan's, whose button
	 * {@link ClanCard} shows, or no refusal at all. {@code group} is the status line's own
	 * name for it.
	 *
	 * <p>A group that keeps members takes an invite; one that has gone, or let this member go, takes
	 * somebody else's, or the orange button's Start a new group for one of the player's own.
	 */
	@Nullable
	static String refusedNextStep(@Nullable RelayClient.Refused refusal, String group)
	{
		if (refusal == null || refusal == RelayClient.Refused.OUT_OF_DATE || refusal.clans())
		{
			return null;
		}
		if (refusal.over())
		{
			return phrase("connect.startOver");
		}
		if (refusal == RelayClient.Refused.BAD_CODE)
		{
			return "Paste the invite again.";
		}
		return refusal == RelayClient.Refused.FULL
			? phrase("connect.makeRoom", group) : phrase("connect.askInvite", group);
	}

	/**
	 * The status card, from the connection the sidebar's refresh has just read: the dot and its
	 * tooltip, the two lines beside and under it, Rename group… and what is shared. EDT.
	 *
	 * <p>A refusal the map holds to ({@link RelayClient#getRefused}) is the first line in a few words, in
	 * the refusal pink beside a red dot, through the five-minute retries that would otherwise bring the
	 * group's name back between two refusals. A press that may answer it is Connecting…, amber.
	 */
	void refreshStatus(Health health, String code, boolean paired, boolean ready)
	{
		if (paired)
		{
			/* A failed Connect is news until a group is had, by that press or any other. */
			connectFailed = null;
		}
		refused = paired ? relay.getRefused() : null;
		if (refused == RelayClient.Refused.OUT_OF_DATE)
		{
			/*
			 * The one refusal no field answers, so its step is here and not under the join field,
			 * which it would open. Said again each refresh while the map holds to it, and let go as
			 * a confirmation is once the map reads this version.
			 */
			under(cardMessage, phrase("connect.update"), false, true);
		}
		Health shown = refused == null ? health : asking ? Health.WAITING : Health.ERROR;
		dot.setForeground(dotHealth(paired, asking, shown).getColor());
		/* The status a transient failure came with, which the first line leaves out, for a bug report. */
		int answered = relay.getFatalError() == null ? relay.getLastTransientStatus() : 0;
		hint(dot, plugin.getStatus()
						   + (answered > 0 ? " · HTTP " + answered : "")
						   + " · last post " + ageOf(relay.getLastSuccessMs())
						   + (directiveStream.isConnected() ? " · stream open" : " · stream closed"));
		/*
		 * Two lines. While the map is being fed, the dot's green says connected, and its tooltip says
		 * it in words with the last post, so the first line is the group's name and the second what
		 * is shared. Otherwise the first line is what is wrong or awaited, and the group's name is
		 * the second, because which group a "Connecting…" is for still matters.
		 */
		var live = ready && shown == Health.LIVE;
		var group = paired ? statusGroup(code, pairing.name(code)) : null;
		setWrapped(statusLabel, refused == null
			? statusWords(paired, ready, asking, connectFailed, health, plugin.getStatus(), group)
			/* In a few words: the map's whole sentence, three lines there, stays in the dot's tooltip. */
			: asking ? "Connecting…" : refused.label, CARD_WIDTH - 18 - SidebarIcons.SIZE - 4);
		statusLabel.setForeground(paired && shown == Health.ERROR ? REFUSED : statusInk);
		hint(statusLabel, live ? "Group code " + forDisplay(code) + " · " + dot.getToolTipText()
			: dot.getToolTipText());
		/* Before a group, no second line: the map's address is in Settings, and is not news. */
		showKeeping(groupLabel, paired && !live ? group : null, CARD_WIDTH);
		hint(groupLabel, "Group code " + forDisplay(code));
		/* Not under a group that refuses the player: the map would refuse the rename too. */
		nameLink.setVisible(refused == null
			&& offersRename(paired, paired && plugin.runsGroup(pairing.serverUrl(), code), pairing.name(code)));

		/*
		 * Before a group, one short line, true of every way in under it; its tooltip and Settings name each part. A group
		 * kept from a version that shared less says more. After, only what the player keeps back.
		 */
		showKeeping(sharingLabel, !paired ? phrase("connect.sees") : !ready ? phrase("connect.toShare") : live && config.hideInWilderness() ? phrase("connect.hidden") : null, CARD_WIDTH);
		hint(sharingLabel, Sharing.tip(pairing.serverLabel()));
	}

	/**
	 * The group's buttons, the list and the orange button, from the remembered groups the sidebar's
	 * refresh read, as of {@code now}: a confirmation is drawn only while it is news. EDT. An invite is
	 * asked for as a member, and a member is a character, so Invite friends waits for one to be logged in.
	 * Join or switch ▾ and the orange button act as the player, and stay.
	 */
	void refreshButtons(boolean paired, boolean ready, boolean loggedIn, List<String> known, long now)
	{
		this.loggedIn = loggedIn;
		copyInviteButton.setEnabled(paired && loggedIn && pairing.hasServerConsent() && !copyingInvite);
		/* Only for want of a character: it is greyed before the map is approved too, and the orange button answers that. */
		hint(copyInviteButton, loggedIn ? null : phrase("connect.inviteLogIn"));
		/*
		 * A refusal the list can answer opens it under the card that says so, as before a group: it is
		 * the way back in, and until then there is nobody to invite and nothing to fold it under.
		 */
		var code = pairingCode();
		var step = refusedNextStep(refused, statusGroup(code, pairing.name(code)));
		var needed = !ready || step != null || refused != null && refused.clans();
		syncRow(groupButtons, paired ? copyInviteButton : null, paired ? switchButton : null);
		visible(paired && !(ready && needed), groupButtons);
		visible(paired, groupActions);
		/* A line about one group is not news in the next, nor after leaving it. */
		if (!paired || !saidFor.equalsIgnoreCase(code))
		{
			visible(false, groupMessage, cardMessage, renamed);
			chatUntil = 0L;
		}
		long chatMs = chatUntil - now;
		visible(inviteOpen && chatMs > 0L && !needed, chatSlot);
		chatLeft.setText("Works for " + (chatMs > 60_000L ? (chatMs + 59_999L) / 60_000L + " minutes" : "1 minute"));
		groupMessage.letGo(now);
		cardMessage.letGo(now);
		renamed.letGo(now);
		joinMessage.letGo(now);
		visible(needed || joinOpen, list);
		/* A line in a list that has folded away has nothing to point at. */
		if (!list.isVisible())
		{
			quiet();
		}
		showOthers(known);
		othersHeading.setText(paired ? "Your other groups" : "Your groups");
		switchButton.setText("Join or switch " + (joinOpen ? "▴" : "▾"));
		visible(paired, large);
		visible(!paired, own);
		showKeeping(nextStep, step, CARD_WIDTH);
		placeList(!needed);
		nameIt();
		joinButton.setEnabled(!asking);
		var over = refused != null && refused.over();
		openMapButton.setText(asking ? (ready ? "Opening…" : "Connecting…") : over ? "Start a new group" : ready ? OPEN_MAP : CONNECT);
		openMapButton.setEnabled(!asking);
		connectButton.setEnabled(!asking);
		var joins = joinsInstead(joinField.getText()) == null ? null : "Join the group in the box";
		hint(connectButton, joins);
		hint(openMapButton, ready && !over ? phrase("connect.openTip", pairing.serverLabel())
			: joins != null || over ? joins : "Connect to this group again");
	}

	/**
	 * The list where it is wanted: under the group's buttons while the one there has it open, and in the
	 * status card otherwise. It is one piece moved between two places, so what was typed in its box
	 * and what it said go with it.
	 */
	private void placeList(boolean below)
	{
		JPanel slot = below ? belowCard : listAbove;
		visible(below && joinOpen, listBelow);
		visible(!below, listAbove);
		if (list.getParent() != slot)
		{
			slot.add(list);
			relayout(listAbove);
			relayout(listBelow);
		}
	}

	/**
	 * How long since a post actually landed, for the tooltip.
	 *
	 * <p>The colour of the dot is a summary; this is the sentence that makes a green that
	 * has not posted in a minute visible as a number rather than a feeling.
	 */
	static String ageOf(long lastSuccessMs)
	{
		if (lastSuccessMs <= 0L)
		{
			return "never";
		}
		long ago = nowMs() - lastSuccessMs;
		if (ago < 2_000L)
		{
			return "just now";
		}
		return ago < 60_000L ? (ago / 1000L) + "s ago" : (ago / 60_000L) + "m ago";
	}

	/**
	 * Copy an invitation to the clipboard — asking the map for a link that expires, if it can.
	 *
	 * <p>The clipboard, not the chat box: a plugin that typed into the game would be generating
	 * input, which is exactly the line this feature does not cross. Pasting it is the player's own
	 * action, in whatever channel they choose.
	 *
	 * <p><b>Why it asks the map first.</b> A message that spells out the code admits anybody who
	 * finds it in a Discord channel three months later, and there is nothing the holder of the
	 * group can do about that short of closing the group. An invite link carries a token the map
	 * minted, which expires and can be revoked, so the group keeps a way to stop admitting people
	 * without ending the group. Only the map can mint one.
	 *
	 * <p><b>And why the old message is still here.</b> A group nobody owns still admits by its bare
	 * code, and the map's invite door answers 404 for one, as a map without the door does; a friend
	 * waiting to be invited there is not the person to make pay for that. The fallback is the old
	 * text, unchanged, and it works for exactly those groups ({@link RelayClient#admitsByCode}).
	 *
	 * <p><b>And why it is not copied for anything else.</b> Every group Connect makes is owned, and an
	 * owned group refuses a bare code from anybody new. Copied there, it would say "Invite copied" to
	 * an inviter whose friend's paste is certain to fail, and neither of them could tell why. A
	 * failure copies nothing and says so, while the inviter can still try again.
	 *
	 * <p>The request carries the member secret the map issued this installation, because minting an
	 * invite is the one thing a member can do that admits a stranger and a member id is not a
	 * secret. A map that wants one and does not get it refuses, which is a failure like any other.
	 */
	private void copyInvite()
	{
		var code = pairingCode();
		var server = pairing.serverUrl();
		if (code.isEmpty() || !pairing.hasServerConsent(server, code) || copyingInvite)
		{
			return;
		}
		/* An invite is asked for as a member, and a member is a character: nobody before login. */
		var memberId = identity.id();
		if (memberId == null)
		{
			refuseUnderGroup(phrase("connect.inviteLogIn"));
			return;
		}
		openList(false);
		/* The one made a moment ago, while its code still works: a friend may be typing it. */
		if (chatUntil > nowMs())
		{
			handOver(inviteMade, "");
			return;
		}
		copyingInvite = true;
		copiedFlash.stop();
		copyInviteButton.setEnabled(false);
		copyInviteButton.setText("Asking the map…");
		var secret = pairing.secret(server, code, memberId);
		relay.requestInvite(server, code, memberId, secret, (invite, status) ->
							invokeLater(() -> finishInvite(server, code, invite, status, secret != null)));
	}

	/**
	 * What Invite friends puts on the clipboard: what to do with it, then the link.
	 *
	 * <p>Both ways in are named, because a friend meets the message in a chat window and may be
	 * holding either a browser or RuneLite: pasted into this plugin's sidebar the invite is spent
	 * there ({@link JoinCode} reads the link out of the whole message), and opened in a browser it
	 * joins the map. It says where the plugin comes from, because the friend who needs an invite is often
	 * the one who has never heard of it. The link comes last, so a chat client that links what it recognises ends the
	 * link where the link ends.
	 */
	static String inviteMessage(String url)
	{
		return phrase("connect.invite", url);
	}

	/** What Invite friends says when the map made no invite a friend could use: the clipboard is as it was. */
	static final String INVITE_FAILED = phrase("connect.inviteFailed");

	/**
	 * What Invite friends puts on the clipboard for the map's answer, or null for nothing at all: the
	 * link when the map made one, and the plain message only for a group that still admits by its
	 * code. Package-private so every answer can be pinned without a clipboard or a server.
	 */
	@Nullable
	static String inviteText(@Nullable RelayClient.Invite invite, int status, boolean heldSecret, String map, String code)
	{
		if (invite != null && !Words.empty(invite.url))
		{
			return inviteMessage(invite.url);
		}
		if (RelayClient.admitsByCode(status, heldSecret))
		{
			return phrase("connect.inviteByCode", map, code);
		}
		return null;
	}

	/** Put the invitation on the clipboard, or say that there was none to put there. */
	private void finishInvite(String server, String code, @Nullable RelayClient.Invite invite, int status, boolean heldSecret)
	{
		copyingInvite = false;
		copyInviteButton.setText(INVITE);
		copyInviteButton.setEnabled(!pairingCode().isEmpty() && pairing.hasServerConsent());
		/* An invite arriving after a switch belongs to the old connection, not the current clipboard action. */
		if (!server.equals(mapUrl.get()) || !code.equalsIgnoreCase(pairingCode()))
		{
			return;
		}

		var message = inviteText(invite, status, heldSecret, mapUrl.get(), code);
		if (message == null)
		{
			refuseUnderGroup(INVITE_FAILED);
			return;
		}
		var linked = invite != null && !Words.empty(invite.url);
		/* Before the clipboard is tried: a code to type is an invite even when it will not take the link. */
		if (linked && isWellFormedChatCode(invite.chatCode) && invite.chatCodeMs > 0L)
		{
			saidFor = code;
			chatCode.setText(forDisplay(invite.chatCode));
			chatUntil = nowMs() + Math.min(invite.chatCodeMs, 3_600_000L);
			inviteMade = message;
		}
		handOver(message, linked ? describeExpiry(invite.expiresAt, nowMs()) : "");
	}

	/**
	 * Put an invite on the clipboard and say so: in its card while it has a code to show, which folds the
	 * list, and on the line under the row otherwise. A clipboard that will not take it leaves the code.
	 */
	private void handOver(String message, String expires)
	{
		joinOpen = false;
		inviteOpen = chatUntil > nowMs();
		var copied = true;
		try
		{
			copy.accept(message);
		}
		catch (RuntimeException e)
		{
			log.debug("could not copy invite", e);
			copied = false;
		}
		visible(copied, inviteCopied);
		if (!copied)
		{
			refuseUnderGroup(phrase("connect.clipboardFailed"));
		}
		else
		{
			showCopied(true);
			confirmUnderGroup("Invite copied." + expires);
			/* The card says it already. */
			visible(!inviteOpen, groupMessage);
		}
		refresh.run();
	}

	/**
	 * "It expires in 7 days.", from the instant the map stated — or nothing at all.
	 *
	 * <p>Nothing at all is the important half. The expiry is the map's number in the map's units,
	 * and this only ever prints it: anything that is not a future instant in milliseconds produces
	 * no sentence rather than a confident wrong one, which is the right way to be wrong about
	 * somebody else's field.
	 *
	 * <p>Days are rounded, because the map's seven days arrive here a moment short of seven, and a
	 * floor would call the invite the website labels <i>7 days</i> six. Below a day it counts whole
	 * hours, so twenty hours is not "1 day".
	 *
	 * <p>Package-private so the cases can be pinned without a clipboard or a server.
	 */
	static String describeExpiry(@Nullable String expiresAt, long now)
	{
		long left;
		try
		{
			left = Long.parseLong(expiresAt) - now;
		}
		catch (NumberFormatException e)
		{
			return "";
		}
		long hours = left / 3_600_000L, count = hours < 24L ? hours : Math.round(left / 86_400_000.0);
		return left <= 0L ? "" : hours < 1L ? " It expires within the hour."
			: " It expires in " + count + (hours < 24L ? " hour" : " day") + (count == 1L ? "." : "s.");
	}

	private String pairingCode()
	{
		return Pairing.codeIn(config);
	}
}
