# Systems Design Interview Challenger

Companheiro de código do livro **Systems Design Interview Challenger**, de Anderson de Brito Oliveira.

English: [README.md](README.md)

Este repositório é um portfólio local de estudo com sistemas executáveis. Não é uma implantação de produção e não é uma cópia do livro. O código-fonte original está sob a Apache License 2.0. O release público ainda depende da visibilidade e dos gates restantes.

## Problema

Respostas de entrevista frequentemente param no diagrama. Este companheiro mantém as mesmas perguntas de projeto ligadas a serviços de exemplo originais que podem ser construídos, testados e quebrados em um laptop. Cada módulo implementado registra o que armazena, o que recusa e qual falha foi realmente exercitada.

## Livro versus código

| Artefato | O que é | Licença / distribuição |
| --- | --- | --- |
| Livro, capa e manuscrito não publicado | Material instrucional protegido por direito autoral | Não é open source. Não copie capítulos, figuras, questionários, gabaritos, arquivos Kindle ou arte da capa para este repositório. |
| Este repositório | Aplicações de exemplo, laboratórios e notas de engenharia originais | Apache License 2.0, somente código-fonte. Veja [LICENSE](LICENSE) e [docs/license-decision.md](docs/license-decision.md). |

URL do produto na Amazon: `UNRESOLVED` — placeholder até o autor fornecer um anúncio publicado. Não invente links de compra, ISBN, resenhas, rankings, contagem de usuários, endossos ou badges.

A arte da capa foi omitida. Mostre uma capa somente se o autor fornecer arte aprovada e permissão de uso público.

A exclusividade KDP Select, quando se aplicar ao livro, não muda por causa deste companheiro. Uma licença de código não se aplica à arte ou ao texto do livro.

## Palavras de status

| Palavra | Significado |
| --- | --- |
| planned | Pasta ou módulo ainda não implementado |
| unit-tested | `./mvnw -f <module>/pom.xml -B verify` passou localmente |
| integration-tested | `./mvnw -f <module>/pom.xml -B verify -Pintegration` passou localmente com Testcontainers |
| blocked | Um gate obrigatório de release ou operação falhou ou não foi executado |

A existência de um arquivo de teste, workflow ou pasta não significa teste aprovado. O GitHub Actions externo permanece **NOT RUN**.

## Módulos implementados

Os resultados locais de unidade e integração abaixo foram reexecutados em 2026-12-29. Detalhes: [docs/evidence/verification-matrix.md](docs/evidence/verification-matrix.md).

