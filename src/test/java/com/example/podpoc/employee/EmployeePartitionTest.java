package com.example.podpoc.employee;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EmployeePartitionTest {
    @Test
    void assignsEveryEmployeeToExactlyOneOfThreePartitions() {
        var p0 = new EmployeePartition(3, "employee-pod-poc-0", -1);
        var p1 = new EmployeePartition(3, "employee-pod-poc-1", -1);
        var p2 = new EmployeePartition(3, "employee-pod-poc-2", -1);

        assertEquals(0, p0.ownerPartition("EMP000003"));
        assertEquals(1, p1.getPartitionId());
        assertEquals(2, p2.getPartitionId());
        assertEquals(1, p0.ownerPartition("EMP000001"));
        assertEquals(2, p0.ownerPartition("EMP000002"));
        assertThrows(IllegalArgumentException.class, () -> p0.ownerPartition("bad-id"));
    }
}
