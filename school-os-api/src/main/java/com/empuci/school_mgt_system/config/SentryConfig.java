package com.empuci.school_mgt_system.config;

import io.sentry.DataCollection;
import io.sentry.DataCollection.Graphql;
import io.sentry.DataCollection.HttpHeaders;
import io.sentry.HttpBodyType;
import io.sentry.Sentry;
import io.sentry.SentryOptions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.EnumSet;

/**
 * Privacy-first Sentry configuration. Sentry is disabled by default via sentry.enabled=false.
 * This config enforces minimal data collection and scrubs sensitive fields.
 */
@Configuration
public class SentryConfig {

    @Bean
    public Sentry.OptionsConfiguration<SentryOptions> sentryPrivacyOptions() {
        return options -> {
            options.setMaxRequestBodySize(SentryOptions.RequestSize.NONE);
            options.setSendDefaultPii(false);

            DataCollection dc = options.getDataCollection();
            if (dc == null) {
                dc = new DataCollection();
                options.setDataCollection(dc);
            }
            dc.setUserInfo(false);
            dc.setCookies(io.sentry.KeyValueCollectionBehavior.off());
            dc.setUrlQueryParams(io.sentry.KeyValueCollectionBehavior.off());
            dc.setDatabaseQueryData(false);
            dc.setFilePaths(false);
            dc.setHttpBodies(EnumSet.noneOf(HttpBodyType.class));
            HttpHeaders headers = dc.getHttpHeaders();
            if (headers != null) {
                headers.setRequest(io.sentry.KeyValueCollectionBehavior.off());
                headers.setResponse(io.sentry.KeyValueCollectionBehavior.off());
            }
            Graphql gq = dc.getGraphql();
            if (gq != null) {
                gq.setDocument(false);
                gq.setVariables(false);
            }

            options.setBeforeSend((event, hint) -> {
                if (event == null) return null;
                if (event.getRequest() != null) {
                    event.getRequest().setQueryString(null);
                    event.getRequest().setCookies(null);
                    event.getRequest().setHeaders(null);
                    event.getRequest().setData(null);
                    event.getRequest().setEnvs(null);
                    if (event.getRequest().getUrl() != null) {
                        String url = event.getRequest().getUrl();
                        int q = url.indexOf('?');
                        if (q >= 0) {
                            event.getRequest().setUrl(url.substring(0, q));
                        }
                    }
                }
                if (event.getUser() != null) {
                    event.setUser(null);
                }
                return event;
            });

            options.setBeforeBreadcrumb((breadcrumb, hint) -> {
                if (breadcrumb == null) return null;
                if (breadcrumb.getMessage() != null) {
                    breadcrumb.setMessage("[REDACTED]");
                }
                if (breadcrumb.getData() != null) {
                    breadcrumb.getData().clear();
                }
                return breadcrumb;
            });
        };
    }
}
