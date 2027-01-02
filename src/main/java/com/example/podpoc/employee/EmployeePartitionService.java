package com.example.podpoc.employee;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Service
public class EmployeePartitionService {
    private static final Logger log = LoggerFactory.getLogger(EmployeePartitionService.class);

    private final EmployeePartitionRepository repository;
    private final EmployeePartition partition;
    private final RestClient restClient;
    private final String headlessService;
    private final long cacheMaximumSize;
    private final Cache<String, EmployeeView> localEmployees;
    private volatile long loadDurationMs;
    private volatile boolean partitionLoadCompleted;

    public EmployeePartitionService(EmployeePartitionRepository repository,
            EmployeePartition partition, RestClient.Builder builder,
            @Value("${employee.partition.headless-service:employee-pod-poc-headless}") String headlessService,
            @Value("${employee.cache.maximum-size:150000}") long cacheMaximumSize) {
        this.repository = repository;
        this.partition = partition;
        this.restClient = builder.build();
        this.headlessService = headlessService;
        this.cacheMaximumSize = cacheMaximumSize;
        this.localEmployees = Caffeine.newBuilder()
                .maximumSize(cacheMaximumSize)
                .recordStats()
                .build();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void loadOwnedEmployees() {
        long started = System.nanoTime();
        partitionLoadCompleted = false;
        log.info("EMPLOYEE_PARTITION_LOAD_STARTED pod={} partitionId={} partitionCount={} cache=CAFFEINE maximumSize={}",
                partition.getPodName(), partition.getPartitionId(), partition.getPartitionCount(), cacheMaximumSize);
        var rows = repository.loadPartition(partition.getPartitionId(), partition.getPartitionCount());
        rows.forEach(employee -> localEmployees.put(employee.getGeid(), employee));
        loadDurationMs = (System.nanoTime() - started) / 1_000_000;
        partitionLoadCompleted = true;
        log.info("EMPLOYEE_PARTITION_LOAD_COMPLETED pod={} partitionId={} loadedEmployees={} durationMs={} cacheSize={}",
                partition.getPodName(), partition.getPartitionId(), localEmployees.estimatedSize(),
                loadDurationMs, localEmployees.estimatedSize());
    }

    public EmployeeView findLocally(String geid) { return localEmployees.getIfPresent(geid); }

    public EmployeeLookupResult lookup(String geid) {
        int owner = partition.ownerPartition(geid);
        log.info("EMPLOYEE_LOOKUP_RECEIVED pod={} geid={} requestPartition={} ownerPartition={}",
                partition.getPodName(), geid, partition.getPartitionId(), owner);
        if (owner == partition.getPartitionId()) {
            EmployeeView employee = localEmployees.getIfPresent(geid);
            log.info("EMPLOYEE_LOOKUP_COMPLETED pod={} geid={} ownerPod={} partitionId={} source=LOCAL_CAFFEINE_CACHE found={}",
                    partition.getPodName(), geid, partition.getPodName(), partition.getPartitionId(), employee != null);
            return new EmployeeLookupResult(employee, partition.getPodName(),
                    partition.getPartitionId(), "LOCAL_CAFFEINE_CACHE");
        }
        String ownerPod = partition.podNameFor(owner);
        log.info("EMPLOYEE_LOOKUP_FORWARDING sourcePod={} geid={} ownerPod={} ownerPartition={} headlessService={}",
                partition.getPodName(), geid, ownerPod, owner, headlessService);
        EmployeeLookupResult remote = restClient.get()
                .uri("http://" + ownerPod + "." + headlessService + ":8080/api/employees/internal/" + geid)
                .retrieve().body(EmployeeLookupResult.class);
        if (remote == null) throw new IllegalStateException("Owner pod returned an empty response: " + ownerPod);
        log.info("EMPLOYEE_LOOKUP_COMPLETED sourcePod={} geid={} ownerPod={} ownerPartition={} source={} found={}",
                partition.getPodName(), geid, remote.ownerPod(), remote.partitionId(),
                remote.source(), remote.employee() != null);
        return remote;
    }

    public EmployeeLookupResult lookupOwned(String geid) {
        if (!partition.owns(geid)) throw new IllegalArgumentException("This pod does not own " + geid);
        EmployeeView employee = localEmployees.getIfPresent(geid);
        log.info("EMPLOYEE_INTERNAL_LOOKUP pod={} geid={} partitionId={} source=LOCAL_CAFFEINE_CACHE found={}",
                partition.getPodName(), geid, partition.getPartitionId(), employee != null);
        return new EmployeeLookupResult(employee, partition.getPodName(),
                partition.getPartitionId(), "LOCAL_CAFFEINE_CACHE");
    }

    public Map<String, Object> status() {
        var stats = localEmployees.stats();
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("podName", partition.getPodName());
        status.put("partitionId", partition.getPartitionId());
        status.put("partitionCount", partition.getPartitionCount());
        status.put("loadCompleted", partitionLoadCompleted);
        status.put("loadedEmployees", localEmployees.estimatedSize());
        status.put("databasePartitionCount", repository.countPartition(
                partition.getPartitionId(), partition.getPartitionCount()));
        status.put("loadDurationMs", loadDurationMs);
        status.put("cacheType", "CAFFEINE");
        status.put("cacheMaximumSize", cacheMaximumSize);
        status.put("cacheHitCount", stats.hitCount());
        status.put("cacheMissCount", stats.missCount());
        status.put("cacheHitRate", stats.hitRate());
        status.put("cacheEvictionCount", stats.evictionCount());
        return status;
    }

    public Map<String, Object> summary() {
        List<Map<String, Object>> partitions = new ArrayList<>();
        List<String> unavailablePods = new ArrayList<>();
        long totalLoadedEmployees = 0;
        int availablePartitions = 0;

        for (int partitionId = 0; partitionId < partition.getPartitionCount(); partitionId++) {
            String podName = partition.podNameFor(partitionId);
            try {
                @SuppressWarnings("unchecked")
                Map<String, Object> podStatus = restClient.get()
                        .uri("http://" + podName + "." + headlessService + ":8080/api/employees/partition")
                        .retrieve().body(Map.class);
                if (podStatus == null) throw new IllegalStateException("Empty status response");
                partitions.add(podStatus);
                Object loaded = podStatus.get("loadedEmployees");
                if (loaded instanceof Number number) totalLoadedEmployees += number.longValue();
                availablePartitions++;
            } catch (RuntimeException ex) {
                unavailablePods.add(podName);
                log.warn("EMPLOYEE_PARTITION_SUMMARY_POD_UNAVAILABLE coordinatorPod={} targetPod={} reason={}",
                        partition.getPodName(), podName, ex.getMessage());
                Map<String, Object> unavailable = new LinkedHashMap<>();
                unavailable.put("podName", podName);
                unavailable.put("partitionId", partitionId);
                unavailable.put("available", false);
                unavailable.put("error", ex.getClass().getSimpleName());
                partitions.add(unavailable);
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalPartitions", partition.getPartitionCount());
        result.put("availablePartitions", availablePartitions);
        result.put("totalLoadedEmployees", totalLoadedEmployees);
        result.put("allPartitionsAvailable", unavailablePods.isEmpty());
        result.put("unavailablePods", unavailablePods);
        result.put("partitions", partitions);
        log.info("EMPLOYEE_PARTITION_SUMMARY coordinatorPod={} totalPartitions={} availablePartitions={} totalLoadedEmployees={}",
                partition.getPodName(), partition.getPartitionCount(), availablePartitions, totalLoadedEmployees);
        return result;
    }

    public record EmployeeLookupResult(EmployeeView employee, String ownerPod,
                                       int partitionId, String source) {}
}
