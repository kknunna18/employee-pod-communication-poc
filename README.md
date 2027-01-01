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
- Deployment: 3 replicas, resource requests/limits, startup/readiness/liveness probes.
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
