package ug.go.nira.cancellation.integration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Stub adapters, enabled only with cancellation.integration.mode=stub. They log and succeed - they are NOT a
 * substitute for the real MOSIP/ID Repository/IDA/notifier calls. With any other mode the application refuses
 * to start because no adapter beans exist.
 */
@Configuration
@ConditionalOnProperty(name = "cancellation.integration.mode", havingValue = "stub")
class StubGateways {
    private static final Logger log = LoggerFactory.getLogger("integration.stub");

    /**
     * Dummy register. Rules, so the screens can be tried without the real system:
     * a value starting MISSING is not registered, DECEASED is a deceased person, anything else is active;
     * a value starting with A is an AIN, anything else a NIN. Nothing here comes from NSIS.
     */
    @Bean Gateways.IdentityRegistry identityRegistry() {
        return new Gateways.IdentityRegistry() {
            public java.util.Optional<Gateways.IdentityRecord> find(String v) {
                log.warn("STUB identity register lookup ***{}", v.length() > 3 ? v.substring(v.length() - 3) : "***");
                if (v.startsWith("MISSING")) return java.util.Optional.empty();
                return java.util.Optional.of(new Gateways.IdentityRecord(v.startsWith("A") ? "AIN" : "NIN", v, v.startsWith("DECEASED") ? "DECEASED" : "ACTIVE", null));
            }
            /** One fixed dummy person for every identifier; only the identifier and its type vary. */
            public java.util.Optional<Gateways.IdentityProfile> profile(String v) {
                return find(v).map(r -> new Gateways.IdentityProfile(r.idType(), v, "Davis", "James", "James", "By Birth", "M", "Single", "Ugandan",
                        java.time.LocalDate.of(1990, 8, 12), "Uganda", "Kampala", "Rubaga", "Nsambya", "Bhudas", "Bagia", "Flat 01, Elgon Terrace",
                        java.util.List.of("Proof of Registration", "Passport Copy", "LC1 Letter", "Copy Physical ID Card")));
            }
        };
    }
    @Bean Gateways.IdentityLookup identityLookup(Gateways.IdentityRegistry registry) {
        return (t, v) -> registry.find(v).map(r -> new Gateways.IdentityInfo(true, r.dateOfBirth(), r.status())).orElse(new Gateways.IdentityInfo(false, null, null));
    }
    @Bean Gateways.IdLifecycle idLifecycle() {
        return new Gateways.IdLifecycle() {
            public void setStopListed(String t, String v, String a) { log.warn("STUB set-stoplisted app={}", a); }
            public void deactivate(String t, String v, String a) { log.warn("STUB deactivate app={}", a); }
            public void reactivate(String t, String v, String a) { log.warn("STUB reactivate app={}", a); }
            public void sendStatus(String t, String v, String a, String s) { log.warn("STUB status app={} status={}", a, s); }
        };
    }
    @Bean Gateways.Notifier notifier() {
        return (ch, to, subj, body) -> log.warn("STUB notify channel={} (recipient and body not logged)", ch);
    }
}
