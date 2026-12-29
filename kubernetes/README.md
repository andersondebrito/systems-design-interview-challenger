# Kubernetes

Local example manifests for the URL shortener. Chapters 31–36. This is not a production deployment.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

The example lives under [url-shortener/](url-shortener/). It uses a Namespace, ClusterIP Services, probes, resource requests and limits, a ConfigMap, Secret references with empty values, NetworkPolicies, and an optional HPA. There is no Ingress and no public LoadBalancer.

## Why the Pod bind address is not loopback

The Java process still defaults to `127.0.0.1` on a laptop. Inside a Pod, ClusterIP traffic does not arrive on loopback, so the ConfigMap sets `APP_BIND_ADDRESS=0.0.0.0`. NetworkPolicy is the restriction. Do not add Ingress.

## Static validation

```bash
kustomize build kubernetes/url-shortener/overlays/local
kubectl apply --dry-run=client -k kubernetes/url-shortener/overlays/local
```

On 2026-12-29, `kustomize build` succeeded and a local schema check found 13 documents, ClusterIP services, empty Secret values, and no Ingress. `kubectl apply --dry-run=client` **FAIL**ed because the `docker-desktop` API at `127.0.0.1:6443` refused the connection. That dry-run is **NOT RUN** as a successful validation. None of this proves a cluster deploy.

## Deploy only with separate authorization

Do not apply these manifests unless the owner separately authorizes an ephemeral local kind or minikube cluster. Never use a public ingress or a production kubecontext. The 2026-12-29 audit found kubecontext `docker-desktop` and did **not** deploy.

HPA needs metrics-server. NetworkPolicy needs a CNI that enforces it.

The application image `url-shortener:local` was **NOT RUN** in this audit. Build it first if a later authorized drill happens:

```bash
./mvnw -f case-studies/url-shortener/pom.xml -B package
docker build -t url-shortener:local case-studies/url-shortener
```

Fill `secret.example.yaml` locally. Do not commit real values. The committed Secret data fields are empty.

## Failure and cleanup

If a later authorized apply fails:

```bash
kubectl -n url-shortener get pods,svc,networkpolicy
kubectl -n url-shortener describe pod -l app=url-shortener
kubectl delete namespace url-shortener
```

Liveness points at process liveness, not PostgreSQL. Readiness includes the database. Redis can fail while redirects still fall back to PostgreSQL.

## Status

- Manifests: present
- Static validation: recorded in [docs/evidence/verification-matrix.md](../docs/evidence/verification-matrix.md)
- Cluster deploy: **NOT RUN**
- Image build: **NOT RUN**
