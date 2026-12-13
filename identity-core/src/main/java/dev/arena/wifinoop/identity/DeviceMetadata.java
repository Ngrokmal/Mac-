package dev.arena.wifinoop.identity;

/** Local metadata for DEVICE_CUSTOM mode; it is not a claim about router-visible fields. */
public record DeviceMetadata(
        String deviceName,
        String dhcpHostname,
        String manufacturer,
        String model,
        String deviceType,
        String notes) {
    public DeviceMetadata {
        deviceName = bounded(deviceName, "deviceName", 128);
        dhcpHostname = validateHostname(dhcpHostname);
        manufacturer = bounded(manufacturer, "manufacturer", 128);
        model = bounded(model, "model", 128);
        deviceType = bounded(deviceType, "deviceType", 128);
        notes = bounded(notes, "notes", 2048);
    }

    private static String bounded(String value, String name, int max) {
        if (value != null && value.length() > max) {
            throw new IllegalArgumentException(name + " is too long");
        }
        return value;
    }

    private static String validateHostname(String value) {
        if (value == null || value.isEmpty()) {
            return value;
        }
        if (value.length() > 63 || !value.matches("[A-Za-z0-9][A-Za-z0-9.-]*")) {
            throw new IllegalArgumentException("invalid dhcpHostname");
        }
        return value;
    }
}
