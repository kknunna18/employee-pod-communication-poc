package com.example.podpoc.employee;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/employees")
public class EmployeeController {
    private static final Logger log = LoggerFactory.getLogger(EmployeeController.class);

    private final EmployeeRepository employeeRepository;
    private final String podName;

    public EmployeeController(EmployeeRepository employeeRepository,
                              @Value("${POD_NAME:local}") String podName) {
        this.employeeRepository = employeeRepository;
        this.podName = podName;
    }

    @GetMapping("/count")
    public Map<String, Long> count() {
        long total = employeeRepository.count();
        log.info("EMPLOYEE_API pod={} endpoint=/api/employees/count source=DATABASE totalEmployees={}",
                podName, total);
        return Map.of("totalEmployees", total);
    }

    @GetMapping
    public Page<EmployeeView> findEmployees(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size,
            @RequestParam(required = false) String active) {
        if (page < 0 || size < 1 || size > 500) {
            throw new IllegalArgumentException("page must be >= 0 and size must be between 1 and 500");
        }
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "geid"));
        Page<EmployeeView> result = active == null ? employeeRepository.findAll(pageable)
                : employeeRepository.findByIsActive(active, pageable);
        log.info("EMPLOYEE_API pod={} endpoint=/api/employees source=DATABASE page={} size={} active={} returned={} total={}",
                podName, page, size, active, result.getNumberOfElements(), result.getTotalElements());
        return result;
    }
}
