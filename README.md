# NetScanner

**Network Reconnaissance & Analysis Tool** — ferramenta educacional para descoberta e diagnóstico de dispositivos em redes próprias ou com autorização explícita.

[![License: Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)

> **Versão 0.8.0 (em desenvolvimento):** adiciona Compare Scans para identificar diferenças entre duas execuções salvas de mesmo tipo e alvo.

## Funcionalidades

- **Dashboard JavaFX:** tela principal para executar e acompanhar as operações disponíveis.
- **Host Discovery:** descoberta limitada de hosts IPv4 em redes privadas autorizadas ou loopback.
- **TCP Port Scan:** verificação TCP connect em um único IPv4 privado/autorizado, com portas configuráveis.
- **Service Hints:** sugestões convencionais de serviço baseadas no número de portas TCP abertas conhecidas; não confirmam o protocolo real.
- **Scan History:** persistência local das execuções bem-sucedidas em SQLite, com tabela de recentes e indicadores no dashboard.
- **Scan Profiles:** criação, listagem, edição e exclusão de perfis locais; aplicar um perfil preenche os campos da operação sem iniciar uma varredura.
- **Reports:** consulta os detalhes das execuções salvas e permite exportar relatórios em HTML e CSV.
- **Compare Scans:** compara duas execuções salvas da mesma operação e do mesmo alvo, destacando hosts e portas adicionados, removidos ou alterados.
- O protocolo JSON permanece na versão 1.0 e a interface utiliza o motor Python existente através da camada Java.

## Tecnologias

| Componente | Tecnologia |
|---|---|
| Aplicação/orquestração | Java 17 + JavaFX 21 |
| Build Java | Maven |
| JSON | Jackson |
| Motor | Python 3.11+ (biblioteca padrão) |
| Testes Java | JUnit 5 |
| Testes Python | Pytest |

## Pré-requisitos

- JDK 17 ou superior (JavaFX 21).
- Maven 3.9 ou superior.
- Python 3.11 ou superior.
- Pytest para testes locais do motor.

## Instalar e testar

Motor Python — Linux/macOS:

    cd python-engine
    python3 -m pip install -e ".[dev]"
    PYTHONPATH=src python3 -m pytest

Motor Python — Windows PowerShell:

    cd python-engine
    py -m pip install -e ".[dev]"
    $env:PYTHONPATH = "src"
    py -m pytest

Aplicação Java integrada — execute na raiz do repositório:

Linux/macOS:

    cd java-app
    NETSCANNER_PYTHON=python3 mvn clean verify

Windows PowerShell:

    cd java-app
    $env:NETSCANNER_PYTHON = "py"
    $env:NETSCANNER_PYTHON_ENGINE = "../python-engine"
    mvn clean verify

Para abrir o dashboard JavaFX — Windows PowerShell (na pasta `java-app`):

    $env:NETSCANNER_PYTHON = "py"
    $env:NETSCANNER_PYTHON_ENGINE = "../python-engine"
    mvn javafx:run

Linux/macOS:

    NETSCANNER_PYTHON=python3 NETSCANNER_PYTHON_ENGINE=../python-engine mvn javafx:run

O dashboard permite executar Host Discovery e TCP Port Scan, visualizar os resultados e consultar as últimas execuções. O histórico é salvo localmente em SQLite: em `%LOCALAPPDATA%/NetScanner/netscanner.db` no Windows ou em `$XDG_DATA_HOME/netscanner/netscanner.db` (quando definido) / `~/.local/share/netscanner/netscanner.db` no Linux/macOS.

O Dashboard, Scan Profiles, Reports e Compare Scans utilizam o banco SQLite local do histórico. Os perfis ficam em uma tabela separada; Reports e Compare Scans reutilizam os resultados completos já armazenados em cada execução, sem migração do banco ou alteração do protocolo Python.

A interface CLI anterior continua disponível. Sem argumentos, `mvn exec:java` executa `system.ping` e confirma a comunicação entre Java e Python.

## Executar Host Discovery

Na pasta `java-app`, substitua o exemplo pelo CIDR da sua rede autorizada.

Linux/macOS:

    NETSCANNER_PYTHON=python3 mvn exec:java -Dexec.args="--discover 192.168.1.0/24"

Windows PowerShell:

    mvn exec:java "-Dexec.args=--discover 192.168.1.0/24"

A descoberta consulta as portas TCP 22, 53, 80, 443, 445 e 3389. Ela não é uma varredura completa de portas.

## Executar TCP Port Scan

A varredura de portas recebe **um único endereço IPv4 privado ou loopback**, não um CIDR. Informe explicitamente as portas ou intervalos desejados.

Linux/macOS:

    NETSCANNER_PYTHON=python3 mvn exec:java -Dexec.args="--scan 192.168.1.10 --ports 22,80,443,8000-8100"

Windows PowerShell:

    mvn exec:java "-Dexec.args=--scan 192.168.1.10 --ports 22,80,443,8000-8100"

Opções adicionais:

    --timeout-ms 500
    --max-workers 64

Exemplo completo no PowerShell:

    mvn exec:java "-Dexec.args=--scan 192.168.1.10 --ports 1-1024 --timeout-ms 500 --max-workers 64"

A lista aceita portas separadas por vírgula e intervalos inclusivos. Portas repetidas são removidas automaticamente. Cada execução aceita no máximo 1.024 portas únicas, no intervalo de 1 a 65.535.

O resultado JSON informa o alvo, a quantidade de portas consultadas, contagens por estado, lista de portas abertas, duração e horário da execução. Cada item em `results` inclui estado e latência; quando a porta aberta possui uma associação convencional conhecida, também inclui uma sugestão de serviço. Essa sugestão não confirma qual aplicação está realmente escutando.

Exemplo de item de resultado:

    {
      "port": 22,
      "state": "open",
      "latency_ms": 2.1,
      "service_hint": "SSH",
      "service_hint_method": "well_known_tcp_port"
    }

## Parâmetros do motor

### network.host_discovery

| Campo | Padrão | Limites | Descrição |
|---|---:|---:|---|
| cidr | — | obrigatório | Rede IPv4 em notação CIDR. |
| timeout_ms | 500 | 100–3.000 | Timeout de cada conexão TCP, em milissegundos. |
| max_workers | 64 | 1–128 | Máximo de hosts processados em paralelo. |

### network.port_scan

| Campo | Padrão | Limites | Descrição |
|---|---:|---:|---|
| target | — | obrigatório | Um endereço IPv4 privado RFC 1918 ou loopback. |
| ports | — | obrigatório | Lista/ranges separados por vírgula, até 1.024 portas únicas. |
| timeout_ms | 500 | 100–3.000 | Timeout de cada conexão TCP, em milissegundos. |
| max_workers | 64 | 1–128 | Máximo de conexões processadas em paralelo. |

Configurações Java:

| Variável | Padrão | Descrição |
|---|---|---|
| NETSCANNER_PYTHON | python | Executável Python chamado pelo Java. |
| NETSCANNER_PYTHON_ENGINE | descoberta automática | Diretório do motor Python. |
| NETSCANNER_TIMEOUT_SECONDS | 30 | Tempo máximo do processo Python (1 a 300 segundos). Ajuste para varreduras maiores ou conexões lentas. |

Consulte `docs/PROTOCOL.md` para o contrato de comunicação.

## Segurança e limitações

- Utilize a ferramenta somente em redes próprias ou com autorização explícita.
- Tanto Host Discovery quanto Port Scan aceitam somente endereços IPv4 privados RFC 1918 (10/8, 172.16/12 e 192.168/16) e loopback (127/8). IPv6 e endereços públicos são rejeitados.
- Host Discovery aceita até 1.024 endereços utilizáveis por execução.
- Port Scan aceita somente um endereço de destino e até 1.024 portas TCP únicas por execução.
- A varredura usa TCP connect: não envia payloads de aplicação e não é uma varredura UDP.
- `service_hint` é uma associação convencional baseada no número da porta, fornecida somente para portas abertas conhecidas. Não é fingerprint de protocolo, banner grabbing nem identificação de versão.
- `open` indica conexão TCP estabelecida; `closed` indica recusa explícita; `filtered` representa timeout ou erro sem recusa explícita e é inconclusivo. Um resultado `filtered` não prova que exista um firewall.
- A varredura não garante detectar serviços que mudem de estado, limitem conexões ou bloqueiem sondagens.
- Na descoberta de hosts, `open_ports` representa somente as portas do conjunto de sondagem (22, 53, 80, 443, 445 e 3389).
- O hostname da descoberta depende da resolução reversa DNS configurada no sistema e pode ser nulo.
- O Java inicia o motor com argumentos separados; stdout permanece reservado ao JSON e mensagens de diagnóstico usam stderr.

## Roadmap

- [x] Estrutura Java/Python e protocolo JSON 1.0.
- [x] Integração com a ação system.ping.
- [x] Tratamento inicial de erros e timeout.
- [x] Testes e pipeline de CI.
- [x] Descoberta limitada de hosts IPv4 em redes privadas autorizadas.
- [x] Scanner de portas TCP dedicado para um host IPv4 privado/autorizado.
- [x] Sugestões básicas de serviço por porta TCP conhecida.
- [x] Dashboard JavaFX para Host Discovery, TCP Port Scan e resultados recentes.
- [x] Histórico local de varreduras em SQLite.
- [x] Scan Profiles para Host Discovery e TCP Port Scan, com persistência local e operações CRUD.
- [x] Reports: consulta, visualização detalhada e exportação HTML/CSV (concluído na v0.7.0).
- [x] Compare Scans: comparação de resultados salvos de mesma operação e alvo (em desenvolvimento na v0.8.0).

## Licença

Este projeto está licenciado sob a **Apache License 2.0**. Consulte o arquivo [LICENSE](LICENSE) para obter o texto completo da licença.

Copyright 2026 Luiz Miguel Rodrigues da Silva Alves.

A licença permite uso, modificação e redistribuição, inclusive para fins comerciais, desde que suas condições sejam respeitadas. Avisos de copyright, atribuição e licença aplicáveis devem ser preservados. Distribuições de versões modificadas também devem indicar os arquivos que foram alterados, conforme a Apache License 2.0.

Consulte também [NOTICE](NOTICE), caso esse arquivo seja incluído em uma distribuição.
