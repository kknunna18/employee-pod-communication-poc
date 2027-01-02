# Employee Pod Communication POC

Spring Boot 3.5 / Java 21 application to demonstrate direct Pod-IP HTTP communication and Kubernetes Service routing on Red Hat OpenShift.

## REST API
- `GET /api/pod-info` — current pod name and IP.
- `GET /api/communication/direct?targetPodIp=<POD_IP>` — the replica receiving the request calls the specified Pod IP and returns source and target identities.
- `GET /api/communication/service` — calls the internal ClusterIP Service DNS; the Service selects an eligible ready endpoint.
- `GET /actuator/health` — health endpoint.
- `GET /swagger-ui/index.html` — Swagger UI.
- `GET /v3/api-docs` — OpenAPI JSON.

## OpenShift resources
- StatefulSet: 3 replicas with stable pod ordinals for deterministic partition ownership.
- ClusterIP Service: stable internal DNS.
- HTTPS Route: edge TLS termination.
- ConfigMap: non-secret settings.
- Existing ImageStream and BuildConfig build the image.

## Deploy
The image reference is configured for the existing Developer Sandbox namespace `kumar-nunna06-dev`.

```cmd
oc project kumar-nunna06-dev
oc apply -f openshift/configmap.yaml
oc apply -f openshift/service.yaml
oc apply -f openshift/deployment.yaml
oc apply -f openshift/route.yaml
oc rollout status deployment/employee-pod-poc
oc get pods -l app=employee-pod-poc -o wide
oc get svc employee-pod-poc
oc get route employee-pod-poc
```

## Swagger / Postman
Get the hostname using `oc get route employee-pod-poc`.

- `https://<route-host>/api/pod-info`
- `https://<route-host>/api/communication/service`
- Swagger: `https://<route-host>/swagger-ui/index.html`

Direct call:
`https://<route-host>/api/communication/direct?targetPodIp=<TARGET_POD_IP>`

The external request first reaches any replica selected by the Route/Service; that replica then calls the target IP directly. To guarantee the source replica, use `oc port-forward pod/<SOURCE_POD_NAME> 18080:8080`, then call `http://localhost:18080/api/communication/direct?targetPodIp=<TARGET_POD_IP>`.

Service routing does not guarantee round-robin alternation.

## Security
This is an unauthenticated POC. Keep it in a non-production project. Do not expose the direct-IP diagnostic endpoint in production without authentication, authorization, network restrictions, timeouts, and a strict target allow-list. Arbitrary internal destinations create an SSRF risk.

Pod IPs are ephemeral. Do not persist them as cache ownership identifiers; use service discovery and explicit partition ownership metadata.

## PostgreSQL employee dataset

The employee model follows the fields visible in the supplied EmployeeView screenshot. The mock data is synthetic and contains 350,000 deterministic records.

### Create the database

```sql
CREATE DATABASE employee_db;
```

### Create the table and indexes

Run from the repository root:

```cmd
psql -U postgres -d employee_db -f database/postgresql/employee_schema.sql
```

### Insert 350,000 mock employees

```cmd
psql -U postgres -d employee_db -f database/postgresql/employee_seed_350k.sql
```

The seed uses PostgreSQL `generate_series`; no CSV or Java data generator is required. It is repeatable for generated IDs EMP000001 through EMP350000 (upserts those IDs).

### Configure Spring Boot

Set these environment variables before starting the application:

```cmd
set DB_URL=jdbc:postgresql://localhost:5432/employee_db
set DB_USERNAME=postgres
set DB_PASSWORD=your_password
```

The application uses Hibernate schema validation. Execute the schema SQL first; Hibernate will not create or alter the table.

### Verify

```sql
SELECT count(*) FROM employee;
SELECT country_code, count(*) FROM employee GROUP BY country_code ORDER BY country_code;
SELECT is_active, count(*) FROM employee GROUP BY is_active;
```

REST endpoints:
- `GET /api/employees/count`
- `GET /api/employees?page=0&size=100`
- `GET /api/employees?page=0&size=100&active=Y`

The list endpoint limits each page to 500 rows. Partition ownership, local partition loading, and distributed evaluation are the next implementation stage; this change adds the database-backed employee model and dataset only.

