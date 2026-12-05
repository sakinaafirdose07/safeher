package com.example.safeher.utils;

import android.os.Handler;
import android.os.Looper;

import com.example.safeher.models.PoliceStation;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Discovers nearby police stations using the free, unbilled OpenStreetMap Overpass API
 * (no API key or paid billing required) and sorts them by distance from the user's location.
 */
public final class PoliceStationHelper {

    private static final String OVERPASS_URL = "https://overpass-api.de/api/interpreter";
    private static final int DEFAULT_RADIUS_METERS = 5000;
    private static final int MAX_RESULTS = 15;
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    private PoliceStationHelper() {
    }

    public interface PoliceSearchCallback {
        void onSuccess(List<PoliceStation> stations);
        void onError(String errorMessage);
    }

    public static void findNearbyPoliceStations(double latitude, double longitude,
                                                PoliceSearchCallback callback) {
        Handler mainHandler = new Handler(Looper.getMainLooper());
        EXECUTOR.execute(() -> {
            HttpURLConnection connection = null;
            try {
                String query = String.format(
                        Locale.US,
                        "[out:json][timeout:12];(node[\"amenity\"=\"police\"](around:%d,%.6f,%.6f);"
                                + "way[\"amenity\"=\"police\"](around:%d,%.6f,%.6f););out center tags;",
                        DEFAULT_RADIUS_METERS, latitude, longitude,
                        DEFAULT_RADIUS_METERS, latitude, longitude
                );
                String body = "data=" + URLEncoder.encode(query, "UTF-8");

                URL url = new URL(OVERPASS_URL);
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(15000);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
                connection.setRequestProperty("User-Agent", "SafeHer-Android/1.0");

                try (OutputStream os = connection.getOutputStream()) {
                    os.write(body.getBytes(StandardCharsets.UTF_8));
                }

                int code = connection.getResponseCode();
                InputStream stream = code >= 200 && code < 300
                        ? connection.getInputStream()
                        : connection.getErrorStream();
                String responseText = readStream(stream);
                if (code < 200 || code >= 300) {
                    mainHandler.post(() -> callback.onError(
                            "OpenStreetMap Overpass returned HTTP " + code + ". Try again or use Google Maps."));
                    return;
                }

                List<PoliceStation> parsed = parseOverpassResponse(responseText, latitude, longitude);
                mainHandler.post(() -> callback.onSuccess(parsed));
            } catch (Exception e) {
                String msg = e.getLocalizedMessage() != null && !e.getLocalizedMessage().trim().isEmpty()
                        ? e.getLocalizedMessage()
                        : "Network error while searching nearby police stations.";
                mainHandler.post(() -> callback.onError(msg));
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        });
    }

    /**
     * Pure Java JSON parser for Overpass API responses (also unit-tested on JVM).
     */
    public static List<PoliceStation> parseOverpassResponse(String jsonText,
                                                            double userLat, double userLng) throws Exception {
        List<PoliceStation> results = new ArrayList<>();
        if (jsonText == null || jsonText.trim().isEmpty()) {
            return results;
        }
        JSONObject root = new JSONObject(jsonText);
        JSONArray elements = root.optJSONArray("elements");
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

    private static String readStream(InputStream stream) throws Exception {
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
