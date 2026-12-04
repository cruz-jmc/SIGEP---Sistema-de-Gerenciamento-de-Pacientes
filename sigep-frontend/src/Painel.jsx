import React from 'react';
import {Cartoes,Estado,useDados,Tabela} from './componentes';
export default function Painel({coord}){
 const [ano,mes]=new Intl.DateTimeFormat('sv-SE',{timeZone:'America/Recife'}).format(new Date()).split('-');
 const periodo='?ano='+ano+'&mes='+mes;
 const pedidos=useDados('/solicitacoes'),avisos=useDados('/notificacoes'),frequencia=useDados('/relatorios/frequencia'+periodo),indicadores=useDados('/relatorios/solicitacoes'+periodo);
 return <><h1>Painel de controle</h1><div className="dashboard">
 <section className="panel destaque"><h2>{coord?'Solicitações aguardando análise':'Minhas solicitações'}</h2><Estado state={pedidos}>{rows=><><strong className="numero">{coord?rows.filter(x=>x.statusSolicitacao==='PENDENTE').length:rows.length}</strong><a href="#solicitacoes">{coord?'Analisar solicitações':'Acompanhar solicitações'}</a></>}</Estado></section>
 <section className="panel"><h2>Atendimentos do mês</h2><Estado state={frequencia}>{r=><><strong className="numero">{r.totais.presencas}</strong><a href="#agenda">Consultar agenda</a></>}</Estado></section>
 <section className="panel"><h2>Atividades recentes</h2><Estado state={pedidos}>{rows=><Tabela dados={[...rows].sort((a,b)=>b.id-a.id).slice(0,5)} colunas={['pacienteNome','especialidadeNome','statusSolicitacao']}/>}</Estado></section>
 <section className="panel"><h2>Avisos internos</h2><Estado state={avisos}>{rows=>rows.some(n=>!n.lida)?<ul>{rows.filter(n=>!n.lida).slice(0,5).map(n=><li key={n.id}>{n.mensagem}</li>)}</ul>:<p>Nenhum aviso pendente de leitura.</p>}</Estado><a href="#notificacoes">Abrir notificações</a></section>
 <section className="panel"><h2>{coord?'Solicitações do mês':'Meus indicadores do mês'}</h2><Estado state={indicadores}>{r=><Cartoes valores={{Pendentes:r.pendentes,Aprovadas:r.aprovadas,Reprovadas:r.rejeitadas,'Aprovação (%)':r.percentual_aprovacao}}/>}</Estado></section></div></>;
}
