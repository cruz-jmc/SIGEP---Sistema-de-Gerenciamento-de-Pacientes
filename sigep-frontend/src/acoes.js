import {api} from './api';
import {modulos} from './catalogo';
export function acoes(tela,r,coord){
 const m=modulos[tela],base=m.path+'/'+r.id,lista=[];
 function add(titulo,method,path,fields=[],op={}){
   lista.push({titulo,fields,contexto:r.nomeCompleto||r.nome||r.pacienteNome||r.mensagem,run:b=>api(typeof path==='function'?path(b):path,method,op.body?op.body(b):fields.length?b:undefined),...op});
 }
 if(['pacientes','profissionais','especialidades','escalas','funcionarios','cotas'].includes(tela)&&(tela!=='cotas'||coord)&&(tela!=='funcionarios'||r.perfil!=='COORDENADOR')){
   add('Editar','PUT',base,m.form.filter(k=>k!=='senha'),{initial:r});
   if(['pacientes','funcionarios'].includes(tela))add(r.ativo?'Inativar':'Reativar',r.ativo?'DELETE':'PATCH',base+(r.ativo?'':'/reativar'));
   if(['profissionais','especialidades'].includes(tela))add(r.ativo?'Inativar':'Reativar','PATCH',base+'/ativo?ativo='+!r.ativo);
   if(tela==='escalas'&&r.ativo)add('Inativar','DELETE',base);
   if(tela==='escalas'&&!r.ativo)add('Reativar','PUT',base,[],{body:()=>({...Object.fromEntries(m.form.map(k=>[k,r[k]])),ativo:true})});
   if(tela==='especialidades'&&coord)add('Limite de complementares','PUT',b=>base+'/limite-complementares?limite='+b.limite,['limite'],{body:()=>undefined});
   if(tela==='funcionarios')add('Redefinir senha','PUT',base+'/senha',['senha']);
 }
 if(tela==='solicitacoes'){
   if(!coord&&r.statusSolicitacao==='REJEITADA')add('Corrigir e reenviar','PUT',base+'/reenviar',m.form,{initial:r,opcionais:['profissionalId']});
   if(coord&&r.statusSolicitacao==='PENDENTE'){
     add('Analisar solicitação','PATCH',base+'/aprovar',['profissionalId','datas','justificativa'],{initial:r,opcionais:['profissionalId','datas','justificativa'],previa:base+'/previa',botao:'Aprovar solicitação'});
     add('Reprovar','PATCH',base+'/rejeitar',['motivo'],{body:b=>b.motivo});
   }
 }
 if(tela==='sessoes'&&r.status==='AGENDADA'){
   if(r.statusPresenca==='PENDENTE'){
     add('Registrar frequência','PATCH',base+'/presenca',['status']);
     add('Cancelar sessão','PATCH',base+'/cancelar',['motivo']);
   }else{
     add('Corrigir frequência','PATCH',base+'/correcao',['status','justificativa']);
     if(['FALTA_PENDENTE_JUSTIFICATIVA','FALTA_NAO_JUSTIFICADA'].includes(r.statusPresenca))
       add('Registrar atestado','POST',base+'/atestado',['apresentadaEm','notasAdministrativas','justificativa'],{opcionais:['notasAdministrativas','justificativa']});
   }
 }
 if(tela==='planos'&&r.statusPlano==='ATIVO')add('Cancelar plano','PATCH',base+'/cancelar',['motivo']);
 if(tela==='planos'&&coord&&r.statusPlano?.startsWith('CANCELADO'))add('Reativar plano','PATCH',base+'/reativar',['motivo']);
 if(tela==='vagas')add('Realocar sessão','PATCH','/realocacoes/'+r.id+'/realocar',['agendamentoDestinoId'],{referencia:'/realocacoes/'+r.id+'/elegiveis'});
 if(tela==='pendencias')add('Resolver pendência','POST',base+'/resolver',r.tipo==='CORRECAO_PRESENCA'?['justificativa']:['data','justificativa']);
 if(tela==='notificacoes'){
   if(!r.lida)add('Marcar como lida','PATCH',base+'/lida');
   add('Excluir aviso','DELETE',base);
 }
 return lista;
}
