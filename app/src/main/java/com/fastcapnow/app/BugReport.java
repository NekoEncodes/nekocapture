package com.fastcapnow.app;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;

final class BugReport {
    private static final String ORIGIN = "https://nekocapture-reports.mildladle128.chatgpt.site";
    private static final Pattern COOKIE = Pattern.compile(
            "(__Host-neko|__Host-reporter)=([0-9a-f]{32})(?:;|$)");
    private static String reporter;

    private BugReport() {}

    private static HttpsURLConnection connect(String path) throws IOException {
        HttpsURLConnection connection = (HttpsURLConnection)new URL(ORIGIN + path).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setUseCaches(false);
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(15000);
        return connection;
    }

    // Keep only the relay's two session cookies in memory. Never parse or execute HTML.
    static String session(Map<String,List<String>> headers) throws IOException {
        String token = null;
        for (Map.Entry<String,List<String>> field : headers.entrySet()) {
            if (!"Set-Cookie".equalsIgnoreCase(field.getKey())) continue;
            for (String value : field.getValue()) {
                Matcher match = COOKIE.matcher(value);
                if (!match.lookingAt()) continue;
                if (match.group(1).equals("__Host-neko")) token = match.group(2);
                else reporter = match.group(2);
            }
        }
        if (token == null) throw new IOException("Missing report session");
        return token;
    }

    static String cookies(String token) {
        return "__Host-neko=" + token + (reporter == null ? "" : "; __Host-reporter=" + reporter);
    }

    static synchronized int send(String json) throws IOException {
        HttpsURLConnection start = connect("/");
        String token;
        try {
            if (reporter != null) start.setRequestProperty("Cookie","__Host-reporter=" + reporter);
            int status = start.getResponseCode();
            if (status != 200) return status == 429 ? 429 : 503;
            token = session(start.getHeaderFields());
        } finally {
            start.disconnect();
        }
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        HttpsURLConnection post = connect("/submit");
        try {
            post.setRequestMethod("POST");
            post.setDoOutput(true);
            post.setFixedLengthStreamingMode(bytes.length);
            post.setRequestProperty("Content-Type","application/json");
            post.setRequestProperty("Origin",ORIGIN);
            post.setRequestProperty("X-Report",token);
            post.setRequestProperty("Cookie",cookies(token));
            try (OutputStream stream = post.getOutputStream()) { stream.write(bytes); }
            return post.getResponseCode();
        } finally {
            post.disconnect();
        }
    }

    static String error(int code) {
        if (code == 204) return null;
        if (code == 429) return "Too many reports. Try again in 10 minutes.";
        if (code == 0) return "Delivery unconfirmed. Check your connection.";
        return "Couldn’t send. Try again later (" + code + ").";
    }
}
