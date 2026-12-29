# Entrega de vídeo

Estudo de caso canônico de um plano de controle para assets de vídeo sintéticos. Capítulos: 44 primeiro, depois 4, 18 e 32. Os laboratórios L08 e L09 são modelos educacionais. Eles não provam os metadados PostgreSQL, o outbox transacional nem as URLs assinadas deste serviço.

English: [README.md](README.md)

Este é um MVP de metadados e URLs assinadas. Não é uma plataforma de streaming. Os bytes ficam em um armazenamento local compatível com S3 e privado. A reprodução usa uma URL GET assinada de curta duração. O transcoder deste módulo é simulado e rotulado `simulated`. O FFmpeg real ficou **NOT RUN**.

## O que faz

- `POST /api/v1/assets` cria uma sessão de upload. `Idempotency-Key` é obrigatório. O servidor escolhe a chave do objeto. O cliente não escolhe o caminho de armazenamento.
- A resposta inclui uma URL PUT pré-assinada de curta duração.
- `POST /api/v1/assets/{id}/complete` verifica se o objeto existe na chave da sessão, se o tamanho confere com o declarado e com o limite de 1 MiB, se o tipo é `video/mp4` e se o objeto começa com uma caixa MP4 `ftyp`.
- `GET /api/v1/assets/{id}` devolve metadados ao dono.
- `GET /api/v1/assets/{id}/playback` devolve uma URL GET assinada restrita ao asset e ao TTL. Só um asset `READY` do próprio chamador pode ser reproduzido.
- `DELETE /api/v1/assets/{id}` marca o asset como `DELETED` e remove os objetos de origem e manifesto.

Rotas de operador: `GET /api/v1/ops/diagnostics` e `POST /api/v1/ops/assets/{id}/retry`.

Estados: `PENDING_UPLOAD`, `PROCESSING`, `READY`, `FAILED`, `DELETED`.

O dono vem do principal autenticado. Um asset alheio ou apagado devolve `404`. Reprodução sem autenticação devolve `401`.

O complete grava `PROCESSING` e a linha de outbox na mesma transação. O relay executa um transcoder simulado que grava um manifesto mock rotulado `simulated`. Processamento duplicado é ignorado por `processed_jobs`. Uma falha permanece `PROCESSING` até 3 tentativas e depois `FAILED`.

O TTL da sessão de upload é 10 minutos. O TTL do PUT pré-assinado é 5 minutos. O TTL de reprodução é 60 segundos no perfil padrão. Os logs registram o id e o estado do asset. Eles não registram URLs assinadas nem material de assinatura.

O bucket é privado. O Compose publica PostgreSQL e Silo só em loopback. As imagens comunitárias oficiais do MinIO não puderam ser baixadas de forma anônima em 2026-12-29, então o armazenamento local é o fork Silo pinado `pgsty/silo:RELEASE.2026-12-16T00-00-00Z`.

CDN, HLS com bitrate adaptativo, proteção de origem, retenção e ciclo de vida são propostas de desenho. Veja [docs/adr-0001-signed-urls-versus-public-origin.md](docs/adr-0001-signed-urls-versus-public-origin.md).

## Subida

Java 21, Docker e o Maven Wrapper do repositório.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/video-delivery
export POSTGRES_HOST_PORT=5439
export S3_HOST_PORT=9000
docker compose up -d
export POSTGRES_PORT=5439
export POSTGRES_PASSWORD=video-local-only
export S3_ENDPOINT=http://127.0.0.1:9000
export S3_ACCESS_KEY=video
export S3_SECRET_KEY=video-local-only-secret
export VIDEO_OWNER_A_PASSWORD=replace-local-owner-a
export VIDEO_OWNER_B_PASSWORD=replace-local-owner-b
export VIDEO_OPERATOR_PASSWORD=replace-local-operator
../../mvnw -f pom.xml -B spring-boot:run
```

O processo escuta em `127.0.0.1:8089`. Ele recusa iniciar se uma senha sintética ou o segredo S3 estiver em branco. A porta 5432 do host já estava em uso na máquina de verificação, então o smoke usou 5439.

Health: `GET /actuator/health`. A readiness verifica o banco e o armazenamento de objetos.

OpenAPI: `GET /v3/api-docs`.

## Exemplos sintéticos

Gere mídia dummy. São bytes sintéticos originais, não filmagem:

```bash
python3 - <<'PY'
from pathlib import Path
payload = b"SYNTHETIC-TEST-MEDIA-NO-COPYRIGHTED-FOOTAGE"
ftyp = bytes.fromhex("000000186674797069736f6d0000000069736f6d")
mdat = (8 + len(payload)).to_bytes(4, "big") + b"mdat" + payload
Path("/tmp/synthetic-clip.mp4").write_bytes(ftyp + mdat)
print(len(ftyp + mdat))
PY
```

Envie o objeto com a `uploadUrl` devolvida, conclua o upload, espere `READY` e peça a reprodução. Não cole URLs assinadas nos logs.

## Drill de falha

Pause o Silo depois de um upload concluído. Complete ou playback devem falhar com `503` se o armazenamento for necessário. Os metadados já gravados no PostgreSQL continuam legíveis. Veja [docs/failure-drill.md](docs/failure-drill.md).

## Testes

```bash
./mvnw -f case-studies/video-delivery/pom.xml -B verify
./mvnw -f case-studies/video-delivery/pom.xml -B verify -Pintegration
```

Os testes de integração sobem PostgreSQL 18.7 e Silo reais. Eles não simulam o banco nem o armazenamento de objetos.

## Premissas, SLO e limites

Estes números são premissas hipotéticas de estudo, não medições:

- 20 criações de sessão de upload por segundo no pico
- leitura de metadados p99 abaixo de 200 ms em um processo local
- emissão de URL de reprodução p99 abaixo de 300 ms
- um PostgreSQL, um nó de armazenamento e um processo da aplicação

Limites:

- Somente transcoder simulado. Sem escada HLS, sem CDN, sem teste de banda.
- A mídia dummy é um objeto minúsculo parecido com MP4, não um encode de produção.
- Um bucket local, sem job de ciclo de vida além da limpeza no delete.
- Checagem Java 25 do módulo NOT RUN. CI externo NOT RUN. Build da imagem Docker NOT RUN.
