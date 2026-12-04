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

    @Bean Gateways.IdentityLookup identityLookup() {
        return (t, v) -> { log.warn("STUB identity lookup {} ***{}", t, v.length() > 3 ? v.substring(v.length() - 3) : "***"); return new Gateways.IdentityInfo(true, null, "ACTIVE"); };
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
