# NetScanner

**Ferramenta de Reconhecimento e Análise de Redes**

**English version:** [Read the original documentation in English](README.md)

[![Licença: Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)

## Resumo

O **NetScanner** é uma ferramenta educacional de reconhecimento e análise de redes, desenvolvida em Java e Python. Ela permite descobrir hosts IPv4 em redes privadas autorizadas, realizar varreduras TCP em portas selecionadas, manter um histórico local e comparar resultados de execuções anteriores.

A aplicação inclui Dashboard, Scan History, Scan Profiles, Reports e Compare Scans. Os resultados são armazenados localmente em SQLite. As sugestões de serviço são associações convencionais baseadas no número da porta e não confirmam qual aplicação está em execução.

**Status:** todas as funcionalidades planejadas para a série 0.x foram implementadas. A versão 1.0.0 é a primeira versão estável, já integrada à branch `main` e publicada no GitHub.

## Funcionalidades

- **Dashboard JavaFX:** inicia operações disponíveis, exibe varreduras recentes e métricas resumidas.
- **Host Discovery:** identifica hosts responsivos em intervalos CIDR IPv4 privados limitados e no loopback.
- **TCP Port Scan:** verifica conexões TCP em um único endereço IPv4 privado e em um conjunto de portas selecionadas pelo usuário.
- **Service Hints:** exibe associações convencionais de serviços para portas TCP conhecidas; essas sugestões não representam detecção de protocolo.
- **Scan History:** armazena resumos de varreduras bem-sucedidas e resultados JSON completos em um banco SQLite local.
- **Scan Profiles:** permite criar, editar, excluir e reutilizar configurações locais de varredura sem iniciar uma varredura automaticamente.
- **Reports:** permite consultar resultados salvos e exportar relatórios HTML autocontidos ou arquivos CSV.
- **Compare Scans:** compara varreduras cronológicas com a mesma operação e o mesmo alvo, identificando resultados adicionados, removidos, alterados e inalterados.
- **Protocolo Java/Python:** comunicação por meio de um contrato JSON sobre stdin/stdout versionado (versão 1.0).

## Arquitetura

A aplicação Java é organizada por responsabilidade: pontos de entrada, configuração, comunicação com o mecanismo, modelos de domínio, persistência, geração de relatórios e apresentação JavaFX. O pacote Python separa o ponto de entrada do processo, o roteamento do protocolo, a descoberta de hosts, a varredura TCP e as sugestões de serviço.

Consulte [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) para visualizar os componentes, o fluxo de dados em tempo de execução e a revisão arquitetural. O contrato de requisição e resposta está documentado em [docs/PROTOCOL.md](docs/PROTOCOL.md).

## Tecnologias utilizadas

| Componente | Tecnologia |
|---|---|
| Aplicação desktop | Java 17 e JavaFX 21 |
| Build Java | Maven |
| Manipulação JSON Java/Python | Jackson |
| Persistência local | SQLite |
| Mecanismo de rede | Biblioteca padrão do Python 3.11+ |
| Testes Java | JUnit 5 |
| Testes Python | Pytest |

A aplicação desktop Java e o pacote do mecanismo Python possuem versionamento independente. Os valores são mantidos em `java-app/pom.xml` e `python-engine/pyproject.toml`, respectivamente.

## Pré-requisitos

- JDK 17 ou superior.
- Maven 3.9 ou superior.
- Python 3.11 ou superior.
- Pytest para executar os testes Python localmente.

## Instalação e testes

### Mecanismo Python — Linux/macOS

```bash
cd python-engine
python3 -m pip install -e ".[dev]"
PYTHONPATH=src python3 -m pytest
```

### Mecanismo Python — Windows PowerShell

```powershell
cd python-engine
py -m pip install -e ".[dev]"
$env:PYTHONPATH = "src"
py -m pytest
```

### Aplicação Java e testes de integração

Execute os comandos a partir do diretório `java-app`.

Linux/macOS:

```bash
NETSCANNER_PYTHON=python3 NETSCANNER_PYTHON_ENGINE=../python-engine mvn clean verify
```

Windows PowerShell:

```powershell
$env:NETSCANNER_PYTHON = "py"
$env:NETSCANNER_PYTHON_ENGINE = "../python-engine"
mvn clean verify
```

### Iniciar o Dashboard JavaFX

A partir de `java-app`:

Linux/macOS:

```bash
NETSCANNER_PYTHON=python3 NETSCANNER_PYTHON_ENGINE=../python-engine mvn javafx:run
```

Windows PowerShell:

```powershell
$env:NETSCANNER_PYTHON = "py"
$env:NETSCANNER_PYTHON_ENGINE = "../python-engine"
mvn javafx:run
```

O aplicativo armazena o banco de dados fora do repositório:

- Windows: `%LOCALAPPDATA%/NetScanner/netscanner.db`
- Linux: `$XDG_DATA_HOME/netscanner/netscanner.db` ou `~/.local/share/netscanner/netscanner.db` quando `XDG_DATA_HOME` não estiver definido.
- macOS: `$XDG_DATA_HOME/netscanner/netscanner.db` ou `~/.local/share/netscanner/netscanner.db` quando `XDG_DATA_HOME` não estiver definido.

O histórico e os perfis de varredura utilizam tabelas SQLite separadas no mesmo banco. Reports e Compare Scans reutilizam os resultados JSON completos já armazenados no histórico; não exigem um banco separado nem alterações no protocolo Python.

## Operações pela linha de comando

A CLI Java continua disponível junto ao Dashboard JavaFX. Execute os comandos a partir de `java-app`.

### Verificação de comunicação com o mecanismo

```bash
mvn exec:java
```

Sem argumentos, a CLI envia `system.ping` e confirma a comunicação entre Java e Python.

### Host Discovery

Utilize um intervalo CIDR IPv4 privado que seja seu ou que você tenha autorização para avaliar.

Linux/macOS:

```bash
NETSCANNER_PYTHON=python3 mvn exec:java -Dexec.args="--discover 192.168.1.0/24"
```

Windows PowerShell:

```powershell
mvn exec:java "-Dexec.args=--discover 192.168.1.0/24"
```

O Host Discovery verifica conexões TCP nas portas 22, 53, 80, 443, 445 e 3389. Não se trata de uma varredura completa de portas.

### TCP Port Scan

Uma varredura de portas aceita um único endereço IPv4 privado ou endereço de loopback, não um intervalo CIDR. Informe explicitamente as portas ou os intervalos inclusivos.

Linux/macOS:

```bash
NETSCANNER_PYTHON=python3 mvn exec:java -Dexec.args="--scan 192.168.1.10 --ports 22,80,443,8000-8100"
```

Windows PowerShell:

```powershell
mvn exec:java "-Dexec.args=--scan 192.168.1.10 --ports 22,80,443,8000-8100"
```

Configurações opcionais:

```text
--timeout-ms 500
--max-workers 64
```

Exemplo completo no PowerShell:

```powershell
mvn exec:java "-Dexec.args=--scan 192.168.1.10 --ports 1-1024 --timeout-ms 500 --max-workers 64"
```

A especificação de portas aceita valores separados por vírgula e intervalos inclusivos. Portas duplicadas são removidas automaticamente. Cada varredura é limitada a 1.024 portas únicas no intervalo de 1 a 65.535.

Cada resultado inclui o alvo, a quantidade de portas verificadas, as contagens por estado, a lista de portas abertas, a duração e o horário da varredura. Os itens individuais incluem o estado e a latência. Uma porta aberta também pode incluir uma sugestão convencional de serviço quando houver um mapeamento disponível.

Exemplo de item de resultado:

```json
{
  "port": 22,
  "state": "open",
  "latency_ms": 2.1,
  "service_hint": "SSH",
  "service_hint_method": "well_known_tcp_port"
}
```

## Parâmetros do mecanismo

### `network.host_discovery`

| Campo | Padrão | Restrições | Descrição |
|---|---:|---:|---|
| `cidr` | — | Obrigatório | Rede IPv4 em notação CIDR. |
| `timeout_ms` | 500 | 100–3.000 | Tempo limite de cada conexão TCP, em milissegundos. |
| `max_workers` | 64 | 1–128 | Número máximo de hosts processados simultaneamente. |

### `network.port_scan`

| Campo | Padrão | Restrições | Descrição |
|---|---:|---:|---|
| `target` | — | Obrigatório | Um endereço IPv4 privado RFC 1918 ou de loopback. |
| `ports` | — | Obrigatório | Portas/intervalos separados por vírgula, até 1.024 portas únicas. |
| `timeout_ms` | 500 | 100–3.000 | Tempo limite de cada conexão TCP, em milissegundos. |
| `max_workers` | 64 | 1–128 | Número máximo de conexões simultâneas. |

### Variáveis de ambiente Java

| Variável | Padrão | Descrição |
|---|---|---|
| `NETSCANNER_PYTHON` | `python` | Executável Python iniciado pelo Java. |
| `NETSCANNER_PYTHON_ENGINE` | Descoberta automática | Caminho para o diretório do mecanismo Python. |
| `NETSCANNER_TIMEOUT_SECONDS` | 30 | Tempo limite global do processo Python (1–300 segundos). Aumente para varreduras maiores ou conexões lentas. |

## Segurança e limitações

- Utilize o NetScanner somente em redes que pertençam a você ou para as quais tenha autorização explícita de avaliação.
- Host Discovery e TCP Port Scan aceitam somente intervalos IPv4 privados RFC 1918 (`10.0.0.0/8`, `172.16.0.0/12` e `192.168.0.0/16)) e loopback (`127.0.0.0/8`). Endereços IPv4 públicos e IPv6 são rejeitados.
- Host Discovery é limitado a 1.024 endereços de host utilizáveis por execução.
- TCP Port Scan aceita um endereço de destino e até 1.024 portas TCP únicas por execução.
- O scanner utiliza TCP connect. Ele não envia payloads de aplicação e não realiza varredura UDP.
- `service_hint` é um mapeamento convencional baseado no número da porta TCP. Não é identificação de protocolo, captura de banner ou detecção de versão.
- `open` significa que a conexão TCP foi estabelecida; `closed` significa que o destino a recusou explicitamente; `filtered` representa um timeout ou outro erro inconclusivo sem recusa explícita. Um resultado `filtered` não comprova a presença de um firewall.
- Condições de rede, limites de taxa e comportamento dos serviços podem afetar os resultados. A ausência de resposta não comprova que um host ou serviço esteja desligado.
- Em Host Discovery, `open_ports` lista somente as portas do conjunto de sondagem (22, 53, 80, 443, 445 e 3389).
- Os nomes de hosts descobertos dependem da resolução DNS reversa configurada no sistema e podem ser nulos.
- O Java inicia o mecanismo Python com argumentos de processo separados. A saída padrão é reservada para JSON; mensagens de diagnóstico utilizam a saída de erro.

## Status do projeto

Todas as funcionalidades planejadas para a série 0.x foram implementadas. A versão 0.8.0 entregou o último conjunto de funcionalidades planejadas. A versão 1.0.0 é a primeira versão estável, integrada à branch `main` e publicada no GitHub. A tag `v1.0.0` e a GitHub Release estão disponíveis.

- [x] Estrutura do projeto Java/Python e protocolo JSON 1.0.
- [x] Integração `system.ping` e tratamento estruturado de erros.
- [x] Host Discovery IPv4 limitado para redes privadas e loopback.
- [x] Varredura TCP connect limitada para um host IPv4 privado.
- [x] Sugestões convencionais de serviço para portas TCP conhecidas.
- [x] Dashboard JavaFX e histórico recente de varreduras.
- [x] Histórico local de varreduras em SQLite.
- [x] Scan Profiles com operações CRUD locais.
- [x] Reports com visualização detalhada e exportação HTML/CSV.
- [x] Compare Scans para operações e alvos correspondentes.
- [x] Suítes de testes automatizados Java e Python e CI com GitHub Actions.

## Licença

O NetScanner é licenciado sob a **Apache License 2.0**. Consulte [LICENSE](LICENSE) para acessar o texto completo da licença.

Copyright 2026 Luiz Miguel Rodrigues da Silva Alves.

A licença permite uso, modificação e redistribuição, inclusive para fins comerciais, desde que seus termos sejam respeitados. Os avisos de direitos autorais, atribuição e licença aplicáveis devem ser preservados. Distribuições modificadas devem identificar claramente os arquivos alterados, conforme exigido pela Apache License 2.0.
