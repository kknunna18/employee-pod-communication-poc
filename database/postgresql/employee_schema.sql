-- Run before employee_seed_350k.sql.
CREATE TABLE IF NOT EXISTS employee (
    geid varchar(32) PRIMARY KEY,
    soeid varchar(32),
    first_name varchar(100),
    middle_name varchar(100),
    last_name varchar(100),
    lvid varchar(32),
    lv_name varchar(150),
    country_name varchar(100),
    employee_type varchar(40),
    country_code varchar(8),
    cluster_code varchar(80),
    is_emt varchar(5),
    internal_app_role_ids jsonb NOT NULL DEFAULT '[]'::jsonb,
    is_active varchar(5),
    mgr_geid varchar(32),
    goc_id varchar(32),
    goc_name varchar(150),
    is_mixed_goc varchar(5),
    job_code varchar(80)
);
CREATE INDEX IF NOT EXISTS idx_employee_active_geid ON employee (is_active, geid);
CREATE INDEX IF NOT EXISTS idx_employee_country_code ON employee (country_code);
CREATE INDEX IF NOT EXISTS idx_employee_cluster_code ON employee (cluster_code);
CREATE INDEX IF NOT EXISTS idx_employee_mgr_geid ON employee (mgr_geid);
CREATE INDEX IF NOT EXISTS idx_employee_goc_id ON employee (goc_id);
