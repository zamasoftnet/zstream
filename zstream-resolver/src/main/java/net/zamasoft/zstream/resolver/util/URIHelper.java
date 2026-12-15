package net.zamasoft.zstream.resolver.util;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.UnsupportedEncodingException;
import java.io.Writer;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.StandardCharsets;
import java.util.BitSet;

/**
 * Helper class for URI parsing. Parses more flexibly than Java's URI class.
 */
public final class URIHelper {
	private static final char[] HEX = { '0', '1', '2', '3', '4', '5', '6', '7', '8', '9', 'A', 'B', 'C', 'D', 'E',
			'F' };
	private static final BitSet SAFE_CHARS = new BitSet(256);
	static {
		// 'lowalpha' rule
		for (int i = 'a'; i <= 'z'; i++) {
			SAFE_CHARS.set(i);
		}
		// 'hialpha' rule
		for (int i = 'A'; i <= 'Z'; i++) {
			SAFE_CHARS.set(i);
		}
		// 'digit' rule
		for (int i = '0'; i <= '9'; i++) {
			SAFE_CHARS.set(i);
		}

		// 'safe' rule
		SAFE_CHARS.set('$');
		SAFE_CHARS.set('-');
		SAFE_CHARS.set('_');
		SAFE_CHARS.set('.');
		SAFE_CHARS.set('+');
		SAFE_CHARS.set('%');

		// 'extra' rule
		SAFE_CHARS.set('!');
		SAFE_CHARS.set('*');
		SAFE_CHARS.set('\'');
		SAFE_CHARS.set('(');
		SAFE_CHARS.set(')');
		SAFE_CHARS.set(',');

		// special characters common to http: file: and ftp: URLs
		SAFE_CHARS.set('/');
		SAFE_CHARS.set(':');
		SAFE_CHARS.set(';');
		SAFE_CHARS.set('@');
		SAFE_CHARS.set('&');
		SAFE_CHARS.set('=');
		SAFE_CHARS.set('?');
		SAFE_CHARS.set('#');
	}
	private static final boolean WINDOWS = System.getProperty("os.name").startsWith("Windows");

	public static final URI CURRENT_URI = URI.create(".");

	private URIHelper() {
		// unused
	}

	private static String filter(String encoding, String uri) {
		String trimmedUri = uri.trim();

		Charset cs;
		try {
			cs = Charset.forName(encoding);
		} catch (Exception e) {
			cs = StandardCharsets.UTF_8;
		}

		if (cs.name().startsWith("UTF-")) {
			cs = StandardCharsets.UTF_8;
		}

		CharsetEncoder enc = cs.canEncode() ? cs.newEncoder() : StandardCharsets.UTF_8.newEncoder();

		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (Writer writer = new OutputStreamWriter(out, enc)) {
			for (int i = 0; i < trimmedUri.length(); ++i) {
				char c = trimmedUri.charAt(i);
				if (!Character.isISOControl(c)) {
					writer.write(c);
				}
			}
		} catch (IOException e) {
			throw new RuntimeException(e);
		}

		byte[] bytes = out.toByteArray();
		StringBuilder buff = new StringBuilder(bytes.length);
		for (byte bByte : bytes) {
			int b = bByte & 0xFF;
			if (SAFE_CHARS.get(b)) {
				buff.append((char) b);
			} else {
				buff.append('%');
				buff.append(HEX[b >> 4]);
				buff.append(HEX[b & 0x0F]);
			}
		}
		return buff.toString();
	}

	private static URI filter(URI uri) throws URISyntaxException {
		String path = uri.getPath();
		if (path == null) {
			return uri;
		}
		while (path.startsWith("/../")) {
			path = path.substring(3);
			uri = new URI(uri.getScheme(), uri.getUserInfo(), uri.getHost(), uri.getPort(), path, uri.getQuery(),
					uri.getFragment());
		}
		String scheme = uri.getScheme();
		if ("file".equals(scheme)) {
			String ssp = uri.getSchemeSpecificPart();
			if (ssp != null && ssp.length() >= 2 && ssp.charAt(0) == '/' && ssp.charAt(1) != '/') {
				uri = new URI(uri.getScheme(), uri.getUserInfo(), uri.getHost(), uri.getPort(), "//" + path,
						uri.getQuery(), uri.getFragment());
			}
		}
		return uri;
	}

