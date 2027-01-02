package com.example.podpoc.employee;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Stable partition assignment based on the numeric suffix of GEID.
 * EMP000001 belongs to partition 1, EMP000002 to partition 2, EMP000003 to partition 0.
 */
@Component
public class EmployeePartition {
    private final int partitionCount;
    private final int partitionId;
    private final String podName;

    public EmployeePartition(
            @Value("${employee.partition.count:3}") int partitionCount,
            @Value("${POD_NAME:local}") String podName,
            @Value("${employee.partition.id:-1}") int configuredPartitionId) {
        if (partitionCount < 1) throw new IllegalArgumentException("partition count must be positive");
        this.partitionCount = partitionCount;
        this.podName = podName;
        int ordinal = configuredPartitionId >= 0 ? configuredPartitionId : parseOrdinal(podName);
        this.partitionId = Math.floorMod(ordinal, partitionCount);
    }

    private int parseOrdinal(String name) {
        if (name != null) {
            int separator = name.lastIndexOf('-');
            if (separator >= 0 && separator < name.length() - 1) {
                try { return Integer.parseInt(name.substring(separator + 1)); }
                catch (NumberFormatException ignored) { }
            }
        }
        // Local development defaults to partition zero. In OpenShift StatefulSet
        // pods have stable ordinals (employee-pod-poc-0, -1, -2).
        return 0;
    }

    public int ownerPartition(String geid) {
        if (geid == null || !geid.matches("EMP\\d+")) {
            throw new IllegalArgumentException("GEID must use EMP followed by digits");
        }
        long sequence = Long.parseLong(geid.substring(3));
        return (int) Math.floorMod(sequence, partitionCount);
    }

    public boolean owns(String geid) { return ownerPartition(geid) == partitionId; }
    public int getPartitionCount() { return partitionCount; }
    public int getPartitionId() { return partitionId; }
    public String getPodName() { return podName; }
    public String podNameFor(int ownerId) { return "employee-pod-poc-" + ownerId; }
}
