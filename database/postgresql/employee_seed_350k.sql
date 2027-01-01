-- Exactly 350,000 deterministic synthetic employee rows.
-- Re-runnable: IDs EMP000001..EMP350000 are upserted.
INSERT INTO employee (
 geid, soeid, first_name, middle_name, last_name, lvid, lv_name,
 country_name, employee_type, country_code, cluster_code, is_emt,
 internal_app_role_ids, is_active, mgr_geid, goc_id, goc_name,
 is_mixed_goc, job_code
)
SELECT
 'EMP' || lpad(n::text, 6, '0'),
 'SOE' || lpad(n::text, 6, '0'),
 (ARRAY['Aarav','Ananya','Arjun','Diya','Ishaan','Kavya','Liam','Mia','Noah','Olivia','Ravi','Sara'])[((n-1)%12)+1],
 (ARRAY['K','R','D','M','S','A','P','V'])[((n-1)%8)+1],
 (ARRAY['Sharma','Reddy','Patel','Smith','Brown','Garcia','Kumar','Jones','Wilson','Taylor'])[((n-1)%10)+1],
 'LV' || lpad(((n-1)%24+1)::text,3,'0'),
 (ARRAY['Hyderabad','Bengaluru','Chennai','Pune','Mumbai','Delhi','London','New York','Toronto','Singapore','Dublin','Sydney'])[((n-1)%12)+1],
 CASE (n-1)%6 WHEN 0 THEN 'India' WHEN 1 THEN 'United States' WHEN 2 THEN 'United Kingdom' WHEN 3 THEN 'Canada' WHEN 4 THEN 'Singapore' ELSE 'Australia' END,
 CASE WHEN n%10<7 THEN 'FULL_TIME' WHEN n%10<9 THEN 'CONTRACT' ELSE 'PART_TIME' END,
 CASE (n-1)%6 WHEN 0 THEN 'IN' WHEN 1 THEN 'US' WHEN 2 THEN 'GB' WHEN 3 THEN 'CA' WHEN 4 THEN 'SG' ELSE 'AU' END,
 'CLUSTER_' || lpad(((n-1)%8+1)::text,2,'0'),
 CASE WHEN n%7=0 THEN 'Y' ELSE 'N' END,
 CASE WHEN n%5=0 THEN jsonb_build_array('ROLE_EMPLOYEE','ROLE_MANAGER')
      WHEN n%11=0 THEN jsonb_build_array('ROLE_EMPLOYEE','ROLE_ADMIN')
      ELSE jsonb_build_array('ROLE_EMPLOYEE') END,
 CASE WHEN n%13=0 THEN 'N' ELSE 'Y' END,
 'EMP' || lpad(greatest(1,((n-1)/25)*25+1)::text,6,'0'),
 'GOC' || lpad(((n-1)%20+1)::text,3,'0'),
 (ARRAY['Technology','Finance','Human Resources','Operations','Engineering'])[((n-1)%5)+1],
 CASE WHEN n%9=0 THEN 'Y' ELSE 'N' END,
 (ARRAY['JAVA_DEVELOPER','SENIOR_JAVA_DEVELOPER','QA_ENGINEER','DEVOPS_ENGINEER','BUSINESS_ANALYST','DATA_ENGINEER','PROJECT_MANAGER','SUPPORT_ENGINEER'])[((n-1)%8)+1]
FROM generate_series(1,350000) AS n
ON CONFLICT (geid) DO UPDATE SET
 soeid=EXCLUDED.soeid, first_name=EXCLUDED.first_name, middle_name=EXCLUDED.middle_name,
 last_name=EXCLUDED.last_name, lvid=EXCLUDED.lvid, lv_name=EXCLUDED.lv_name,
 country_name=EXCLUDED.country_name, employee_type=EXCLUDED.employee_type,
 country_code=EXCLUDED.country_code, cluster_code=EXCLUDED.cluster_code,
 is_emt=EXCLUDED.is_emt, internal_app_role_ids=EXCLUDED.internal_app_role_ids,
 is_active=EXCLUDED.is_active, mgr_geid=EXCLUDED.mgr_geid, goc_id=EXCLUDED.goc_id,
 goc_name=EXCLUDED.goc_name, is_mixed_goc=EXCLUDED.is_mixed_goc, job_code=EXCLUDED.job_code;
ANALYZE employee;
SELECT count(*) AS generated_employee_count
FROM employee WHERE geid BETWEEN 'EMP000001' AND 'EMP350000';
