package com.example.podpoc.employee;

import org.springframework.web.bind.annotation.*;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/employees")
public class EmployeeBenchmarkController {
    private final EmployeeRepository employeeRepository;
    private final EmployeePartitionService partitionService;

    public EmployeeBenchmarkController(EmployeeRepository employeeRepository,
                                       EmployeePartitionService partitionService) {
        this.employeeRepository = employeeRepository;
        this.partitionService = partitionService;
    }

    /** Compares a direct PostgreSQL primary-key read with owner-routed partition lookup. */
    @GetMapping("/benchmark/{geid}")
    public Map<String, Object> benchmark(@PathVariable String geid) {
        long dbStarted = System.nanoTime();
        var databaseEmployee = employeeRepository.findById(geid).orElse(null);
        long databaseMs = (System.nanoTime() - dbStarted) / 1_000_000;

        long partitionStarted = System.nanoTime();
        var partitionResult = partitionService.lookup(geid);
        long partitionMs = (System.nanoTime() - partitionStarted) / 1_000_000;

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("geid", geid);
        result.put("databaseFound", databaseEmployee != null);
        result.put("databaseReadMs", databaseMs);
        result.put("partitionFound", partitionResult.employee() != null);
        result.put("partitionLookupMs", partitionMs);
        result.put("ownerPod", partitionResult.ownerPod());
        result.put("ownerPartitionId", partitionResult.partitionId());
        result.put("partitionSource", partitionResult.source());
        result.put("note", "Single-request timings are diagnostic only; run repeated trials and compare p50/p95 before drawing performance conclusions.");
        return result;
    }
}
