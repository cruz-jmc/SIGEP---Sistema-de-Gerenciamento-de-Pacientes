export const campos={
  nome:'Nome',nomeCompleto:'Nome completo',email:'E-mail',senha:'Senha inicial',senhaAtual:'Senha atual',novaSenha:'Nova senha',
  cpf:'CPF',cartaoSus:'Cartão SUS',telefone:'Telefone',endereco:'Endereço',ubsOrigem:'UBS de origem',dataNascimento:'Nascimento',
  descricao:'Descrição',conselho:'Conselho',registroConselho:'Registro no conselho',ativo:'Situação',perfil:'Perfil',
  profissionalId:'Profissional',especialidadeId:'Especialidade',pacienteId:'Paciente',pacienteNome:'Paciente',especialidadeNome:'Especialidade',profissionalNome:'Profissional',
  turno:'Turno',grupo:'Grupo',diaSemana:'Dia da semana',vigenciaInicio:'Início da vigência',vigenciaFim:'Fim da vigência',horaInicio:'Início do turno',horaFim:'Fim do turno',
  pacientesPorTurno:'Capacidade por turno',qtdCotaLimite:'Limite da cota',anoReferencia:'Ano',mesReferencia:'Mês',limite:'Limite',limiteComplementares:'Limite de complementares',
  encaminhadoEm:'Encaminhamento',dataAtendimentoInicial:'Data inicial',statusSolicitacao:'Situação',motivoRejeicao:'Motivo da rejeição',
  statusPlano:'Situação',criadoEm:'Criado em',numeroSessao:'Sessão',dataAgendada:'Data agendada',statusPresenca:'Frequência',
  dataDisponivel:'Data da vaga',agendamentoDestinoId:'Sessão a antecipar',mensagem:'Mensagem',criadaEm:'Recebida em',lida:'Leitura',
  ator:'Ator',acao:'Ação',registroId:'Registro',tabelaNome:'Tabela',justificativa:'Justificativa',motivo:'Motivo',apresentadaEm:'Apresentação do atestado',notasAdministrativas:'Notas administrativas',
  datas:'Dez datas confirmadas (uma por linha)',status:'Situação',tipo:'Tipo',data:'Data',criada_em:'Criada em',plano_id:'Plano',sessao_id:'Sessão',id:'ID'
};
const mod=(titulo,path,colunas,form=[],nome='Cadastrar')=>({titulo,path,colunas:colunas.split(' '),form:form.length?form.split(' '):[],nome});
export const modulos={
 pacientes:mod('Cadastro de pacientes','/pacientes','nomeCompleto cpf cartaoSus dataNascimento ubsOrigem ativo','nomeCompleto cpf cartaoSus dataNascimento telefone endereco ubsOrigem','Novo paciente'),
 profissionais:mod('Profissionais','/profissionais','nome conselho registroConselho ativo','nome conselho registroConselho especialidadeId','Novo profissional'),
 especialidades:mod('Especialidades','/especialidades','nome descricao limiteComplementares ativo','nome descricao','Nova especialidade'),
 escalas:mod('Escalas de atendimento','/escalas','profissionalNome especialidadeNome turno grupo diaSemana horaInicio horaFim pacientesPorTurno ativo','especialidadeId profissionalId grupo diaSemana turno horaInicio horaFim vigenciaInicio vigenciaFim pacientesPorTurno','Nova escala'),
 cotas:mod('Cotas mensais','/cotas','especialidadeNome mesReferencia anoReferencia qtdCotaLimite consumo saldo','especialidadeId mesReferencia anoReferencia qtdCotaLimite','Configurar cota'),
 solicitacoes:mod('Solicitações de agendamento','/solicitacoes','pacienteNome especialidadeNome profissionalNome encaminhadoEm dataAtendimentoInicial turno statusSolicitacao motivoRejeicao','pacienteId especialidadeId profissionalId encaminhadoEm turno dataAtendimentoInicial','Solicitar agendamento'),
 planos:mod('Planos de tratamento','/planos-tratamento','pacienteNome especialidadeNome grupo statusPlano aprovadoEm'),
 sessoes:mod('Sessões e frequência','/agendamentos-sessoes','pacienteNome especialidadeNome profissionalNome numeroSessao dataAgendada status statusPresenca'),
 vagas:mod('Vagas para realocação','/realocacoes/disponiveis','dataDisponivel profissionalNome especialidadeNome status'),
 funcionarios:mod('Gestão de funcionários','/usuarios','nome email perfil ativo','nome email senha','Novo funcionário'),
 notificacoes:mod('Notificações','/notificacoes','criadaEm mensagem lida'),
 pendencias:mod('Pendências de tratamento','/pendencias','tipo sessao_id plano_id motivo criada_em'),
 auditoria:mod('Auditoria','/auditorias/cronologica','criadoEm ator tabelaNome registroId acao justificativa')
};
export const titulos={inicio:'Painel de controle',agenda:'Agenda',relatorios:'Relatórios e indicadores',perfil:'Meu perfil',...Object.fromEntries(Object.entries(modulos).map(([k,m])=>[k,m.titulo]))};
export const referencias={pacienteId:'pacientes',especialidadeId:'especialidades',profissionalId:'profissionais',agendamentoDestinoId:'sessoes'};
export const escolhas={turno:['MANHA','TARDE'],grupo:['GRUPO_A','GRUPO_B'],diaSemana:['DOMINGO','SEGUNDA','TERCA','QUARTA','QUINTA','SEXTA','SABADO'],status:['COMPARECEU','FALTA_NAO_JUSTIFICADA']};
export const tipos={senha:'password',senhaAtual:'password',novaSenha:'password',email:'email',dataNascimento:'date',encaminhadoEm:'date',dataAtendimentoInicial:'date',vigenciaInicio:'date',vigenciaFim:'date',apresentadaEm:'date',data:'date',horaInicio:'time',horaFim:'time',qtdCotaLimite:'number',mesReferencia:'number',anoReferencia:'number',limite:'number',pacientesPorTurno:'number'};
export function exibir(v){
 if(v===null||v===undefined||v==='') return '—';
 if(typeof v==='boolean')return v?'Sim':'Não';
 if(typeof v==='string' && /^\d{4}-\d\d-\d\d/.test(v))return v.slice(0,10).split('-').reverse().join('/')+(v.includes('T')?' '+v.slice(11,16):'');
 if(typeof v==='string' && /^[A-Z_]+$/.test(v))return v.toLowerCase().replaceAll('_',' ');
 return String(v);
}
