package dev.arena.wifinoop.identity;

/** Coarse security class used for saved-network matching. */
public enum SecurityClass {
    OPEN,
    WPA_PSK,
    WPA2_PSK,
    WPA3_SAE,
    EAP,
    OWE,
    UNKNOWN
}
