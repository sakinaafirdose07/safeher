package com.example.safeher.utils;

import com.example.safeher.models.PoliceStation;

import org.junit.Test;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for PoliceStationHelper retry, HTTP 502 handling, and fallback endpoint logic.
 */
public class PoliceStationHelperFallbackTest {

    private static final List<String> TEST_ENDPOINTS = Arrays.asList(
            "https://primary.example/api/interpreter",
            "https://fallback1.example/api/interpreter",
            "https://fallback2.example/api/interpreter"
    );

    @Test
    public void isRetryableHttpStatus_identifiesTemporaryServerErrors() {
        assertTrue(PoliceStationHelper.isRetryableHttpStatus(502));
        assertTrue(PoliceStationHelper.isRetryableHttpStatus(503));
        assertTrue(PoliceStationHelper.isRetryableHttpStatus(504));
        assertTrue(PoliceStationHelper.isRetryableHttpStatus(429));
        assertTrue(PoliceStationHelper.isRetryableHttpStatus(500));

        assertFalse(PoliceStationHelper.isRetryableHttpStatus(200));
        assertFalse(PoliceStationHelper.isRetryableHttpStatus(400));
        assertFalse(PoliceStationHelper.isRetryableHttpStatus(404));
    }

    @Test
    public void http502OnFirstAttempt_retriesSameEndpointAndSucceeds() {
        List<String> calledUrls = new ArrayList<>();
        AtomicInteger sleepCalls = new AtomicInteger(0);
        AtomicReference<List<PoliceStation>> successResult = new AtomicReference<>();
        AtomicReference<String> errorResult = new AtomicReference<>();

        PoliceStationHelper.HttpTransport transport = (url, body) -> {
            calledUrls.add(url);
            if (calledUrls.size() == 1) {
                return new PoliceStationHelper.HttpResponse(502, "Bad Gateway");
            }
            return new PoliceStationHelper.HttpResponse(200, "OK_JSON");
        };

        PoliceStation expected = new PoliceStation("Central PS", "Main Rd", 12.97, 77.59, 350f, "100");
        PoliceStationHelper.searchAcrossEndpoints(
                12.97, 77.59, TEST_ENDPOINTS, 2, 10L,
                transport,
                millis -> sleepCalls.incrementAndGet(),
                (json, lat, lng) -> Collections.singletonList(expected),
                new PoliceStationHelper.PoliceSearchCallback() {
                    @Override
                    public void onSuccess(List<PoliceStation> stations) {
                        successResult.set(stations);
                    }

                    @Override
                    public void onError(String errorMessage) {
                        errorResult.set(errorMessage);
                    }
                }
        );

        assertNull(errorResult.get());
        assertNotNull(successResult.get());
        assertEquals(1, successResult.get().size());
        assertEquals("Central PS", successResult.get().get(0).getName());
        assertEquals(Arrays.asList(TEST_ENDPOINTS.get(0), TEST_ENDPOINTS.get(0)), calledUrls);
        assertEquals(1, sleepCalls.get());
    }

    @Test
    public void http502ExhaustsPrimary_fallsBackToSecondaryEndpoint() {
        List<String> calledUrls = new ArrayList<>();
        AtomicReference<List<PoliceStation>> successResult = new AtomicReference<>();
        AtomicReference<String> errorResult = new AtomicReference<>();

        PoliceStationHelper.HttpTransport transport = (url, body) -> {
            calledUrls.add(url);
            if (url.equals(TEST_ENDPOINTS.get(0))) {
                return new PoliceStationHelper.HttpResponse(502, "Bad Gateway");
            }
            return new PoliceStationHelper.HttpResponse(200, "OK_FALLBACK");
        };

        PoliceStation fallbackStation = new PoliceStation("Fallback PS", "Ring Rd", 12.98, 77.60, 900f, "");
        PoliceStationHelper.searchAcrossEndpoints(
                12.97, 77.59, TEST_ENDPOINTS, 2, 10L,
                transport,
                millis -> {},
                (json, lat, lng) -> Collections.singletonList(fallbackStation),
                new PoliceStationHelper.PoliceSearchCallback() {
                    @Override
                    public void onSuccess(List<PoliceStation> stations) {
                        successResult.set(stations);
                    }

                    @Override
                    public void onError(String errorMessage) {
                        errorResult.set(errorMessage);
                    }
                }
        );

        assertNull(errorResult.get());
        assertNotNull(successResult.get());
        assertEquals("Fallback PS", successResult.get().get(0).getName());
        assertEquals(Arrays.asList(
                TEST_ENDPOINTS.get(0),
                TEST_ENDPOINTS.get(0),
                TEST_ENDPOINTS.get(1)
        ), calledUrls);
    }

