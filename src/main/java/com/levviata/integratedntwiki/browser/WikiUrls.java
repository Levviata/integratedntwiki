package com.levviata.integratedntwiki.browser;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The navigation security boundary, as pure functions over URL strings (no Minecraft or CEF types).
 * <p>
 * Top-level navigation is strictly {@code https://nucleartech.wiki[:443]/...}. Subresources may additionally
 * come from the explicit allow-list below, which was derived from what the real wiki pages reference.
 * URLs are parsed with {@link URI} and compared by scheme/host/port; nothing here uses substring matching.
 * Anything that does not parse cleanly is rejected (fail closed), including every URL containing characters
 * that Chromium and Java could disagree on (backslashes, whitespace, control or non-ASCII characters).
 */
public final class WikiUrls {
    public enum Kind { MAIN_FRAME, SUB_FRAME, IMAGE, OTHER }

    public static final String WIKI_HOST = "nucleartech.wiki";
    public static final String HOME_URL = "https://" + WIKI_HOST + "/";

    /**
     * Extra origins and what they may supply (images only). Evidence: the Main Page embeds the Liberapay donate
     * button, and a u-group13.org 88x31 button (seen blocked in latest.log during Phase 2 testing), and upload.wikimedia.org (Commons-hosted files such as
     * Broken_link.png, which showed as a broken image because this policy blocked them), and thumb.wikimedia.org (Commons file thumbnails, e.g.
     * 60px-Broken_link.png on Category:Fluids; seen blocked in latest.log on 2026-10-27).
     */
    private static final Set<String> IMAGE_ONLY_HOSTS = Set.of("liberapay.com", "u-group13.org", "upload.wikimedia.org", "thumb.wikimedia.org");
    private static final Set<String> RESERVED_TLDS =
            Set.of("local", "localhost", "internal", "lan", "intranet", "corp", "home", "localdomain", "arpa");
    private static final Pattern LABEL = Pattern.compile("[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?");
    private static final Pattern TLD = Pattern.compile("[a-z]{2,63}|xn--[a-z0-9-]{1,59}");
    private static final int MAX_LENGTH = 8192;
    /** The only headers a {@code mailto:} link may carry (RFC 6068). Anything else (attach, from, x-...) is refused: some mail programs act on them. */
    private static final Set<String> MAILTO_HEADERS = Set.of("to", "cc", "bcc", "subject", "body", "in-reply-to");
    private static final Pattern MAILTO_LOCAL = Pattern.compile("[A-Za-z0-9._%+'!#$&*/=^`{|}~-]{1,64}");
    private static final int MAILTO_MAX_RECIPIENTS = 50;

    /**
     * The query types (XEP-0147) an {@code xmpp:} link may ask for. Each only opens a conversation, a room, a subscription or a
     * registration form in the user's own XMPP client, which shows it to the person first. Everything else (command, pubsub,
     * disco, vcard, login, ...) is refused: those make a client act, so a web page must not be able to trigger them.
     */
    private static final Set<String> XMPP_ACTIONS = Set.of("message", "join", "roster", "subscribe", "unsubscribe", "register", "remove", "invite");
    /** The parameters an {@code xmpp:} query may carry. Anything else (from, password, ...) is refused. */
    private static final Set<String> XMPP_PARAMS = Set.of("body", "subject", "thread", "type", "id", "name", "group", "jid");
    private static final Set<String> XMPP_MESSAGE_TYPES = Set.of("chat", "normal", "headline", "groupchat");
    /** The local part as it may appear raw in the URI (percent-escapes are decoded and checked separately; none of {@code " & ' / : < > @} may survive decoding). */
    private static final Pattern XMPP_LOCAL = Pattern.compile("[A-Za-z0-9._%+!#$*=^`{|}~-]{1,3069}");
    private static final String XMPP_FORBIDDEN_LOCAL = "\"&'/:<>@";
    private static final int XMPP_PART_MAX_BYTES = 1023;

    private WikiUrls() {}

    /** Whether the integrated browser may load {@code url} as the given kind of resource. */
    public static boolean isAllowed(String url, Kind kind) {
        if (url == null) return false;
        boolean frame = kind == Kind.MAIN_FRAME || kind == Kind.SUB_FRAME;
        // data: URLs carry their content inline (CSS/SVG backgrounds); they never reach the network.
        if (!frame && url.regionMatches(true, 0, "data:", 0, 5)) return true;
        if (!wellFormed(url)) return false;
        if (kind == Kind.SUB_FRAME && url.equalsIgnoreCase("about:blank")) return true;
        if (!frame && url.regionMatches(true, 0, "blob:", 0, 5)) return isWikiPage(url.substring(5));
        return switch (kind) {
            case MAIN_FRAME, SUB_FRAME, OTHER -> isWikiPage(url);
            case IMAGE -> isWikiPage(url) || httpsHost(url).filter(IMAGE_ONLY_HOSTS::contains).isPresent();
        };
    }

    /** Top-level navigation rule: {@code https}, host exactly {@value #WIKI_HOST}, default port, no credentials. */
    public static boolean isTopLevelAllowed(String url) {
        return isAllowed(url, Kind.MAIN_FRAME);
    }

    /**
     * Whether a blocked link may be handed to a program outside the integrated browser: plain http(s) to a public domain
     * name (IP literals in any notation, single-label hosts and local/reserved suffixes are refused), or a well-formed
     * {@code mailto:} link ({@link #normalizeMailto}) or {@code xmpp:} link ({@link #normalizeXmpp}). Which program receives it
     * (the configured external browser, the mail program or the XMPP client) is decided by {@code ExternalLaunch}.
     */
    public static boolean isExternalOpenAllowed(String url) {
        if (isMailto(url)) return normalizeMailto(url).isPresent();
        if (isXmpp(url)) return normalizeXmpp(url).isPresent();
        if (!wellFormed(url)) return false;
        Optional<URI> uri = parse(url);
        if (uri.isEmpty()) return false;
        String scheme = uri.get().getScheme();
        if (scheme == null || !(scheme.equalsIgnoreCase("https") || scheme.equalsIgnoreCase("http"))) return false;
        if (uri.get().getRawUserInfo() != null) return false;
        String host = uri.get().getHost();
        return host != null && isPublicDomain(host.toLowerCase(Locale.ROOT));
    }

    /** Whether the text starts with the {@code mailto:} scheme (says nothing about whether the rest is acceptable). */
    public static boolean isMailto(String url) {
        return url != null && url.regionMatches(true, 0, "mailto:", 0, 7);
    }

    /** Whether the text starts with the {@code xmpp:} scheme (says nothing about whether the rest is acceptable). */
    public static boolean isXmpp(String url) {
        return url != null && url.regionMatches(true, 0, "xmpp:", 0, 5);
    }

    /** {@code mailto:} or {@code xmpp:}: a link for a program outside the browser that never loads in a tab. */
    public static boolean isExternalProtocol(String url) {
        return isMailto(url) || isXmpp(url);
    }

    /**
     * Validates an {@code xmpp:} link (RFC 5122 / XEP-0147) and returns it complete, in a form {@link URI} and the OS accept,
     * or empty if it must not be handed over. The whole link is kept: the address, an optional {@code /resource} and the
     * {@code ?action;key=value} query. Accepted: {@code xmpp:local@public.domain[/resource][?action[;key=value]...]} with an action
     * from {@code message, join, roster, subscribe, unsubscribe, register, remove, invite} and keys from
     * {@code body, subject, thread, type, id, name, group, jid}. Refused (fail closed): the {@code xmpp://authority/} form,
     * a missing local part, IP literals and reserved domains, forbidden characters in the local part, invalid percent-encoding or
     * UTF-8, control characters (a body may hold line breaks), unknown actions or keys, fragments, whitespace and non-ASCII.
     */
    public static Optional<String> normalizeXmpp(String url) {
        if (!isXmpp(url) || !wellFormed(url) || url.indexOf('#') >= 0) return Optional.empty();
        String rest = url.substring(5);
        if (rest.startsWith("/")) return Optional.empty(); // xmpp://authority/jid: sending as another account is not supported
        int q = rest.indexOf('?');
        if (!validXmppTarget(q < 0 ? rest : rest.substring(0, q))) return Optional.empty();
        if (q >= 0) {
            String[] parts = rest.substring(q + 1).split(";", -1);
            if (!XMPP_ACTIONS.contains(parts[0].toLowerCase(Locale.ROOT))) return Optional.empty();
            for (int i = 1; i < parts.length; i++) {
                int eq = parts[i].indexOf('=');
                if (eq <= 0) return Optional.empty();
                String name = percentDecode(parts[i].substring(0, eq));
                String value = percentDecode(parts[i].substring(eq + 1));
                if (name == null || value == null || !XMPP_PARAMS.contains(name.toLowerCase(Locale.ROOT))) return Optional.empty();
                switch (name.toLowerCase(Locale.ROOT)) {
                    case "body" -> { if (hasControl(value, true)) return Optional.empty(); }
                    case "type" -> { if (!XMPP_MESSAGE_TYPES.contains(value)) return Optional.empty(); }
                    case "jid" -> { if (!validXmppDecodedJid(value)) return Optional.empty(); }
                    default -> { if (hasControl(value, false)) return Optional.empty(); }
                }
            }
        }
        return asciiUri(url);
    }

    /** {@code local@domain[/resource]} as written in the URI (the local part and the resource may be percent-encoded). */
    private static boolean validXmppTarget(String target) {
        int slash = target.indexOf('/');
        String bare = slash < 0 ? target : target.substring(0, slash);
        int at = bare.indexOf('@');
        if (at < 1 || at != bare.lastIndexOf('@')) return false;
        String local = bare.substring(0, at);
        if (!XMPP_LOCAL.matcher(local).matches()) return false;
        String resource = slash < 0 ? null : percentDecode(target.substring(slash + 1));
        if (slash >= 0 && (resource == null || resource.isEmpty())) return false;
        return validXmppJidParts(percentDecode(local), bare.substring(at + 1), resource);
    }

    /** A JID given as a (decoded) parameter value: {@code local@domain[/resource]}. */
    private static boolean validXmppDecodedJid(String jid) {
        int slash = jid.indexOf('/');
        String bare = slash < 0 ? jid : jid.substring(0, slash);
        int at = bare.indexOf('@');
        if (at < 1 || at != bare.lastIndexOf('@')) return false;
        String resource = slash < 0 ? null : jid.substring(slash + 1);
        if (slash >= 0 && resource.isEmpty()) return false;
        return validXmppJidParts(bare.substring(0, at), bare.substring(at + 1), resource);
    }

    private static boolean validXmppJidParts(String local, String domain, String resource) {
        if (local == null || local.isEmpty() || hasControl(local, false) || local.getBytes(StandardCharsets.UTF_8).length > XMPP_PART_MAX_BYTES) return false;
        for (int i = 0; i < local.length(); i++) {
            char c = local.charAt(i);
            if (XMPP_FORBIDDEN_LOCAL.indexOf(c) >= 0 || Character.isWhitespace(c)) return false;
        }
        if (!isPublicDomain(domain.toLowerCase(Locale.ROOT))) return false;
        return resource == null || (!hasControl(resource, false) && resource.getBytes(StandardCharsets.UTF_8).length <= XMPP_PART_MAX_BYTES);
    }

    /** The URI with the characters Chromium may leave raw but {@link URI} refuses percent-encoded, or empty if it still does not parse. */
    private static Optional<String> asciiUri(String url) {
        StringBuilder out = new StringBuilder(url.length() + 8);
        for (int i = 0; i < url.length(); i++) {
            char c = url.charAt(i);
            if (c == '"' || c == '<' || c == '>' || c == '^' || c == '`' || c == '{' || c == '|' || c == '}') out.append('%').append(String.format("%02X", (int) c));
            else out.append(c);
        }
        try {
            return Optional.of(new URI(out.toString()).toASCIIString());
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
    }

    /**
     * Validates a {@code mailto:} link and returns it in a form {@link URI} and the OS accept (characters Chromium may leave
     * raw, such as {@code | ^ `}, are percent-encoded), or empty if it must not be handed over. Accepted: any number (up to
     * {@value #MAILTO_MAX_RECIPIENTS}) of comma-separated recipients after the colon, then an optional query made only of
     * {@code to, cc, bcc, subject, body, in-reply-to}. Refused (fail closed): unknown headers (so no {@code attach=}),
     * recipients that are not {@code local@public.domain}, invalid percent-encoding or UTF-8, control characters in any
     * header other than the body (no header injection through {@code %0D%0A}), fragments, whitespace and non-ASCII.
     */
    public static Optional<String> normalizeMailto(String url) {
        if (!isMailto(url) || !wellFormed(url) || url.indexOf('#') >= 0) return Optional.empty();
        String rest = url.substring(7);
        int q = rest.indexOf('?');
        String recipients = q < 0 ? rest : rest.substring(0, q);
        if (!validRecipients(percentDecode(recipients), MAILTO_MAX_RECIPIENTS)) return Optional.empty();
        if (q >= 0 && q + 1 < rest.length()) {
            for (String pair : rest.substring(q + 1).split("&", -1)) {
                int eq = pair.indexOf('=');
                if (eq <= 0) return Optional.empty();
                String name = percentDecode(pair.substring(0, eq));
                String value = percentDecode(pair.substring(eq + 1));
                if (name == null || value == null || !MAILTO_HEADERS.contains(name.toLowerCase(Locale.ROOT))) return Optional.empty();
                switch (name.toLowerCase(Locale.ROOT)) {
                    case "to", "cc", "bcc" -> { if (!validRecipients(value, MAILTO_MAX_RECIPIENTS)) return Optional.empty(); }
                    case "body" -> { if (hasControl(value, true)) return Optional.empty(); }
                    default -> { if (hasControl(value, false)) return Optional.empty(); }
                }
            }
        }
        return asciiUri(url);
    }

    /** Comma-separated {@code local@public.domain} addresses (empty list is fine); null input (bad encoding) is refused. */
    private static boolean validRecipients(String list, int max) {
        if (list == null || hasControl(list, false)) return false;
        if (list.isEmpty()) return true;
        String[] parts = list.split(",", -1);
        if (parts.length > max) return false;
        for (String part : parts) {
            String address = part.strip();
            int at = address.lastIndexOf('@');
            if (at < 1 || address.length() > 254) return false;
            if (!MAILTO_LOCAL.matcher(address.substring(0, at)).matches()) return false;
            if (!isPublicDomain(address.substring(at + 1).toLowerCase(Locale.ROOT))) return false;
        }
        return true;
    }

    private static boolean hasControl(String s, boolean allowLineBreaks) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (allowLineBreaks && (c == '\r' || c == '\n' || c == '\t')) continue;
            if (c < 0x20 || c == 0x7F) return true;
        }
        return false;
    }

    /** Strict percent-decoding (UTF-8; '+' stays '+', as in mailto); null when the encoding is invalid. */
    private static String percentDecode(String s) {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '%') {
                if (i + 2 >= s.length()) return null; // truncated escape
                int hi = Character.digit(s.charAt(i + 1), 16), lo = Character.digit(s.charAt(i + 2), 16);
                if (hi < 0 || lo < 0) return null;
                bytes.write(hi * 16 + lo);
                i += 2;
            } else {
                bytes.write(c); // wellFormed() guarantees ASCII
            }
        }
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes.toByteArray())).toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }

    private static boolean isWikiPage(String url) {
        return httpsHost(url).filter(WIKI_HOST::equals).isPresent();
    }

    /** The lower-cased host of a strict https URL (default port, no credentials), if it is one. */
    private static Optional<String> httpsHost(String url) {
        return parse(url)
                .filter(u -> "https".equalsIgnoreCase(u.getScheme()))
                .filter(u -> u.getRawUserInfo() == null)
                .filter(u -> u.getPort() == -1 || u.getPort() == 443)
                .map(URI::getHost)
                .map(h -> h.toLowerCase(Locale.ROOT));
    }

    private static Optional<URI> parse(String url) {
        try {
            URI uri = new URI(url);
            return uri.isOpaque() || uri.getHost() == null ? Optional.empty() : Optional.of(uri);
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
    }

    private static boolean wellFormed(String url) {
        if (url == null || url.isEmpty() || url.length() > MAX_LENGTH) return false;
        for (int i = 0; i < url.length(); i++) {
            char c = url.charAt(i);
            if (c <= 0x20 || c >= 0x7F || c == '\\') return false;
        }
        return true;
    }

    private static boolean isPublicDomain(String host) {
        if (host.length() > 253) return false;
        String[] labels = host.split("\\.", -1);
        if (labels.length < 2) return false;
        for (String label : labels) if (!LABEL.matcher(label).matches()) return false;
        String tld = labels[labels.length - 1];
        return TLD.matcher(tld).matches() && !RESERVED_TLDS.contains(tld);
    }
}
