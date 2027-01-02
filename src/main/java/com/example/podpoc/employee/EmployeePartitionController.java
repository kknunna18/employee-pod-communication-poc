package com.example.podpoc.employee;

import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/employees")
public class EmployeePartitionController {
    private final EmployeePartitionService service;

    public EmployeePartitionController(EmployeePartitionService service) {
        this.service = service;
    }

    /** Routes the lookup to the pod that owns the GEID. */
    @GetMapping("/lookup/{geid}")
    public EmployeePartitionService.EmployeeLookupResult lookup(@PathVariable String geid) {
        return service.lookup(geid);
    }

    /** Internal owner-only endpoint; called by the routing pod over the headless Service DNS. */
    @GetMapping("/internal/{geid}")
    public EmployeePartitionService.EmployeeLookupResult lookupOwned(@PathVariable String geid) {
        return service.lookupOwned(geid);
    }

    /** Returns the local pod's partition and Caffeine cache statistics. */
    @GetMapping("/partition")
    public Map<String, Object> partitionStatus() {
        return service.status();
    }

    /** Aggregates partition status from every StatefulSet pod using headless Service DNS. */
    @GetMapping("/partition/summary")
    public Map<String, Object> partitionSummary() {
        return service.summary();
    }
}
