import React,{useRef,useEffect} from 'react';
import {Estado,useDados,Tabela} from './componentes';
export default function HistoricoPaciente({paciente,fechar}) {
 const ref=useRef(null);
 useEffect(()=>{ref.current.showModal();},[]);
 const planos=useDados('/planos-tratamento'),sessoes=useDados('/agendamentos-sessoes');
 return <dialog className="historico" ref={ref} onCancel={e=>{e.preventDefault();fechar();}}><div className="row"><h2>Histórico de tratamentos</h2><button onClick={fechar}>Fechar</button></div><h3>{paciente.nomeCompleto}</h3><h3>Planos</h3><Estado state={planos}>{dados=><Tabela dados={dados.filter(r=>r.pacienteId===paciente.id)} colunas={['especialidadeNome','grupo','aprovadoEm','statusPlano']}/>}</Estado>
 <h3>Sessões</h3><Estado state={sessoes}>{dados=><Tabela dados={dados.filter(r=>r.pacienteId===paciente.id).sort((a,b)=>b.dataAgendada.localeCompare(a.dataAgendada))} colunas={['dataAgendada','profissionalNome','status','statusPresenca','motivoCancelamento']}/>}</Estado></dialog>
}
