const cp=require('node:child_process'),fs=require('node:fs'),os=require('node:os'),path=require('node:path');
const serial=process.argv[2],scenario=process.argv[3]||'all',fixture=process.argv[4];
if(!/^emulator-\d+$/.test(serial||'')||!['all','network','notifications','regression'].includes(scenario)){
 console.error('Usage: node android/scripts/check-errors-reminders.cjs emulator-SERIAL [all|network|notifications|regression] [catalog-response.json]');process.exit(2);
}
const sdk=process.env.ANDROID_HOME||process.env.ANDROID_SDK_ROOT;
const adb=process.env.ADB||(sdk?path.join(sdk,'platform-tools',process.platform==='win32'?'adb.exe':'adb'):'adb');
const target='com.lastpaycheck.hardwaretest',runner=target+'.test/androidx.test.runner.AndroidJUnitRunner';
const output=fs.mkdtempSync(path.join(os.tmpdir(),'last-paycheck-errors-'));
function command(...args){return cp.execFileSync(adb,['-s',serial,...args],{encoding:'utf8',timeout:15000,maxBuffer:4*1024*1024});}
if(!command('shell','pm','path',target).startsWith('package:'))throw Error('Install the isolated hardwareTest APK first');
const wifi=command('shell','settings','get','global','wifi_on').trim();
const data=command('shell','settings','get','global','mobile_data').trim();
console.log('Isolated package:',target,'Device:',serial,'Logs:',output);
function run(name,klass,extra=[]){
 console.log('Running',name);
 const result=commandInstrumentation(klass,extra);
 fs.writeFileSync(path.join(output,name+'.log'),result);process.stdout.write(result);
 if(!/OK \(\d+ tests?\)/.test(result)||result.includes('FAILURES!!!'))throw Error(name+' failed; logs: '+output);
}
function commandInstrumentation(klass,extra){return cp.execFileSync(adb,['-s',serial,'shell','am','instrument','-w','-e','class',klass,...extra,runner],{encoding:'utf8',timeout:240000,maxBuffer:4*1024*1024});}
function restart(){command('shell','am','force-stop',target);}
function network(enabled){command('shell','svc','wifi',enabled?'enable':'disable');command('shell','svc','data',enabled?'enable':'disable');}
function waitNetwork(enabled){
 const deadline=Date.now()+35000;
 while(Date.now()<deadline){
  const status=command('shell','dumpsys','connectivity');
  const online=/Active default network:\s*\d+/.test(status);
  if(online===enabled)return;
  cp.execFileSync(adb,['-s',serial,'shell','sleep','1']);
 }
 throw Error('Network did not reach expected state');
}
try{
 if(scenario==='all'||scenario==='network'){
  if(!fixture||!fs.existsSync(fixture))throw Error('Provide the public catalog JSON fixture for MockWebServer');
  command('push',path.resolve(fixture),'/data/local/tmp/lp22-catalog.json');
  command('shell','run-as',target,'mkdir','-p','files');
  command('shell','run-as',target,'cp','/data/local/tmp/lp22-catalog.json','files/lp22-catalog.json');
  network(true);waitNetwork(true);restart();
  run('live-catalog','com.lastpaycheck.app.NetworkScenarioTest#aRealSupabaseCatalogWarmsCache');
  network(false);waitNetwork(false);restart();
  run('offline-catalog-auth','com.lastpaycheck.app.NetworkScenarioTest#bOfflineCacheRetryAndAuthExplainNetworkLossWithoutChangingTheSave');
  run('offline-navigation','com.lastpaycheck.app.GameNavigationTest#cityStoreSelectionAndFridgeKeepTheExpectedBackStack');
  run('offline-garage-save','com.lastpaycheck.app.NetworkScenarioTest#eOfflineGarageAndSavedSessionSurviveActivityRecreation');
  run('http-errors-retry','com.lastpaycheck.app.NetworkScenarioTest#cHttp500And503RetryReachesSuccessAndMalformedJsonKeepsCachedData',
   ['-e','catalogFixture','/data/user/0/'+target+'/files/lp22-catalog.json']);
  network(true);waitNetwork(true);restart();
  run('live-recovery','com.lastpaycheck.app.NetworkScenarioTest#dRealSupabaseRecoversAfterNetworkRestoration');
 }
 if(scenario==='all'||scenario==='notifications'){
  restart();command('shell','pm','revoke',target,'android.permission.POST_NOTIFICATIONS');
  run('notification-permissions','com.lastpaycheck.app.ReminderScenarioTest#aExplicitOptInDenialGrantAndRecreationKeepOnePeriodicTask');
  network(false);waitNetwork(false);restart();
  run('notification-delivery-offline','com.lastpaycheck.app.ReminderScenarioTest#bRestartAndOfflineWorkerPostARealNotificationWhichOpensTheApp');
  command('shell','pm','revoke',target,'android.permission.POST_NOTIFICATIONS');restart();
  run('notification-revocation','com.lastpaycheck.app.ReminderScenarioTest#cRevokedPermissionIsReflectedAfterProcessRestartWithoutClearingOptIn');
 }
 if(scenario==='all'||scenario==='regression'){
  network(true);waitNetwork(true);restart();
  run('regression','com.lastpaycheck.app.GameNavigationTest,com.lastpaycheck.app.HardwareRegressionTest');
 }
 console.log('PASS. Screenshots: /sdcard/Android/data/'+target+'/files');
}catch(error){console.error(error.message);process.exitCode=1;}finally{
 command('shell','svc','wifi',wifi==='0'?'disable':'enable');
 command('shell','svc','data',data==='0'?'disable':'enable');
}
