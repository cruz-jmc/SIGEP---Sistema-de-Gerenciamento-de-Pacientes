# SIGEP — Sistema de Gerenciamento de Pacientes

Aplicação local da Universidade de Pernambuco para gestão de pacientes, encaminhamentos, cotas, tratamentos e frequência. O backend usa Java 21, Spring Boot, PostgreSQL 17 e Flyway. O frontend usa React, JavaScript, HTML e CSS com Vite. As duas aplicações compartilham a origem HTTP pelo proxy local.

## Iniciar

1. Na primeira instalação, copie `.env.example` para `.env` sem substituir um arquivo já configurado. Defina a mesma senha em `DB_PASSWORD` e `LOCAL_DB_PASSWORD`, e informe `SIGEP_ADMIN_NOME`, `SIGEP_ADMIN_EMAIL` e `SIGEP_ADMIN_SENHA`. A senha administrativa aceita pelo menos 12 caracteres e no máximo 72 bytes.
2. Na raiz, execute `docker compose up -d --build`. O PostgreSQL usa o volume nomeado do projeto. O Flyway aplica V1, V2, V4, V5, V6, V7 e V8. A instalação limpa cria apenas o coordenador. Reiniciar preserva a identidade e a senha atuais.
3. Abra [SIGEP local](http://127.0.0.1:5173). A API também atende em `127.0.0.1:8080`. O PostgreSQL atende no loopback pela porta 5433.
4. Para parar preservando a base, execute `docker compose stop`. Para voltar, execute `docker compose start`.

Para desenvolver a interface com atualização imediata, inicie apenas `docker compose up -d backend` e execute `npm ci && npm run dev` em `sigep-frontend`. Caso o frontend do Compose já ocupe a porta 5173, use `npm run dev -- --port 5174`. O Vite envia as chamadas `/api` ao Spring Boot local. O build estático é gerado por `npm run build`.

## Validação

Na raiz, execute os comandos abaixo. A suíte usa `sigep_test` na mesma instância, com usuário próprio, e limpa seus registros de teste entre cenários.

```bash
docker compose up -d db
./scripts/preparar-testes.sh
./scripts/verificar-backend.sh
```

O Maven verifica o limite global de 80% das linhas e grava os resultados de linhas e ramificações em `sigep-backend/target/site/jacoco/index.html`. Os resultados individuais ficam em `target/surefire-reports` e `target/failsafe-reports`. A suíte recusa conexão de integração à base de desenvolvimento.

O roteiro opcional de demonstração está na pasta **18 - Fluxo completo** da coleção Bruno. Ele cria dados reais pela API local somente quando executado. Use credenciais próprias de demonstração e um e-mail de funcionário ainda livre a cada execução. Para homologar pela interface, use o mesmo banco e os usuários do roteiro. [Guia do Bruno](SIGEP-HTTPtests/README.md)

O teste de navegador em `sigep-frontend` usa `npm run test:browser`, um navegador Chromium local selecionado por `SIGEP_BROWSER` e `SIGEP_WEB_URL`. Informe `SIGEP_E2E_COORD_EMAIL`, `SIGEP_E2E_COORD_SENHA`, `SIGEP_E2E_FUNC_EMAIL` e `SIGEP_E2E_FUNC_SENHA` no ambiente do processo. Ele percorre as telas e verifica os PDFs nos dois perfis. O teste adicional de escrita exige `SIGEP_E2E_ESCRITA=1`, dados da pasta 18 e o Vite dedicado em `127.0.0.1:15173` com `SIGEP_API_TESTE=1`, que usa a API de teste em 18080.

## Administração local

Para recuperar o acesso do coordenador ativo, abra um terminal interativo no servidor e execute o comando abaixo. A senha é lida pelo terminal sem eco. O procedimento incrementa a revisão das credenciais e registra o ator SISTEMA na auditoria.

```bash
docker compose exec backend java -jar app.jar --spring.main.web-application-type=none --spring.flyway.enabled=false --sigep.recuperar-coordenador=true
```

O histórico de implementação contém o inventário de migrations, o backup anterior à V8, o procedimento de restauração em uma base separada e os resultados das validações. A homologação manual cabe ao responsável pelo projeto. [Progresso e restauração](docs/SIGEP_Progresso_Implementacao.md)
