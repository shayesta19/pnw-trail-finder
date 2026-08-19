package com.shayesta.trailfinder.domain;

/**
 * What the hiker is driving, ordered least to most capable. A road is passable by a vehicle when
 * the road's requirement is at or below the vehicle's capability.
 */
public enum Vehicle {

    PASSENGER_CAR(0),
    AWD(1),
    HIGH_CLEARANCE(2);

    private final int capability;

    Vehicle(int capability) {
        this.capability = capability;
    }

    public boolean canHandle(Vehicle required) {
        return this.capability >= required.capability;
    }
}
