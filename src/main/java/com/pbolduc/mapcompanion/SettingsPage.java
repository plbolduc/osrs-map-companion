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
import java.util.*;
import java.util.function.*;
import javax.annotation.*;
import javax.inject.Inject;
import javax.swing.*;
import lombok.*;
import lombok.experimental.*;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.callback.*;
import net.runelite.client.util.*;
import static com.pbolduc.mapcompanion.MapCompanionPanel.*;
import static net.runelite.client.ui.ColorScheme.*;

/**
 * Settings, the page behind the gear: What's new, the boxes ({@link SettingsBoxes}), the player-owned
 * house, the group's name and the way out of it, then Forget kill log at its foot.
 *
 * <p>A class of its own because it is a page of its own ({@link SidebarPages}), set once and seldom
 * read again, and nothing on it is part of a session. What Leave group did is said on the daily page
 * it turns back to, under the join field, through {@link ConnectCard}. {@link MapCompanionPanel} hands
 * it to the pages and calls {@link #refresh(boolean)} last in its own.
 *
 * <p><b>Leave group</b> is the other half of joining one: it clears the code, forgets every credential
 * that group issued, and drops it from the remembered list, so that leaving is a thing a player can
 * do rather than a thing they have to trust was done. Their other groups stay as they were.
 */
@Slf4j
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
final class SettingsPage extends JPanel
{
	/** Settings actions share the same profile, readers and run state as the live plugin. */
	@RequiredArgsConstructor(onConstructor_ = @Inject)
	static final class Actions
	{
		final MapCompanionConfig config;
		final ConfigStore settings;
		final LootLog lootLog;
		final Pairing pairing;
		final MemberIdentity identity;
		final FarmRunState farmRunState;
		final FarmRunClient farmRunClient;
		final DestinationState destinationState;

		Iterable<Pairing.Signed> leave()
		{
			// Clearing the code raises ConfigChanged, which stops the stream and resets the relay.
			var held = pairing.leave();
			/* With no group left to know it, the id goes too, so the next one meets somebody new. */
			if (pairing.knownCodes().isEmpty())
			{
				identity.forget();
			}
			farmRunClient.clear();
			farmRunState.clear();
			destinationState.clear();
			return held;
		}

	}

	Actions actions;
	/** Where Leave group and a new map address say what they did, under the join field on the daily page. */
	ConnectCard connectCard;
	/** The sidebar's refresh, run after a press has changed what it should say. */
	Runnable refresh;
	/** Settings in place of the daily page, or the daily page back. See {@link SidebarPages}. */
	Consumer<Boolean> settingsOpen;

	SettingsBoxes boxes;
	JCheckBox fairyRing = small(new JCheckBox("Fairy ring"));
	JCheckBox spiritTree = small(new JCheckBox("Spirit tree"));
	JLabel gardenHint = tag("settings.gardenHint", label(SUBTLE));

	/**
	 * The group: its name, for whoever the map said may change it, so nobody is offered a press it would
	 * refuse, and the way out. Rename was the last line of Join or switch ▾, where it read as part of
	 * the friend's line over it.
	 */
	JPanel group = column(), groupRow = row(PANEL);
	JButton renameButton = tag("settings.rename", smallButton("Rename group")), leaveButton = tag("settings.leave", smallButton("Leave group"));
	/* The page's foot: not a thing a player does every session. */
	JPanel foot = row(PANEL);
	JLabel logNotice = label(BRAND_ORANGE);
	/** Only ever present once there is a log to forget. */
	JButton forgetLootButton = smallButton("Forget kill log");

