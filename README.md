# SIGEP — Sistema de Gerenciamento de Pacientes

![Java](https://img.shields.io/badge/Java-21-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.0.8-green)
![React](https://img.shields.io/badge/React-Frontend-blue)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-17-blue)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED)

## Sobre o projeto

O SIGEP é um sistema web desenvolvido no contexto das disciplinas de Programação Web e Padrões de Projeto da Universidade de Pernambuco (UPE), voltado à gestão dos atendimentos do CESMUC, em Garanhuns.

O projeto busca informatizar o trabalho administrativo da secretaria, centralizando o cadastro de pacientes, profissionais e especialidades, o encaminhamento de solicitações, o planejamento terapêutico e o acompanhamento da frequência. A aplicação permite controlar a disponibilidade de atendimento e reduzir inconsistências no agendamento, mantendo o histórico das operações.

## Sumário

- [Funcionalidades](#funcionalidades)
- [Perfis de acesso](#perfis-de-acesso)
- [Fluxo de funcionamento](#fluxo-de-funcionamento)
- [Regras de negócio](#regras-de-negócio)
- [Tecnologias utilizadas](#tecnologias-utilizadas)
- [Arquitetura](#arquitetura)
- [Padrões de projeto](#padrões-de-projeto)
- [Execução local](#execução-local)
- [Testes e homologação](#testes-e-homologação)
- [Segurança](#segurança)

## Funcionalidades

- Cadastro e gerenciamento de pacientes, profissionais e especialidades.
- Gestão de funcionários e controle de acesso por perfil.
- Configuração de escalas, turnos, grupos e capacidade de atendimento.
- Controle de cotas mensais por especialidade.
- Envio, análise, aprovação, rejeição e reenvio de solicitações.
- Geração de planos terapêuticos e sessões de atendimento.
- Registro de presença, faltas, atestados e correções de frequência.
- Gestão de sessões complementares, absenteísmo e pendências.
- Realocação de vagas disponíveis.
- Notificações internas e histórico de auditoria.
- Relatórios, indicadores e exportação em PDF.

## Perfis de acesso

| Coordenador | Funcionário |
| --- | --- |
| Gerencia funcionários e credenciais | Cadastra e consulta pacientes |
| Analisa, aprova e rejeita solicitações | Envia e acompanha suas solicitações |
| Configura cotas mensais | Consulta informações de atendimento |
| Consulta auditoria administrativa | Registra frequência e atestados |
| Acompanha planos, agenda e indicadores | Acompanha planos, agenda e indicadores |

A tabela destaca responsabilidades principais, não constituindo uma matriz exaustiva de permissões. As operações compartilhadas também são submetidas às regras de autorização do backend.

## Fluxo de funcionamento

```mermaid
flowchart TD
    A[Coordenador configura especialidades, profissionais, escalas e cotas] --> B[Funcionário cadastra paciente]
    B --> C[Funcionário envia solicitação]
    C --> D[Solicitação pendente]
    D --> E[Coordenador analisa prévia]
    E --> F{Datas disponíveis?}
    F -- Não --> G[Ajustar datas e justificar]
    G --> E
    F -- Sim --> H{Decisão do coordenador}
    H -- Rejeitar --> I[Registrar motivo]
    I --> J[Corrigir e reenviar]
    J --> D
    H -- Aprovar --> K[Criar plano terapêutico]
    K --> L[Gerar dez sessões e reservar cotas]
    L --> M[Acompanhar frequência e tratamento]
```

O funcionário registra o paciente e envia uma solicitação contendo a especialidade, o profissional sugerido, a data de encaminhamento, a data inicial pretendida e o turno. O coordenador analisa a prévia do agendamento, verificando a disponibilidade das escalas e das cotas.

Após a aprovação, o backend cria o plano terapêutico, gera as sessões e contabiliza as reservas nas competências correspondentes. Os registros podem ser consultados tanto pela interface React quanto pela API REST.

## Regras de negócio

| Regra | Funcionamento |
| --- | --- |
| Plano inicial | Dez sessões, com intervalo padrão de 15 dias corridos |
| Exceções de agendamento | Datas alternativas confirmadas pelo coordenador, com justificativa |
| Escalas | Disponibilidade por profissional, dia, turno, grupo, vigência e capacidade |
| Cotas | Limite mensal compartilhado por especialidade; reserva na aprovação |
| Alerta de cota | Notificação ao atingir o limiar de 80% de consumo |
| Duplicidade | Restrições a solicitações pendentes e planos ativos para o mesmo paciente e especialidade |
| Frequência | Presença após início do turno; falta após seu encerramento |
| Sessões complementares | Reposição sujeita ao limite configurado para a especialidade e à disponibilidade |
| Absenteísmo | Duas faltas injustificadas consecutivas podem levar ao cancelamento, respeitado o prazo de justificativa |
| Conclusão | Dez comparecimentos válidos; sessões excedentes são tratadas conforme as regras do plano |
| Realocação | Antecipação de uma sessão existente mediante vaga elegível |
| Histórico | Decisões e alterações relevantes são preservadas para rastreabilidade |

## Tecnologias utilizadas

### Backend

| Tecnologia | Finalidade |
| --- | --- |
| Java 21 | Linguagem de implementação das regras de negócio |
| Spring Boot 4.0.8 | Configuração e execução da aplicação web |
| Spring Web | Controllers e endpoints REST |
| Spring Security | Autenticação, autorização e proteção CSRF |
| Spring Data JPA | Abstração da camada de persistência |
| Hibernate | Mapeamento objeto-relacional |
| Bean Validation | Validação dos dados recebidos |
| Maven | Dependências, compilação e execução de testes |

### Frontend

| Tecnologia | Finalidade |
| --- | --- |
| React | Interface baseada em componentes reutilizáveis |
| JavaScript / JSX | Comportamento e composição da interface |
| HTML5 e CSS3 | Estrutura e apresentação visual |
| Vite | Ambiente de desenvolvimento e build |
| jsPDF e AutoTable | Geração de relatórios em PDF |
| Nginx | Distribuição do frontend e encaminhamento das chamadas à API no ambiente Docker |

### Banco de dados, infraestrutura e testes

| Tecnologia | Finalidade |
| --- | --- |
| PostgreSQL 17 | Persistência relacional e integridade dos registros |
| Flyway | Versionamento e aplicação das migrações do banco |
| Docker | Empacotamento dos serviços em contêineres |
| Docker Compose | Orquestração local do frontend, backend e banco |
| Bruno | Requisições HTTP e homologação da API |
| JUnit / Spring Boot Test | Testes automatizados do backend |
| JaCoCo | Medição de cobertura de código Java |
| Git e GitHub | Controle de versão e colaboração |

## Arquitetura

O SIGEP utiliza uma arquitetura cliente-servidor com backend organizado em camadas. O frontend consome a API REST; o backend concentra a autorização, as validações e as regras de negócio, independentemente da interface utilizada.

```mermaid
flowchart LR
    U[Usuário] --> R[React]
    R --> N[Nginx / proxy]
    N --> C[REST Controllers]
    B[Bruno] --> C
    C --> S[Services]
    S --> P[Repositories / JPA]
    P --> DB[(PostgreSQL)]
    F[Flyway] --> DB
```

| Camada | Responsabilidade |
| --- | --- |
| Controller | Receber requisições HTTP e devolver respostas |
| DTO | Definir contratos de entrada e saída |
| Service | Coordenar regras de negócio e transações |
| Repository | Consultar e persistir entidades |
| Entity | Representar o domínio persistido |
| Mapper | Converter entidades e DTOs |
| Validation | Aplicar validações de entrada e domínio |
| Config / Exception | Configurações transversais e tratamento de erros |

### Organização do repositório

```text
SIGEP/
├── sigep-backend/       # API Java / Spring Boot
├── sigep-frontend/      # Interface React
├── SIGEP-HTTPtests/     # Coleção de requisições Bruno
├── scripts/            # Preparação e verificação de testes
├── docs/               # Documentação do projeto
├── compose.yaml        # Serviços Docker
├── .env.example        # Modelo de configuração local
└── README.md
```

## Padrões de projeto

O projeto aplica cinco padrões GoF para separar responsabilidades, reduzir acoplamento e facilitar a evolução do código.

| Padrão | Categoria | Aplicação no SIGEP |
| --- | --- | --- |
| Factory | Criacional | Centraliza a criação de planos terapêuticos |
| Builder | Criacional | Organiza a construção dos DTOs de resposta das sessões |
| Chain of Responsibility | Comportamental | Encadeia verificações de disponibilidade, capacidade, cotas e conflitos |
| Observer | Comportamental | Reage a eventos do domínio para produzir notificações |
| Strategy | Comportamental | Permite alternar critérios de priorização de vagas |

### Factory

A `PlanoTratamentoFactory` centraliza a construção do plano, evitando espalhar sua lógica de criação pelas camadas consumidoras.

### Builder

O `AgendamentoSessaoResponseDTOBuilder` organiza a montagem da resposta de agendamento, tornando mais legível a construção de DTOs com diversos atributos.

### Chain of Responsibility

As validações de agendamento são distribuídas em etapas especializadas. Cada etapa verifica uma condição, como escala, capacidade, cota ou conflito, permitindo manter as regras separadas.

### Observer

Eventos como `SessaoConcluidaEvent` e `VagaDisponibilizadaEvent` permitem que componentes interessados reajam a acontecimentos do domínio sem concentrar toda a lógica de notificações no serviço que origina o evento.

### Strategy

A seleção de vagas para realocação admite critérios distintos, como data mais próxima ou ordem de disponibilização, sem exigir a alteração do fluxo principal a cada mudança de estratégia.

## Execução local

### Pré-requisitos

- Git.
- Docker com Docker Compose v2.
- Bruno ou sua extensão para VS Code (opcional, para testar a API).

Java, Maven e Node.js instalados no host não são necessários para a execução integral via Docker, mas podem ser necessários para desenvolvimento e testes fora dos contêineres.

### 1. Clonar o repositório

Copie a URL de clonagem disponível no GitHub e execute:

```bash
git clone <URL_DO_REPOSITORIO>
cd SIGEP---Sistema-de-Gerenciamento-de-Pacientes
```

### 2. Configurar o ambiente

Linux/macOS (ou Git Bash):

```bash
cp .env.example .env
```

Windows PowerShell:

```powershell
Copy-Item .env.example .env
```

Se já existir um `.env`, preserve-o e confira suas configurações em vez de sobrescrevê-lo. Preencha as variáveis conforme o modelo do repositório, incluindo as credenciais do banco e do coordenador inicial. Mantenha `DB_PASSWORD` e `LOCAL_DB_PASSWORD` compatíveis conforme a configuração do Compose. Utilize uma senha forte para o coordenador (mínimo de 12 caracteres e máximo de 72 bytes).

Nunca versione o arquivo `.env`.

### 3. Iniciar a aplicação

```bash
docker compose config --quiet
docker compose up -d --build
docker compose ps
```

O Flyway aplica as migrações na inicialização do backend. Em uma instalação limpa, o coordenador inicial é configurado pelas variáveis de ambiente; os cadastros operacionais devem ser realizados posteriormente.

### 4. Acessar o sistema

| Serviço | Endereço local |
| --- | --- |
| Frontend | http://localhost:5173 |
| Backend / API | http://localhost:8080 |
| PostgreSQL | localhost:5433 |

Entre com as credenciais do coordenador configuradas no ambiente. A raiz da API não precisa apresentar uma página web: utilize o frontend ou os endpoints da coleção Bruno.

### 5. Gerenciar os serviços

```bash
# Acompanhar logs do backend
docker compose logs -f backend

# Parar os serviços preservando os dados
docker compose stop

# Reiniciar os serviços
docker compose start
```

> **Atenção:** `docker compose down -v` remove os volumes e pode apagar todos os registros locais, inclusive os bancos de teste. Não utilize esse comando para uma reinicialização comum.

## Testes e homologação

### Testes automatizados do backend

Na raiz do projeto, em um ambiente Bash com os pré-requisitos de desenvolvimento instalados:

```bash
docker compose up -d db
./scripts/preparar-testes.sh
./scripts/verificar-backend.sh
```

Os scripts preparam um banco separado para testes e executam a verificação Maven. Os relatórios podem ser consultados em `sigep-backend/target/surefire-reports/`, `sigep-backend/target/failsafe-reports/` e `sigep-backend/target/site/jacoco/index.html`, conforme a execução realizada.

### Testes HTTP com Bruno

1. Abra a pasta `SIGEP-HTTPtests` como coleção OpenCollection.
2. Selecione o ambiente `Local`.
3. Configure `baseUrl` como `http://localhost:8080`.
4. Configure as credenciais privadas de coordenador e funcionário.
5. Mantenha o gerenciamento de cookies habilitado.
6. Obtenha o token CSRF antes e depois do login.
7. Utilize os IDs reais retornados pelas requisições.

A coleção está organizada em módulos numerados de 00 a 18. A pasta `18 - Fluxo completo` permite executar um cenário integrado que cria registros de demonstração e altera o banco. Utilize-a em ambiente apropriado e com e-mail de funcionário ainda não cadastrado.

Consulte o [guia de homologação do Bruno](SIGEP-HTTPtests/README.md) para detalhes.

### Demonstração integrada

O fluxo manual validado durante o ensaio consistiu em configurar os cadastros estruturais no frontend, autenticar o funcionário pelo Bruno, cadastrar um paciente, enviar uma solicitação pela API, ajustar as datas de atendimento, aprovar pelo frontend e consultar o plano e as dez sessões pelo Bruno.

O ensaio também evidenciou a necessidade de configurar o limite de sessões complementares antes da aprovação e de confirmar datas compatíveis com as escalas.

## Segurança

- Autenticação por sessão HTTP e cookies.
- Senhas armazenadas por meio de hash BCrypt.
- Proteção CSRF nas operações que alteram dados.
- Autorização por perfil no backend.
- Validação dos dados recebidos e restrições de integridade no banco.
- Registro de auditoria das operações relevantes.
- Credenciais locais mantidas fora do controle de versão.

Respostas HTTP `401 Unauthorized` indicam ausência de autenticação válida; `403 Forbidden` indica acesso proibido ou falha em controles de segurança, como CSRF.

O ambiente acadêmico deve utilizar exclusivamente dados de demonstração. A execução local não representa, por si só, homologação para uso em produção com dados reais de saúde.

## Documentação e contexto acadêmico

A pasta `docs/` reúne os materiais de planejamento e documentação do projeto. O SIGEP foi desenvolvido no contexto acadêmico da UPE, integrando conceitos de desenvolvimento web, persistência, segurança, arquitetura em camadas e padrões de projeto.

**Universidade de Pernambuco — UPE | Garanhuns, PE**
