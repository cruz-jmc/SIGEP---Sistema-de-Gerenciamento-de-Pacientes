import {chromium} from 'playwright-core';
import {validarFluxo} from './fluxo.mjs';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';

const origem=new URL(process.env.SIGEP_WEB_URL || 'http://127.0.0.1:15173');
assert.ok(['localhost','127.0.0.1'].includes(origem.hostname),'O teste exige uma interface local.');
const vars={coordenadorEmail:process.env.SIGEP_E2E_COORD_EMAIL,coordenadorSenha:process.env.SIGEP_E2E_COORD_SENHA,
            funcionarioEmail:process.env.SIGEP_E2E_FUNC_EMAIL,funcionarioSenha:process.env.SIGEP_E2E_FUNC_SENHA};
assert.ok(Object.values(vars).every(Boolean),'Informe as credenciais dos dois perfis de demonstração no ambiente.');
(async()=>{
 const browser=await chromium.launch({executablePath:process.env.SIGEP_BROWSER || '/usr/bin/brave-browser',headless:true});
 try{
 for(const role of ['coordenador','funcionario']){
  const ctx=await browser.newContext({locale:'pt-BR'}),page=await ctx.newPage();
  const errors=[];page.on('pageerror',e=>errors.push(e.message));
  await page.goto(origem.href);
  await page.getByLabel('E-mail institucional').fill(vars[role+'Email']);
  await page.getByLabel('Senha',{exact:true}).fill(vars[role+'Senha']);
  await page.getByRole('button',{name:'Entrar no sistema'}).click();
  await page.locator('nav').waitFor();
  const links=await page.locator('nav a').allTextContents();
  for(const item of links){
   await page.getByRole('link',{name:item,exact:true}).click();await page.waitForLoadState('networkidle');
   if(await page.getByRole('alert').count())throw Error(item+': '+await page.getByRole('alert').first().textContent());
   if(item==='Cadastro de pacientes'){
    await page.getByRole('button',{name:'Histórico',exact:true}).first().click();
    await page.locator('dialog table').first().waitFor();await page.getByRole('button',{name:'Fechar'}).click();
   }
   if(item==='Solicitações de agendamento'){
    await page.getByRole('button',{name:'Decisões',exact:true}).first().click();
    await page.locator('dialog tbody tr').first().waitFor();
    await page.getByRole('button',{name:'Fechar'}).click();
   }
   if(item==='Relatórios e indicadores') for(const nome of ['Cotas','Solicitações','Frequência']){
    await page.getByRole('button',{name:nome,exact:true}).click();await page.waitForLoadState('networkidle');
    if(await page.getByRole('alert').count())throw Error('Relatório '+nome);
    const baixar=page.waitForEvent('download');
    await page.getByRole('button',{name:'Exportar PDF'}).click();
    const arquivo=await baixar;
    const pdf=await readFile(await arquivo.path());
    assert.equal(pdf.subarray(0,5).toString(),'%PDF-');
   }
  }
  if(errors.length)throw Error(errors.join('\n'));
  await page.getByRole('button',{name:'Sair',exact:true}).click();
  await page.getByRole('button',{name:'Entrar no sistema'}).waitFor();
  console.log(role,links.length,'telas, históricos, PDFs e logout OK');
  await ctx.close();
 }
 if(process.env.SIGEP_E2E_ESCRITA==='1')await validarFluxo(browser,origem,vars);
 }finally{await browser.close();}
})().catch(e=>{console.error(e.message);process.exitCode=1});
