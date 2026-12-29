# Kubernetes

Manifestos de exemplo locais para o encurtador de URL. Capítulos 31–36. Isto não é uma implantação de produção.

English: [README.md](README.md)

O exemplo está em [url-shortener/](url-shortener/). Usa Namespace, Services ClusterIP, probes, requests e limits, ConfigMap, referências de Secret com valores vazios, NetworkPolicies e um HPA opcional. Não há Ingress nem LoadBalancer público.

Dentro do Pod o ConfigMap define `APP_BIND_ADDRESS=0.0.0.0` porque o tráfego ClusterIP não chega em loopback. A restrição fica na NetworkPolicy.

## Validação estática

```bash
kubectl kustomize kubernetes/url-shortener/overlays/local
kubectl apply --dry-run=client -k kubernetes/url-shortener/overlays/local
```

Em 2026-12-29 o `kustomize build` passou. O `kubectl apply --dry-run=client` falhou porque a API local recusou a conexão. Isso não é um deploy.

## Implantação só com autorização separada

Não aplique estes manifestos sem autorização explícita para um cluster local efêmero kind ou minikube. Nunca use ingress público nem um kubecontext de produção. A auditoria de 2026-12-29 encontrou o contexto `docker-desktop` e **não** implantou.

## Status

- Manifestos: presentes
- Deploy em cluster: **NOT RUN**
- Build da imagem: **NOT RUN**
