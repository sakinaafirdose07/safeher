package com.example.safeher.repositories;

import com.example.safeher.models.VehicleRecord;

/**
 * Modular contract for vehicle verification data sources.
 * Implementations can be backed by an offline demonstration dataset or
 * an authorized live vehicle-data API in the future.
 */
public interface VehicleVerificationRepository {

    /**
     * Looks up a vehicle by its registration number.
     *
     * @param registrationNumber Vehicle registration number (implementations should normalize as needed).
     * @param callback           Callback receiving the matching {@link VehicleRecord}, {@code null} if
     *                           the format is valid but no record was found, or an error message on failure.
     */
    void verifyVehicle(String registrationNumber, RepositoryCallback<VehicleRecord> callback);
}
