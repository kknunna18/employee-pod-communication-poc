# Employee Pod Communication POC

A small Java 21 / Spring Boot application for testing direct pod-to-pod HTTP calls and Kubernetes Service load balancing on OpenShift.

It deploys **three replicas** of the same application.

## Endpoints

- `GET /api/pod-info` — returns the receiving pod's name and IP.
- `GET /api/communication/direct?targetPodIp=<POD_IP>` — makes a second HTTP request directly to the supplied pod IP.
- `GET /api/communication/service` — calls the Kubernetes Service DNS name `employee-pod-poc`; the Service can route to any ready replica.
- `GET /actuator/health` — health endpoint.

## Deploy to the current OpenShift project

Run these commands from the project root in a terminal where `oc` is logged in and the correct project is selected.

### 1. Confirm project and access

```bash
oc whoami
oc project
oc get limits
```

### 2. Create the image stream and binary Docker build

```bash
oc apply -f openshift/imagestream.yaml
oc apply -f openshift/buildconfig.yaml
oc start-build employee-pod-poc --from-dir=. --follow
```

The build uses the included Dockerfile. It compiles the Gradle project and creates a Java 21 runtime image in the project's internal image registry.

### 3. Get the internal registry hostname

```bash
oc get image.config.openshift.io/cluster -o jsonpath='{.status.internalRegistryHostname}'
```

If the command returns an empty value or access is denied, check the OpenShift console's image/build details or ask the sandbox administrator; do not guess the registry hostname.

### 4. Create the Deployment and Service

Set `PROJECT` to the current project name and `IMAGE_REGISTRY` to the registry hostname returned above.

Bash / Git Bash example:

```bash
PROJECT="$(oc project -q)"
IMAGE_REGISTRY="$(oc get image.config.openshift.io/cluster -o jsonpath='{.status.internalRegistryHostname}')"

oc process -f openshift/app-template.yaml   -p PROJECT="$PROJECT"   -p IMAGE_REGISTRY="$IMAGE_REGISTRY" | oc apply -f -
```

PowerShell example:

```powershell
$PROJECT = (oc project -q).Trim()
$IMAGE_REGISTRY = (oc get image.config.openshift.io/cluster -o jsonpath='{.status.internalRegistryHostname}').Trim()

oc process -f openshift/app-template.yaml -p PROJECT=$PROJECT -p IMAGE_REGISTRY=$IMAGE_REGISTRY | oc apply -f -
```

### 5. Wait for all three replicas

```bash
oc rollout status deployment/employee-pod-poc
oc get pods -l app=employee-pod-poc -o wide
oc get svc employee-pod-poc
oc get endpointslices -l kubernetes.io/service-name=employee-pod-poc
```

You should see three Ready pods with different pod IP addresses. The sandbox may enforce resource quotas; if three replicas cannot schedule, inspect `oc describe pod` and project quota/limit information.

## Test communication

Choose two different pod IPs from `oc get pods -o wide`.

### A. Test the pod endpoint locally

```bash
oc exec deployment/employee-pod-poc -- curl -s http://localhost:8080/api/pod-info
```

If the image does not contain `curl`, use the web console's Developer Topology or a temporary curl pod if the sandbox permits it.

### B. Test direct Pod IP communication

Exec into one specific pod:

```bash
oc get pods -l app=employee-pod-poc -o wide
oc exec -it <SOURCE_POD_NAME> -- sh
```

From the source pod, call a different pod's IP:

```bash
curl "http://<TARGET_POD_IP>:8080/api/pod-info"
```

This request targets the specified pod IP directly and bypasses the Service virtual IP/load-balancing path.

You can also test through the application's Java client. From a client reaching the Deployment, call:

```text
GET /api/communication/direct?targetPodIp=<TARGET_POD_IP>
```

Important: this outer request goes through the Service if you call the Service/Route URL. The application instance receiving it then makes a second direct-IP request to the target pod. The first request can land on any replica.

### C. Test Service load balancing

Call:

```text
GET /api/communication/service
```

Repeat the request several times. The `targetResponse.podName` field tells you which pod answered. Service routing is not guaranteed to rotate evenly, and a request may return the same pod more than once.

## Notes

- The `POD_IP` and `POD_NAME` environment variables are populated using the Kubernetes Downward API.
- The direct-IP endpoint is for a controlled POC only. Do not expose it publicly or accept arbitrary target addresses in production.
- Pod IPs can change when pods are recreated. Production cache routing must use service discovery/ownership metadata rather than hardcoded IPs.
- The POC has no authentication. Keep it inside the sandbox project and remove it when testing is complete.
- If NetworkPolicies restrict traffic, allow TCP/8080 between the application pods.
- OpenShift Route is not required for pod-to-pod communication. Use the internal ClusterIP Service or pod IP from inside the cluster.
