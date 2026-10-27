package com.levviata.integratedntwiki.client.screen;

import com.levviata.integratedntwiki.client.WikiTarget;
import com.levviata.integratedntwiki.config.WikiConfig;
import com.levviata.integratedntwiki.shell.WindowResize;
import com.levviata.integratedntwiki.shell.desktop.Box;
import com.levviata.integratedntwiki.wiki.Article;
import com.levviata.integratedntwiki.wiki.WikiException;
import com.levviata.integratedntwiki.wiki.WikiHtml;
import com.levviata.integratedntwiki.wiki.WikiHtml.Block;
import com.levviata.integratedntwiki.wiki.WikiSession;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CompletionException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

/**
 * The integrated wiki browser: a movable, resizable, modal window drawn over the previous screen.
 * Drag the toolbar to move; drag any edge or corner to resize (the opposite edge or corner stays where it is).
 */
public final class WikiScreen extends Screen {
    private static final int TOOLBAR = 16, GRIP = 10, BAND = 3, MIN_W = 180, MIN_H = 110;
    /** GLFW's standard resize cursors (GLFW 3.4: RESIZE_EW, RESIZE_NS, RESIZE_NWSE, RESIZE_NESW), created once. */
    private static final int CURSOR_EW = 0x36005, CURSOR_NS = 0x36006, CURSOR_NWSE = 0x36007, CURSOR_NESW = 0x36008;
    private static final java.util.Map<Integer, Long> CURSORS = new java.util.HashMap<>();
    private static final int ERROR_COLOR = 0xFFFF5555, FILL = 0xE6101418, BAR = 0xFF1C2026, EDGE = 0xFF3A3F47;

    // Browser state survives minimizing: the window, current article and history.
    private static int fx = -1, fy, fw, fh;
    private static String title = "";
    private static List<Block> blocks = List.of();
    private static final Deque<String> HISTORY = new ArrayDeque<>();
    private static int scroll;

    private enum Drag { NONE, MOVE, RESIZE }

    private final Screen parent;
    private final long openedAt = System.currentTimeMillis();
    private EditBox search, userBox, passBox;
    private Button back, loginButton, loginSubmit, minimize, close;
    private PageLayout layout;
    private int layoutWidth = -1;
    private String error = "";
    private boolean loginOpen, loading;
    private Drag drag = Drag.NONE;
    /** A resize in progress: the edges that follow the pointer ({@link WindowResize}), the window and the pointer when the button went down. */
    private int resizeEdges, pressX, pressY, cursorEdges;
    private Box resizeStart;

    private WikiScreen(Screen parent) {
        super(Component.translatable("integratedntwiki.title"));
        this.parent = parent;
    }

    /** Opens the browser over {@code parent} (may be null) and searches for {@code target} if present. */
    public static void open(Screen parent, WikiTarget target, String noTargetMessage) {
        WikiScreen screen = new WikiScreen(parent);
        Minecraft.getInstance().gui.setScreen(screen);
        if (target != null) {
            screen.load(target.candidates(), true, false);
            return;
        }
        screen.fail(noTargetMessage);
        if (blocks.isEmpty()) screen.load(List.of(WikiSession.MAIN_PAGE), false, true);
    }

    // ---------------------------------------------------------------- loading

    private void load(List<String> names, boolean pushHistory, boolean keepError) {
        if (!keepError) error = "";
        loading = true;
        WikiSession.INSTANCE.load(names).whenComplete((article, failure) -> minecraft.execute(() -> {
            loading = false;
            if (failure == null) {
                show(article, pushHistory);
                return;
            }
            WikiException problem = failure instanceof CompletionException c && c.getCause() instanceof WikiException w
                    ? w : new WikiException(WikiException.Kind.OTHER, "Web error: " + failure.getMessage());
            fail(problem.getMessage());
            switch (problem.kind()) {
                case LOGIN_REQUIRED -> openLogin();
                case NOT_FOUND -> {
                    if (!names.equals(List.of(WikiSession.MAIN_PAGE))) load(List.of(WikiSession.MAIN_PAGE), false, true);
                }
                default -> { }
            }
        }));
    }

