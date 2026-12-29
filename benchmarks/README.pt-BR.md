# Benchmarks

Scripts locais reproduzíveis para algumas misturas sintéticas. Resultados não são afirmações de throughput nem SLO de produção.

English: [README.md](README.md)

## Travas de segurança

- O alvo precisa ser `http://127.0.0.1:<porta>` ou `http://localhost:<porta>`.
- Tetos padrão: 20 req/s, 15 s de medição, 3 s de aquecimento, 2 s de resfriamento, concorrência 4.
- A execução só começa com `BENCHMARK_OWNER_APPROVED=yes`. A auditoria de 2026-12-29 **não** definiu essa variável.

## Status

- Scripts: presentes
- Medições em 2026-12-29: **NOT RUN**
