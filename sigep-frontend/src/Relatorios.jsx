import React,{useState} from 'react';
import {useDados,Estado,Tabela,Cartoes} from './componentes';
function MesAtual(){return new Intl.DateTimeFormat('sv-SE',{timeZone:'America/Recife'}).format(new Date()).slice(0,7);}
export function Relatorios({tela,coord}){
 const [mes,setMes]=useState(MesAtual),[esp,setEsp]=useState(''),[pro,setPro]=useState(''),[status,setStatus]=useState(''),[func,setFunc]=useState('');
 const [situacao,setSituacao]=useState('');
 const [erroPdf,setErroPdf]=useState('');
 const [aba,setAba]=useState('frequencia');
 const rel=tela==='agenda'?'agenda':tela==='inicio'?'frequencia':aba;
 const [ano,numero]=mes.split('-'),params=new URLSearchParams({ano,mes:numero});
 if(esp)params.set('especialidade',esp);
 if(pro&&rel!=='cotas')params.set('profissional',pro);
 if(status&&['agenda','frequencia'].includes(rel))params.set('status',status);
 if(situacao&&rel==='solicitacoes')params.set('situacao',situacao);
 if(func&&coord&&rel==='solicitacoes')params.set('funcionario',func);
 const dados=useDados('/relatorios/'+rel+'?'+params);
 const especialidades=useDados('/especialidades'),profissionais=useDados('/profissionais');
 async function baixar(){
   setErroPdf('');
   try{
     const {exportar}=await import('./pdf');
     const filtros=[esp&&('Especialidade: '+(especialidades.data?.find(x=>x.id===Number(esp))?.nome||esp)),pro&&rel!=='cotas'&&('Profissional: '+(profissionais.data?.find(x=>x.id===Number(pro))?.nome||pro)),status,func&&rel==='solicitacoes'&&('Funcionário '+func)].filter(Boolean);
     exportar(rel,mes,dados.data,filtros);
   }catch(e){setErroPdf(e.message);}
 }
 return <>{erroPdf&&<p role="alert">{erroPdf}</p>}<div className="row"><h1>{tela==='inicio'?'Painel de controle':tela==='agenda'?'Agenda de atendimento':'Relatórios e indicadores'}</h1>{tela==='relatorios'&&<button disabled={!dados.data} onClick={baixar}>Exportar PDF</button>}</div>
 {tela==='relatorios'&&<div className="tabs">{Object.entries({frequencia:'Frequência',cotas:'Cotas',solicitacoes:'Solicitações'}).map(([k,v])=><button className={aba===k?'selected':''} key={k} onClick={()=>setAba(k)}>{v}</button>)}</div>}
 <div className="filters"><label>Competência<input type="month" value={mes} onChange={e=>e.target.value&&setMes(e.target.value)}/></label>
 <label>Especialidade<select value={esp} onChange={e=>setEsp(e.target.value)}><option value="">Todas</option>{especialidades.data?.map(x=><option value={x.id} key={x.id}>{x.nome}</option>)}</select></label>
 {rel!=='cotas'&&<label>Profissional<select value={pro} onChange={e=>setPro(e.target.value)}><option value="">Todos</option>{profissionais.data?.map(x=><option key={x.id} value={x.id}>{x.nome}</option>)}</select></label>}
 {['agenda','frequencia'].includes(rel)&&<label>Frequência<select value={status} onChange={e=>setStatus(e.target.value)}>{Object.entries({'':'Todas',PENDENTE:'Pendente',COMPARECEU:'Compareceu',FALTA_NAO_JUSTIFICADA:'Falta injustificada',FALTA_JUSTIFICADA_POR_ATESTADO:'Falta justificada',FALTA_PENDENTE_JUSTIFICATIVA:'Aguardando atestado'}).map(([k,v])=><option key={k} value={k}>{v}</option>)}</select></label>}
 {rel==='solicitacoes'&&<label>Situação<select value={situacao} onChange={e=>setSituacao(e.target.value)}><option value="">Todas</option><option value="PENDENTE">Pendentes</option><option value="APROVADA">Aprovadas</option><option value="REJEITADA">Reprovadas</option></select></label>}
 {rel==='solicitacoes'&&coord&&<Funcionarios valor={func} set={setFunc}/>}</div>
 {[especialidades.erro,profissionais.erro].filter(Boolean).map((m,i)=><p role="alert" key={i}>{m}</p>)}
 <Estado state={dados}>{r=>{
 if(rel==='agenda')return <Tabela dados={r} colunas={['data_agendada','hora_inicio','paciente','profissional','especialidade','turno','grupo','status','status_presenca']}/>;
 if(rel==='cotas')return <Tabela dados={r} colunas={['especialidade','limite','consumo','saldo','percentual']}/>;
 if(rel==='solicitacoes')return <Cartoes valores={{Solicitações:r.total,Pendentes:r.pendentes,Aprovadas:r.aprovadas,Reprovadas:r.rejeitadas,'Aprovação (%)':r.percentual_aprovacao}}/>;
 return <><Cartoes valores={{Comparecimentos:r.totais.presencas,'Faltas registradas':r.totais.faltas,'Comparecimento (%)':r.totais.percentual_presenca,'Absenteísmo (%)':r.totais.percentual_falta}}/>
 <div className="panel"><h2>Frequência por especialidade</h2><Cartoes valores={{Justificadas:r.totais.justificadas,Injustificadas:r.totais.injustificadas,'Aguardando atestado':r.totais.aguardando_atestado}}/>
 <Tabela dados={r.matriz} colunas={['dia','profissional','especialidade','sessoes','presencas','faltas']}/></div></>;
 }}</Estado></>;
}
function Funcionarios({valor,set}){
 const usuarios=useDados('/usuarios');return <label>Funcionário<select value={valor} onChange={e=>set(e.target.value)}><option value="">Todos</option>{usuarios.data?.filter(x=>x.perfil==='FUNCIONARIO').map(x=><option key={x.id} value={x.id}>{x.nome}</option>)}</select>{usuarios.erro&&<span role="alert">{usuarios.erro}</span>}</label>
}
