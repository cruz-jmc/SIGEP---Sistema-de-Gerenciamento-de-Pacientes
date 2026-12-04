import React,{useRef,useEffect} from 'react';
import {Estado,useDados,Tabela} from './componentes';
export default function Decisoes({solicitacao,fechar}){
 const ref=useRef(null);useEffect(()=>{ref.current.showModal();},[]);
 const state=useDados('/solicitacoes/'+solicitacao.id+'/decisoes');
 return <dialog className="historico" ref={ref} onCancel={e=>{e.preventDefault();fechar();}}><div className="row"><h2>Histórico de decisões</h2><button onClick={fechar}>Fechar</button></div><p>{solicitacao.pacienteNome} · {solicitacao.especialidadeNome}</p><Estado state={state}>{r=><Tabela dados={r} colunas={['registrado_em','resultado','revisor','justificativa']}/>}</Estado></dialog>;
}
