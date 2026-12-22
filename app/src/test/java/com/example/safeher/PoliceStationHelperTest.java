package com.example.safeher;

import com.example.safeher.models.PoliceStation;
import com.example.safeher.utils.PoliceStationHelper;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for PoliceStationHelper distance calculations and PoliceStation formatting.
 */
public class PoliceStationHelperTest {

    @Test
    public void computeDistanceMeters_returnsAccurateHaversineDistance() {
        // ~1.11 km between 12.9700,77.5900 and 12.9800,77.5900
        float meters = PoliceStationHelper.computeDistanceMeters(12.9700, 77.5900, 12.9800, 77.5900);
        assertTrue(meters > 1050f && meters < 1200f);

        float zero = PoliceStationHelper.computeDistanceMeters(12.9716, 77.5946, 12.9716, 77.5946);
        assertEquals(0f, zero, 0.01f);
    }

    @Test
    public void policeStation_handlesMissingFieldsAndFormatsDistance() {
        PoliceStation nearby = new PoliceStation("", "", 12.972, 77.595, 420f, "");
        assertEquals("Police Station", nearby.getName());
        assertEquals("Address not listed in OpenStreetMap", nearby.getAddress());
        assertFalse(nearby.hasPhoneNumber());
        assertEquals("420 m away", nearby.formatDistance());

        PoliceStation farther = new PoliceStation("City Station", "MG Road", 12.99, 77.61, 1550f, "080-22940000");
        assertTrue(farther.hasPhoneNumber());
        assertEquals("1.55 km away", farther.formatDistance());
    }

    @Test
    public void buildOverpassQuery_usesFiveKmRadiusAndLocaleUsDecimals() {
        String query = PoliceStationHelper.buildOverpassQuery(12.971600, 77.594600);
        assertTrue(query.contains("around:5000,12.971600,77.594600"));
        assertTrue(query.contains("\"amenity\"=\"police\""));
        assertTrue(query.contains("[out:json]"));
    }

    @Test
    public void getOverpassEndpoints_includesPrimaryAndFallbackMirrors() {
        assertTrue(PoliceStationHelper.getOverpassEndpoints().size() >= 2);
        assertEquals("https://overpass-api.de/api/interpreter",
                PoliceStationHelper.getOverpassEndpoints().get(0));
    }
}
