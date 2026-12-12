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

import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.runelite.client.util.ImageUtil;

/**
 * The website's 16px ride pictures. Two ships with the same words can use different docks, so
 * each leg names its own picture. Only a local name can reach the resource loader, even on a
 * route another player sent. The sidebar and overlay paint on different threads.
 */
final class RideIcons
{
	static final Set<String> NAMES = Set.of(
		"balloon", "boat", "canoe", "carpet", "fairy_ring", "gnome_glider", "minecart", "mooring",
		"mountain_guide", "portal", "quetzal", "rowboat", "spirit_tree", "teleport_lever", "transport_node", "wilderness_obelisk");
	private static final Map<String, BufferedImage> IMAGES = new ConcurrentHashMap<>();

	private RideIcons()
	{
	}

	@Nullable
	static String known(@Nullable String name)
	{
		return name != null && NAMES.contains(name) ? name : null;
	}

	static BufferedImage image(String name)
	{
		String local = known(name);
		return IMAGES.computeIfAbsent(local == null ? "transport_node" : local,
			key -> ImageUtil.loadImageResource(RideIcons.class, "/rides/" + key + ".png"));
	}
}
