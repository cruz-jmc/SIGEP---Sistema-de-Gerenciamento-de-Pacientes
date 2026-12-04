import React,{useEffect,useState,useRef} from 'react';
import {api} from './api';
import {campos,tipos,modulos,escolhas,referencias,exibir} from './catalogo';

export default function Modal({acao,fechar,concluir}){
 const [val,setVal]=useState(()=>Object.fromEntries(acao.fields.map(k=>[k,acao.initial?.[k]??''])));
 const [listas,setListas]=useState({}),[erro,setErro]=useState(''),[ocupado,setOcupado]=useState(false);
 const [previa,setPrevia]=useState(null);
 const ref=useRef(null);
 useEffect(()=>{ref.current.showModal();},[]);
 useEffect(()=>{
   let ativo=true;
   Promise.all(acao.fields.filter(k=>referencias[k]).map(async k=>[k,await api(acao.referencia||modulos[referencias[k]].path)]))
    .then(x=>ativo&&setListas(Object.fromEntries(x))).catch(e=>ativo&&setErro(e.message));
   return ()=>{ativo=false;};
 },[acao]);
 function alterar(k,v){setVal({...val,[k]:v});setPrevia(null);}
 async function enviar(e){
   e.preventDefault();setErro('');setOcupado(true);
   try{
     const payload={};
     for(const [k,v] of Object.entries(val)){
       if(v==='')continue;
       payload[k]=k==='datas'?v.trim().split(/\s+/):referencias[k]||tipos[k]==='number'?Number(v):v;
     }
     if(acao.previa && !previa){setPrevia(await api(acao.previa,'POST',payload));return;}
     if(previa){
       payload.profissionalId=previa.profissionalId;payload.grupoConfirmado=previa.grupo;
       payload.escalasConfirmadas=previa.datas.map(d=>d.escalaId);
     }
     await acao.run(payload);concluir();
   }catch(e){setErro(e.message);if(e.status===409)setPrevia(null);}finally{setOcupado(false);}
 }
 return <dialog ref={ref} onCancel={e=>{e.preventDefault();if(!ocupado)fechar();}}><form onSubmit={enviar}><div className="row"><h2>{acao.titulo}</h2><button aria-label="Fechar" type="button" onClick={fechar} disabled={ocupado}>×</button></div>
 {acao.contexto&&<p>{acao.contexto}</p>}
 {acao.fields.map(k=>{const required=!acao.opcionais?.includes(k); const common={value:val[k],required,onChange:e=>alterar(k,e.target.value)};
 return <label key={k}>{campos[k]||k}{!required?' (opcional)':''}
 {referencias[k]?<select {...common}><option value="">Selecione</option>{(listas[k]||[]).filter(r=>r.ativo!==false&&(k!=='agendamentoDestinoId'||acao.referencia||(r.status==='AGENDADA'&&r.statusPresenca==='PENDENTE'))&&(k!=='profissionalId'||!val.especialidadeId||!r.especialidadeId||Number(val.especialidadeId)===r.especialidadeId)).map(r=><option key={r.id} value={r.id}>{r.nome||r.nomeCompleto||[r.pacienteNome,exibir(r.dataAgendada),r.numeroSessao].join(' · ')}</option>)}</select>:
 escolhas[k]?<select {...common}><option value="">Selecione</option>{escolhas[k].map(x=><option key={x} value={x}>{exibir(x)}</option>)}</select>:
 ['motivo','datas','justificativa','notasAdministrativas','descricao'].includes(k)?<textarea {...common} rows={k==='datas'?5:2}/>:
 <input type={tipos[k]||'text'} {...common} min={k==='mesReferencia'||k==='pacientesPorTurno'?1:tipos[k]==='number'?0:undefined} max={k==='mesReferencia'?12:undefined} autoComplete={tipos[k]==='password'?'off':undefined}/>}</label>;})}
 {previa&&<section><h3>Prévia do agendamento</h3><p>{exibir(previa.grupo)} · Profissional {previa.profissionalId||'indisponível'}</p><ol>{previa.datas.map(d=><li key={d.data}>{exibir(d.data)} · {d.conflito||'Disponível'}</li>)}</ol></section>}
 {erro&&<p role="alert">{erro}</p>}<div className="actions"><button type="button" onClick={fechar} disabled={ocupado}>Voltar</button><button className="primary" disabled={ocupado||previa?.datas.some(d=>d.conflito)}>{ocupado?'Processando…':acao.previa&&!previa?'Consultar prévia':acao.botao||'Confirmar'}</button></div></form></dialog>
}
