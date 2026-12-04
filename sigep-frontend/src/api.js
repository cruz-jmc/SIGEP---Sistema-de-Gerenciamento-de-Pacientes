export async function api(path,method='GET',body) {
  const headers={Accept:'application/json'};
  if(method!=='GET'){
    const token=await api('/auth/csrf');
    headers[token.headerName]=token.token;
  }
  const form=body instanceof URLSearchParams;
  if(body!==undefined && !form) headers['Content-Type']=typeof body==='string'?'text/plain':'application/json';
  const response=await fetch('/api'+path,{method,headers,credentials:'same-origin',cache:'no-store',
    body:form||typeof body==='string'?body:JSON.stringify(body)});
  const text=await response.text();
  let data;
  try{data=JSON.parse(text);}catch{data=text;}
  if(!response.ok){
    if(response.status===401 && path!=='/auth/login') window.dispatchEvent(new Event('sessao-expirada'));
    const err=new Error(data?.erro || data?.mensagem || data?.message || data?.detail || (response.status===400 && typeof data==="object"?Object.entries(data).map(([campo,mensagem])=>campo+" — "+mensagem).join(". "):null) || (response.status===403?'Operação sem permissão.':response.status===401?'E-mail ou senha inválidos.':'Falha na operação ('+response.status+').'));
    err.status=response.status;
    throw err;
  }
  return data;
}
