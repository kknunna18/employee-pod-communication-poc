package com.example.podpoc.employee;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class EmployeePartitionService {
    private static final Logger log = LoggerFactory.getLogger(EmployeePartitionService.class);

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
        log.info("EMPLOYEE_PARTITION_LOAD_STARTED pod={} partitionId={} partitionCount={}",
                partition.getPodName(), partition.getPartitionId(), partition.getPartitionCount());
        var rows = repository.loadPartition(partition.getPartitionId(), partition.getPartitionCount());
        rows.forEach(employee -> localEmployees.put(employee.getGeid(), employee));
        loadDurationMs = (System.nanoTime() - started) / 1_000_000;
        log.info("EMPLOYEE_PARTITION_LOAD_COMPLETED pod={} partitionId={} loadedEmployees={} durationMs={}",
                partition.getPodName(), partition.getPartitionId(), localEmployees.size(), loadDurationMs);
    }

    public EmployeeView findLocally(String geid) { return localEmployees.get(geid); }

    public EmployeeLookupResult lookup(String geid) {
        int owner = partition.ownerPartition(geid);
        log.info("EMPLOYEE_LOOKUP_RECEIVED pod={} geid={} requestPartition={} ownerPartition={}",
                partition.getPodName(), geid, partition.getPartitionId(), owner);
        if (owner == partition.getPartitionId()) {
            EmployeeView employee = localEmployees.get(geid);
            log.info("EMPLOYEE_LOOKUP_COMPLETED pod={} geid={} ownerPod={} partitionId={} source=LOCAL_PARTITION found={}",
                    partition.getPodName(), geid, partition.getPodName(), partition.getPartitionId(), employee != null);
            return new EmployeeLookupResult(employee, partition.getPodName(),
                    partition.getPartitionId(), "LOCAL_PARTITION");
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
        EmployeeView employee = localEmployees.get(geid);
        log.info("EMPLOYEE_INTERNAL_LOOKUP pod={} geid={} partitionId={} source=LOCAL_PARTITION found={}",
                partition.getPodName(), geid, partition.getPartitionId(), employee != null);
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
