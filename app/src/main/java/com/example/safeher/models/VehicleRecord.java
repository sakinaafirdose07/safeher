package com.example.safeher.models;

/**
 * Represents a vehicle record returned by Vehicle Verification.
 * Includes a demonstration-data flag so sample offline records are clearly
 * distinguished from live government/RTO verification.
 */
public class VehicleRecord {

    private final String registrationNumber;
    private final String make;
    private final String model;
    private final String vehicleType;
    private final String fuelType;
    private final String registrationStatus;
    private final boolean demonstrationData;

    public VehicleRecord(
            String registrationNumber,
            String make,
            String model,
            String vehicleType,
            String fuelType,
            String registrationStatus,
            boolean demonstrationData) {
        this.registrationNumber = registrationNumber != null ? registrationNumber.trim() : "";
        this.make = make != null ? make.trim() : "";
        this.model = model != null ? model.trim() : "";
        this.vehicleType = vehicleType != null ? vehicleType.trim() : "";
        this.fuelType = fuelType != null ? fuelType.trim() : "";
        this.registrationStatus = registrationStatus != null ? registrationStatus.trim() : "";
        this.demonstrationData = demonstrationData;
    }

    public String getRegistrationNumber() {
        return registrationNumber;
    }

    public String getMake() {
        return make;
    }

    public String getModel() {
        return model;
    }

    public String getVehicleType() {
        return vehicleType;
    }

    public String getFuelType() {
        return fuelType;
    }

    public String getRegistrationStatus() {
        return registrationStatus;
    }

    public boolean isDemonstrationData() {
        return demonstrationData;
    }
}
