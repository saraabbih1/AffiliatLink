const fs=require('fs');
const path=require('path');
const crypto=require('crypto');
const http=require('http');
const net=require('net');
const cp=require('child_process');
// Runs the saved collection against disposable local services. No user database.
const root=path.resolve(__dirname,'..');
const runId=crypto.randomUUID().replace(/-/g,'').slice(0,12);
const startedAtUtc=new Date().toISOString();
const dir=path.join(root,'logs/postman-live',runId);
const collection=path.join(dir,'collection-v3');
const windowsCli=path.join(process.env.LOCALAPPDATA||'','Microsoft/WindowsApps/postman.exe');
const cli=process.env.POSTMAN_CLI||(process.platform==='win32'?(fs.existsSync(windowsCli)?windowsCli:'postman.exe'):'postman');
const cliJar=path.join(root,'target/cli/AffiliatLink-0.0.1-SNAPSHOT.jar');
const jar=process.env.AFFILIATE_JAR||(fs.existsSync(cliJar)?cliJar:path.join(root,'target/AffiliatLink-0.0.1-SNAPSHOT.jar'));
const dbName='affiliate-postman-'+runId;
const smtpName='affiliate-postman-mail-'+runId;
const secret=()=>crypto.randomBytes(32).toString('base64');
const suffix='postman-'+runId;
const adminPassword=crypto.randomUUID();
const adminEmail='admin.'+suffix+'@example.test';
const bootstrapEmail='bootstrap.'+suffix+'@example.test';
const dbPassword=crypto.randomBytes(32).toString('hex');
const jwtSecret=secret(),ipSecret=secret();
let java=null,dbId=null,smtpId=null;
const sleep=ms=>new Promise(resolve=>setTimeout(resolve,ms));
function exec(file,args,options={}) {
  const r=cp.spawnSync(file,args,{cwd:root,encoding:'utf8',windowsHide:true,timeout:120000,...options});
  if(r.error)throw r.error;
  if(r.status!==0)throw new Error(file+' failed ('+r.status+'): '+(r.stderr||r.stdout||'').slice(0,1200));
  return r.stdout.trim();
}
function db(sql){return exec('docker',['exec','-i',dbName,'psql','-U','postman_test','-d','affiliate_postman','-X','-q','-t','-A','-v','ON_ERROR_STOP=1'],{input:sql});}
function request(method,route,body,token) {
  return new Promise((resolve,reject)=>{
    const data=body===undefined?null:JSON.stringify(body);
    const headers={'Content-Type':'application/json'};
    if(data)headers['Content-Length']=Buffer.byteLength(data);
    if(token)headers.Authorization='Bearer '+token;
    const req=http.request(base+route,{method,headers,timeout:20000},res=>{
      let text='';res.on('data',chunk=>text+=chunk);res.on('end',()=>{
        try{resolve({status:res.statusCode,json:text?JSON.parse(text):null});}catch{reject(new Error('Non-JSON response on '+route));}
      });
    });
    req.on('error',reject);req.on('timeout',()=>req.destroy(new Error('API timeout')));
    if(data)req.write(data);req.end();
  });
}
async function freePort(){return new Promise((resolve,reject)=>{const s=net.createServer();s.once('error',reject);s.listen(0,'127.0.0.1',()=>{const port=s.address().port;s.close(()=>resolve(port));});});}
let port,base,pgPort,mailPort;
async function startApi(quota,phase) {
  const out=fs.openSync(path.join(dir,'api-'+phase+'.stdout.log'),'w');
  const err=fs.openSync(path.join(dir,'api-'+phase+'.stderr.log'),'w');
  const env={...process.env,DB_URL:'jdbc:postgresql://127.0.0.1:'+pgPort+'/affiliate_postman',DB_USERNAME:'postman_test',DB_PASSWORD:dbPassword,
    AUTH_JWT_SECRET:jwtSecret,AFFILIATE_IP_HASH_SECRET_BASE64:ipSecret,AFFILIATE_PUBLIC_BASE_URL:base,AFFILIATE_POSTBACK_MAX_PER_MINUTE:String(quota),
    SMTP_HOST:'127.0.0.1',SMTP_PORT:String(mailPort),SMTP_AUTH:'false',SMTP_STARTTLS:'false',SMTP_USERNAME:'',SMTP_PASSWORD:''};
  java=cp.spawn('java',['-jar',jar,'--server.address=127.0.0.1','--server.port='+port,'--spring.docker.compose.enabled=false','--logging.level.root=WARN','--logging.file.name='+path.join(dir,'api-'+phase+'.log')],
    {cwd:root,env,stdio:['ignore',out,err],windowsHide:true});
  fs.closeSync(out);fs.closeSync(err);
  java.once('error',error=>console.error('API process failed: '+error.message));
  for(let i=0;i<240;i++){
    if(java.exitCode!==null)throw new Error('API stopped before readiness; inspect ignored API logs');
    try{if((await request('GET','/api/offres')).status===401){console.log('API ready; quota='+quota);return;}}catch{}
    await sleep(500);
  }
  throw new Error('API readiness timed out');
}
async function stopApi(){if(java){const p=java;java=null;if(p.exitCode===null && p.signalCode===null){p.kill();await Promise.race([new Promise(resolve=>p.once('exit',resolve)),sleep(15000)]);if(p.exitCode===null && p.signalCode===null)throw new Error('API process did not stop');}}}
function configure(values){
  const file=path.join(collection,'.resources/definition.yaml');
  let content=fs.readFileSync(file,'utf8');
  if(!/^variables:[\s\S]*?^scripts:/m.test(content))throw new Error('Unexpected migrated definition');
  content=content.replace(/^variables:[\s\S]*?(?=^scripts:)/m,'variables: '+JSON.stringify(values)+'\n');
  fs.writeFileSync(file,content);
}
async function runFolders(names,phase){
  const args=['collection','run',collection,'--no-report-events','--ignore-redirects','--timeout-request','20000','--disable-unicode'];
  for(const name of names)args.push('-i',name);
  const log=fs.openSync(path.join(dir,'postman-'+phase+'.log'),'w');
  const child=cp.spawn(cli,args,{cwd:root,stdio:['ignore',log,log],windowsHide:true,timeout:180000});
  fs.closeSync(log);
  const code=await new Promise((resolve,reject)=>{child.once('error',reject);child.once('exit',resolve);});
  const text=fs.readFileSync(path.join(dir,'postman-'+phase+'.log'),'utf8');
  const count=name=>{
    const match=text.match(new RegExp('\\|\\s*'+name+'\\s*\\|\\s*(\\d+)\\s*\\|\\s*(\\d+)\\s*\\|'));
    if(!match)throw new Error('Missing CLI counters for '+phase+'/'+name+'; inspect ignored log');
    return {executed:Number(match[1]),failed:Number(match[2])};
  };
  const result={name:phase,exitCode:code,requests:count('requests'),assertions:count('assertions'),scripts:count('test-scripts')};
  console.log(JSON.stringify(result));
  if(code!==0||result.requests.failed||result.assertions.failed||result.scripts.failed)throw new Error('Saved Postman assertions failed in '+phase);
  return result;
}
async function login(email,password){const r=await request('POST','/api/auth/login',{email,password});if(r.status!==200)throw new Error('Fixture login failed: '+r.status);return r.json.accessToken;}
const initial={};
const source=JSON.parse(fs.readFileSync(path.join(root,'docs/affiliate/affiliate.postman_collection.json'),'utf8'));
for(const v of source.variable)initial[v.key]=v.value;
Object.assign(initial,{demo_suffix:suffix,demo_password:crypto.randomUUID(),admin_email:adminEmail,admin_password:adminPassword,missing_click_id:crypto.randomUUID()});
for(const role of ['advertiser','other','publisher','pending'])initial[role+'_email']=role+'.'+suffix+'@example.test';
for(const key of ['order_1','order_2','order_foreign','order_unknown','order_wrong_type','order_forbidden','order_other_quota'])initial[key]=key+'-'+suffix;
async function capturePhaseState(){
  const state=JSON.parse(db(`select json_build_object(
    'accounts',(select json_agg(json_build_object('id',id,'profile_id',profile_id,'login_email',login_email)) from auth_accounts),
    'participations',(select json_agg(json_build_object('id',id,'publisher_id',publisher_id,'campaign_id',campaign_id,'code',code)) from affiliate_participations),
    'conversions',(select json_agg(json_build_object('id',id,'advertiser_id',advertiser_id,'order_id',order_id,'click_id',click_id)) from affiliate_conversions),
    'commissions',(select json_agg(json_build_object('id',id,'conversion_id',conversion_id)) from affiliate_commissions),
    'campaigns',(select json_agg(json_build_object('id',id,'offer_id',offer_id)) from offer_campaigns));`));
  const values={...initial};
  values.admin_token=await login(adminEmail,adminPassword);
  for(const role of ['advertiser','other','publisher','pending']){
    const account=state.accounts.find(a=>a.login_email===initial[role+'_email']);
    if(!account)throw new Error('Missing fixture account '+role);
    values[role+'_id']=String(account.profile_id);
    values[role+'_token']=await login(initial[role+'_email'],initial.demo_password);
  }
  const p=(state.participations||[]).find(p=>String(p.publisher_id)===values.publisher_id);
  if(!p)throw new Error('Missing first phase participation');
  values.code=p.code;values.campaign_id=String(p.campaign_id);values.participation_id=String(p.id);values.affiliate_link=base+'/r/'+p.code;
  values.offer_id=String(state.campaigns.find(c=>c.id===p.campaign_id).offer_id);
  const conversion=state.conversions.find(c=>c.order_id===initial.order_1);
  if(!conversion)throw new Error('Missing idempotent conversion');
  values.click_id=conversion.click_id;values.conversion_id=String(conversion.id);
  values.commission_id=String(state.commissions.find(c=>c.conversion_id===conversion.id).id);
  const second=state.conversions.find(c=>c.order_id===initial.order_2);
  if(second){values.conversion_2_id=String(second.id);values.commission_2_id=String(state.commissions.find(c=>c.conversion_id===second.id).id);}
  return values;
}
function validateStructuredLogs(state){
  const privateValues=[jwtSecret,ipSecret,dbPassword,adminPassword,initial.demo_password,adminEmail,bootstrapEmail,
    ...Object.entries(initial).filter(([key])=>key.endsWith('_email')||key.startsWith('order_')).map(([,value])=>value),
    ...Object.entries(state).filter(([key])=>key.endsWith('_token')||key==='click_id').map(([,value])=>value)]
    .filter(value=>typeof value==='string'&&value.length>6);
  const events={},traceIds={};let jsonRecords=0,correlatedPostbackLogs=0;
  for(const phase of ['standard','quota5']){
    const text=fs.readFileSync(path.join(dir,'api-'+phase+'.log'),'utf8');
    if(privateValues.some(value=>text.includes(value)))throw new Error('Sensitive fixture detected in application log');
    for(const line of text.split(/\r?\n/).filter(Boolean)){
      let record;try{record=JSON.parse(line);}catch{throw new Error('Application log is not structured JSON');}
      jsonRecords++;
      if(record.event)events[record.event]=(events[record.event]||0)+1;
      if(record.event==='affiliate.postback'&&/^[a-f0-9]{32}$/.test(record.traceId||'')&&/^[a-f0-9]{16}$/.test(record.spanId||'')){
        correlatedPostbackLogs++;
        if(['accepted','duplicate','refused'].includes(record.result)&&(record.logger_name||'').endsWith('.ConversionService'))traceIds[record.result]=record.traceId;
      }
    }
  }
  for(const event of ['affiliate.click','affiliate.postback','affiliate.commission.created','affiliate.commission.decision','affiliate.campaign.paused'])
    if(!events[event])throw new Error('Missing structured business event '+event);
  if(process.env.TELEMETRY_ENABLED==='true'&&correlatedPostbackLogs!==events['affiliate.postback'])throw new Error('Postback logs are missing trace correlation');
  return {jsonRecords,events,correlatedPostbackLogs,traceIds,privacyChecksPassed:true};
}
async function main(){
  fs.mkdirSync(dir,{recursive:true});
  exec('git',['check-ignore',path.join(dir,'fixture-state.json')]);
  if(!fs.existsSync(jar))throw new Error('Run mvn clean verify before this demonstration');
  const cliVersion=exec(cli,['--version']);
  exec(cli,['collection','migrate',path.join(root,'docs/affiliate/affiliate.postman_collection.json'),'-o',collection]);
  exec(cli,['collection','lint',collection]);
  port=await freePort();base='http://127.0.0.1:'+port;initial.base_url=base;
  dbId=exec('docker',['run','-d','--rm','--name',dbName,'--label','affiliate.postman.run='+runId,'-e','POSTGRES_PASSWORD','-e','POSTGRES_DB=affiliate_postman','-e','POSTGRES_USER=postman_test','-p','127.0.0.1::5432','postgres:17'],{env:{...process.env,POSTGRES_PASSWORD:dbPassword}});
  smtpId=exec('docker',['run','-d','--rm','--name',smtpName,'--label','affiliate.postman.run='+runId,'-p','127.0.0.1::1025','axllent/mailpit:latest']);
  pgPort=exec('docker',['port',dbName,'5432/tcp']).split(':').pop();
  mailPort=exec('docker',['port',smtpName,'1025/tcp']).split(':').pop();
  console.log(JSON.stringify({runId,api:base,database:'disposable PostgreSQL17',smtp:'isolated Mailpit',cliVersion,reportEvents:false}));
  await startApi(60,'standard');
  const registered=await request('POST','/api/publishers',{email:bootstrapEmail,password:adminPassword,firstName:'Bootstrap',lastName:'Test',niche:'TECH',country:'MA'});
  if(registered.status!==201)throw new Error('Bootstrap registration failed');
  db(`insert into auth_accounts(login_email,password_hash,role) select '${adminEmail}',password_hash,'ADMIN' from auth_accounts where login_email='${bootstrapEmail}';`);
  configure(initial);
  const a=await runFolders(source.item.slice(0,7).map(g=>g.name),'us0-us6');
  if(process.env.TELEMETRY_ENABLED==='true')await sleep(15000);
  const state=await capturePhaseState();
  await stopApi();await startApi(5,'quota5');
  configure(state);
  const b=await runFolders(source.item.slice(7).map(g=>g.name),'us7-us8');
  if(process.env.TELEMETRY_ENABLED==='true')await sleep(15000);
  const retained=JSON.parse(db('select json_build_object(\'commissions\',(select count(*) from affiliate_commissions),\'validated\',(select count(*) from affiliate_commissions where status=\'VALIDEE\'),\'rejected\',(select count(*) from affiliate_commissions where status=\'REFUSEE\'),\'inactive_participations\',(select count(*) from affiliate_participations where active=false));'));
  const requests=a.requests.executed+b.requests.executed;
  if(requests!==65)throw new Error('Expected all 65 saved requests to execute');
  const report={runId,startedAtUtc,finishedAtUtc:new Date().toISOString(),passed:true,apiTarget:'local application JAR, PostgreSQL17, isolated SMTP',cliVersion,
    logging:validateStructuredLogs(state),
    jarSha256:crypto.createHash('sha256').update(fs.readFileSync(jar)).digest('hex'),
    collectionSha256:crypto.createHash('sha256').update(fs.readFileSync(path.join(root,'docs/affiliate/affiliate.postman_collection.json'))).digest('hex'),
    requests,assertions:a.assertions.executed+b.assertions.executed,phases:[a,b],retained,reportEvents:false};
  fs.writeFileSync(path.join(dir,'safe-result.json'),JSON.stringify(report,null,2)+'\n');
  console.log(JSON.stringify({passed:true,requests,assertions:report.assertions,retained,report:path.relative(root,path.join(dir,'safe-result.json'))}));
}
main().catch(error=>{console.error(error.message);process.exitCode=1;}).finally(async()=>{
  try{await stopApi();}catch(error){console.error(error.message);process.exitCode=1;}
  for(const id of [smtpId,dbId])if(id){try{const label=exec('docker',['inspect','--format','{{index .Config.Labels "affiliate.postman.run"}}',id]);if(label!==runId)throw new Error('Container ownership mismatch');exec('docker',['stop','--time','5',id]);}catch(error){console.error(error.message);process.exitCode=1;}}
});
