# Portfólio

Resumos originais de estudo para os módulos executáveis deste repositório. Estas páginas não são capítulos do livro, questionários nem gabaritos.

English: [README.md](README.md)

Autor: Anderson de Brito Oliveira. Companheiro de *Systems Design Interview Challenger*.

URL da Amazon: `UNRESOLVED`. A arte da capa fica omitida até o autor fornecer arte aprovada e permissão.

## Como ler uma página

Cada resumo nomeia o dono dos dados, uma alternativa recusada, uma restrição, perguntas de entrevista escritas para este repositório, o drill de falha registrado e a evidência medida. Os labs continuam modelos educacionais e não provam os serviços.

## Páginas

- [Estudos de caso](case-studies.pt-BR.md)
- [Módulos de IA](ai.pt-BR.md)
- [Matriz de verificação](../evidence/verification-matrix.md)
- [Checklist de release](../release/checklist.md)

## Status

Os 18 módulos registrados estão **integration-tested** em 2026-12-29. Os demais estudos de caso, ainda sem nome, estão **planned**. O código-fonte original está sob a Apache License 2.0. O release público está **blocked** nos gates restantes do checklist.

```mermaid
flowchart TB
  Leitor[Leitor de estudo]
  Portfolio[docs/portfolio]
  Modulos[Módulos registrados]
  Evidencia[docs/evidence]
  Leitor --> Portfolio
  Portfolio --> Modulos
  Portfolio --> Evidencia
```
