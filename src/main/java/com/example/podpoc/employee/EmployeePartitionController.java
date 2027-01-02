package com.example.podpoc.employee;

import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/employees")
public class EmployeePartitionController {
    private final EmployeePartitionService service;
    private final EmployeePartition partition;

    public EmployeePartitionController(EmployeePartitionService service, EmployeePartition partition) {
        this.service = service;
        this.partition = partition;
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

    @GetMapping("/partition")
    public Map<String, Object> partitionStatus() { return service.status(); }
}
