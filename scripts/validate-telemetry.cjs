const fs = require('fs');
const path = require('path');
const assert = require('assert/strict');
const grafana = process.env.GRAFANA_URL || 'http://127.0.0.1:3000';
const service = process.env.OTEL_SERVICE_NAME || 'affiliatlink';
const runs = path.join(__dirname,'../logs/postman-live');
const reports = fs.existsSync(runs) ? fs.readdirSync(runs).map(run=>path.join(runs,run,'safe-result.json')).filter(file=>fs.existsSync(file)) : [];
const proof = process.argv[3] ? JSON.parse(fs.readFileSync(process.argv[3],'utf8')) : reports.map(file=>JSON.parse(fs.readFileSync(file,'utf8')))
  .filter(report=>report.passed&&report.startedAtUtc&&report.logging?.traceIds)
  .sort((a,b)=>Date.parse(b.finishedAtUtc)-Date.parse(a.finishedAtUtc))[0];
const pause = ms => new Promise(r => setTimeout(r, ms));
async function get(route) {
  const response = await fetch(grafana + route, {signal:AbortSignal.timeout(15000)});
  assert(response.ok, 'Grafana HTTP ' + response.status + ' for ' + route.split('?')[0]);
  return response.json();
}
async function prom(query) {
  const instant = proof?.finishedAtUtc ? '&time=' + Date.parse(proof.finishedAtUtc)/1000 : '';
  const data = await get('/api/datasources/proxy/uid/prometheus/api/v1/query?query=' + encodeURIComponent(query) + instant);
  assert.equal(data.status, 'success');
  return data.data.result;
}
async function validate() {
  assert(proof, 'Run the telemetry-enabled Postman demonstration first');
  const dashboard = await get('/api/dashboards/uid/affiliatlink-business');
  assert(dashboard.dashboard.panels.length >= 7, 'Missing dashboard panels');
  const metrics = {};
  for (const name of ['affiliate_clics_total','affiliate_postbacks_seconds_count','affiliate_postbacks_seconds_sum',
      'affiliate_postbacks_limites_total','affiliate_commissions_total','affiliate_commissions_decisions_total','affiliate_campagnes_pauses_total']) {
    const series = await prom(name);
    assert(series.length, 'No OTLP series for ' + name);
    assert(series.some(s => Number(s.value[1]) > 0), 'No real activity for ' + name);
    const freshness = await prom('timestamp(' + name + ')');
    assert(freshness.some(s=>Number(s.value[1])>=Date.parse(proof.startedAtUtc)/1000), 'No fresh OTLP sample for '+name);
    metrics[name] = {series:series.length, total:series.reduce((n,s) => n + Number(s.value[1]), 0)};
  }
  for (const panel of dashboard.dashboard.panels) {
    for (const target of panel.targets || []) {
      const result = await prom(target.expr.replaceAll('$__rate_interval','1m').replaceAll('$__range','15m'));
      assert(result.length, 'Empty dashboard query for ' + panel.title);
    }
  }
  const correlated = {};
  for (const outcome of ['accepted','duplicate','refused']) {
    const traceId = proof.logging.traceIds[outcome];
    assert(traceId, 'No local trace proof for '+outcome);
    const query = '{service_name="' + service + '"} | trace_id = "' + traceId + '"';
    const logs = await get('/api/datasources/proxy/uid/loki/loki/api/v1/query_range?query=' +
        encodeURIComponent(query) + '&start=' + (BigInt(Date.parse(proof.startedAtUtc))*1000000n) +
        '&end=' + (BigInt(Date.now())*1000000n) + '&limit=100');
    const count = (logs.data?.result || []).reduce((n,s) => n+s.values.length,0);
    assert(count, 'No Loki logs for current '+outcome+' postback');
    const trace = await get('/api/datasources/proxy/uid/tempo/api/traces/' + traceId);
    assert(trace.batches?.length || trace.resourceSpans?.length, 'Trace body missing');
    assert(JSON.stringify(trace).includes('affiliate.postback.process'), 'Business span missing');
    correlated[outcome] = {traceId,logRecords:count};
  }
  const sources = await get('/api/datasources');
  assert(sources.find(s=>s.uid==='tempo')?.jsonData?.tracesToLogsV2?.datasourceUid==='loki', 'Tempo-to-Loki link missing');
  assert(sources.find(s=>s.uid==='loki')?.jsonData?.derivedFields?.some(f=>f.datasourceUid==='tempo'), 'Loki-to-Tempo link missing');
  return {passed:true,postmanRun:proof.runId,finishedAtUtc:new Date().toISOString(),dashboard:grafana+'/d/affiliatlink-business',metrics,correlated,export:'OTLP HTTP :4318',sources:['prometheus','tempo','loki']};
}
(async () => {
  let result, last;
  const attempts = Number(process.env.TELEMETRY_VALIDATION_ATTEMPTS || 18);
  for (let attempt=0;attempt<attempts;attempt++) {
    try { result=await validate();break; } catch(error) {
      last=error;
      if(attempt===0)console.log('Telemetry pending: '+error.message);
      await pause(5000);
    }
  }
  if(!result) throw last;
  const output = process.argv[2] || path.join(__dirname,'../logs/telemetry-safe-result.json');
  fs.mkdirSync(path.dirname(output),{recursive:true});
  fs.writeFileSync(output,JSON.stringify(result,null,2)+'\n');
  console.log(JSON.stringify(result));
})().catch(error=>{console.error(error.message);process.exitCode=1;});

