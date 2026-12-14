package dev.arena.wifinoop.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ScopedMappingGuardTest {
    private static final NetworkKey TARGET = new NetworkKey(
            "target-network", SecurityClass.WPA2_PSK, "abcdef0123456789");
    private static final NetworkKey OTHER = new NetworkKey(
            "other-network", SecurityClass.WPA2_PSK, "abcdef0123456780");
    private static final String TARGET_BSSID = "02:11:22:33:44:55";
    private static final TargetIdentityMapping PREVIOUS = new TargetIdentityMapping(
            10, TARGET, TARGET_BSSID, "02:aa:bb:cc:dd:ee", "target-device");

    @Test
    void clearsOnDisconnect() {
        assertDecision(
                new ConnectionIdentityContext(
                        TARGET,
                        null,
                        ConnectionIdentityContext.ConnectionPhase.DISCONNECTED,
                        10),
                ScopedMappingGuard.RetentionDecision.Action.CLEAR,
                ScopedMappingGuard.RetentionDecision.Reason.DISCONNECTED);
    }

    @Test
    void clearsOnReconnectWithANewGeneration() {
        assertDecision(
                connected(TARGET, TARGET_BSSID, 11),
                ScopedMappingGuard.RetentionDecision.Action.CLEAR,
                ScopedMappingGuard.RetentionDecision.Reason.GENERATION_CHANGED);
    }

    @Test
    void clearsWhenTheNetworkChanges() {
        assertDecision(
                connected(OTHER, TARGET_BSSID, 10),
                ScopedMappingGuard.RetentionDecision.Action.CLEAR,
                ScopedMappingGuard.RetentionDecision.Reason.NETWORK_CHANGED);
    }

    @Test
    void clearsOnRoamingBeforeAFreshGenerationMappingIsSelected() {
        assertDecision(
                new ConnectionIdentityContext(
                        TARGET,
                        "02:11:22:33:44:56",
                        ConnectionIdentityContext.ConnectionPhase.ROAMING,
                        11),
                ScopedMappingGuard.RetentionDecision.Action.CLEAR,
                ScopedMappingGuard.RetentionDecision.Reason.ROAMING);
    }

    @Test
    void clearsWhenABssidQualifiedMappingMovesToAnotherBssid() {
        assertDecision(
                connected(TARGET, "02:11:22:33:44:56", 10),
                ScopedMappingGuard.RetentionDecision.Action.CLEAR,
                ScopedMappingGuard.RetentionDecision.Reason.BSSID_CHANGED);
    }

    @Test
    void retainsOnlyForSameGenerationDhcpRenewal() {
        assertDecision(
                new ConnectionIdentityContext(
                        TARGET,
                        TARGET_BSSID,
                        ConnectionIdentityContext.ConnectionPhase.DHCP_RENEWAL,
                        10),
                ScopedMappingGuard.RetentionDecision.Action.RETAIN,
                ScopedMappingGuard.RetentionDecision.Reason.SAME_GENERATION_TARGET);
    }

    @Test
    void clearsWhileAssociatingToAvoidPreConnectionLeakage() {
        assertDecision(
                new ConnectionIdentityContext(
                        TARGET,
                        TARGET_BSSID,
                        ConnectionIdentityContext.ConnectionPhase.ASSOCIATING,
                        10),
                ScopedMappingGuard.RetentionDecision.Action.CLEAR,
                ScopedMappingGuard.RetentionDecision.Reason.ASSOCIATING);
    }

    private static ConnectionIdentityContext connected(NetworkKey network, String bssid, long generation) {
        return new ConnectionIdentityContext(
                network, bssid, ConnectionIdentityContext.ConnectionPhase.CONNECTED, generation);
    }

    private static void assertDecision(
            ConnectionIdentityContext current,
            ScopedMappingGuard.RetentionDecision.Action action,
            ScopedMappingGuard.RetentionDecision.Reason reason) {
        ScopedMappingGuard.RetentionDecision decision = new ScopedMappingGuard()
                .evaluate(PREVIOUS, current);
        assertEquals(action, decision.action());
        assertEquals(reason, decision.reason());
    }
}