    private void show(Article article, boolean pushHistory) {
        if (pushHistory && !title.isEmpty() && !title.equals(article.title())) HISTORY.push(title);
        title = article.title();
        blocks = WikiHtml.parse(article.html());
        scroll = 0;
        layout = null;
        search.setValue(title);
    }

    private void fail(String message) {
        error = message;
        if (!WikiConfig.FOCUS_SEARCH_ON_ERROR.get() || loginOpen) return;
        search.setValue("");
        setFocused(search);
    }

    private void submitSearch() {
        String text = search.getValue().trim();
        if (!text.isEmpty()) load(new WikiTarget(text, text).candidates(), true, false);
    }

    private void goBack() {
        if (!HISTORY.isEmpty()) load(List.of(HISTORY.pop()), false, false);
    }

    private void submitLogin() {
        String user = userBox.getValue().trim();
        if (user.isEmpty() || passBox.getValue().isEmpty()) return;
        WikiSession.INSTANCE.login(user, passBox.getValue()).whenComplete((notice, failure) -> minecraft.execute(() -> {
            passBox.setValue("");
            if (failure != null) {
                fail(failure.getCause() != null ? failure.getCause().getMessage() : failure.getMessage());
                return;
            }
            loginOpen = false;
            error = notice == null ? "" : notice;
            updateLayout();
            if (!title.isEmpty()) load(List.of(title), false, true);
        }));
    }

    private void openLogin() {
        loginOpen = true;
        updateLayout();
        setFocused(userBox);
    }

    // ---------------------------------------------------------------- widgets

    @Override
    protected void init() {
        if (fx < 0) {
            fw = Math.min(width - 20, Math.max(MIN_W, width * 7 / 10));
            fh = Math.min(height - 20, Math.max(MIN_H, height * 8 / 10));
            fx = (width - fw) / 2;
            fy = (height - fh) / 2;
        }
        search = new EditBox(font, 0, 0, 100, TOOLBAR, Component.translatable("integratedntwiki.search"));
        search.setMaxLength(100);
        search.setHint(Component.translatable("integratedntwiki.search"));
        userBox = new EditBox(font, 0, 0, 140, 16, Component.translatable("integratedntwiki.username"));
        userBox.setHint(Component.translatable("integratedntwiki.username"));
        passBox = new EditBox(font, 0, 0, 140, 16, Component.translatable("integratedntwiki.password"));
        passBox.setHint(Component.translatable("integratedntwiki.password"));
        passBox.addFormatter((text, offset) -> FormattedCharSequence.forward("*".repeat(text.length()), Style.EMPTY));
        back = Button.builder(Component.literal("<"), b -> goBack()).bounds(0, 0, 20, TOOLBAR).build();
        loginButton = Button.builder(Component.empty(), b -> {
            if (loginOpen) loginOpen = false;
            else openLogin();
            updateLayout();
        }).bounds(0, 0, 60, TOOLBAR).build();
        loginSubmit = Button.builder(Component.translatable("integratedntwiki.login"), b -> submitLogin())
                .bounds(0, 0, 140, 16).build();
        minimize = Button.builder(Component.literal("-"), b -> onClose()).bounds(0, 0, 16, TOOLBAR).build();
        close = Button.builder(Component.literal("x"), b -> {
            blocks = List.of();
            title = "";
            HISTORY.clear();
            onClose();
        }).bounds(0, 0, 16, TOOLBAR).build();
        for (AbstractWidget w : List.of(search, back, loginButton, minimize, close, userBox, passBox, loginSubmit))
            addRenderableWidget(w);
        search.setValue(title);
        updateLayout();
    }