	/**
	 * Creates a URI.
	 * 
	 * @param encoding The encoding for multibyte characters.
	 * @param href     The URI string.
	 * @return The generated URI.
	 * @throws URISyntaxException If the URI is invalid.
	 */
	public static URI create(String encoding, String href) throws URISyntaxException {
		String filteredHref = filter(encoding, href);
		URI uri = new URI(filteredHref);
		return filter(uri);
	}

	/**
	 * Resolves a relative URI.
	 * 
	 * @param encoding The encoding for multibyte characters.
	 * @param baseURI  The base URI.
	 * @param href     The relative URI string.
	 * @return The resolved URI.
	 * @throws URISyntaxException If the URI is invalid.
	 */
	public static URI resolve(final String encoding, final URI baseURI, String href) throws URISyntaxException {
		final String scheme = baseURI.getScheme();
		String currentHref = href;
		if (("http".equals(scheme) || "https".equals(scheme) || isWebURL(currentHref))
				&& !currentHref.startsWith("file:")) {
			currentHref = filter(encoding, currentHref);
		}
		if (isWindowsDrive(currentHref)) {
			currentHref = "file:///" + currentHref;
		}
		if (WINDOWS) {
			currentHref = withBaseDrive(baseURI, currentHref);
		}
		currentHref = escapeIllegal(currentHref, scheme);
		URI hrefURI = new URI(currentHref);
		if ("jar".equals(scheme) && !hrefURI.isAbsolute()) {
			URI uri = new URI(baseURI.getSchemeSpecificPart()).resolve(hrefURI);
			return new URI("jar:" + uri);
		}
		URI uri = baseURI.resolve(hrefURI);
		if (uri.getScheme() == null && scheme != null) {
			uri = new URI(scheme, uri.getSchemeSpecificPart(), uri.getFragment());
		}
		if ((hasWindowsDrive(baseURI) && !hrefURI.isAbsolute()) || hasWindowsDrive(hrefURI)) {
			// Workaround for Windows file path issue where relative resolution removes
			// colon
			String path = uri.getSchemeSpecificPart();
			int driveLetterIndex = 0;
			while (driveLetterIndex < path.length() && path.charAt(driveLetterIndex) == '/') {
				driveLetterIndex++;
			}

			if (driveLetterIndex < path.length()) {
				int colonIndex = driveLetterIndex + 1;
				if (colonIndex >= path.length() || path.charAt(colonIndex) != ':') {
					// Colon is missing
					String newPath = path.substring(0, colonIndex) + ":"
							+ (colonIndex < path.length() ? path.substring(colonIndex) : "");
					uri = new URI(uri.getScheme(), newPath, uri.getFragment());
				}
			}
		}

		uri = filter(uri);
		return uri;
	}

	/**
	 * A path-absolute reference ({@code /shared/x.css}) with the drive of a {@code file:} base on Windows put before it
	 * ({@code /F:/shared/x.css}), as the URL Standard keeps a base's Windows drive letter (2026-11-29). The drive was
	 * lost in the resolution, and the workaround above that puts a missing colon back took the first letter of the path
	 * for one: a local page's {@code @import url('/shared/fonts/a.css')} went to {@code file:///s:hared/fonts/a.css}.
	 *
	 * @return the reference, the same instance when it is not path-absolute, already has a drive, or the base has none
	 */
	static String withBaseDrive(final URI baseURI, final String href) {
		if (!href.startsWith("/") || href.startsWith("//") || !"file".equalsIgnoreCase(baseURI.getScheme())) {
			return href;
		}
		if (href.length() >= 3 && href.charAt(2) == ':' && isAsciiLetter(href.charAt(1))) {
			return href;
		}
		final String path = baseURI.getSchemeSpecificPart();
		int start = 0;
		while (start < path.length() && path.charAt(start) == '/') {
			start++;
		}
		if (start == 0 || path.length() < start + 2 || path.charAt(start + 1) != ':'
				|| !isAsciiLetter(path.charAt(start))) {
			return href;
		}
		return "/" + path.substring(start, start + 2) + href;
	}

	/** Whether a reference is an absolute http: or https: URL. */
	static boolean isWebURL(final String href) {
		return href.regionMatches(true, 0, "http://", 0, 7) || href.regionMatches(true, 0, "https://", 0, 8);
	}

