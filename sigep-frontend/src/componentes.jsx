import React,{useEffect,useState} from 'react';
import {api} from './api';
import {campos,exibir} from './catalogo';
export function useDados(path,revisao=0){
 const [state,set]=useState({loading:true});
 useEffect(()=>{let ativo=true;set({loading:true}); api(path).then(data=>ativo&&set({path,revisao,data})).catch(e=>ativo&&set({path,revisao,erro:e.message}));return()=>{ativo=false;};},[path,revisao]);
 return state.path===path && state.revisao===revisao?state:{loading:true};
}
export function Estado({state,children}){
 if(state.loading)return <p role="status">Carregando…</p>;
 if(state.erro)return <p role="alert">{state.erro}</p>;
 return children(state.data);
}
export function Tabela({dados,colunas,operacoes}){
 if(!dados.length)return <div className="empty">Nenhum registro encontrado.</div>;
 return <div className="scroll"><table><thead><tr>{colunas.map(k=><th key={k}>{campos[k]||k.replaceAll('_',' ')}</th>)}{operacoes&&<th>Ações</th>}</tr></thead><tbody>{dados.map((r,i)=><tr key={r.id??i}>{colunas.map(k=><td key={k}>{k==='ativo'?(r.ativo?'Ativo':'Inativo'):k==='lida'?(r.lida?'Lida':'Não lida'):exibir(r[k])}</td>)}{operacoes&&<td><div className="actions">{operacoes(r)}</div></td>}</tr>)}</tbody></table></div>;
}
export function Cartoes({valores}){
 return <div className="cards">{Object.entries(valores).map(([k,v])=><article key={k}><span>{k}</span><strong>{v??'—'}</strong></article>)}</div>;
}
