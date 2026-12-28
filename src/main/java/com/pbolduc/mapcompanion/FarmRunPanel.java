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

import com.google.inject.Inject;
import java.awt.BorderLayout;
import java.util.List;
import javax.annotation.*;
import javax.swing.*;
import static com.pbolduc.mapcompanion.MapCompanionPanel.*;

/**
 * One ordered farm run: the runs the map can build, and the run being followed ({@link RunView}).
 *
 * <p>Time Tracking remains the patch timer. This adds only the itinerary and the evidence that
 * advances it. A port-task run is followed on the Port tasks card instead; while one is going, this
 * card says a farm run waits for it, since a Start here would replace it.
 */
final class FarmRunPanel extends RunView.Card
{
	static final String AFTER_PORT_RUN = phrase("farm.afterPortRun");
	static final String PICKED = "Run: ";
	/** The picker's runs, in its order: the kind the map plans, then its name in the list. */
	private static final List<String> STARTS = Resources.lines("/farm-starts.txt");
	/** Where the run last picked is kept, by the kind the map plans, since the list's words may change. */
	static final String LAST = "farmRunKind";

	private final JComboBox<String> kind = new JComboBox<>();

	/*
	 * The kind of run and Start run, hidden while a run is going or being planned: there is one run at
	 * a time, so a press here would replace the run being walked. The Port tasks card holds the same
	 * rule; the picker comes back when the run's last stop is done, or when it is ended.
	 */
	private final JPanel picker = new JPanel(new BorderLayout(0, 4));
	/* Where the picker was while the Port tasks card's run is going, so its absence is explained. */
	private final JLabel waiting = wrapped(AFTER_PORT_RUN, SUBTLE,
		CARD_WIDTH);

	@Inject
	FarmRunPanel(RunView.Model model)
	{
		super(model, false);
		var card = taskCard(this, "farmRun", run.heading, model.sprites, "Farming", model.settings);
		picker.setBackground(getBackground());
		/* The first run stays picked when nothing is kept, or a kind this version does not list. */
		var last = model.settings.get(LAST);
		STARTS.forEach(choice ->
		{
			var parts = choice.split("\\|");
			kind.addItem(parts[1]);
			if (parts[0].equals(last))
			{
				kind.setSelectedItem(parts[1]);
			}
		});
		small(kind);
		hint(kind, phrase("farm.kindTip"));
		/* Closed, the picker names what it picks: "Ready now" alone reads as a status. The list stays plain. */
		var rows = kind.getRenderer();
		kind.setRenderer((list, value, index, selected, focused) ->
			rows.getListCellRendererComponent(list, index < 0 && value != null ? PICKED + value : value, index, selected, focused));
		picker.add(kind, BorderLayout.CENTER);
		picker.add(start, BorderLayout.SOUTH);
		pad(picker, 5, 0, 5, 0);
		card.add(left(picker));
		pad(waiting, 5, 0, 5, 0);
		stack(card, waiting, run);

		onClick(start, () ->
		{
			var chosen = chosen();
			model.client.start(chosen[0], chosen[1]);
		});
		kind.addActionListener(e -> model.settings.set(LAST, chosen()[0]));
	}

	/** The run picked: the kind the map plans, then its name in the list. EDT. */
	private String[] chosen()
	{
		return STARTS.get(kind.getSelectedIndex()).split("\\|");
	}

	/**
	 * Called on the EDT by the sidebar refresh; character state has already been read on a game tick.
	 * With no character logged in, no run is offered to start.
	 */
	void refresh(boolean connected, boolean loggedIn)
	{
		boolean showing = run.refresh(connected, loggedIn, nowMs());
		setVisible(connected || showing);
		visible(!run.busy() && !run.otherBusy(), picker);
		visible(!run.busy() && run.otherBusy(), waiting);
		start.setEnabled(connected && loggedIn && model.client.ready());
		/* Greyed by the wait alone, it says how long is left. Else what the press asks. */
		MapWait.tip(start, loggedIn ? phrase("farm.startTip") : RoutePress.LOG_IN, model.routes.pressWait(nowMs()));
		/* Choosing asks the map nothing, so the wait between presses holds Start run and not the picker. */
		kind.setEnabled(connected && loggedIn);
	}
}
