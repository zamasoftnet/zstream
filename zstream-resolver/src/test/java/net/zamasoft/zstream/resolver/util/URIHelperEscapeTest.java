package net.zamasoft.zstream.resolver.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.net.URI;

import org.junit.jupiter.api.Test;

/**
 * A reference with characters {@link URI} refuses is resolved as a browser resolves it (2026-12-15,
 * {@link URIHelper#escapeIllegal}): in a local page an image named {@code a b.png} was not read, and a
 * {@code <base href>} with a {@code |} in its path lost every style sheet of the page.
 */
public class URIHelperEscapeTest {
	private static final URI FILE = URI.create("file:///home/u/doc/x.html");

	@Test
	public void resolvesLocalReferences() throws Exception {
		assertEquals("file:///home/u/doc/a%20b.png", URIHelper.resolve("UTF-8", FILE, "a b.png").toString());
		assertEquals("file:///home/u/doc/sub%20dir/c.png",
				URIHelper.resolve("UTF-8", FILE, "sub dir/c.png").toString());
		assertEquals("file:///home/u/doc/x%5Ey%7Bz%7D%7Cw.png",
				URIHelper.resolve("UTF-8", FILE, "x^y{z}|w.png").toString());
		assertEquals("file:///home/u/doc/f%5B1%5D.png", URIHelper.resolve("UTF-8", FILE, "f[1].png").toString());
		assertEquals("file:///home/u/doc/100%25.png", URIHelper.resolve("UTF-8", FILE, "100%.png").toString());
		assertEquals("file:///home/u/doc/a%20b.png", URIHelper.resolve("UTF-8", FILE, "a%20b.png").toString());
		assertEquals("file:///home/u/doc/img/a.png", URIHelper.resolve("UTF-8", FILE, "img\\a.png").toString());
		// Non-ASCII is left to URI, which a file: path reads as UTF-8
		assertEquals("/home/u/doc/画像.png", URIHelper.resolve("Shift_JIS", FILE, "画像.png").getPath());
	}

	@Test
	public void resolvesWebReferencesFromALocalPage() throws Exception {
		final URI base = URIHelper.resolve("UTF-8", FILE, "https://example.org/e/249|53|54/a-b");
		assertEquals("https://example.org/e/249%7C53%7C54/a-b", base.toString());
		assertEquals("https://example.org/t/theme.css?1",
				URIHelper.resolve("UTF-8", base, "/t/theme.css?1").toString());
		assertEquals("https://example.org/e/249%7C53%7C54/x.png", URIHelper.resolve("UTF-8", base, "x.png").toString());
	}

	@Test
	public void leavesValidReferences() {
		for (final String href : new String[] { "a.png", "a%20b.png", "//[::1]/a", "http://[::1]/a?q=1#f",
				"data:image/png;base64,AAAA", "../x/y.css?a=b&c=d", "画像.png" }) {
			assertSame(href, URIHelper.escapeIllegal(href, "file"));
		}
		assertEquals("data:image/svg+xml,%3Csvg%20width='100%25'%3E",
				URIHelper.escapeIllegal("data:image/svg+xml,<svg width='100%'>", "file"));
		assertEquals("//[::1]/a%5B1%5D", URIHelper.escapeIllegal("//[::1]/a[1]", "http"));
		assertEquals("a%5Cb", URIHelper.escapeIllegal("a\\b", "http"));
	}
}
