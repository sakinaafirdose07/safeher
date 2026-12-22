package com.example.safeher.utils;

import android.os.Handler;
import android.os.Looper;

import com.example.safeher.models.PoliceStation;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Discovers nearby police stations using the free, unbilled OpenStreetMap Overpass API
 * (no API key or paid billing required) with retry and fallback endpoints,
 * and sorts real results by distance from the user's location.
 */
public final class PoliceStationHelper {

    public static final int DEFAULT_RADIUS_METERS = 5000;
    private static final int MAX_RESULTS = 15;
    private static final int CONNECT_TIMEOUT_MS = 8000;
    private static final int READ_TIMEOUT_MS = 15000;
    private static final int MAX_ATTEMPTS_PER_ENDPOINT = 2;
    private static final long RETRY_DELAY_MS = 600L;

    private static final List<String> OVERPASS_ENDPOINTS = Collections.unmodifiableList(Arrays.asList(
            "https://overpass-api.de/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter",
            "https://maps.mail.ru/osm/tools/overpass/api/interpreter"
    ));

    // Bounded multi-thread pool avoids head-of-line blocking when multiple screens query concurrently
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2);

    private PoliceStationHelper() {
    }

    public interface PoliceSearchCallback {
        void onSuccess(List<PoliceStation> stations);

        void onError(String errorMessage);
    }

    interface HttpTransport {
        HttpResponse postForm(String endpointUrl, String formBody) throws IOException;
    }

    interface Sleeper {
        void sleep(long millis) throws InterruptedException;
    }

    interface ResponseParser {
        List<PoliceStation> parse(String jsonText, double userLat, double userLng) throws Exception;
    }

    static final class HttpResponse {
        final int statusCode;
        final String body;

        HttpResponse(int statusCode, String body) {
            this.statusCode = statusCode;
            this.body = body != null ? body : "";
        }
    }

    public static List<String> getOverpassEndpoints() {
        return OVERPASS_ENDPOINTS;
    }

    public static String buildOverpassQuery(double latitude, double longitude) {
        return String.format(
                Locale.US,
                "[out:json][timeout:12];(node[\"amenity\"=\"police\"](around:%d,%.6f,%.6f);"
                        + "way[\"amenity\"=\"police\"](around:%d,%.6f,%.6f););out center tags;",
                DEFAULT_RADIUS_METERS, latitude, longitude,
                DEFAULT_RADIUS_METERS, latitude, longitude
        );
    }

    public static void findNearbyPoliceStations(double latitude, double longitude,
                                                PoliceSearchCallback callback) {
        if (callback == null) {
            return;
        }
        Handler mainHandler = new Handler(Looper.getMainLooper());
        EXECUTOR.execute(() -> searchAcrossEndpoints(
                latitude,
                longitude,
                OVERPASS_ENDPOINTS,
                MAX_ATTEMPTS_PER_ENDPOINT,
                RETRY_DELAY_MS,
                PoliceStationHelper::executeHttpPost,
                Thread::sleep,
                PoliceStationHelper::parseOverpassResponse,
                new PoliceSearchCallback() {
                    @Override
                    public void onSuccess(List<PoliceStation> stations) {
                        mainHandler.post(() -> callback.onSuccess(stations));
                    }

                    @Override
                    public void onError(String errorMessage) {
                        mainHandler.post(() -> callback.onError(errorMessage));
                    }
                }
        ));
    }

    /**
     * Executes the Overpass search synchronously across endpoints with bounded retries.
     * Extracted for deterministic JVM unit testing without Android Looper or live network calls.
     */
    static void searchAcrossEndpoints(double latitude,
                                      double longitude,
                                      List<String> endpoints,
                                      int maxAttemptsPerEndpoint,
                                      long retryDelayMs,
                                      HttpTransport transport,
                                      Sleeper sleeper,
                                      ResponseParser parser,
                                      PoliceSearchCallback callback) {
        if (callback == null) {
            return;
        }
        if (endpoints == null || endpoints.isEmpty()) {
            callback.onError("No OpenStreetMap Overpass endpoints configured.");
            return;
        }

        String body;
        try {
            String query = buildOverpassQuery(latitude, longitude);
            body = "data=" + URLEncoder.encode(query, "UTF-8");
        } catch (Exception e) {
            callback.onError("Unable to build nearby police search request.");
            return;
        }

        String lastFailureReason = "Unable to reach OpenStreetMap Overpass servers.";
        int attemptsPerHost = Math.max(1, maxAttemptsPerEndpoint);

        for (String endpoint : endpoints) {
            for (int attempt = 1; attempt <= attemptsPerHost; attempt++) {
                try {
                    HttpResponse response = transport.postForm(endpoint, body);
                    int code = response.statusCode;

                    if (code >= 200 && code < 300) {
                        List<PoliceStation> parsed = parser.parse(
                                response.body, latitude, longitude);
                        callback.onSuccess(parsed);
                        return;
                    }

                    lastFailureReason = "OpenStreetMap Overpass returned HTTP " + code + ".";
                    if (!isRetryableHttpStatus(code)) {
                        // Non-retryable HTTP status on this host; move straight to next fallback
                        break;
                    }
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    callback.onError("Nearby police search was interrupted.");
                    return;
                } catch (IOException | JSONException e) {
                    String msg = e.getLocalizedMessage();
                    lastFailureReason = (msg != null && !msg.trim().isEmpty())
                            ? msg.trim()
                            : "Network error while contacting OpenStreetMap Overpass.";
                } catch (Exception e) {
                    String msg = e.getLocalizedMessage();
                    lastFailureReason = (msg != null && !msg.trim().isEmpty())
                            ? msg.trim()
                            : "Unexpected error while parsing nearby police data.";
                    break;
                }

                if (attempt < attemptsPerHost && retryDelayMs > 0L) {
                    try {
                        sleeper.sleep(retryDelayMs);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        callback.onError("Nearby police search was interrupted.");
                        return;
                    }
                }
            }
        }

        callback.onError(lastFailureReason
                + " All OpenStreetMap servers failed—please tap Google Maps or Call Emergency 112.");
    }

    static boolean isRetryableHttpStatus(int statusCode) {
        return statusCode == 429
                || statusCode == 500
                || statusCode == 502
                || statusCode == 503
                || statusCode == 504;
    }

    private static HttpResponse executeHttpPost(String endpointUrl, String formBody) throws IOException {
        HttpURLConnection connection = null;
        try {
            byte[] payload = formBody.getBytes(StandardCharsets.UTF_8);
            URL url = new URL(endpointUrl);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setDoOutput(true);
            connection.setUseCaches(false);
            connection.setFixedLengthStreamingMode(payload.length);
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "SafeHer-Android/1.0");

            try (OutputStream os = connection.getOutputStream()) {
                os.write(payload);
            }

            int code = connection.getResponseCode();
            InputStream stream = code >= 200 && code < 300
                    ? connection.getInputStream()
                    : connection.getErrorStream();
            String responseText = readStream(stream);
            return new HttpResponse(code, responseText);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    /**
     * Pure Java JSON parser for Overpass API responses (also unit-tested on JVM).
     */
    public static List<PoliceStation> parseOverpassResponse(String jsonText,
                                                            double userLat, double userLng) throws Exception {
        List<PoliceStation> results = new ArrayList<>();
        if (jsonText == null || jsonText.trim().isEmpty()) {
            throw new IOException("Empty response from OpenStreetMap Overpass.");
        }
        JSONObject root = new JSONObject(jsonText);
        JSONArray elements = root.optJSONArray("elements");
        String remark = root.optString("remark", "").trim();
        if ((elements == null || elements.length() == 0) && !remark.isEmpty()) {
            String lowerRemark = remark.toLowerCase(Locale.ROOT);
            if (lowerRemark.contains("error") || lowerRemark.contains("timed out")
                    || lowerRemark.contains("busy")) {
                throw new IOException("OpenStreetMap Overpass busy: " + remark);
            }
        }
        if (elements == null) {
            return results;
        }

        for (int i = 0; i < elements.length(); i++) {
            JSONObject el = elements.optJSONObject(i);
            if (el == null) {
                continue;
            }
            double lat = el.optDouble("lat", Double.NaN);
            double lon = el.optDouble("lon", Double.NaN);
            if (Double.isNaN(lat) || Double.isNaN(lon)) {
                JSONObject center = el.optJSONObject("center");
                if (center != null) {
                    lat = center.optDouble("lat", Double.NaN);
                    lon = center.optDouble("lon", Double.NaN);
                }
            }
            if (Double.isNaN(lat) || Double.isNaN(lon)) {
                continue;
            }

            JSONObject tags = el.optJSONObject("tags");
            String name = tags != null ? tags.optString("name", "") : "";
            String address = buildAddressFromTags(tags);
            String phone = extractPhoneFromTags(tags);
            float distanceMeters = computeDistanceMeters(userLat, userLng, lat, lon);

            results.add(new PoliceStation(name, address, lat, lon, distanceMeters, phone));
        }

        Collections.sort(results, Comparator.comparingDouble(PoliceStation::getDistanceMeters));
        if (results.size() > MAX_RESULTS) {
            return new ArrayList<>(results.subList(0, MAX_RESULTS));
        }
        return results;
    }

    public static float computeDistanceMeters(double lat1, double lon1, double lat2, double lon2) {
        double earthRadiusMeters = 6371000.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2.0) * Math.sin(dLat / 2.0)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2.0) * Math.sin(dLon / 2.0);
        double c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));
        return (float) (earthRadiusMeters * c);
    }

    private static String buildAddressFromTags(JSONObject tags) {
        if (tags == null) {
            return "";
        }
        String full = tags.optString("addr:full", "").trim();
        if (!full.isEmpty()) {
            return full;
        }
        List<String> parts = new ArrayList<>();
        String[] keys = {"addr:housenumber", "addr:street", "addr:suburb", "addr:city", "addr:postcode"};
        for (String key : keys) {
            String value = tags.optString(key, "").trim();
            if (!value.isEmpty()) {
                parts.add(value);
            }
        }
        return String.join(", ", parts);
    }

    private static String extractPhoneFromTags(JSONObject tags) {
        if (tags == null) {
            return "";
        }
        String[] keys = {"phone", "contact:phone", "contact:mobile"};
        for (String key : keys) {
            String val = tags.optString(key, "").trim();
            if (!val.isEmpty()) {
                // If multiple semicolon-separated numbers exist, take the first clean one
                int semi = val.indexOf(';');
                return semi > 0 ? val.substring(0, semi).trim() : val;
            }
        }
        return "";
    }

    private static String readStream(InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }
}
