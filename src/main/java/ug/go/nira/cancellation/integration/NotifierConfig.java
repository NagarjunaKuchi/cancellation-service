package ug.go.nira.cancellation.integration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ug.go.nira.cancellation.security.CancellationProperties;

/**
 * Chooses the notification adapter. cancellation.integration.notifier = mosip uses MOSIP's kernel-notification-service;
 * stub (or blank with integration.mode=stub) only logs. With neither, no Notifier bean exists and the application refuses to start.
 */
@Configuration
class NotifierConfig {
    private static final Logger log = LoggerFactory.getLogger("integration.stub");

    @Bean
    @ConditionalOnExpression("'${cancellation.integration.notifier:}' == 'stub' or ('${cancellation.integration.notifier:}' == '' and '${cancellation.integration.mode:none}' == 'stub')")
    Gateways.Notifier stubNotifier() {
        return (ch, to, subj, body) -> log.warn("STUB notify channel={} (recipient and body not logged)", ch);
    }

    @Bean
    @ConditionalOnProperty(name = "cancellation.integration.notifier", havingValue = "mosip")
    Gateways.Notifier mosipNotifier(CancellationProperties props) {
        return new MosipNotifier(props.notification());
    }
}
