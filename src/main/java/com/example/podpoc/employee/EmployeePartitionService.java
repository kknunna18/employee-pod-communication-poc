package com.example.podpoc.employee;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class EmployeePartitionService {
    private final EmployeePartitionRepository repository;
    private final EmployeePartition partition;
    private final RestClient restClient;
    private final String headlessService;
    private final Map<String, EmployeeView> localEmployees = new ConcurrentHashMap<>();
    private volatile long loadDurationMs;

    public EmployeePartitionService(EmployeePartitionRepository repository,
            EmployeePartition partition, RestClient.Builder builder,
            @Value("${employee.partition.headless-service:employee-pod-poc-headless}") String headlessService) {
        this.repository = repository;
        this.partition = partition;
        this.restClient = builder.build();
        this.headlessService = headlessService;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void loadOwnedEmployees() {
        long started = System.nanoTime();
        var rows = repository.loadPartition(partition.getPartitionId(), partition.getPartitionCount());
        rows.forEach(employee -> localEmployees.put(employee.getGeid(), employee));
        loadDurationMs = (System.nanoTime() - started) / 1_000_000;
    }

    public EmployeeView findLocally(String geid) { return localEmployees.get(geid); }

    public EmployeeLookupResult lookup(String geid) {
        int owner = partition.ownerPartition(geid);
        if (owner == partition.getPartitionId()) {
            EmployeeView employee = localEmployees.get(geid);
            return new EmployeeLookupResult(employee, partition.getPodName(),
                    partition.getPartitionId(), "LOCAL_PARTITION");
        }
        String ownerPod = partition.podNameFor(owner);
        EmployeeLookupResult remote = restClient.get()
                .uri("http://" + ownerPod + "." + headlessService + ":8080/api/employees/internal/" + geid)
                .retrieve().body(EmployeeLookupResult.class);
        if (remote == null) throw new IllegalStateException("Owner pod returned an empty response: " + ownerPod);
        return remote;
    }

    public EmployeeLookupResult lookupOwned(String geid) {
        if (!partition.owns(geid)) throw new IllegalArgumentException("This pod does not own " + geid);
        EmployeeView employee = localEmployees.get(geid);
        return new EmployeeLookupResult(employee, partition.getPodName(),
                partition.getPartitionId(), "LOCAL_PARTITION");
    }

    public Map<String, Object> status() {
        return Map.of("podName", partition.getPodName(),
                "partitionId", partition.getPartitionId(),
                "partitionCount", partition.getPartitionCount(),
                "loadedEmployees", localEmployees.size(),
                "databasePartitionCount", repository.countPartition(
                        partition.getPartitionId(), partition.getPartitionCount()),
                "loadDurationMs", loadDurationMs);
    }

    public record EmployeeLookupResult(EmployeeView employee, String ownerPod,
                                       int partitionId, String source) {}
}