    private void updateLayout() {
        fw = Math.max(MIN_W, Math.min(fw, width));
        fh = Math.max(MIN_H, Math.min(fh, height));
        fx = Math.max(0, Math.min(fx, width - fw));
        fy = Math.max(0, Math.min(fy, height - fh));
        boolean borders = WikiConfig.WINDOW_BORDERS.get();
        int right = fx + fw;
        close.visible = minimize.visible = borders;
        if (borders) {
            close.setX(right -= 16);
            minimize.setX(right -= 16);
            close.setY(fy);
            minimize.setY(fy);
        }
        loginButton.setX(right -= 60);
        loginButton.setY(fy);
        loginButton.setMessage(Component.literal(WikiSession.INSTANCE.user().orElse(Component.translatable("integratedntwiki.login").getString())));
        back.setX(fx);
        back.setY(fy);
        search.setX(fx + 20);
        search.setY(fy);
        search.setWidth(right - fx - 20);
        int mid = fx + fw / 2 - 70, top = fy + TOOLBAR + 24;
        for (AbstractWidget w : List.of(userBox, passBox, loginSubmit)) {
            w.setX(mid);
            w.visible = loginOpen;
        }
        userBox.setY(top);
        passBox.setY(top + 20);
        loginSubmit.setY(top + 40);
        layout = null;
    }

