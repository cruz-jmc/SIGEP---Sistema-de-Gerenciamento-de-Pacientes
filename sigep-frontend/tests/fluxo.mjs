import assert from 'node:assert/strict';

// O fluxo usa a especialidade e as escalas cadastradas pela pasta 18 do Bruno.
export async function validarFluxo(browser,origem,vars) {
 assert.equal(origem.origin,'http://127.0.0.1:15173','A validação de escrita usa o proxy dedicado a sigep_test.');
 const contas={};
 for(const papel of ['coordenador','funcionario']){
   const ctx=await browser.newContext(),page=await ctx.newPage();
   await page.goto(origem.href);
   await page.getByLabel('E-mail institucional').fill(vars[papel+'Email']);
   await page.getByLabel('Senha',{exact:true}).fill(vars[papel+'Senha']);
   await page.getByRole('button',{name:'Entrar no sistema'}).click();
   await page.locator('nav').waitFor();
   contas[papel]={ctx,page};
 }
 const f=contas.funcionario.page,c=contas.coordenador.page;
 const navegar=async(page,nome)=>{await page.getByRole('link',{name:nome,exact:true}).click();await page.waitForLoadState('networkidle');};
 const dialog=page=>page.getByRole('dialog');
 const botao=(parent,nome)=>parent.getByRole('button',{name:nome,exact:true});
 const confirmar=async(page,nome='Confirmar')=>{
   await botao(dialog(page),nome).click();await page.waitForLoadState('networkidle');
   if(await dialog(page).getByRole('alert').count())throw Error(await dialog(page).getByRole('alert').textContent());
   await dialog(page).waitFor({state:'hidden'});
 };
 const stamp=String(Date.now()),paciente='Paciente navegador '+stamp;
 let cpf=stamp.slice(-9);
 for(let i=9;i<=10;i++){let soma=0;for(let j=0;j<i;j++)soma+=Number(cpf[j])*(i+1-j);cpf+=soma%11<2?0:11-soma%11;}
 const base='7'+stamp.slice(-12);let cns;
 for(let i=0;i<10;i++){let s=base+i,soma=0;for(let j=0;j<14;j++)soma+=Number(s[j])*(15-j);let dig=(11-soma%11)%11;if(dig<10){cns=s+dig;break;}}
 try{
   await navegar(f,'Cadastro de pacientes');await botao(f,'+ Novo paciente').click();
   for(const [label,valor] of Object.entries({'Nome completo':paciente,CPF:cpf,'Cartão SUS':cns,Nascimento:'2001-01-01',Telefone:'81900000000',Endereço:'Endereço de demonstração','UBS de origem':'UBS local'}))
     await dialog(f).getByLabel(label,{exact:true}).fill(valor);
   await confirmar(f);
   await navegar(f,'Solicitações de agendamento');await botao(f,'+ Solicitar agendamento').click();
   await dialog(f).getByLabel('Paciente',{exact:true}).selectOption({label:paciente});
   const lista=dialog(f).getByLabel('Especialidade',{exact:true});
   const opcao=await lista.locator('option').filter({hasText:'Fisioterapia'}).last().getAttribute('value');
   await lista.selectOption(opcao);
   const hoje=new Date();await dialog(f).getByLabel('Encaminhamento').fill(hoje.toISOString().slice(0,10));
   hoje.setUTCDate(hoje.getUTCDate()+2);
   await dialog(f).getByLabel('Data inicial').fill(hoje.toISOString().slice(0,10));
   await dialog(f).getByLabel('Turno').selectOption('MANHA');await confirmar(f);
   await navegar(c,'Solicitações de agendamento');
   const linha=page=>page.getByRole('row').filter({hasText:paciente});
   await botao(linha(c),'Reprovar').click();await dialog(c).getByLabel('Motivo').fill('Conferir dados do encaminhamento');await confirmar(c);
   await f.reload();await botao(linha(f),'Corrigir e reenviar').click();await confirmar(f);
   await c.reload();await botao(linha(c),'Analisar solicitação').click();await botao(dialog(c),'Consultar prévia').click();
   await dialog(c).getByRole('heading',{name:'Prévia do agendamento'}).waitFor();
   assert.equal(await dialog(c).locator('li').count(),10);await confirmar(c,'Aprovar solicitação');
   await navegar(c,'Planos de tratamento');await botao(linha(c),'Cancelar plano').click();
   await dialog(c).getByLabel('Motivo').fill('Pausa solicitada');await confirmar(c);
   await botao(linha(c),'Reativar plano').click();await dialog(c).getByLabel('Motivo').fill('Retomada confirmada');await confirmar(c);
   await navegar(f,'Sessões e frequência');assert.equal(await linha(f).count(),10);
   console.log('Cadastro, solicitação, reprovação, reenvio, prévia, aprovação, cancelamento e reativação OK');
 }finally{for(const {ctx} of Object.values(contas))await ctx.close();}
}
