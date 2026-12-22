package com.rentora.repair;

/** Who paid for a repair, as recorded by the landlord. Tenant-paid repairs matter at settlement (M7). */
public enum CostBorneBy {
    LANDLORD,
    TENANT,
    SHARED
}
