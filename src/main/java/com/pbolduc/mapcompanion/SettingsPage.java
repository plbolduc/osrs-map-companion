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
 * house, then Leave group and Forget kill log at its foot.
 *
 * <p>A class of its own because it is a page of its own ({@link SidebarPages}), set once and seldom
 * read again, and nothing on it is part of a session. What Leave group did is said on the daily page
 * it turns back to, under the join field, through {@link ConnectCard}. {@link MapCompanionPanel} hands
 * it to the pages and calls {@link #refresh(boolean)} last in its own.
 *
 * <p><b>Leave group</b> is the other half of joining one: it clears the code, forgets the id this installation was known by
 * along with every credential a map ever issued that id, and drops the group from the remembered
 * list, so that leaving is a thing a player can do rather than a thing they have to trust was
 * done.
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
			identity.forget();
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

	/* The reset actions are the page's foot: neither is a thing a player does every session. */
	JPanel foot = row(PANEL);
	JButton leaveButton = smallButton("Leave group");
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
		/*
		 * The foot: the two presses that are about leaving, neither a setting. The map
		 * address is in RuneLite's own list alone: only somebody running a map of their own changes it.
		 */
		stack(this, gap(8), left(foot), logNotice);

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

		syncRow(foot, paired ? leaveButton : null, actions.lootLog.hasLog() ? forgetLootButton : null);
		visible(foot.getComponentCount() > 0, foot);
		var issue = actions.lootLog.warning();
		visible(issue != null, logNotice);
		if (issue != null)
		{
			setWrapped(logNotice, issue, TEXT_WIDTH);
		}
	}

	/**
	 * Leave, properly.
	 *
	 * <p>Clearing the code stops the sending; forgetting the id is the other half, and it is the half
	 * a player cannot do for themselves. Without it a member who left and came back arrived as the
	 * same dot they were before — a stable identifier for a person across every group they ever join,
	 * which is exactly the thing {@link MemberIdentity} is arranged not to create.
	 *
	 * <p>The member secrets go with the id rather than with the group, and every one of them goes.
	 * A secret proves that a particular member id belongs to this installation, so an id that no
	 * longer exists leaves nothing for any of them to prove — and a credential kept for a member
	 * nobody can be is the opposite of what this button says. {@link Pairing#leave} does it.
	 *
	 * <p>The kill log is deliberately untouched. It is the player's own, it never needed the map, and
	 * leaving a group is not a reason to throw away a year of counting. It has its own button.
	 *
	 * <p>The group also leaves the remembered list, because a one-press way back into a group
	 * somebody deliberately left is the opposite of what this button says.
	 *
	 * <p>The question names the group in its title and the act on its button, with Cancel the default
	 * so Enter does not leave, and it says what the press costs in the player's words rather than
	 * the plugin's: the way back is a new invite, and so is the way back to any other group that
	 * keeps members, which goes from the list with this one ({@link Pairing#leave}).
	 */
	private void leaveGroup()
	{
		var pairing = actions.pairing;
		var code = Pairing.codeIn(actions.config);
		int others = 0;
		for (var held : pairing.codesHoldingSecrets())
		{
			if (!held.equalsIgnoreCase(code))
			{
				others++;
			}
		}
		if (!confirm(SwingUtilities.getWindowAncestor(this), leaveMessage(others),
			"Leave " + ConnectCard.statusGroup(code, pairing.name(code)) + "?", "Leave group"))
		{
			return;
		}
		var held = actions.leave();
		connectCard.confirm("Left the group.");
		settingsOpen.accept(false);
		refresh.run();
		/* Each map last, once everything here has gone, and never waited for: a slow one delays nothing. */
		connectCard.leaving(held);
	}

	/**
	 * What Leave group's question says, one paragraph that RuneLite's dialog wraps itself: what
	 * leaving does, the way back, what it costs the {@code others} remembered groups that keep
	 * members, and the one thing it keeps.
	 */
	static String leaveMessage(int others)
	{
		return phrase("settings.leaving")
			+ (others == 1 ? phrase("settings.leaveOther")
			: others > 1 ? phrase("settings.leaveOthers", others)
			: "")
			+ " Your kill log stays.";
	}

	/**
	 * Forget kill log's question, put the way Leave group beside it puts its own: the act on its
	 * button, and Cancel the default.
	 *
	 * <p>Both buttons erase something and sit side by side, so both ask. One press would clear every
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