| Módulo | Caminho | Status | Evidência |
| --- | --- | --- | --- |
| Encurtador de URL | [case-studies/url-shortener](case-studies/url-shortener/README.pt-BR.md) | integration-tested, 27 unidade / 7 IT | [matriz de verificação](docs/evidence/verification-matrix.md) |
| Limitador de taxa | [case-studies/distributed-rate-limiter](case-studies/distributed-rate-limiter/README.pt-BR.md) | integration-tested, 12 / 6 | [matriz de verificação](docs/evidence/verification-matrix.md) |
| Reservas de horário | [case-studies/appointment-reservations](case-studies/appointment-reservations/README.pt-BR.md) | integration-tested, 10 / 7 | [matriz de verificação](docs/evidence/verification-matrix.md) |
| Plataforma de notificações | [case-studies/notification-platform](case-studies/notification-platform/README.pt-BR.md) | integration-tested, 10 / 7 | [matriz de verificação](docs/evidence/verification-matrix.md) |
| Agendador de jobs | [case-studies/distributed-job-scheduler](case-studies/distributed-job-scheduler/README.pt-BR.md) | integration-tested, 11 / 7 | [matriz de verificação](docs/evidence/verification-matrix.md) |
| Mensagens privadas | [case-studies/private-messaging](case-studies/private-messaging/README.pt-BR.md) | integration-tested, 9 / 8 | [matriz de verificação](docs/evidence/verification-matrix.md) |
| Feed de atividade social | [case-studies/social-activity-feed](case-studies/social-activity-feed/README.pt-BR.md) | integration-tested, 9 / 10 | [matriz de verificação](docs/evidence/verification-matrix.md) |
| Busca de produtos | [case-studies/product-search](case-studies/product-search/README.pt-BR.md) | integration-tested, 9 / 7 | [matriz de verificação](docs/evidence/verification-matrix.md) |
| Entrega de vídeo | [case-studies/video-delivery](case-studies/video-delivery/README.pt-BR.md) | integration-tested, 9 / 5 | [matriz de verificação](docs/evidence/verification-matrix.md) |
| Checkout de e-commerce | [case-studies/ecommerce-checkout](case-studies/ecommerce-checkout/README.pt-BR.md) | integration-tested, 10 / 9 | [matriz de verificação](docs/evidence/verification-matrix.md) |
| Orquestração de pagamentos | [case-studies/payment-orchestration](case-studies/payment-orchestration/README.pt-BR.md) | integration-tested, 10 / 8 | [matriz de verificação](docs/evidence/verification-matrix.md) |
| Livro-razão financeiro | [case-studies/financial-ledger](case-studies/financial-ledger/README.pt-BR.md) | integration-tested, 6 / 9 | [matriz de verificação](docs/evidence/verification-matrix.md) |
| Recrutamento multi-inquilino | [case-studies/multi-tenant-recruitment](case-studies/multi-tenant-recruitment/README.pt-BR.md) | integration-tested, 6 / 9 | [matriz de verificação](docs/evidence/verification-matrix.md) |
| Despacho de corridas | [case-studies/ride-dispatch](case-studies/ride-dispatch/README.pt-BR.md) | integration-tested, 10 / 6 | [matriz de verificação](docs/evidence/verification-matrix.md) |
| Ingestão de eventos | [case-studies/event-ingestion-analytics](case-studies/event-ingestion-analytics/README.pt-BR.md) | integration-tested, 11 / 11 | [matriz de verificação](docs/evidence/verification-matrix.md) |
| Bancos vetoriais | [artificial-intelligence/vector-databases](artificial-intelligence/vector-databases/README.pt-BR.md) | integration-tested, 9 / 8 | [matriz de verificação](docs/evidence/verification-matrix.md) |
| RAG | [artificial-intelligence/rag](artificial-intelligence/rag/README.pt-BR.md) | integration-tested, 11 / 9 | [matriz de verificação](docs/evidence/verification-matrix.md) |
| Agente MCP | [artificial-intelligence/mcp](artificial-intelligence/mcp/README.pt-BR.md) | integration-tested, 15 / 6 | [matriz de verificação](docs/evidence/verification-matrix.md) |
| Laboratórios legados L01–L14 | [labs/legacy](labs/legacy/README.md) | script local PASS, 17 Java / 8 SQLite / 6 Python | [auditoria 2026-12-29](docs/evidence/2026-12-29-repository-audit.md) |
| Demais estudos de caso | planned: ainda sem diretório | planned | [case-studies/README.md](case-studies/README.md) |
| Receita Spring em quarentena | [labs/legacy/examples/spring-recipe](labs/legacy/examples/spring-recipe/QUARANTINE.md) | blocked / NOT RUN | Não iniciar |
| Licença do código | [LICENSE](LICENSE) | Apache License 2.0, somente código-fonte | Livro e capa ficam fora desta licença |
| CI externo | `.github/workflows/` | blocked / NOT RUN | Os workflows existem; o CI remoto não rodou |
| Scanners de dependência e segredo | — | blocked / NOT RUN | Ferramentas ausentes |
| Build de imagens Docker | Dockerfiles dos módulos | blocked / NOT RUN | |
| Deploy Kubernetes | [kubernetes/](kubernetes/README.pt-BR.md) | blocked | Kustomize PASS; dry-run kubectl FAIL; deploy NOT RUN |
| Benchmarks medidos | [benchmarks/](benchmarks/README.pt-BR.md) | blocked / NOT RUN | Scripts existem; nenhuma medição aprovada |

Resumos de portfólio: [docs/portfolio/](docs/portfolio/README.pt-BR.md).

## Mapeamento de capítulos e labs

Os intervalos são uma correlação de estudo. Não copiam o texto dos capítulos. O plano semanal está em [docs/study-roadmap/](docs/study-roadmap/).

