# Homologação local no Bruno

Abra esta pasta como coleção OpenCollection e selecione o ambiente Local. Configure `baseUrl` com a origem local da API. Defina os segredos `coordenadorEmail`, `coordenadorSenha`, `funcionarioEmail` e `funcionarioSenha` no Bruno. Os primeiros identificam o coordenador existente. Os últimos serão usados para criar o funcionário da demonstração. Use um endereço ainda livre e uma senha válida. Mantenha o cookie jar ativo.

## Roteiro para apresentação

1. Inicie o SIGEP com o Docker Compose. Após uma instalação limpa, faça login como coordenador e confira que pacientes, funcionários e planos estão vazios.
2. Execute **18 - Fluxo completo** em ordem. Essa pasta é autônoma e cria as fichas fictícias pela API. Um identificador da execução diferencia especialidade, conselho e documentos. O roteiro usa datas futuras calculadas na execução, configura sete escalas e seis competências e conserva os registros para navegação.
3. O funcionário envia a solicitação. O acesso desse perfil à auditoria retorna 403. O coordenador consulta a prévia e aprova dez datas. Verifique plano, agenda, relatórios, notificações e auditoria. Ao concluir, o roteiro encerra a sessão.
4. Na interface React, entre com o funcionário, abra o paciente e consulte Histórico. Abra Solicitações e consulte Decisões. Entre como coordenador para consultar a auditoria e os indicadores individuais.
5. Para conferir reprovação e reenvio, cadastre um segundo paciente, envie a solicitação como funcionário, reprove com motivo como coordenador, corrija e reenvie como solicitante. Confirme que o ID e a criação permanecem. Aprove e compare a agenda com as dez datas exibidas.
6. Com uma sessão futura, cancele com justificativa. Consulte vagas e selecione uma sessão elegível. A realocação antecipa uma sessão existente. A competência de destino deve ter saldo quando houver mudança de mês.
7. Para frequência retroativa use um plano com sessões efetivamente vencidas. Presença exige início do turno. Falta exige término. As integrações do Maven exercitam esses limites, a expiração de atestados e o absenteísmo sem depender do calendário da apresentação.
8. Em Relatórios e indicadores, escolha competência, filtros e aba. Exporte o PDF e confira os valores contra o resultado de `GET /api/relatorios` na rota de cada relatório.

Com a CLI Bruno 4, execute a pasta abaixo a partir da raiz da coleção. Informe as variáveis usando um arquivo de ambiente privado, fora do Git, em formato JSON ou Bruno aceito pela CLI.

```bash
bru run '18 - Fluxo completo' --env-file /caminho/privado/local.json --bail
```

## Requisições por módulo

As pastas 00–17 servem à homologação dirigida. Selecione casos conforme o estado do banco e o perfil autenticado. Para cada nova sessão, obtenha `GET /api/auth/csrf` antes do login e novamente depois dele. Use o cookie recebido e o token do corpo no cabeçalho X-XSRF-TOKEN. Login e logout bem-sucedidos retornam 200. Requisições de usuário anônimo retornam 401 e operações proibidas retornam 403. A API preserva as notificações de terceiros e o histórico de auditoria.

Use os IDs das respostas de cadastro e listagem. Para o cenário de oitava presença da pasta 13, selecione um plano ativo com seis presenças, sessões 7–9 já iniciadas e uma décima sessão futura. Confirme a sessão autenticada, salve o plano como `planoId` e execute **Listar sessões de um plano** para obter os IDs e a data da décima. Para consultar elegíveis, selecione `vagaId` da lista de vagas. Configure datas de apresentação e reposição conforme o plano escolhido. Operações de usuário, senha ou cancelamento só devem ser executadas em registros preparados para essa finalidade.
