package com.abdulbaset.basetvideodownloader;

import java.net.URI;
import java.util.Locale;

/** Which site a link belongs to, for the decisions that differ per site. */
public final class UrlRules {

    private UrlRules() {
    }

    /**
     * True only for an Instagram link, judged from the host in the URL. Instagram is the one
     * site whose only stream is VP9, so it is the only one that gets converted.
     */
    public static boolean isInstagram(String url) {
        String host = host(url);
        if (host == null) return false;
        return host.equals("instagram.com") || host.endsWith(".instagram.com");
    }

    /** True for a YouTube link: the site whose extractor has its own bot check. */
    public static boolean isYouTube(String url) {
        String host = host(url);
        if (host == null) return false;
        return host.equals("youtube.com") || host.endsWith(".youtube.com")
                || host.equals("youtu.be") || host.endsWith(".youtu.be");
    }

    static String host(String url) {
        if (url == null) return null;
        String trimmed = url.trim();
        if (trimmed.isEmpty()) return null;
        String withScheme = trimmed.contains("://") ? trimmed : "https://" + trimmed;
        try {
            String host = new URI(withScheme).getHost();
            if (host == null) return null;
            host = host.toLowerCase(Locale.US);
            if (host.startsWith("www.")) host = host.substring(4);
            return host;
        } catch (Exception e) {
            return null;
        }
    }
}