| Pasta | Intervalo | Status do código |
| --- | --- | --- |
| [fundamentals/](fundamentals/) | 1–7 | Somente índice. L01 legado existe. Reservas e mensagens privadas estão ligadas |
| [distributed-systems/](distributed-systems/) | 8–13 | Somente índice. L04, L05 e L08 existem. Limitador, agendador, feed social e despacho estão ligados |
| [design-patterns/](design-patterns/) | 56–62 | Somente índice |
| [java/](java/) | 26–30 | Somente índice. L07 e L08 existem. Testes de concorrência dos módulos implementados estão ligados |
| [spring-boot/](spring-boot/) | 1–7, 31–36, 56–62 | Somente índice. Módulos Spring Boot implementados estão ligados |
| [databases/](databases/) | 14–19 | Somente índice. L09–L11 existem em SQLite. Schemas implementados estão ligados |
| [microservices/](microservices/) | 8–13, 31–36 | Somente índice |
| [kafka/](kafka/) | 20–25 | Somente índice. L09, L10 e L12 existem como modelos locais. Módulos com outbox estão ligados |
| [redis/](redis/) | 14–19 | Somente índice. Limitador, feed social e despacho usam Redis |
| [opensearch/](opensearch/) | 14–19, 56–62 | Somente índice. A busca de produtos usa uma projeção OpenSearch real |
| [docker/](docker/) | 31–36 | Guia Compose local. Build de imagens NOT RUN |
| [kubernetes/](kubernetes/) | 31–36 | Manifestos do encurtador. Deploy NOT RUN |
| [artificial-intelligence/vector-databases/](artificial-intelligence/vector-databases/) | 59, 18, 33 | integration-tested |
| [artificial-intelligence/rag/](artificial-intelligence/rag/) | 60, 59, 33 | integration-tested |
| [artificial-intelligence/mcp/](artificial-intelligence/mcp/) | 61, 33, 35 | integration-tested |
| [case-studies/](case-studies/) | 37–51 | 15 estudos integration-tested; demais casos planned |
| [labs/](labs/) | 1–62, por lab | L01–L14 legados implementados |
| [benchmarks/](benchmarks/) | — | Scripts presentes. Medições NOT RUN |

## Início rápido

Trabalhe localmente. Não exponha serviços publicamente.

### Obrigatório

- JDK 21. O build padrão exige `[21,22)`.
- O Maven Wrapper deste repositório (`./mvnw`), que baixa o Apache Maven 3.10.3.
- Git, se você estiver rastreando histórico local.

### Opcional

- Docker Engine e Docker Compose, necessários para Testcontainers e Compose por aplicação.
- JDK 25, somente para `-Pjava25-compat`. Os checks locais de unidade em Java 25 passaram em 2026-12-29 e são só compatibilidade.
- Python 3.12, para labs legados. A reexecução de 2026-12-29 usou Python 3.11.4 com sucesso.

### Primeiros comandos

```bash
cp .env.example .env
./mvnw -B verify
```

Depois rode um demo, por exemplo o encurtador de URL, usando o README do módulo. Não existe um Compose global.

```bash
./mvnw -f case-studies/url-shortener/pom.xml -B verify
./mvnw -f case-studies/url-shortener/pom.xml -B -Pintegration verify
bash labs/legacy/run-tests.sh
```

Os diretórios `.local-input/` e `.local-prompts/` estão no gitignore. Valores de exemplo ficam em [.env.example](.env.example).

Notas de clone limpo deste release candidate: [docs/evidence/2026-12-29-release-candidate.md](docs/evidence/2026-12-29-release-candidate.md).

## Toolchain

Versões pinadas: [docs/adrs/0001-toolchain.md](docs/adrs/0001-toolchain.md).

## Contrato de engenharia

Leia [AGENTS.md](AGENTS.md) antes de alterar o repositório.

## Segurança, contribuição e release

- [SECURITY.md](SECURITY.md)
- [CONTRIBUTING.md](CONTRIBUTING.md)
- [CHANGELOG.md](CHANGELOG.md)
- [LICENSE](LICENSE)
- [docs/THIRD-PARTY.md](docs/THIRD-PARTY.md)
- [docs/evidence/](docs/evidence/README.md)
- [docs/release/checklist.md](docs/release/checklist.md)
- [docs/release/pr-description.md](docs/release/pr-description.md)

Não faça commit de segredos, dados reais, código de empregador ou conteúdo protegido do livro. Não crie tag nem publique release até o autor completar o checklist.
