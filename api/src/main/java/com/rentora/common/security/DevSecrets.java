package com.rentora.common.security;

import java.util.Set;

/**
 * application.yml ships "dev-only-..." defaults so the app runs locally with no setup. Those values are
 * public on GitHub, so any other environment must refuse to start with them.
 */
public final class DevSecrets {

    private static final Set<String> DEV_ENVIRONMENTS = Set.of("local", "test", "docker");

    private DevSecrets() {}

    public static void requireRealSecret(String settingName, String value, String environment) {
        if (value.startsWith("dev-only") && !DEV_ENVIRONMENTS.contains(environment)) {
            throw new IllegalStateException("Environment '" + environment + "' is using the dev-only value for "
                    + settingName + ". Set a real secret before deploying.");
        }
    }
}
