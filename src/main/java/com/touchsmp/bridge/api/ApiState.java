package com.touchsmp.bridge.api;

/**
 * Explicit backend connection state machine to distinguish Render Free cold starts
 * from invalid API keys or unreachable networks.
 */
public enum ApiState {
    UNKNOWN,
    WAKING,
    ONLINE,
    AUTH_FAILED,
    INSTANCE_MISMATCH,
    UNREACHABLE
}
