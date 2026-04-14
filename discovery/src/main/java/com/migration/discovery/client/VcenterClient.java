package com.migration.discovery.client;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Component
@RequiredArgsConstructor
public class VcenterClient {

    private final WebClient webClient;

    @Value("${vsphere.url}")
    private String url;

    @Value("${vsphere.username}")
    private String username;

    @Value("${vsphere.password}")
    private String password;

    private String sessionToken;

    private Mono<String> login() {

        return webClient.post()
                .uri(url + "/api/session")
                .headers(h -> h.setBasicAuth(username, password))
                .retrieve()
                .bodyToMono(String.class)
                .map(token -> token.replace("\"", ""))
                .doOnNext(t -> this.sessionToken = t);
    }

    public Mono<WebClient> authenticated() {

        if (sessionToken != null) {
            return Mono.just(
                    webClient.mutate()
                            .defaultHeader("vmware-api-session-id", sessionToken)
                            .build()
            );
        }

        return login().map(token ->
                webClient.mutate()
                        .defaultHeader("vmware-api-session-id", token)
                        .build()
        );
    }

    public String getUrl() {
        return url;
    }
}