    @Test
    public void networkTimeoutOnPrimary_fallsBackToThirdEndpoint() {
        List<String> calledUrls = new ArrayList<>();
        AtomicReference<List<PoliceStation>> successResult = new AtomicReference<>();

        PoliceStationHelper.HttpTransport transport = (url, body) -> {
            calledUrls.add(url);
            if (url.equals(TEST_ENDPOINTS.get(0))) {
                throw new SocketTimeoutException("Read timed out");
            }
            if (url.equals(TEST_ENDPOINTS.get(1))) {
                return new PoliceStationHelper.HttpResponse(503, "Service Unavailable");
            }
            return new PoliceStationHelper.HttpResponse(200, "OK_THIRD");
        };

        PoliceStation station = new PoliceStation("Third Mirror PS", "2nd Ave", 12.99, 77.61, 1200f, "");
        PoliceStationHelper.searchAcrossEndpoints(
                12.97, 77.59, TEST_ENDPOINTS, 2, 10L,
                transport,
                millis -> {},
                (json, lat, lng) -> Collections.singletonList(station),
                new PoliceStationHelper.PoliceSearchCallback() {
                    @Override
                    public void onSuccess(List<PoliceStation> stations) {
                        successResult.set(stations);
                    }

                    @Override
                    public void onError(String errorMessage) {
                    }
                }
        );

        assertNotNull(successResult.get());
        assertEquals("Third Mirror PS", successResult.get().get(0).getName());
        assertEquals(5, calledUrls.size());
        assertEquals(TEST_ENDPOINTS.get(2), calledUrls.get(4));
    }

    @Test
    public void allEndpointsFail_reportsClearErrorAndNeverReturnsFabricatedStations() {
        List<String> calledUrls = new ArrayList<>();
        AtomicReference<List<PoliceStation>> successResult = new AtomicReference<>();
        AtomicReference<String> errorResult = new AtomicReference<>();

        PoliceStationHelper.HttpTransport transport = (url, body) -> {
            calledUrls.add(url);
            if (url.equals(TEST_ENDPOINTS.get(2))) {
                throw new IOException("Connection reset");
            }
            return new PoliceStationHelper.HttpResponse(502, "Bad Gateway");
        };

        PoliceStationHelper.searchAcrossEndpoints(
                12.97, 77.59, TEST_ENDPOINTS, 2, 10L,
                transport,
                millis -> {},
                (json, lat, lng) -> Collections.singletonList(
                        new PoliceStation("Should Not Run", "", 0, 0, 0f, "")),
                new PoliceStationHelper.PoliceSearchCallback() {
                    @Override
                    public void onSuccess(List<PoliceStation> stations) {
                        successResult.set(stations);
                    }

                    @Override
                    public void onError(String errorMessage) {
                        errorResult.set(errorMessage);
                    }
                }
        );

        assertNull(successResult.get());
        assertNotNull(errorResult.get());
        assertTrue(errorResult.get().contains("Google Maps"));
        assertTrue(errorResult.get().contains("112"));
        assertEquals(6, calledUrls.size());
    }

    @Test
    public void nonRetryableHttp400_skipsRemainingRetriesOnSameHost() {
        List<String> calledUrls = new ArrayList<>();
        AtomicReference<List<PoliceStation>> successResult = new AtomicReference<>();

        PoliceStationHelper.HttpTransport transport = (url, body) -> {
            calledUrls.add(url);
            if (url.equals(TEST_ENDPOINTS.get(0))) {
                return new PoliceStationHelper.HttpResponse(400, "Bad Request");
            }
            return new PoliceStationHelper.HttpResponse(200, "OK");
        };

        PoliceStationHelper.searchAcrossEndpoints(
                12.97, 77.59, TEST_ENDPOINTS, 2, 10L,
                transport,
                millis -> {},
                (json, lat, lng) -> Collections.emptyList(),
                new PoliceStationHelper.PoliceSearchCallback() {
                    @Override
                    public void onSuccess(List<PoliceStation> stations) {
                        successResult.set(stations);
                    }

                    @Override
                    public void onError(String errorMessage) {
                    }
                }
        );

        assertNotNull(successResult.get());
        assertEquals(Arrays.asList(TEST_ENDPOINTS.get(0), TEST_ENDPOINTS.get(1)), calledUrls);
    }
}
