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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * The Hub measures production Java without comments. Its token count excludes resources, tests
 * and README text. The local character budget is an early warning. Only the Hub can confirm
 * automatic review eligibility.
 *
 * <p>The first 1.13.0 submission (b7a1182) passed the old 748,000-character guard at 747,446
 * characters, but the Hub reported 201k tokens. The ratio moved from about 3.81 characters per
 * token in 1.10.0 to about 3.72. Keep the budget below the equivalent of 200k at that ratio.
 */
public class SourceSizeTest
{
	static final int BUDGET = 740_000;

	@Test
	public void theSourceStaysUnderTheSizeTheHubReviewsAutomatically() throws IOException
	{
		List<Path> sources;
		try (Stream<Path> files = Files.walk(Paths.get("src/main/java")))
		{
			sources = files.filter(f -> f.toString().endsWith(".java")).collect(Collectors.toList());
		}
		assertTrue("the plugin's sources were not found from " + Paths.get("").toAbsolutePath(), sources.size() > 10);
		long total = 0;
		for (Path source : sources)
		{
			total += strip(new String(Files.readAllBytes(source), StandardCharsets.UTF_8)).length();
		}
		assertTrue("src/main/java has " + total + " characters without comments. The budget is " + BUDGET
			+ " to allow for the Plugin Hub's 200k-token limit. Share repeated code and keep text and tables"
			+ " in src/main/resources.", total <= BUDGET);
	}

	/** The counting rule on its own: what goes, what stays. */
	@Test
	public void commentsGoAndLiteralsStay()
	{
		assertEquals("\nint a = 1;\nString b = \"// kept\";\nchar c = '/';\nint d;\n",
			strip("/* licence */\nint a = 1; // a note\n\n\nString b = \"// kept\";   \nchar c = '/';\n/**\n * doc\n */\nint d;\n"));
		assertEquals("String e = \"a \\\" /* not a comment */\";\n", strip("String e = \"a \\\" /* not a comment */\";\n"));
	}

	/**
	 * What the Hub's count leaves: line and block comments removed, string, character and text-block
	 * literals kept whole, then trailing blanks and the empty lines comments leave behind.
	 */
	static String strip(String src)
	{
		StringBuilder out = new StringBuilder();
		for (int i = 0; i < src.length(); )
		{
			char c = src.charAt(i);
			if (src.startsWith("\"\"\"", i))
			{
				int end = src.indexOf("\"\"\"", i + 3);
				int stop = end < 0 ? src.length() : end + 3;
				out.append(src, i, stop);
				i = stop;
			}
			else if (c == '"' || c == '\'')
			{
				int j = i + 1;
				while (j < src.length() && src.charAt(j) != c)
				{
					j += src.charAt(j) == '\\' ? 2 : 1;
				}
				int stop = Math.min(j + 1, src.length());
				out.append(src, i, stop);
				i = stop;
			}
			else if (src.startsWith("//", i))
			{
				while (i < src.length() && src.charAt(i) != '\n')
				{
					i++;
				}
			}
			else if (src.startsWith("/*", i))
			{
				int end = src.indexOf("*/", i + 2);
				i = end < 0 ? src.length() : end + 2;
			}
			else
			{
				out.append(c);
				i++;
			}
		}
		return out.toString().replaceAll("(?m)[ \\t]+$", "").replaceAll("\n{2,}", "\n");
	}
}
