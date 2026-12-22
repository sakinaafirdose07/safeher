package com.example.safeher.repositories;

import com.example.safeher.models.VehicleRecord;
import com.example.safeher.utils.VehicleValidationUtils;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Offline demonstration implementation of {@link VehicleVerificationRepository}.
 * Stores a fixed set of fictional sample vehicle records for college/offline demos.
 */
public class LocalSampleVehicleRepository implements VehicleVerificationRepository {

    private final Map<String, VehicleRecord> sampleRecords;

    public LocalSampleVehicleRepository() {
        Map<String, VehicleRecord> records = new HashMap<>();
        addSampleRecord(records, "MH12DE0001", "Maruti Suzuki", "Swift", "Hatchback", "Petrol", "ACTIVE (DEMO)");
        addSampleRecord(records, "MH12DE0002", "Hyundai", "Creta", "SUV", "Diesel", "ACTIVE (DEMO)");
        addSampleRecord(records, "MH14DE0003", "Tata", "Nexon EV", "SUV", "Electric", "ACTIVE (DEMO)");
        addSampleRecord(records, "DL01DE0004", "Honda", "City", "Sedan", "Petrol", "ACTIVE (DEMO)");
        addSampleRecord(records, "DL04DE0005", "Bajaj", "RE Compact", "Auto Rickshaw", "CNG", "ACTIVE (DEMO)");
        addSampleRecord(records, "KA01DE0006", "Toyota", "Innova Crysta", "MPV", "Diesel", "ACTIVE (DEMO)");
        addSampleRecord(records, "KA05DE0007", "TVS", "Jupiter", "Two-Wheeler", "Petrol", "EXPIRED (DEMO)");
        addSampleRecord(records, "TN09DE0008", "Mahindra", "XUV700", "SUV", "Diesel", "ACTIVE (DEMO)");
        addSampleRecord(records, "UP16DE0009", "Kia", "Seltos", "SUV", "Petrol", "SUSPENDED (DEMO)");
        addSampleRecord(records, "GJ01DE0010", "Suzuki", "Access 125", "Two-Wheeler", "Petrol", "ACTIVE (DEMO)");
        addSampleRecord(records, "RJ14DE0011", "Tata", "Tiago", "Hatchback", "CNG", "ACTIVE (DEMO)");
        addSampleRecord(records, "WB02DE0012", "MG", "ZS EV", "SUV", "Electric", "ACTIVE (DEMO)");
        addSampleRecord(records, "TS09DE0013", "Hyundai", "i20", "Hatchback", "Petrol", "ACTIVE (DEMO)");
        addSampleRecord(records, "22BH0014AA", "Honda", "Elevate", "SUV", "Petrol", "ACTIVE (DEMO)");
        addSampleRecord(records, "23BH0015BB", "Maruti Suzuki", "Dzire", "Sedan", "CNG", "EXPIRED (DEMO)");
        this.sampleRecords = Collections.unmodifiableMap(records);
    }

    private static void addSampleRecord(
            Map<String, VehicleRecord> map,
            String registrationNumber,
            String make,
            String model,
            String vehicleType,
            String fuelType,
            String registrationStatus) {
        String normalized = VehicleValidationUtils.normalizeRegistrationNumber(registrationNumber);
        map.put(normalized, new VehicleRecord(
                normalized,
                make,
                model,
                vehicleType,
                fuelType,
                registrationStatus,
                true
        ));
    }

    @Override
    public void verifyVehicle(String registrationNumber, RepositoryCallback<VehicleRecord> callback) {
        if (callback == null) {
            return;
        }

        String validationError = VehicleValidationUtils.validateRegistrationNumber(registrationNumber);
        if (validationError != null) {
            callback.onError(validationError);
            return;
        }

        String normalized = VehicleValidationUtils.normalizeRegistrationNumber(registrationNumber);
        VehicleRecord match = sampleRecords.get(normalized);
        if (match == null) {
            callback.onError("No matching demonstration record found for " + normalized + ".");
            return;
        }

        callback.onSuccess(match);
    }
}
