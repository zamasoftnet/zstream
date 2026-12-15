package net.zamasoft.zstream.resolver.protocol.file;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.zamasoft.zstream.resolver.util.URIHelper;

/**
 * A {@code file:} URI names the file as a browser reads it (2026-12-15): its query is not part of the name, and its
 * path is decoded once.
 */
public class FileSourceUriTest {
	@TempDir
	Path dir;

	@Test
	public void dropsTheQuery() throws Exception {
		final File css = Files.write(this.dir.resolve("u.css"), new byte[] { 'a' }).toFile();
		final URI base = this.dir.resolve("x.html").toUri();
		final URI uri = URIHelper.resolve("UTF-8", base, "u.css?v=3|4");
		final FileSource source = new FileSource(uri);
		assertTrue(source.exists());
		assertEquals(css.getCanonicalFile(), source.getFile().getCanonicalFile());
	}

	@Test
	public void decodesOnce() throws Exception {
		final File named = Files.write(this.dir.resolve("a%20b.png"), new byte[] { 'a' }).toFile();
		final File spaced = Files.write(this.dir.resolve("c d.png"), new byte[] { 'a' }).toFile();
		assertEquals(named.getCanonicalFile(), new FileSource(named.toURI()).getFile().getCanonicalFile());
		assertEquals(spaced.getCanonicalFile(), new FileSource(spaced.toURI()).getFile().getCanonicalFile());
		final URI base = this.dir.resolve("x.html").toUri();
		assertTrue(new FileSource(URIHelper.resolve("UTF-8", base, "c d.png")).exists());
	}
}
