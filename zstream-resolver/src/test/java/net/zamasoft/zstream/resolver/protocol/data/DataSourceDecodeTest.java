package net.zamasoft.zstream.resolver.protocol.data;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

/**
 * Pins the decoding semantics of {@code data:} URIs (2026-08-01: proves that
 * replacing commons-codec's {@code URLCodec.decodeUrl} with a local implementation
 * preserved the behavior).
 */
public class DataSourceDecodeTest {

	private static byte[] read(final String uri) throws IOException {
		final DataSource source = new DataSource(URI.create(uri));
		try (InputStream in = source.getInputStream()) {
			final ByteArrayOutputStream out = new ByteArrayOutputStream();
			final byte[] buffer = new byte[256];
			for (int n; (n = in.read(buffer)) != -1;) {
				out.write(buffer, 0, n);
			}
			return out.toByteArray();
		}
	}

	@Test
	public void testPercentDecoding() throws Exception {
		assertArrayEquals("Hello, World!".getBytes(StandardCharsets.US_ASCII),
				read("data:,Hello%2C%20World!"));
	}

	@Test
	public void testPlusBecomesSpaceInTextualData() throws Exception {
		// URLCodec semantics (www-form): in non-base64 data, '+' is a space
		assertArrayEquals("a b".getBytes(StandardCharsets.US_ASCII), read("data:,a+b"));
	}

	@Test
	public void testBase64Plain() throws Exception {
		// base64 of "AB+/" without escapes: '+' is kept as a base64 letter
		assertArrayEquals(new byte[] { 0, 16, (byte) 0xBF }, read("data:application/octet-stream;base64,ABC/"));
	}

	@Test
	public void testBase64WithPercentEscapes() throws Exception {
		// base64 with % escapes: '+' is escaped to %2B beforehand and does not become a space
		// (the behavior since the URLCodec days)
		final byte[] viaEscaped = read("data:;base64,AB%2BF");
		final byte[] viaPlain = read("data:;base64,AB+F");
		assertArrayEquals(viaPlain, viaEscaped);
	}

	@Test
	public void testMimeTypeAndCharsetParsing() throws Exception {
		final DataSource source = new DataSource(URI.create("data:text/plain;charset=UTF-8,%E3%81%82"));
		assertArrayEquals("あ".getBytes(StandardCharsets.UTF_8), read("data:text/plain;charset=UTF-8,%E3%81%82"));
		assertEquals("text/plain", source.getMimeType());
	}

	// java.net.URI itself rejects a malformed % escape, so a valid URI never reaches
	// the guard in decodeUrl (the same as in the URLCodec days).
	// The guard stays as defense in depth

	/**
	 * A URI that failed to parse gives the same IOException however often it is asked (2026-10-04; until then the
	 * first failure set only the parsed flag, and the second query threw NullPointerException). Malformed base64 is an
	 * IOException too.
	 */
	@Test
	public void testFailedParseFailsAgainTheSameWay() {
		for (final String uri : new String[] { "data:broken", "data:;base64,A" }) {
			final DataSource source = new DataSource(URI.create(uri));
			assertThrows(IOException.class, source::getInputStream, uri);
			assertThrows(IOException.class, source::getLength, uri);
			assertThrows(IOException.class, source::getMimeType, uri);
		}
	}

	@Test
	public void testWhiteSpaceAroundTheMediaType() throws Exception {
		// "data: image/svg+xml, <svg>" from a style sheet, its spaces escaped on the way (2026-12-15, peakaccount.com)
		for (final String uri : new String[] { "data:%20image/svg+xml,%3Csvg/%3E", "data:%20image/svg+xml%20;%20charset=utf-8%20,x",
				"data:image/svg+xml;%20base64%20,PHN2Zy8+" }) {
			final DataSource source = new DataSource(URI.create(uri));
			assertEquals("image/svg+xml", source.getMimeType(), uri);
		}
		assertEquals("utf-8", new DataSource(URI.create("data:%20image/svg+xml%20;%20charset=utf-8%20,x")).getEncoding());
		assertArrayEquals("<svg/>".getBytes(StandardCharsets.US_ASCII), read("data:image/svg+xml;%20base64%20,PHN2Zy8+"));
	}
}
