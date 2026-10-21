package com.levviata.integratedntwiki.client.screen;

import com.levviata.integratedntwiki.wiki.WikiHtml.Block;
import com.levviata.integratedntwiki.wiki.WikiHtml.Span;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;

/** Word-wrapped article text positioned in content space (x from the left, line index from the top). */
final class PageLayout {
    record Piece(int x, int line, String text, int color, String link, int width) {}

    private static final int INDENT = 10;

    final List<Piece> pieces = new ArrayList<>();
    int lines;

    static PageLayout build(List<Block> blocks, Font font, int width) {
        PageLayout layout = new PageLayout();
        int line = 0;
        for (Block block : blocks) {
            if (block.heading()) line++;
            int left = block.indent() * INDENT;
            int x = left;
            for (Span span : block.spans()) {
                for (String word : span.text().split("(?<= )")) {
                    int full = font.width(word);
                    int visible = font.width(word.stripTrailing());
                    if (x > left && x + visible > width) {
                        line++;
                        x = left;
                        if (word.isBlank()) continue;
                    }
                    layout.pieces.add(new Piece(x, line, word, span.color(), span.link(), visible));
                    x += full;
                }
            }
            line += 2;
        }
        layout.lines = line;
        return layout;
    }
}
