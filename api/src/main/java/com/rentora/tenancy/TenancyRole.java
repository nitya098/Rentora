package com.rentora.tenancy;

public enum TenancyRole {
    LANDLORD,
    TENANT;

    public String label() {
        return this == LANDLORD ? "landlord" : "tenant";
    }
}
