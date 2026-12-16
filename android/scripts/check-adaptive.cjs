const cp = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');
const serial = process.argv[2];
const configuration = process.argv[3] || 'phone-portrait';
if (!/^emulator-\d+$/.test(serial || '')) throw Error('Use an isolated Practice23 emulator');
const adb = process.env.ADB || 'adb';
const target = 'com.lastpaycheck.hardwaretest';
function command(...args) {
  return cp.execFileSync(adb, ['-s', serial, ...args], {encoding:'utf8', timeout:20000, maxBuffer:8*1024*1024});
}
const avd = command('shell','getprop','ro.boot.qemu.avd_name').trim();
if (!['Practice23_Phone','Practice23_Tablet'].includes(avd)) throw Error('Refusing to alter a user AVD');
const configurations = {
  'phone-portrait': [0,1,'ru-RU','Compact'],
  'phone-landscape': [1,1,'ru-RU','Expanded'],
  'tablet-landscape': [1,1,'ru-RU','Expanded'],
  medium: [0,1,'ru-RU','Medium'],
  font150: [0,1.5,'ru-RU','Compact'],
  font200: [0,2,'ru-RU','Compact'],
  'english-dark': [0,1,'en-US','Compact']
};
const value = configurations[configuration];
if (!value || (configuration.startsWith('tablet') !== avd.endsWith('Tablet'))) throw Error('Configuration/AVD mismatch');
const [rotation,font,locale,widthClass] = value;
command('shell','wm','size',configuration === 'medium' ? '1800x2400' : 'reset');
command('shell','settings','put','system','font_scale',String(font));
command('shell','settings','put','secure','show_ime_with_hard_keyboard','1');
command('shell','wm','user-rotation','lock',String(rotation));
command('shell','cmd','locale','set-app-locales',target,'--locales',locale);
command('shell','cmd','statusbar','collapse');
command('shell','am','force-stop',target);
const output = cp.execFileSync(adb,['-s',serial,'shell','am','instrument','-w','-e','class',
  'com.lastpaycheck.app.AdaptiveScenarioTest#screensRemainReachableAndAccessibleAtTheActualWindowSize',
  '-e','configuration',configuration,'-e','windowClass',widthClass,'-e','fontScale',String(font),
  target+'.test/androidx.test.runner.AndroidJUnitRunner'],{encoding:'utf8',timeout:360000,maxBuffer:16*1024*1024});
process.stdout.write(output);
const dest = path.resolve(__dirname,'../../docs/practice-23',configuration);
fs.mkdirSync(dest,{recursive:true});
const external = '/sdcard/Android/data/'+target+'/files/';
const files = command('shell','ls',external).split(/\r?\n/).filter(f=>f.startsWith(configuration+'-'));
for (const file of files) command('pull',external+file,path.join(dest,file));
const density = command('shell','wm','density').trim();
const densityScale = Number(density.match(/(?:Override|Physical) density: (\d+)/)?.[1]) / 160;
const screenshots = files.filter(file=>file.endsWith('.png')).map(file=>{
  const png = fs.readFileSync(path.join(dest,file));
  const widthPixels = png.readUInt32BE(16), heightPixels = png.readUInt32BE(20);
  return {file,screen:file.replace(configuration+'-','').replace('.png',''),widthPixels,heightPixels,
    displayWidthDp:Math.round(widthPixels/densityScale),displayHeightDp:Math.round(heightPixels/densityScale)};
});
fs.writeFileSync(path.join(dest,'configuration.json'),JSON.stringify({avd,api:command('shell','getprop','ro.build.version.sdk').trim(),
  orientation:rotation ? 'landscape' : 'portrait',fontScale:font,locale,windowClass:widthClass,
  theme:configuration === 'english-dark' ? 'dark' : 'light',
  screenSize:command('shell','wm','size').trim(),density,screenshots,files},null,2)+'\n');
if (!/OK \(1 test\)/.test(output)) throw Error('Adaptive scenario failed; inspect instrumentation output');
