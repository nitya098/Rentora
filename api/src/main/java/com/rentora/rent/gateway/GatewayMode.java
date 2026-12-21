package com.rentora.rent.gateway;

/**
 * RAZORPAY: real Razorpay API (test-mode keys in this project). SIMULATED: an in-process stand-in that
 * signs callbacks and webhooks exactly like Razorpay, for local development and tests; refused outside
 * local/test/docker. DISABLED: no online payments; offline payments still work.
 */
public enum GatewayMode {
    RAZORPAY,
    SIMULATED,
    DISABLED
}