    // ---------------------------------------------------------------- rendering

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // Deliberately empty: the browser has no background; the previous screen shows through.
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        if (parent != null) parent.extractRenderState(g, -1, -1, partialTick);
        g.fill(fx, fy, fx + fw, fy + fh, FILL);
        g.fill(fx, fy, fx + fw, fy + TOOLBAR, BAR);
        drawArticle(g, mouseX, mouseY);
        if (loginOpen) {
            g.fill(fx, fy + TOOLBAR, fx + fw, fy + fh, 0xF0000000);
            g.centeredText(font, Component.translatable("integratedntwiki.login.prompt"), fx + fw / 2, fy + TOOLBAR + 8, 0xFFFFFFFF);
        }
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        if (WikiConfig.WINDOW_BORDERS.get()) {
            g.fill(fx, fy, fx + fw, fy + 1, EDGE);
            g.fill(fx, fy + fh - 1, fx + fw, fy + fh, EDGE);
            g.fill(fx, fy, fx + 1, fy + fh, EDGE);
            g.fill(fx + fw - 1, fy, fx + fw, fy + fh, EDGE);
        }
        if (!error.isEmpty()) g.text(font, error, 4, height - 12, ERROR_COLOR, true);
    }

    private int lineHeight() {
        return font.lineHeight + 2;
    }

    private int viewHeight() {
        return fh - TOOLBAR;
    }

    private int maxScroll() {
        return layout == null ? 0 : Math.max(0, layout.lines * lineHeight() - viewHeight() + 8);
    }

    private void drawArticle(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (layout == null || layoutWidth != fw) {
            layout = PageLayout.build(blocks, font, fw - 16);
            layoutWidth = fw;
        }
        scroll = Math.min(scroll, maxScroll());
        int top = fy + TOOLBAR;
        g.enableScissor(fx, top, fx + fw, fy + fh);
        for (PageLayout.Piece p : layout.pieces) {
            int y = top + 4 + p.line() * lineHeight() - scroll;
            if (y + font.lineHeight < top || y > fy + fh) continue;
            int x = fx + 4 + p.x();
            boolean hover = p.link() != null && mouseX >= x && mouseX < x + p.width() && mouseY >= y && mouseY < y + lineHeight();
            int color = hover ? 0xFFFFFFFF : p.color();
            g.text(font, p.text(), x, y, color, false);
            if (p.link() != null) g.fill(x, y + font.lineHeight, x + p.width(), y + font.lineHeight + 1, color);
        }
        if (loading) g.text(font, Component.translatable("integratedntwiki.loading"), fx + 6, top + 4, 0xFFAAAAAA, false);
        int max = maxScroll();
        if (max > 0) {
            int bar = Math.max(10, viewHeight() * viewHeight() / (viewHeight() + max));
            int barY = top + (viewHeight() - bar) * scroll / max;
            g.fill(fx + fw - 3, barY, fx + fw - 1, barY + bar, 0xAAFFFFFF);
        }
        g.disableScissor();
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        if (event.button() != 0 || x < fx || x >= fx + fw || y < fy || y >= fy + fh) return true; // modal
        int edges = edgesAt(x, y);
        if (edges != WindowResize.NONE) {
            drag = Drag.RESIZE;
            resizeEdges = edges;
            resizeStart = new Box(fx, fy, fw, fh);
            pressX = (int) x;
            pressY = (int) y;
            return true;
        }
        if (super.mouseClicked(event, doubleClick)) return true;
        if (y < fy + TOOLBAR) {
            drag = Drag.MOVE;
            return true;
        }
        if (!loginOpen && layout != null) {
            for (PageLayout.Piece p : layout.pieces) {
                int px = fx + 4 + p.x(), py = fy + TOOLBAR + 4 + p.line() * lineHeight() - scroll;
                if (p.link() != null && x >= px && x < px + p.width() && y >= py && y < py + lineHeight()) {
                    load(List.of(p.link()), true, false);
                    break;
                }
            }
        }
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        switch (drag) {
            case MOVE -> {
                fx += (int) dx;
                fy += (int) dy;
            }
            case RESIZE -> {
                Box next = WindowResize.resize(resizeStart, resizeEdges, (int) event.x() - pressX, (int) event.y() - pressY,
                        MIN_W, MIN_H, new Box(0, 0, width, height));
                fx = next.x();
                fy = next.y();
                fw = next.w();
                fh = next.h();
            }
            default -> {
                return super.mouseDragged(event, dx, dy);
            }
        }
        updateLayout();
        return true;
    }

    /** The edges of the window the point is on: the whole frame (3 units), with corners within {@link #GRIP} of the corner, and the original square grip at the bottom right. */
    private int edgesAt(double x, double y) {
        if (x >= fx + fw - GRIP && y >= fy + fh - GRIP && x < fx + fw && y < fy + fh) return WindowResize.RIGHT | WindowResize.BOTTOM;
        int band = Math.max(BAND, WindowResize.units(WikiConfig.RESIZE_GRAB.get(), (int) Math.max(1, Math.round(minecraft.getWindow().getGuiScale()))));
        return WindowResize.edges(x, y, fx, fy, fw, fh, band, Math.max(GRIP, 2 * band));
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        super.mouseMoved(mouseX, mouseY);
        if (drag != Drag.NONE) return;
        showResizeCursor(edgesAt(mouseX, mouseY));
    }

    private void showResizeCursor(int edges) {
        if (edges == cursorEdges) return;
        cursorEdges = edges;
        long window = GLFW.glfwGetCurrentContext();
        int shape = switch (WindowResize.shape(edges)) {
            case HORIZONTAL -> CURSOR_EW;
            case VERTICAL -> CURSOR_NS;
            case DIAGONAL_NW_SE -> CURSOR_NWSE;
            case DIAGONAL_NE_SW -> CURSOR_NESW;
            default -> 0;
        };
        GLFW.glfwSetCursor(window, shape == 0 ? 0L : CURSORS.computeIfAbsent(shape, GLFW::glfwCreateStandardCursor));
    }

    @Override
    public void removed() {
        showResizeCursor(WindowResize.NONE); // the resize cursor must not outlive the screen
        super.removed();
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        drag = Drag.NONE;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) (scrollY * lineHeight() * 3)));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        boolean enter = key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER;
        if (enter && search.isFocused()) {
            submitSearch();
            return true;
        }
        if (enter && loginOpen) {
            submitLogin();
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && loginOpen) {
            loginOpen = false;
            updateLayout();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        // The H that opened the browser also arrives as a character: don't type it into the search bar.
        return System.currentTimeMillis() - openedAt < 150 || super.charTyped(event);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
