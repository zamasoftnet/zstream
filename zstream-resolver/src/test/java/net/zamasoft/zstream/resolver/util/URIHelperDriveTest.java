package net.zamasoft.zstream.resolver.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.net.URI;

import org.junit.jupiter.api.Test;

/**
 * A path-absolute reference keeps the Windows drive of a {@code file:} base (2026-11-29,
 * {@link URIHelper#withBaseDrive}): {@code /shared/a.css} from {@code file:///F:/dev/x.html} is
 * {@code /F:/shared/a.css}, not {@code /s:hared/a.css}.
 */
public class URIHelperDriveTest {
	@Test
	public void keepsTheBaseDrive() {
		assertEquals("/F:/shared/a.css", URIHelper.withBaseDrive(URI.create("file:///F:/dev/x.html"), "/shared/a.css"));
		assertEquals("/c:/a", URIHelper.withBaseDrive(URI.create("file:/c:/dir/x.html"), "/a"));
	}

	@Test
	public void leavesOtherReferences() {
		final URI base = URI.create("file:///F:/dev/x.html");
		for (final String href : new String[] { "shared/a.css", "//host/a.css", "/C:/a.css", "http://x/a" }) {
			assertSame(href, URIHelper.withBaseDrive(base, href));
		}
		final String href = "/shared/a.css";
		assertSame(href, URIHelper.withBaseDrive(URI.create("file:///home/u/x.html"), href));
		assertSame(href, URIHelper.withBaseDrive(URI.create("http://x/dev/x.html"), href));
	}
}
