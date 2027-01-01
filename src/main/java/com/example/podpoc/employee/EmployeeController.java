package com.example.podpoc.employee;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/employees")
public class EmployeeController {
    private final EmployeeRepository employeeRepository;
    public EmployeeController(EmployeeRepository employeeRepository) {
        this.employeeRepository = employeeRepository;
    }
    @GetMapping("/count")
    public Map<String, Long> count() {
        return Map.of("totalEmployees", employeeRepository.count());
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
        return active == null ? employeeRepository.findAll(pageable)
                : employeeRepository.findByIsActive(active, pageable);
    }
}
