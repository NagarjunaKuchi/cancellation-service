package ug.go.nira.cancellation.integration;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ug.go.nira.cancellation.security.CancellationProperties;

/** Real NIRA ID Repository adapters, enabled with cancellation.integration.mode=nsis. Missing base URL or credentials stop the start-up. */
@Configuration
@ConditionalOnProperty(name = "cancellation.integration.mode", havingValue = "nsis")
class NsisConfig {
    /** One bean implementing IdentityRegistry, IdentityLookup and IdLifecycle; injection by those types resolves to it. */
    @Bean NsisGateways nsisGateways(CancellationProperties props) {
        return new NsisGateways(props.nsis(), new NsisClient(props.nsis()));
    }
}
