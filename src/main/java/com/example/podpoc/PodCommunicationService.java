package com.example.podpoc;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Service
public class PodCommunicationService {

    private final RestClient restClient;
    private final String serviceUrl;

    public PodCommunicationService(
            RestClient.Builder builder,
            @Value("${poc.service-url:http://employee-pod-poc:8080}") String serviceUrl) {
        this.restClient = builder.build();
        this.serviceUrl = serviceUrl;
    }

    public PodInfo callDirectPod(String targetPodIp) {
        // This URL targets the supplied pod IP directly; it does not use the
        // Kubernetes Service virtual IP or its load-balancing.
        return restClient.get()
                .uri("http://" + targetPodIp + ":8080/api/pod-info")
                .retrieve()
                .body(PodInfo.class);
    }

    public PodInfo callService() {
        // This URL uses the ClusterIP Service DNS name and can reach any
        // ready endpoint selected by the Service.
        return restClient.get()
                .uri(serviceUrl + "/api/pod-info")
                .retrieve()
                .body(PodInfo.class);
    }
}
