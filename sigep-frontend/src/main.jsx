import React,{useEffect,useState} from 'react';
import {createRoot} from 'react-dom/client';
import {api} from './api';
import {acoes} from './acoes';
import {modulos,titulos} from './catalogo';
import {Relatorios} from './Relatorios';
import {Estado,useDados,Tabela,Cartoes} from './componentes';
import Modal from './Modal';
import Decisoes from './Decisoes';
import Painel from './Painel';
import HistoricoPaciente from './HistoricoPaciente';
import './style.css';

function Login({entrar}){
 const [erro,setErro]=useState(''),[ocupado,setOcupado]=useState(false),[perfil,setPerfil]=useState('');
 async function login(e){e.preventDefault();setOcupado(true);setErro('');try{await api('/auth/login','POST',new URLSearchParams(new FormData(e.target)));const usuario=await api('/auth/me');if(perfil&&!usuario.permissoes.includes('ROLE_'+perfil)){await api('/auth/logout','POST');throw new Error('Selecione o perfil associado à sua conta.');}entrar(usuario);}catch(e){setErro(e.message);}finally{setOcupado(false);}}
 return <main className="login"><div className="brand"><img src="/marca-sigep.png" alt="SIGEP, Sistema de Gerenciamento de Pacientes"/></div><section><form onSubmit={login}><h1>Bem-vindo ao SIGEP</h1><p>Acesse sua conta institucional</p><fieldset className="perfis"><legend>Perfil de acesso</legend>{[['COORDENADOR','Coordenação geral'],['FUNCIONARIO','Atendimento e recepção']].map(([k,t])=><label key={k}><input type="radio" checked={perfil===k} onChange={()=>setPerfil(k)}/>{t}</label>)}</fieldset><label>E-mail institucional<input type="email" name="email" autoComplete="username" required autoFocus/></label><label>Senha<input type="password" name="password" autoComplete="current-password" required/></label>{erro&&<p role="alert">{erro}</p>}<button className="gold" disabled={ocupado}>{ocupado?'Entrando…':'Entrar no sistema'}</button></form></section></main>
}
function Cadastro({tela,coord,abrir,revisao}){
 const [paciente,setPaciente]=useState(null),[pedido,setPedido]=useState(null);
 const m=modulos[tela], [busca,setBusca]=useState(''),[criterio,setCriterio]=useState('DATA_MAIS_PROXIMA'),[sugerir,setSugerir]=useState(false);
 const path=tela==='vagas'?(sugerir?'/realocacoes/sugerir':m.path)+'?criterio='+criterio:m.path;
 const state=useDados(path,revisao);
 const podeCriar=m.form.length>0&&(tela!=='cotas'||coord)&&(tela!=='solicitacoes'||!coord);
 return <><div className="row"><h1>{m.titulo}</h1>{podeCriar&&<button className="primary" onClick={()=>abrir({titulo:m.nome,fields:m.form,opcionais:tela==='solicitacoes'?['profissionalId']:[],run:b=>api(m.path,'POST',b)})}>+ {m.nome}</button>}</div>
 <Estado state={state}>{res=>{const lista=Array.isArray(res)?res:res?[res]:[];
 const ativos=lista.filter(x=>x.ativo).length;
 return <>{['pacientes','funcionarios','profissionais'].includes(tela)&&<Cartoes valores={{'Total de registros':lista.length,Ativos:ativos,Inativos:lista.length-ativos}}/>}
 <div className="panel"><div className="filters"><label>Pesquisar<input type="search" placeholder="Nome, situação ou identificador" value={busca} onChange={e=>setBusca(e.target.value)}/></label>
 {tela==='vagas'&&<><label>Prioridade<select value={criterio} onChange={e=>setCriterio(e.target.value)}><option value="DATA_MAIS_PROXIMA">Data mais próxima</option><option value="ORDEM_DISPONIBILIZACAO">Ordem de disponibilização</option></select></label><button onClick={()=>setSugerir(!sugerir)}>{sugerir?'Ver todas':'Sugerir vaga'}</button></>}</div>
 <Tabela dados={lista.filter(x=>[x.id,...m.colunas.map(k=>x[k])].some(v=>String(v??'').toLocaleLowerCase('pt-BR').includes(busca.toLocaleLowerCase('pt-BR'))))} colunas={m.colunas} operacoes={tela==='auditoria'?undefined:r=><>{tela==='solicitacoes'&&<button onClick={()=>setPedido(r)}>Decisões</button>}{tela==='pacientes'&&<button onClick={()=>setPaciente(r)}>Histórico</button>}{acoes(tela,r,coord).map(a=><button key={a.titulo} onClick={()=>abrir(a)}>{a.titulo}</button>)}</>}/></div></>}}</Estado>{pedido&&<Decisoes solicitacao={pedido} fechar={()=>setPedido(null)}/ >}{paciente&&<HistoricoPaciente paciente={paciente} fechar={()=>setPaciente(null)}/>}</>
}
function App(){
 const [user,setUser]=useState(undefined),[erro,setErro]=useState(''),[acao,setAcao]=useState(null),[rev,setRev]=useState(0),[msg,setMsg]=useState(''),[rota,setRota]=useState(location.hash.slice(1)||'inicio');
 async function iniciar(){setErro('');try{setUser(await api('/auth/me'));}catch(e){if(e.status===401)setUser(null);else setErro(e.message);}}
 useEffect(()=>{iniciar();const navegar=()=>{setRota(location.hash.slice(1)||'inicio');setAcao(null);setMsg('');};const expirar=()=>{setAcao(null);setUser(null);};window.addEventListener('hashchange',navegar);window.addEventListener('sessao-expirada',expirar);return()=>{window.removeEventListener('hashchange',navegar);window.removeEventListener('sessao-expirada',expirar);};},[]);
 if(user===undefined)return <main><h1>SIGEP</h1>{erro?<><p role="alert">{erro}</p><button onClick={iniciar}>Tentar novamente</button></>:<p>Verificando sessão…</p>}</main>;
 if(!user)return <Login entrar={u=>{setUser(u);location.hash='inicio';}}/>;
 const coord=user.permissoes.includes('ROLE_COORDENADOR');
 const itens=['inicio','agenda','solicitacoes','pacientes','profissionais','especialidades','escalas','cotas','planos','sessoes','vagas',...(coord?['pendencias','funcionarios']:[]),'relatorios','notificacoes',...(coord?['auditoria']:[]),'perfil'];
 const tela=itens.includes(rota)?rota:'inicio';
 return <div className="shell"><aside><strong className="wordmark">SIGEP</strong><nav aria-label="Navegação principal">{itens.map(k=><a aria-current={tela===k?'page':undefined} key={k} href={'#'+k}>{titulos[k]}</a>)}</nav><footer>{coord?'Coordenador':'Funcionário'}<small>{user.email}</small><button onClick={async()=>{try{await api('/auth/logout','POST');setUser(null);}catch(e){setErro(e.message);}}}>Sair</button></footer></aside><main><header>Sistema de Gerenciamento de Pacientes <span>/ {titulos[tela]}</span></header>{msg&&<p role="status">{msg}</p>}{erro&&<p role="alert">{erro}</p>}
 {tela==='inicio'?<Painel coord={coord}/>:['agenda','relatorios'].includes(tela)?<Relatorios key={tela} tela={tela} coord={coord}/>:tela==='perfil'?<><h1>Meu perfil</h1><section className="panel"><p>{user.email}</p><button onClick={()=>setAcao({titulo:'Atualizar credenciais',fields:['nome','email','senhaAtual','novaSenha'],initial:{email:user.email,nome:user.nome},run:async b=>{await api('/usuarios/me/credenciais','PUT',b);setUser(null);}})}>Alterar credenciais</button></section></>:<Cadastro key={tela} tela={tela} coord={coord} abrir={setAcao} revisao={rev}/>}
 {acao&&<Modal acao={acao} fechar={()=>setAcao(null)} concluir={()=>{setAcao(null);setRev(rev+1);setMsg('Operação concluída.');}}/>}</main></div>;
}
createRoot(document.getElementById('root')).render(<App/>);
