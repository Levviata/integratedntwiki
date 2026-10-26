package com.levviata.integratedntwiki.wiki;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Converts MediaWiki HTML into plain text blocks with headings and clickable internal links. */
public final class WikiHtml {
    public static final int TEXT = 0xFFDDDDDD, LINK = 0xFF55AAFF, HEADING = 0xFFFFAA00, BOLD = 0xFFFFFFFF;

    /** A run of same-styled text; link is a wiki article title or null. */
    public record Span(String text, int color, String link) {}

    public record Block(List<Span> spans, int indent, boolean heading) {}

    private static final Pattern TOKEN =
            Pattern.compile("<!--.*?-->|<(/?)([a-zA-Z0-9]+)([^>]*)>|([^<]+)|<", Pattern.DOTALL);
    private static final Pattern HREF = Pattern.compile("href=\"([^\"]*)\"");
    private static final Pattern CLASS = Pattern.compile("class=\"([^\"]*)\"");
    private static final Set<String> VOID = Set.of("br", "hr", "img", "meta", "link", "input", "wbr");
    private static final Set<String> BREAKING = Set.of(
            "p", "div", "li", "tr", "td", "th", "br", "hr", "table", "ul", "ol", "dl", "dt", "dd",
            "h1", "h2", "h3", "h4", "h5", "h6", "blockquote", "pre", "caption");
    private static final Set<String> DROPPED = Set.of("script", "style", "figure");
    private static final Pattern DROPPED_CLASSES = Pattern.compile("mw-editsection|reference|navbox|noprint|mw-empty-elt|toc\\b");

    private final List<Block> blocks = new ArrayList<>();
    private List<Span> line = new ArrayList<>();
    private int indent;
    private boolean heading;

    private WikiHtml() {}

    public static List<Block> parse(String html) {
        WikiHtml out = new WikiHtml();
        out.run(html);
        return out.blocks;
    }

    private void run(String html) {
        Deque<String> links = new ArrayDeque<>();
        String skipTag = null;
        int skipDepth = 0;
        boolean bold = false;
        Matcher m = TOKEN.matcher(html);
        while (m.find()) {
            String name = m.group(2);
            if (name == null) {
                if (skipTag == null && m.group(4) != null) addText(decode(m.group(4)), headingColor(bold), links.peek());
                continue;
            }
            name = name.toLowerCase(java.util.Locale.ROOT); // not the default locale: Turkish turns "DIV" into "dıv"
            boolean close = !m.group(1).isEmpty();
            if (skipTag != null) {
                if (name.equals(skipTag)) skipDepth += close ? -1 : 1;
                if (skipDepth == 0) skipTag = null;
                continue;
            }
            if (!close && !VOID.contains(name) && shouldDrop(name, m.group(3))) {
                skipTag = name;
                skipDepth = 1;
                continue;
            }
            if (BREAKING.contains(name)) flush();
            switch (name) {
                case "ul", "ol" -> {
                    indent = Math.max(0, indent + (close ? -1 : 1));
                }
                case "li" -> {
                    if (!close) addText("• ", TEXT, null);
                }
                case "h1", "h2", "h3", "h4", "h5", "h6" -> heading = !close;
                case "b", "strong" -> bold = !close;
                case "a" -> {
                    if (close) links.poll();
                    else links.push(articleOf(m.group(3)) == null ? "" : articleOf(m.group(3)));
                }
                default -> { }
            }
        }
        flush();
    }

    private int headingColor(boolean bold) {
        return heading ? HEADING : bold ? BOLD : TEXT;
    }

    private static boolean shouldDrop(String tag, String attrs) {
        if (DROPPED.contains(tag)) return true;
        Matcher c = CLASS.matcher(attrs);
        return c.find() && DROPPED_CLASSES.matcher(c.group(1)).find();
    }

    private void addText(String text, int color, String link) {
        String collapsed = text.replaceAll("\\s+", " ");
        if (collapsed.isEmpty()) return;
        boolean linked = link != null && !link.isEmpty();
        line.add(new Span(collapsed, linked ? LINK : color, linked ? link : null));
    }

    private void flush() {
        boolean empty = line.stream().allMatch(s -> s.text().isBlank());
        if (!empty) blocks.add(new Block(line, indent, heading));
        line = new ArrayList<>();
    }

    /** "/wiki/Foo_Bar#x" -> "Foo Bar"; anything that isn't an existing internal article -> null. */
    private static String articleOf(String attrs) {
        Matcher h = HREF.matcher(attrs);
        if (!h.find() || !h.group(1).startsWith("/wiki/") || h.group(1).contains("redlink=1")) return null;
        String title = h.group(1).substring("/wiki/".length());
        int fragment = title.indexOf('#');
        if (fragment >= 0) title = title.substring(0, fragment);
        return URLDecoder.decode(title, StandardCharsets.UTF_8).replace('_', ' ');
    }

    private static String decode(String s) {
        Matcher m = Pattern.compile("&(#x?[0-9a-fA-F]+|[a-zA-Z]+);").matcher(s);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String e = m.group(1);
            String r = switch (e) {
                case "amp" -> "&";
                case "lt" -> "<";
                case "gt" -> ">";
                case "quot" -> "\"";
                case "apos" -> "'";
                case "nbsp" -> " ";
                default -> e.startsWith("#x") ? new String(Character.toChars(Integer.parseInt(e.substring(2), 16)))
                        : e.startsWith("#") ? new String(Character.toChars(Integer.parseInt(e.substring(1)))) : m.group();
            };
            m.appendReplacement(out, Matcher.quoteReplacement(r));
        }
        return m.appendTail(out).toString();
    }
}
