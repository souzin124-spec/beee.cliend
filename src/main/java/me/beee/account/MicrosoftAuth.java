package me.beee.account;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Device code sign-in. Talks only to Microsoft, Xbox Live and Minecraft services over HTTPS.
 * Tokens stay in memory: they are never logged or saved.
 */
final class MicrosoftAuth {
    record Account(String name, UUID uuid, String token) {
    }

    private static final String OAUTH = "https://login.microsoftonline.com/consumers/oauth2/v2.0/";
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(15))
            .proxy(HttpClient.Builder.NO_PROXY)
            .build();

    private MicrosoftAuth() {
    }

    /** Blocks until signed in; call off the render thread. */
    static Account login(String clientId, Consumer<String> showCode, BooleanSupplier cancelled)
            throws IOException, InterruptedException {
        JsonObject device = form("devicecode", "client_id=" + enc(clientId) + "&scope=XboxLive.signin");
        require(device, "device_code");
        showCode.accept(device.get("user_code").getAsString());

        String msToken = null;
        int interval = device.get("interval").getAsInt();
        long end = System.currentTimeMillis() + device.get("expires_in").getAsLong() * 1000;
        while (msToken == null) {
            Thread.sleep(interval * 1000L);
            if (cancelled.getAsBoolean()) throw new IOException("Cancelled");
            if (System.currentTimeMillis() > end) throw new IOException("Code expired");
            JsonObject r = form("token", "grant_type=" + enc("urn:ietf:params:oauth:grant-type:device_code")
                    + "&client_id=" + enc(clientId) + "&device_code=" + enc(device.get("device_code").getAsString()));
            if (r.has("access_token")) msToken = r.get("access_token").getAsString();
            else {
                String error = r.has("error") ? r.get("error").getAsString() : "unknown";
                if (error.equals("slow_down")) interval += 5;
                else if (!error.equals("authorization_pending")) throw new IOException(error);
            }
        }

        JsonObject user = new JsonObject();
        user.addProperty("AuthMethod", "RPS");
        user.addProperty("SiteName", "user.auth.xboxlive.com");
        user.addProperty("RpsTicket", "d=" + msToken);
        JsonObject xbl = post("https://user.auth.xboxlive.com/user/authenticate",
                xboxBody(user, "http://auth.xboxlive.com"));
        require(xbl, "Token");

        JsonObject props = new JsonObject();
        props.addProperty("SandboxId", "RETAIL");
        JsonArray tokens = new JsonArray();
        tokens.add(xbl.get("Token").getAsString());
        props.add("UserTokens", tokens);
        JsonObject xsts = post("https://xsts.auth.xboxlive.com/xsts/authorize",
                xboxBody(props, "rp://api.minecraftservices.com/"));
        require(xsts, "Token");
        String hash = xsts.getAsJsonObject("DisplayClaims").getAsJsonArray("xui")
                .get(0).getAsJsonObject().get("uhs").getAsString();

        JsonObject identity = new JsonObject();
        identity.addProperty("identityToken", "XBL3.0 x=" + hash + ";" + xsts.get("Token").getAsString());
        JsonObject mc = post("https://api.minecraftservices.com/authentication/login_with_xbox", identity);
        require(mc, "access_token");
        String token = mc.get("access_token").getAsString();

        JsonObject profile = send(HttpRequest.newBuilder(URI.create("https://api.minecraftservices.com/minecraft/profile"))
                .header("Authorization", "Bearer " + token).GET());
        require(profile, "id");
        UUID uuid = UUID.fromString(profile.get("id").getAsString()
                .replaceFirst("(.{8})(.{4})(.{4})(.{4})(.{12})", "$1-$2-$3-$4-$5"));
        return new Account(profile.get("name").getAsString(), uuid, token);
    }

    private static JsonObject xboxBody(JsonObject properties, String relyingParty) {
        JsonObject body = new JsonObject();
        body.add("Properties", properties);
        body.addProperty("RelyingParty", relyingParty);
        body.addProperty("TokenType", "JWT");
        return body;
    }

    /** Error messages carry codes only, never response bodies. */
    private static void require(JsonObject r, String key) throws IOException {
        if (r.has(key)) return;
        String why = r.has("XErr") ? "Xbox " + r.get("XErr").getAsString()
                : r.has("error") ? r.get("error").getAsString() : "HTTP " + r.get("status").getAsInt();
        throw new IOException(why);
    }

    private static JsonObject form(String endpoint, String body) throws IOException, InterruptedException {
        return send(HttpRequest.newBuilder(URI.create(OAUTH + endpoint))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body)));
    }

    private static JsonObject post(String url, JsonObject body) throws IOException, InterruptedException {
        return send(HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())));
    }

    private static JsonObject send(HttpRequest.Builder request) throws IOException, InterruptedException {
        HttpResponse<String> response = HTTP.send(request.timeout(Duration.ofSeconds(30)).build(),
                HttpResponse.BodyHandlers.ofString());
        JsonObject out = new JsonObject();
        try {
            var parsed = JsonParser.parseString(response.body());
            if (parsed.isJsonObject()) out = parsed.getAsJsonObject();
        } catch (RuntimeException ignored) {
            // Not JSON: the status below is all we report.
        }
        if (!out.has("status")) out.addProperty("status", response.statusCode());
        return out;
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