	SettingsPage(Actions actions, ConnectCard connectCard, Runnable refresh, Consumer<Boolean> settingsOpen,
		Supplier<String> mapUrl, BooleanSupplier paths)
	{
		this.actions = actions;
		this.connectCard = connectCard;
		this.refresh = refresh;
		this.settingsOpen = settingsOpen;
		boxes = new SettingsBoxes(actions.config, actions.settings, actions.pairing, paths);
		column(this, PANEL);

		/*
		 * Where an update's changes are written down, the same page the once-per-version chat line
		 * names: RuneLite shows no changelog, and the README links to that page.
		 */
		var whatsNew = tag("settings.whatsNew", linkButton("What's new in " + CompanionVersion.VERSION + " ›"));
		whatsNew.setForeground(BRAND_ORANGE);
		hint(whatsNew, phrase("settings.whatsNewTip"));
		onClick(whatsNew, () -> LinkBrowser.browse(mapUrl.get() + "/whats-new"));
		stack(this, whatsNew, gap(4), sectionHead("What you share"));
		stack(this, boxes, gap(8), sectionHead("Player-owned house"));
		for (var box : Arrays.asList(fairyRing, spiritTree))
		{
			box.setBackground(PANEL);
			hint(box, "Tick what you built. The map uses your house town for these routes.");
			onClick(box, () -> GardenChoices.choose(actions.settings.character(), box == fairyRing, box.isSelected()));
		}
		add(left(row(PANEL, fairyRing, spiritTree)));
		/* Only when the boxes would not reach the map: synced is what a player expects, and needs no line. */
		add(gardenHint);
		pad(connectCard.renamed, 4, 0, 0, 0);
		stack(group, gap(8), sectionHead("Your group"), gap(4), left(groupRow), connectCard.renamed);
		/* The map address is in RuneLite's own list alone: only somebody running a map of their own changes it. */
		stack(this, group, gap(8), left(foot), logNotice);

		hint(renameButton, phrase("connect.renameTip"));
		onClick(renameButton, () -> connectCard.renameGroup(connectCard.renamed));
		onClick(leaveButton, this::leaveGroup);
		onClick(forgetLootButton, () ->
		{
			forgetKillLog(actions.lootLog, this::confirmForgetKillLog);
			refresh.run();
		});
	}

	void refresh(boolean paired)
	{
		boxes.refresh();
		var profile = actions.settings.character();
		var choices = GardenChoices.read(profile);
		var available = profile.scopeKey() != null;
		fairyRing.setEnabled(available);
		spiritTree.setEnabled(available);
		fairyRing.setSelected(choices.fairyRing > 0);
		spiritTree.setSelected(choices.spiritTree > 0);
		showKeeping(gardenHint, actions.pairing.hasServerConsent() ? null : phrase("settings.garden"), TEXT_WIDTH);

		syncRow(groupRow, connectCard.mayRename() ? renameButton : null, leaveButton);
		visible(paired, group);
		syncRow(foot, actions.lootLog.hasLog() ? forgetLootButton : null);
		visible(foot.getComponentCount() > 0, foot);
		var issue = actions.lootLog.warning();
		visible(issue != null, logNotice);
		if (issue != null)
		{
			setWrapped(logNotice, issue, TEXT_WIDTH);
		}
	}

	/**
	 * Leave this group, and no other: a player in a friend's, their clan's and their own keeps the other
	 * two, and switches to one from the list. This used to leave all of them at once, because it always
	 * forgot the id this installation is known by, which every group's credential is for. The id goes
	 * only with the last group now: until then another group still knows the player by it, and after it
	 * nothing links who comes next to who left, which is what {@link MemberIdentity} is arranged for.
	 *
	 * <p>The kill log is deliberately untouched. It is the player's own, it never needed the map, and
	 * leaving a group is not a reason to throw away a year of counting. It has its own button.
	 *
	 * <p>The group also leaves the remembered list, because a one-press way back into a group
	 * somebody deliberately left is the opposite of what this button says.
	 *
	 * <p>The question names the group in its title and the act on its button, with Cancel the default
	 * so Enter does not leave, and it says what the press costs and what it leaves alone.
	 */
	private void leaveGroup()
	{
		var pairing = actions.pairing;
		var code = Pairing.codeIn(actions.config);
		if (!confirm(SwingUtilities.getWindowAncestor(this), pairing.knownCodes().size() > 1 ? phrase("settings.leavingOne") : phrase("settings.leaving"),
			"Leave " + ConnectCard.statusGroup(code, pairing.name(code)) + "?", "Leave group"))
		{
			return;
		}
		var held = actions.leave();
		connectCard.confirm("Left the group.");
		settingsOpen.accept(false);
		refresh.run();
		/* The map last, once everything here has gone, and never waited for: a slow one delays nothing. */
		connectCard.leaving(held);
	}

	/**
	 * Forget kill log's question, put the way Leave group over it puts its own: the act on its
	 * button, and Cancel the default.
	 *
	 * <p>Both buttons erase something, so both ask. One press would clear every
	 * count this character has and its pinned drop, and the plugin keeps no other copy to give back.
	 */
	private boolean confirmForgetKillLog()
	{
		return confirm(SwingUtilities.getWindowAncestor(this),
			phrase("settings.forgetLoot"), "Forget kill log", "Forget kill log");
	}

	/** Clear the kill log once the player has said yes, and only then. True when it was cleared. */
	static boolean forgetKillLog(LootLog log, BooleanSupplier confirmed)
	{
		return log.forget(confirmed);
	}
}