## Three-pod employee partitioning

The partitioning stage uses a StatefulSet so each pod has a stable ordinal and DNS identity:
- `employee-pod-poc-0` owns partition 0.
- `employee-pod-poc-1` owns partition 1.
- `employee-pod-poc-2` owns partition 2.

Ownership is deterministic from the numeric GEID suffix: `partitionId = numericGeid % 3`. For example, EMP000001 belongs to pod 1, EMP000002 to pod 2, and EMP000003 to pod 0. No ownership table or schema change is required.

Each pod loads only its assigned rows into a local cache after the application is ready. A lookup is served locally by the owner or forwarded to the owner pod using the headless Service DNS. The regular ClusterIP Service remains the client entry point.

### APIs

- `GET /api/employees/partition` — current pod's partition status, database partition count, load duration, and Caffeine cache statistics.
- `GET /api/employees/partition/summary` — queries all three StatefulSet pods through headless Service DNS and aggregates their status. Unreachable pods are listed under `unavailablePods`; their employee count is not treated as zero.
- `GET /api/employees/benchmark/{geid}` — diagnostic comparison of a PostgreSQL primary-key read and owner-routed partition lookup.
- `GET /api/employees/lookup/{geid}` — locate the owning pod and return the employee from its local partition.
- `GET /api/employees/internal/{geid}` — owner-only internal lookup used for pod-to-pod forwarding.

### Caffeine cache configuration

Each pod has its own Caffeine cache. It only stores employees assigned to that pod's partition; this is not a shared/distributed cache. The default maximum is 150,000 entries per pod, configurable with:

```bash
EMPLOYEE_CACHE_MAXIMUM_SIZE=150000
```

The cache records hits, misses, hit rate, and evictions. No time-based expiry is configured because the POC preloads the complete partition at startup and should retain those entries for the lifetime of the pod. A restart reloads the partition from PostgreSQL. Changes made directly in PostgreSQL are not automatically reflected in an already-running pod cache; a refresh/invalidation strategy is a separate enhancement.

### Example requests

```bash
curl http://localhost:8080/api/employees/partition
curl http://localhost:8080/api/employees/partition/summary
curl http://localhost:8080/api/employees/lookup/EMP000001
curl http://localhost:8080/api/employees/lookup/EMP000002
curl http://localhost:8080/api/employees/lookup/EMP000003
```

For 350,000 GEIDs with numeric suffixes 1 through 350,000, the expected partition counts are 116,666 for partition 0 and 116,667 each for partitions 1 and 2. Actual counts are reported by the API based on the current database.

### OpenShift deployment

The manifests deploy a three-replica StatefulSet. Before applying them, ensure `openshift/configmap.yaml` contains a PostgreSQL URL reachable from the OpenShift cluster. Do not use localhost unless PostgreSQL is running in the same pod. The database and employee table must already exist and contain the dataset.

```bash
oc project kumar-nunna06-dev
oc apply -f openshift/imagestream.yaml
oc apply -f openshift/buildconfig.yaml
oc start-build employee-pod-poc --from-dir=. --follow
oc apply -f openshift/configmap.yaml
oc apply -f openshift/headless-service.yaml
oc apply -f openshift/service.yaml
oc apply -f openshift/deployment.yaml
oc apply -f openshift/route.yaml
oc rollout status statefulset/employee-pod-poc
```

Create the database Secret without committing credentials to Git:

```bash
oc create secret generic employee-pod-poc-db --from-literal=DB_USERNAME=<your-db-username> --from-literal=DB_PASSWORD=<your-db-password>
```

If the Secret already exists, update it through your approved secret-management process rather than recreating it. Restart the StatefulSet after changing ConfigMap or Secret values so the new environment values are loaded:

```bash
oc rollout restart statefulset/employee-pod-poc
oc rollout status statefulset/employee-pod-poc
```

This remains a POC. Each pod independently loads its deterministic partition from PostgreSQL at startup. It does not dynamically rebalance partitions or automatically refresh cached employee data. It requires the three StatefulSet replicas and reachable headless-Service DNS for cross-pod lookups.
