package dev.arena.wifinoop.identity;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;

/** Deterministic, dependency-free bytes to sign for a profile handoff bundle. */
public final class ProfileHandoffCanonicalizer {
    private static final byte[] DOMAIN = "ARENA-WIFI-PROFILE-HANDOFF-V1".getBytes(StandardCharsets.US_ASCII);

    private ProfileHandoffCanonicalizer() {
    }

    public static byte[] payload(ProfileHandoffBundle bundle) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(DOMAIN.length);
            out.write(DOMAIN);
            writeString(out, bundle.keyId());
            out.writeLong(bundle.generation());
            out.writeLong(bundle.issuedAtEpochMs());
            out.writeLong(bundle.expiresAtEpochMs());

            List<NetworkProfile> profiles = bundle.profiles().stream()
                    .sorted(Comparator.comparing(NetworkProfile::profileId))
                    .toList();
            out.writeInt(profiles.size());
            for (NetworkProfile profile : profiles) {
                writeProfile(out, profile);
            }
            out.flush();
            return bytes.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException("in-memory canonicalization failed", impossible);
        }
    }

    private static void writeProfile(DataOutputStream out, NetworkProfile profile) throws IOException {
        writeString(out, profile.profileId());
        writeString(out, profile.network().ssid());
        writeString(out, profile.network().securityClass().name());
        writeString(out, profile.network().configurationFingerprint());
        writeString(out, profile.mode().name());
        out.writeBoolean(profile.enabled());
        writeString(out, profile.customMac());
        DeviceMetadata device = profile.device();
        out.writeBoolean(device != null);
        if (device != null) {
            writeString(out, device.deviceName());
            writeString(out, device.dhcpHostname());
            writeString(out, device.manufacturer());
            writeString(out, device.model());
            writeString(out, device.deviceType());
            writeString(out, device.notes());
        }
    }

    private static void writeString(DataOutputStream out, String value) throws IOException {
        if (value == null) {
            out.writeInt(-1);
            return;
        }
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length);
        out.write(bytes);
    }
}
