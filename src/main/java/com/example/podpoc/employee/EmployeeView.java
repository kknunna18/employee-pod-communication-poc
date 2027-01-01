package com.example.podpoc.employee;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import com.fasterxml.jackson.annotation.JsonAutoDetect;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.util.List;

/** Employee projection based on the fields supplied for this POC. */
@Entity
@Table(name = "employee")
@JsonAutoDetect(fieldVisibility = JsonAutoDetect.Visibility.ANY)
public class EmployeeView {
    @Id @Column(name = "geid", nullable = false, length = 32)
    private String geid;
    @Column(name = "soeid", length = 32) private String soeid;
    @Column(name = "first_name", length = 100) private String firstName;
    @Column(name = "middle_name", length = 100) private String middleName;
    @Column(name = "last_name", length = 100) private String lastName;
    @Column(name = "lvid", length = 32) private String lvid;
    @Column(name = "lv_name", length = 150) private String lvName;
    @Column(name = "country_name", length = 100) private String countryName;
    @Column(name = "employee_type", length = 40) private String employeeType;
    @Column(name = "country_code", length = 8) private String countryCode;
    @Column(name = "cluster_code", length = 80) private String clusterCode;
    @Column(name = "is_emt", length = 5) private String isEmt;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "internal_app_role_ids", columnDefinition = "jsonb")
    private List<String> internalAppRoleIds;
    @Column(name = "is_active", length = 5) private String isActive;
    @Column(name = "mgr_geid", length = 32) private String mgrGeid;
    @Column(name = "goc_id", length = 32) private String gocId;
    @Column(name = "goc_name", length = 150) private String gocName;
    @Column(name = "is_mixed_goc", length = 5) private String isMixedGoc;
    @Column(name = "job_code", length = 80) private String jobCode;

    protected EmployeeView() {}
    public String getGeid() { return geid; }
    public String getSoeid() { return soeid; }
    public String getFirstName() { return firstName; }
    public String getMiddleName() { return middleName; }
    public String getLastName() { return lastName; }
    public String getLvid() { return lvid; }
    public String getLvName() { return lvName; }
    public String getCountryName() { return countryName; }
    public String getEmployeeType() { return employeeType; }
    public String getCountryCode() { return countryCode; }
    public String getClusterCode() { return clusterCode; }
    public String getIsEmt() { return isEmt; }
    public List<String> getInternalAppRoleIds() { return internalAppRoleIds; }
    public String getIsActive() { return isActive; }
    public String getMgrGeid() { return mgrGeid; }
    public String getGocId() { return gocId; }
    public String getGocName() { return gocName; }
    public String getIsMixedGoc() { return isMixedGoc; }
    public String getJobCode() { return jobCode; }
}
