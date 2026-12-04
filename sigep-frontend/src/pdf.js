import {jsPDF} from 'jspdf';
import {autoTable} from 'jspdf-autotable';
import {exibir} from './catalogo';
export function exportar(tipo,mes,dados,filtros){
 const doc=new jsPDF({orientation:'landscape'});
 const nome={frequencia:'Frequência',cotas:'Cotas mensais',solicitacoes:'Solicitações'}[tipo];
 doc.setFontSize(18);doc.text('SIGEP · '+nome,14,18);doc.setFontSize(10);
 doc.text('Competência '+mes.split('-').reverse().join('/')+'    '+filtros.join('   '),14,27,{maxWidth:266});
 function tabela(titulo,linhas,chaves,y){
   doc.setFontSize(12);doc.text(titulo,14,y);
   autoTable(doc,{startY:y+3,head:[chaves.map(([_,nome])=>nome)],body:linhas.map(r=>chaves.map(([k])=>exibir(r[k]))),
     headStyles:{fillColor:[7,25,65]},styles:{fontSize:9},margin:{top:16,bottom:16}});
 }
 if(tipo==='frequencia'){
   tabela('Frequência registrada',[dados.totais],[['presencas','Comparecimentos'],['justificadas','Justificadas'],['injustificadas','Injustificadas'],['aguardando_atestado','Aguardando atestado'],['percentual_presenca','Comparecimento (%)']],42);
   tabela('Matriz diária',dados.matriz,[['dia','Dia'],['profissional','Profissional'],['especialidade','Especialidade'],['sessoes','Sessões'],['presencas','Presenças'],['faltas','Faltas']],doc.lastAutoTable.finalY+10);
 }else if(tipo==='cotas')tabela('Consumo por especialidade',dados,[['especialidade','Especialidade'],['limite','Limite'],['consumo','Consumo'],['saldo','Saldo'],['percentual','Consumo (%)']],42);
 else tabela('Solicitações por data de criação',[dados],[['total','Total'],['pendentes','Pendentes'],['aprovadas','Aprovadas'],['rejeitadas','Reprovadas'],['percentual_aprovacao','Aprovação (%)']],42);
 const total=doc.getNumberOfPages();for(let i=1;i<=total;i++){doc.setPage(i);doc.setFontSize(9);doc.text(i+' / '+total,280,201,{align:'right'});}
 doc.save('SIGEP-'+tipo+'-'+mes+'.pdf');
}
