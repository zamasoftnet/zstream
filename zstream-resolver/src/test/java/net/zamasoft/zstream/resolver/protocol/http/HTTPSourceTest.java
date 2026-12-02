package net.zamasoft.zstream.resolver.protocol.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

class HTTPSourceTest {
	/**
	 * Reading the type and the encoding of a source and then its body is one request (2026-12-03). Every stream
	 * closed the connection and opened another, so the body came from a second response: with a second answer that
	 * names no charset, the reader had a null encoding (a NullPointerException).
	 */
	@Test
	void theBodyComesFromTheResponseTheEncodingCameFrom() throws Exception {
		final AtomicInteger hits = new AtomicInteger();
		final HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		server.createContext("/page.html", exchange -> {
			try {
				// Only the first answer names its charset, and each answer has its own body
				final int n = hits.incrementAndGet();
				final byte[] body = ("answer " + n + " é").getBytes(StandardCharsets.UTF_8);
				exchange.getResponseHeaders().set("Content-Type", n == 1 ? "text/html; charset=UTF-8" : "text/html");
				exchange.sendResponseHeaders(200, body.length);
				exchange.getResponseBody().write(body);
			} finally {
				exchange.close();
			}
		});
		server.start();
		final HTTPSource source = new HTTPSource(new URI("http", null, server.getAddress().getHostString(),
				server.getAddress().getPort(), "/page.html", null, null));
		try {
			assertTrue(source.exists());
			assertEquals("text/html; charset=UTF-8", source.getMimeType());
			assertEquals("UTF-8", source.getEncoding());
			assertTrue(source.isReader());
			final StringBuilder text = new StringBuilder();
			try (Reader reader = source.getReader()) {
				for (int c; (c = reader.read()) != -1;) {
					text.append((char) c);
				}
			}
			assertEquals("answer 1 é", text.toString());
			assertEquals(1, hits.get());
			// A second reader of the same source is a new request, as before; its answer names no charset, which is
			// a failure to read this source
			assertThrows(IOException.class, source::getReader);
			assertEquals(2, hits.get());
			// (Java 8 source level: no InputStream.readAllBytes)
			final java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
			try (java.io.InputStream in = source.getInputStream()) {
				for (int c; (c = in.read()) != -1;) {
					bytes.write(c);
				}
			}
			assertEquals("answer 3 é", new String(bytes.toByteArray(), StandardCharsets.UTF_8));
			assertEquals(3, hits.get());
		} finally {
			source.close();
			server.stop(0);
		}
	}
}
