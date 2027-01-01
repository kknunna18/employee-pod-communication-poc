package com.example.podpoc;

import java.time.Instant;

public record PodInfo(
        String podName,
        String podIp,
        String status,
        String message,
        Instant timestamp) {
}
