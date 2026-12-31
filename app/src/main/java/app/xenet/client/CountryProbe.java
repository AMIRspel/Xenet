package app.xenet.client;

import java.util.concurrent.Executor;
import java.io.IOException;
import java.util.Locale;
import okhttp3.*;
import org.json.JSONObject;

/** All attempts use the same physical network or the same tunnel proxy. */
final class CountryProbe implements Callback {
    interface Result { void accept(String code); }

    private final Executor main;
    private OkHttpClient client;
    private Call current;
    private Result listener;
    private static final String[] ENDPOINTS = {
        "https://ipinfo.io/country",
        "https://www.cloudflare.com/cdn-cgi/trace",
        "https://api.country.is/"
    };
    private int next;

    CountryProbe(Executor main) {
        this.main = main;
    }

    synchronized void start(OkHttpClient network, Result callback) {
        cancel();
        if (network == null) return;
        client = network;
        listener = callback;
        next = 0;
        attempt();
    }

    synchronized void cancel() {
        if (current != null) current.cancel();
        current = null;
        client = null;
        listener = null;
    }

    private void attempt() {
        Request request = new Request.Builder().url(ENDPOINTS[next++])
                .header("Cache-Control", "no-store")
                .header("User-Agent", "Xenet/1.0").build();
        current = client.newCall(request);
        current.enqueue(this);
    }

    // The trace also contains city-independent diagnostics and the public IP.
    // Forward only the ISO country code to the service.
    static String country(String body) {
        String code = "";
        body = body.trim();
        if (body.matches("[a-zA-Z]{2}")) return normalize(body);
        if (body.startsWith("{")) {
            try {
                code = new JSONObject(body).optString("country", "");
            } catch (org.json.JSONException ignored) {
                return "";
            }
        } else {
            for (String line : body.split("\n")) {
                if (line.startsWith("loc=")) {
                    code = line.substring(4);
                    break;
                }
            }
        }
        return normalize(code);
    }

    private static String normalize(String code) {
        code = code.trim().toUpperCase(Locale.ROOT);
        return code.matches("[A-Z]{2}") && !code.equals("XX") && !code.equals("ZZ") ? code : "";
    }

    @Override public void onFailure(Call call, IOException error) {
        complete(call,"");
    }

    @Override public void onResponse(Call call, Response response) {
        String code = "";
        try (Response r = response) {
            if (r.isSuccessful() && r.body() != null) code = country(r.peekBody(16384).string());
        } catch (IOException ignored) {
            // A partial body should also use the fallback on the same network.
        }
        complete(call,code);
    }

    private synchronized void complete(Call call,String code) {
        // OkHttp marks a timed-out call as canceled too. Only an explicit
        // cancel or a newer connection has removed this call from current.
        if (call != current) return;
        if (code.isEmpty() && next < ENDPOINTS.length) {
            attempt();
            return;
        }
        main.execute(() -> deliver(call,code));
    }

    private synchronized void deliver(Call call,String code) {
        if (current != call) return;
        Result callback = listener;
        current = null;
        listener = null;
        client = null;
        if (!code.isEmpty()) callback.accept(code);
    }
}
