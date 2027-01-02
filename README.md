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

Each pod loads only its assigned rows into an in-memory map after the application is ready. A lookup is served locally by the owner or forwarded to the owner pod using the headless Service DNS. The regular ClusterIP Service remains the client entry point.

### New APIs
- `GET /api/employees/partition` — current pod, partition ID, local row count, DB partition count, and load duration.
- `GET /api/employees/benchmark/{geid}` — diagnostic comparison of a PostgreSQL primary-key read and owner-routed partition lookup.
- `GET /api/employees/lookup/{geid}` — locate the owning pod and return the employee from its local partition.
- `GET /api/employees/internal/{geid}` — owner-only internal lookup used for pod-to-pod forwarding.

### OpenShift deployment

The manifests below deploy a three-replica StatefulSet. Before applying them, edit `openshift/configmap.yaml` and replace `REPLACE_WITH_POSTGRES_HOST` in `DB_URL` with the real PostgreSQL hostname or IP reachable from the OpenShift cluster. Do not use `localhost` unless PostgreSQL is running in the same pod. The database and employee table must already exist and contain the dataset.

Build and publish the image from this branch:
```bash
oc project kumar-nunna06-dev
oc apply -f openshift/imagestream.yaml
oc apply -f openshift/buildconfig.yaml
oc start-build employee-pod-poc --from-dir=. --follow
```

Create or update the database Secret (do not commit credentials to Git). If it already exists, use `oc set data secret/employee-pod-poc-db DB_USERNAME=... DB_PASSWORD=...` or update it through your approved secret-management process:
```bash
oc create secret generic employee-pod-poc-db --from-literal=DB_USERNAME=<your-db-username> --from-literal=DB_PASSWORD=<your-db-password>
```

Apply the resources in this order:
```bash
oc apply -f openshift/configmap.yaml
oc apply -f openshift/headless-service.yaml
oc apply -f openshift/service.yaml
oc apply -f openshift/deployment.yaml
oc apply -f openshift/route.yaml
oc rollout status statefulset/employee-pod-poc
oc get pods -l app=employee-pod-poc -o wide
oc get svc employee-pod-poc employee-pod-poc-headless
oc get route employee-pod-poc
```

The StatefulSet requires `DB_URL` from the ConfigMap and `DB_USERNAME`/`DB_PASSWORD` from the Secret. All three are injected as container environment variables. Changing ConfigMap or Secret values does not update existing process environments; restart the StatefulSet after changing them:
```bash
oc rollout restart statefulset/employee-pod-poc
oc rollout status statefulset/employee-pod-poc
```

For an existing Secret, do not run the `oc create secret` command again unchanged; it will report that the Secret already exists.

### Local verification
```cmd
curl http://localhost:8080/api/employees/partition
curl http://localhost:8080/api/employees/lookup/EMP000001
curl http://localhost:8080/api/employees/lookup/EMP000002
curl http://localhost:8080/api/employees/lookup/EMP000003
```

This is a POC implementation. Each pod independently loads its deterministic partition from PostgreSQL at startup. It is not a replicated cache, does not dynamically rebalance partitions, and requires the three StatefulSet replicas plus reachable headless-Service DNS for cross-pod lookups.