	/**
	 * A reference with the ASCII characters {@link URI} refuses written as a browser takes them (2026-12-15): a space,
	 * {@code " < > ^ ` { | }} and a {@code %} not followed by two hexadecimal digits are percent-encoded, {@code [}
	 * and {@code ]} past the authority too, and a {@code \} is a {@code /} in a {@code file:} URL, as the URL Standard
	 * reads it there. Non-ASCII characters are left as they are: {@link URI} takes them, and a {@code file:} path reads
	 * them as UTF-8, as Chrome encodes them. The reference failed as a whole before: in a local page an image named
	 * {@code a b.png} was not read, and a {@code <base href>} with a {@code |} in its path (a Joomla event page) lost
	 * every style sheet of the page.
	 *
	 * @param href       the reference
	 * @param baseScheme the scheme of the base URI, for a reference without one; may be null
	 * @return the reference, the same instance when nothing changes
	 */
	static String escapeIllegal(final String href, final String baseScheme) {
		final int colon = schemeEnd(href);
		final String scheme = colon == -1 ? baseScheme : href.substring(0, colon);
		final boolean file = "file".equalsIgnoreCase(scheme);
		// The authority, where [ and ] enclose an IPv6 address
		int authorityEnd = -1;
		final int slashes = colon == -1 ? 0 : colon + 1;
		if (href.startsWith("//", slashes)) {
			authorityEnd = slashes + 2;
			while (authorityEnd < href.length() && "/?#".indexOf(href.charAt(authorityEnd)) == -1) {
				authorityEnd++;
			}
		}
		StringBuilder buff = null;
		for (int i = 0; i < href.length(); ++i) {
			final char c = href.charAt(i);
			final String replacement;
			if (c == '\\' && file) {
				replacement = "/";
			} else if (c == '%') {
				replacement = i + 2 < href.length() && isHex(href.charAt(i + 1)) && isHex(href.charAt(i + 2)) ? null
						: "%25";
			} else if ((c == '[' || c == ']') && i >= authorityEnd) {
				replacement = c == '[' ? "%5B" : "%5D";
			} else if (c == ' ' || c == '"' || c == '<' || c == '>' || c == '^' || c == '`' || c == '{' || c == '|'
					|| c == '}' || c == '\\') {
				replacement = "%" + HEX[c >> 4] + HEX[c & 0x0F];
			} else {
				replacement = null;
			}
			if (replacement != null && buff == null) {
				buff = new StringBuilder(href.length() + 16);
				buff.append(href, 0, i);
			}
			if (buff != null) {
				if (replacement != null) {
					buff.append(replacement);
				} else {
					buff.append(c);
				}
			}
		}
		return buff == null ? href : buff.toString();
	}

	/** The index of the colon that ends the scheme of a reference, or -1 when it has none. */
	private static int schemeEnd(final String href) {
		if (href.isEmpty() || !isAsciiLetter(href.charAt(0))) {
			return -1;
		}
		for (int i = 1; i < href.length(); ++i) {
			final char c = href.charAt(i);
			if (c == ':') {
				return i;
			}
			if (!isAsciiLetter(c) && !(c >= '0' && c <= '9') && c != '+' && c != '-' && c != '.') {
				return -1;
			}
		}
		return -1;
	}

	private static boolean isHex(final char c) {
		return (c >= '0' && c <= '9') || (c >= 'A' && c <= 'F') || (c >= 'a' && c <= 'f');
	}

	private static boolean isAsciiLetter(final char c) {
		return (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z');
	}

	public static URI resolve(String encoding, String baseURI, String href) throws URISyntaxException {
		return resolve(encoding, create(encoding, baseURI), href);
	}

	private static boolean hasWindowsDrive(URI uri) {
		if (!WINDOWS) {
			return false;
		}
		if (!"file".equalsIgnoreCase(uri.getScheme())) {
			return false;
		}
		String path = uri.getSchemeSpecificPart();
		int start = 0;
		while (start < path.length() && path.charAt(start) == '/') {
			start++;
		}
		return start > 0 && path.length() >= start + 2 && path.charAt(start + 1) == ':'
				&& ((path.charAt(start) >= 'A' && path.charAt(start) <= 'Z')
						|| (path.charAt(start) >= 'a' && path.charAt(start) <= 'z'));
	}

	private static boolean isWindowsDrive(String href) {
		if (!WINDOWS) {
			return false;
		}
		return href.length() >= 2 && ((href.charAt(0) >= 'A' && href.charAt(0) <= 'Z')
				|| (href.charAt(0) >= 'a' && href.charAt(0) <= 'z')) && href.charAt(1) == ':';
	}

	public static String decode(String uri) {
		// Do not convert + to space
		String safeUri = uri.replace("+", "%2B");
		try {
			return URLDecoder.decode(safeUri, StandardCharsets.UTF_8.name());
		} catch (UnsupportedEncodingException e) {
			throw new RuntimeException(e);
		}
	}
}
