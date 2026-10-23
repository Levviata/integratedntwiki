package com.levviata.integratedntwiki.shell;

/** Turns Chromium's load error code name (e.g. ERR_NAME_NOT_RESOLVED) into a plain-language explanation key. Pure. */
public final class LoadErrors {
    private LoadErrors() {}

    /** @return the lang-key suffix ("integratedntwiki.error.why.<result>") explaining why the page failed */
    public static String reason(String codeName) {
        String c = codeName == null ? "" : codeName;
        if (c.equals("ERR_INTERNET_DISCONNECTED") || c.equals("ERR_NETWORK_CHANGED") || c.equals("ERR_ADDRESS_UNREACHABLE")
                || c.equals("ERR_NETWORK_ACCESS_DENIED") || c.equals("ERR_NETWORK_IO_SUSPENDED")) return "offline";
        if (c.startsWith("ERR_NAME_") || c.startsWith("ERR_DNS_")) return "dns";
        if (c.equals("ERR_TIMED_OUT") || c.equals("ERR_CONNECTION_TIMED_OUT")) return "timeout";
        if (c.equals("ERR_CONNECTION_REFUSED") || c.equals("ERR_CONNECTION_RESET") || c.equals("ERR_CONNECTION_CLOSED")
                || c.equals("ERR_CONNECTION_ABORTED") || c.equals("ERR_CONNECTION_FAILED") || c.equals("ERR_EMPTY_RESPONSE")
                || c.startsWith("ERR_PROXY_") || c.startsWith("ERR_TUNNEL_") || c.startsWith("ERR_SOCKS_")) return "server";
        if (c.startsWith("ERR_CERT_") || c.startsWith("ERR_SSL_") || c.equals("ERR_INSECURE_RESPONSE")) return "secure";
        if (c.equals("ERR_TOO_MANY_REDIRECTS") || c.equals("ERR_UNSAFE_REDIRECT") || c.equals("ERR_INVALID_REDIRECT")) return "redirect";
        return "other";
    }
}
