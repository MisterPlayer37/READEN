package com.readen.legacy;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class CatalogClient {

    public static final String BOOKS_CATALOG_URL =
            "https://raw.githubusercontent.com/MisterPlayer37/READEN/refs/heads/main/catalog/v1/books.json";
    public static final String THEMES_CATALOG_URL =
            "https://raw.githubusercontent.com/MisterPlayer37/READEN/refs/heads/main/catalog/v1/themes.json";
    public static final String RELEASES_LATEST_URL =
            "https://api.github.com/repos/MisterPlayer37/READEN/releases/latest";

    public static final class CatalogItem {
        public final String id;
        public final String title;
        public final String version;
        public final String downloadUrl;
        public final String sha256;
        public final long sizeBytes;

        public CatalogItem(
                String id,
                String title,
                String version,
                String downloadUrl,
                String sha256,
                long sizeBytes) {
            this.id = id;
            this.title = title;
            this.version = version;
            this.downloadUrl = downloadUrl;
            this.sha256 = sha256;
            this.sizeBytes = sizeBytes;
        }
    }

    public interface Callback<T> {
        void onSuccess(T result);
        void onError(String message);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private CatalogClient() {}

    public static void fetchCatalog(final String urlStr, final Callback<List<CatalogItem>> cb) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String raw = new String(httpGetBytes(urlStr, null), "UTF-8");
                    JSONObject obj = new JSONObject(raw);
                    JSONArray arr = obj.optJSONArray("items");
                    final List<CatalogItem> items = new ArrayList<CatalogItem>();
                    if (arr != null) {
                        for (int i = 0; i < arr.length(); i++) {
                            JSONObject it = arr.getJSONObject(i);
                            items.add(new CatalogItem(
                                    it.getString("id"),
                                    it.getString("title"),
                                    it.getString("version"),
                                    it.getString("download_url"),
                                    it.getString("sha256").toLowerCase(Locale.US),
                                    it.getLong("size_bytes")));
                        }
                    }
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            cb.onSuccess(items);
                        }
                    });
                } catch (final Exception e) {
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            cb.onError(e.getMessage() != null ? e.getMessage() : "Erro de rede");
                        }
                    });
                }
            }
        }).start();
    }

    public static void downloadVerified(
            final String urlStr,
            final String expectedSha256,
            final Callback<byte[]> cb) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final byte[] bytes = httpGetBytes(urlStr, null);
                    String actual = sha256Hex(bytes);
                    if (!actual.equalsIgnoreCase(expectedSha256 != null ? expectedSha256.trim() : "")) {
                        throw new IllegalStateException("Falha na verificação SHA-256");
                    }
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            cb.onSuccess(bytes);
                        }
                    });
                } catch (final Exception e) {
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            cb.onError(e.getMessage() != null ? e.getMessage() : "Erro ao baixar");
                        }
                    });
                }
            }
        }).start();
    }

    public static void checkLatestRelease(final String currentVersion, final Callback<String> cb) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String raw = new String(
                            httpGetBytes(RELEASES_LATEST_URL, "application/vnd.github+json"),
                            "UTF-8");
                    JSONObject obj = new JSONObject(raw);
                    String latestTag = obj.optString("tag_name", "unknown");
                    String htmlUrl = obj.optString(
                            "html_url",
                            "https://github.com/MisterPlayer37/READEN/releases");
                    String normCur = currentVersion.replaceFirst("^v", "");
                    String normLat = latestTag.replaceFirst("^v", "");
                    final String msg = (!"unknown".equals(normLat) && !normLat.equals(normCur))
                            ? "Nova versão disponível: " + latestTag + "\nAtual: " + currentVersion + "\n" + htmlUrl
                            : "Você já está na versão mais recente (" + currentVersion + ").";
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            cb.onSuccess(msg);
                        }
                    });
                } catch (final Exception e) {
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            cb.onError("Offline ou erro de rede: " + e.getMessage());
                        }
                    });
                }
            }
        }).start();
    }

    private static byte[] httpGetBytes(String urlStr, String accept) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(15000);
        conn.setRequestMethod("GET");
        conn.setRequestProperty("User-Agent", "READEN-Legacy-Android");
        if (accept != null) conn.setRequestProperty("Accept", accept);
        try {
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IllegalStateException("HTTP " + code);
            }
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            InputStream in = conn.getInputStream();
            try {
                byte[] chunk = new byte[8192];
                int n;
                while ((n = in.read(chunk)) > 0) {
                    buf.write(chunk, 0, n);
                }
            } finally {
                in.close();
            }
            return buf.toByteArray();
        } finally {
            conn.disconnect();
        }
    }

    private static String sha256Hex(byte[] bytes) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
        StringBuilder sb = new StringBuilder(digest.length * 2);
        for (byte b : digest) {
            sb.append(String.format(Locale.US, "%02x", b & 0xff));
        }
        return sb.toString();
    }
}
