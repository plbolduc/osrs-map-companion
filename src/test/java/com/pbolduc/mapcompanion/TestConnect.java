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
import com.google.gson.JsonObject;
import java.awt.Component;
import java.awt.Container;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import javax.swing.AbstractButton;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * {@link ConnectCard} on its own, with a map that answers what the test tells it to and a clipboard
 * that holds what the test put there. Nothing leaves the machine, and the machine's own clipboard is
 * neither read nor written.
 */
final class TestConnect
{
	static final String SECRET = "K7PQ2M3XABCDEFGHJKMNPQRSTVWXYZ23";

	final HarnessStore store = new HarnessStore();
	final HarnessConfig config = new HarnessConfig(store, MapCompanionConfig.DEFAULT_MAP_URL);
	final Pairing pairing = new Pairing(store, new Gson());
	final MemberIdentity identity = new MemberIdentity(store);
	final MapCompanionPlugin plugin = new MapCompanionPlugin();
	final List<Request> sent = new CopyOnWriteArrayList<>();
	/** The map's answers in order, each a status and a body. */
	private final Deque<Object[]> answers = new ArrayDeque<>();
	private final OkHttpClient map = new OkHttpClient.Builder().addInterceptor(chain ->
	{
		sent.add(chain.request());
		Object[] answer = answers.remove();
		return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code((Integer) answer[0]).message("")
			.body(ResponseBody.create(MediaType.get("application/json"), (String) answer[1])).build();
	}).build();
	final RelayClient relay = new RelayClient(map, new Gson());
	final ConnectCard card = new ConnectCard(new JPanel(), config, plugin, identity, pairing, relay,
		new DirectiveStream(new OkHttpClient(), new Gson(), (action, delay) -> null), new ConnectClient(map, new Gson()),
		() -> { }, open -> { }, () -> MapCompanionConfig.DEFAULT_MAP_URL);
	/** What the player copied, how often a press looked, and what the plugin put there. */
	String clipboard;
	int looked;
	final List<String> copied = new ArrayList<>();
	boolean loggedIn = true;

	TestConnect()
	{
		card.clipboard = () ->
		{
			looked++;
			return clipboard;
		};
		card.copy = copied::add;
	}

	void answer(int status, String body)
	{
		answers.add(new Object[] {status, body});
	}

	/** In this group now, by this name, with a secret of its own as after a first post. */
	void in(String code, String name)
	{
		assertTrue(pairing.connect(JoinCode.parse(code), () -> true));
		pairing.rememberName(code, name);
		pairing.rememberSecret(pairing.serverUrl(), code, identity.id(), SECRET);
	}

	/** As the sidebar's own refresh draws it. */
	void draw()
	{
		draw(System.currentTimeMillis());
	}

	void draw(long now)
	{
		boolean paired = !pairing.code().isEmpty();
		boolean ready = paired && pairing.hasServerConsent();
		card.refreshStatus(Health.LIVE, pairing.code(), paired, ready);
		card.refreshButtons(paired, ready, loggedIn, pairing.knownCodes(), now);
	}

	/** Press the button of that name where a player could, and draw what follows. */
	void press(String name) throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			draw();
			AbstractButton button = (AbstractButton) named(name);
			assertTrue(name + " is there to press", shown(button) && button.isEnabled());
			button.doClick();
			draw();
		});
	}

	JTextField box()
	{
		return (JTextField) named("join.field");
	}

	Container others()
	{
		return (Container) named("join.others");
	}

	void waitFor(BooleanSupplier done) throws Exception
	{
		boolean[] met = {false};
		for (long until = System.nanoTime() + 5_000_000_000L; !met[0] && System.nanoTime() < until;)
		{
			SwingUtilities.invokeAndWait(() -> met[0] = done.getAsBoolean());
		}
		assertTrue("never happened; sent " + sent, met[0]);
		SwingUtilities.invokeAndWait(this::draw);
	}

	/** What the only request so far asked, as the map reads it. */
	JsonObject asked() throws Exception
	{
		assertEquals(sent.toString(), 1, sent.size());
		Buffer buffer = new Buffer();
		sent.get(0).body().writeTo(buffer);
		return new Gson().fromJson(buffer.readString(StandardCharsets.UTF_8), JsonObject.class);
	}

	/** Everything a player can read now, in order: nothing hidden, and no markup. */
	List<String> words()
	{
		List<String> out = new ArrayList<>();
		for (Container part : new Container[] {card, card.groupActions})
		{
			collect(part, out);
		}
		return out;
	}

	private static void collect(Component component, List<String> out)
	{
		if (!component.isVisible())
		{
			return;
		}
		if (!(component instanceof Container) || ((Container) component).getComponentCount() == 0)
		{
			out.addAll(SidebarWords.words(component));
			return;
		}
		for (Component child : ((Container) component).getComponents())
		{
			collect(child, out);
		}
	}

	Component named(String name)
	{
		Component found = named(card, name);
		return found != null ? found : named(card.groupActions, name);
	}

	static Component named(Container in, String name)
	{
		for (Component child : in.getComponents())
		{
			Component found = name.equals(child.getName()) ? child : child instanceof Container ? named((Container) child, name) : null;
			if (found != null)
			{
				return found;
			}
		}
		return null;
	}

	/** The first of that kind. */
	static <C extends Component> C find(Container in, Class<C> type)
	{
		for (Component child : in.getComponents())
		{
			C found = type.isInstance(child) ? type.cast(child) : child instanceof Container ? find((Container) child, type) : null;
			if (found != null)
			{
				return found;
			}
		}
		return null;
	}

	boolean shown(Component component)
	{
		for (Component at = component; at != null; at = at.getParent())
		{
			if (!at.isVisible())
			{
				return false;
			}
			if (at == card || at == card.groupActions)
			{
				return true;
			}
		}
		return false;
	}
}
