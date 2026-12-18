package ug.go.nira.cancellation.integration;

/** Outbound ports. Real MOSIP / ID Repository / IDA / SMS / e-mail adapters are not implemented yet; see StubGateways. */
public interface Gateways {

    record IdentityInfo(boolean exists, java.time.LocalDate dateOfBirth, String status) {}

    /** What the national ID register says about an identifier. {@code status} is ACTIVE or DECEASED (others pass through). */
    record IdentityRecord(String idType, String idValue, String status, java.time.LocalDate dateOfBirth) {}

    /** Reads the national ID register. Empty when the identifier is not registered. The value is already trimmed and upper-cased. */
    interface IdentityRegistry {
        java.util.Optional<IdentityRecord> find(String idValue);
        /** Full register entry for the ID Details screen. Adapters that cannot supply it return empty. */
        default java.util.Optional<IdentityProfile> profile(String idValue) { return java.util.Optional.empty(); }
    }

    /** Personal details, place of residence and the documents held for a person in the register. */
    record IdentityProfile(String idType, String idValue, String surname, String givenName, String otherName, String registrationType, String gender,
                           String maritalStatus, String nationality, java.time.LocalDate dateOfBirth,
                           String country, String district, String county, String subCounty, String parish, String village, String address,
                           java.util.List<String> documents) {}

    /** Looks up a NIN/AIN in the national ID system. */
    interface IdentityLookup { IdentityInfo lookup(String idType, String idValue); }

    /** Stop-list / deactivate / reactivate / status push. Must be idempotent: the outbox may call twice. */
    interface IdLifecycle {
        void setStopListed(String idType, String idValue, String applicationId);
        void deactivate(String idType, String idValue, String applicationId);
        void reactivate(String idType, String idValue, String applicationId);
        /** Ends the stop-list on a NIN/AIN whose case was cleared (the ID stays active). Working decision: the real call is not yet agreed with NIRA. */
        void clearStopList(String idType, String idValue, String applicationId);
        void sendStatus(String idType, String idValue, String applicationId, String status);
    }

    interface Notifier { void send(String channel, String recipient, String subject, String body); }
}
