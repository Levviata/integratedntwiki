package com.levviata.integratedntwiki.wiki;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.levviata.integratedntwiki.config.WikiConfig;
import com.levviata.integratedntwiki.wiki.WikiException.Kind;
import java.io.IOException;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/** Talks to nucleartech.wiki (and only nucleartech.wiki) through the MediaWiki API. */
public final class WikiSession {
    public static final WikiSession INSTANCE = new WikiSession();
    public static final String MAIN_PAGE = "Main_Page";

    private static final String SITE = "https://nucleartech.wiki/";
    private static final String API = SITE + "w/api.php";
    private static final Set<String> LOGIN_CODES = Set.of("readapidenied", "permissiondenied", "login-required");
    private static final Set<String> MISSING_CODES = Set.of("missingtitle", "invalidtitle");

    private final CookieManager cookies = new CookieManager();
    private final HttpClient http =
            HttpClient.newBuilder()
                    .cookieHandler(cookies)
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .connectTimeout(Duration.ofSeconds(10))
                    .build();
    private volatile String user;
    private boolean cookiesLoaded;

    private WikiSession() {}

    public Optional<String> user() {
        return Optional.ofNullable(user);
    }

    /** Tries each candidate name in order (exact title, then search). Fails with NOT_FOUND if none match. */
    public CompletableFuture<Article> load(List<String> names) {
        return CompletableFuture.supplyAsync(
                () -> {
                    loadCachedCookies();
                    for (String name : names) {
                        Optional<Article> article = find(name);
                        if (article.isPresent()) return article.get();
                    }
                    String tried = names.stream().map(n -> "\"" + n + "\"").collect(Collectors.joining(", "));
                    throw new WikiException(Kind.NOT_FOUND, "Couldn't find an article for " + tried);
                });
    }

    /** Logs in; the future's value is a one-time notice to display (or null). */
    public CompletableFuture<String> login(String name, String password) {
        return CompletableFuture.supplyAsync(
                () -> {
                    JsonObject tokens = request("GET", Map.of("action", "query", "meta", "tokens", "type", "login"));
                    String token = tokens.getAsJsonObject("query").getAsJsonObject("tokens").get("logintoken").getAsString();
                    Map<String, String> form = new LinkedHashMap<>();
                    form.put("action", "clientlogin");
                    form.put("username", name);
                    form.put("password", password);
                    form.put("logintoken", token);
                    form.put("loginreturnurl", SITE);
                    form.put("rememberMe", "1");
                    JsonObject result = request("POST", form).getAsJsonObject("clientlogin");
                    if (result == null || !"PASS".equals(result.get("status").getAsString())) {
                        String why = result != null && result.has("message")
                                ? result.get("message").getAsString() : "additional verification is required";
                        throw new WikiException(Kind.LOGIN_REQUIRED, "Couldn't log in: " + why);
                    }
                    user = name;
                    if (WikiConfig.CACHE_LOGIN_COOKIE.get()) {
                        WikiCookies.save(cookies);
                        return null;
                    }
                    WikiCookies.delete();
                    return WikiCookies.consumeNoticeOnce()
                            ? "Won't log in again next session: login cookies aren't cached" : null;
                });
    }

    private void loadCachedCookies() {
        if (cookiesLoaded) return;
        cookiesLoaded = true;
        if (!WikiConfig.CACHE_LOGIN_COOKIE.get()) return;
        WikiCookies.load(cookies);
        if (!WikiCookies.cached().isEmpty()) restoreUser();
    }

    /** The cookies of an earlier login are valid again: ask the wiki who they belong to, so the player is logged in without typing a password. */
    private void restoreUser() {
        try {
            JsonObject result = request("GET", Map.of("action", "query", "meta", "userinfo"));
            JsonObject info = result == null ? null : result.getAsJsonObject("query").getAsJsonObject("userinfo");
            if (info != null && !info.has("anon") && info.has("name")) user = info.get("name").getAsString();
        } catch (RuntimeException e) {
            // expired cookies or no network: simply not logged in
        }
    }

    private Optional<Article> find(String name) {
        Optional<Article> exact = parse(name);
        if (exact.isPresent()) return exact;
        JsonObject result = request("GET", Map.of("action", "query", "list", "search", "srsearch", name, "srlimit", "1"));
        var hits = result.getAsJsonObject("query").getAsJsonArray("search");
        return hits.isEmpty() ? Optional.empty() : parse(hits.get(0).getAsJsonObject().get("title").getAsString());
    }

    private Optional<Article> parse(String title) {
        JsonObject result = request("GET", Map.of(
                "action", "parse", "page", title, "redirects", "1", "prop", "text",
                "disableeditsection", "1", "disabletoc", "1"));
        if (result == null) return Optional.empty();
        JsonObject parsed = result.getAsJsonObject("parse");
        return Optional.of(new Article(parsed.get("title").getAsString(), parsed.get("text").getAsString()));
    }

    /** Performs an API call. Returns null only for "page doesn't exist" errors. */
    private JsonObject request(String method, Map<String, String> params) {
        Map<String, String> all = new LinkedHashMap<>(params);
        all.put("format", "json");
        all.put("formatversion", "2");
        String query = all.entrySet().stream()
                .map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .timeout(Duration.ofSeconds(20))
                .header("User-Agent", "IntegratedNTWiki/1.0 (Minecraft mod)");
        builder = method.equals("POST")
                ? builder.uri(URI.create(API)).header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(query))
                : builder.uri(URI.create(API + "?" + query)).GET();
        JsonObject json = send(builder.build());
        if (!json.has("error")) return json;
        JsonObject error = json.getAsJsonObject("error");
        String code = error.get("code").getAsString();
        if (MISSING_CODES.contains(code)) return null;
        String info = error.has("info") ? error.get("info").getAsString() : code;
        throw new WikiException(LOGIN_CODES.contains(code) ? Kind.LOGIN_REQUIRED : Kind.OTHER,
                LOGIN_CODES.contains(code) ? "Login required to read this article (" + info + ")" : "Wiki error: " + info);
    }

    private JsonObject send(HttpRequest request) {
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200)
                throw new WikiException(Kind.OTHER, "Web error: HTTP " + response.statusCode());
            try {
                return JsonParser.parseString(response.body()).getAsJsonObject();
            } catch (RuntimeException e) {
                throw new WikiException(Kind.OTHER, "Web error: unexpected response (bot protection page?)");
            }
        } catch (IOException e) {
            throw new WikiException(Kind.OTHER, "Web error: " + e.getClass().getSimpleName() + " " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new WikiException(Kind.OTHER, "Web error: interrupted");
        }
    }
}
