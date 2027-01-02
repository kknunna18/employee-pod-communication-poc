package com.example.podpoc.employee;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface EmployeePartitionRepository extends JpaRepository<EmployeeView, String> {
    @Query(value = """
        select * from employee
        where mod(cast(substring(geid from 4) as bigint), :partitionCount) = :partitionId
        order by geid
        """, nativeQuery = true)
    List<EmployeeView> loadPartition(@Param("partitionId") int partitionId,
                                     @Param("partitionCount") int partitionCount);

    @Query(value = """
        select count(*) from employee
        where mod(cast(substring(geid from 4) as bigint), :partitionCount) = :partitionId
        """, nativeQuery = true)
    long countPartition(@Param("partitionId") int partitionId,
                        @Param("partitionCount") int partitionCount);
}
