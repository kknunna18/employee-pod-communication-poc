package com.example.podpoc.employee;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmployeeRepository extends JpaRepository<EmployeeView, String> {
    Page<EmployeeView> findByIsActive(String isActive, Pageable pageable);
}
