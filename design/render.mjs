// Renders the checked-in artboards without the canvas: a small stand-in for its template runtime.
import { readFileSync, writeFileSync, mkdirSync, rmSync } from 'node:fs';
import { execFile } from 'node:child_process';
// node design/render.mjs <repository> <output> <chrome> [only names with this in them]
const [root, out, chrome, only = ''] = process.argv.slice(2);
const fonts = { '193bc1f25f8c002cd57805d9e931bb82': 'regular', '3cb872b32f3f129fdd938c420df795a6': 'medium', '1a1065b26d3c9b2593356f1ef931ced2': 'semibold' };
const runtime = `
class DCLogic { constructor(p){this.props=p} setState(u,cb){const n=typeof u==='function'?u(this.state):u; if(n) this.state={...this.state,...n}; cb&&cb();} }
const get=(s,p)=>p.trim().split('.').reduce((o,k)=>o==null?o:o[k],s);
const fill=(t,s)=>t.replace(/\\{\\{([^}]+)\\}\\}/g,(_,p)=>{const v=get(s,p);return v==null||typeof v==='function'?'':v});
const whole=(t,s)=>{const m=/^\\{\\{([^}]+)\\}\\}$/.exec(t.trim());return m?get(s,m[1]):t};
function walk(node,scope,into){ for(const n of [...node.childNodes]){
  if(n.nodeType===3){into.append(fill(n.data,scope));continue} if(n.nodeType!==1)continue;
  const tag=n.localName;
  if(tag==='sc-if'){ if(whole(n.getAttribute('value'),scope)) walk(n,scope,into); continue }
  if(tag==='sc-for'){ for(const item of whole(n.getAttribute('list'),scope)||[]) walk(n,{...scope,[n.getAttribute('as')]:item},into); continue }
  const c=n instanceof SVGElement?n.cloneNode(false):document.createElement(tag.replace(/^x-/,''));for(const a of n.attributes)c.setAttribute(a.name,a.value);
  for(const a of [...c.attributes]){ if(a.name.startsWith('on')||a.name==='ref'){c.removeAttribute(a.name);continue}
    if(a.name==='disabled'){ if(!whole(a.value,scope)) c.removeAttribute('disabled'); continue }
    a.value=fill(a.value,scope); }
  walk(n,scope,c); into.append(c);} }
`;
const boards = {
  'desktop-decks': ['Main', 1440, 900, {}], 'desktop-question': ['Main', 1440, 900, { view: 'study' }], 'desktop-answer': ['Main', 1440, 900, { view: 'study', answered: true }],
  'phone-decks': ['Phone', 390, 844, {}], 'phone-question': ['Phone', 390, 844, { view: 'study' }], 'phone-answer': ['Phone', 390, 844, { view: 'study', answered: true }],
  'tablet-decks': ['Pad', 1194, 834, {}], 'tablet-question': ['Pad', 1194, 834, { view: 'study' }], 'tablet-answer': ['Pad', 1194, 834, { view: 'study', answered: true }],
  'tablet-portrait-decks': ['Pad', 834, 1194, { portrait: true }], 'tablet-portrait-question': ['Pad', 834, 1194, { view: 'study', portrait: true }], 'tablet-portrait-answer': ['Pad', 834, 1194, { view: 'study', answered: true, portrait: true }],
  'desktop-browse': ['Main', 1440, 900, { view: 'browse' }], 'desktop-add': ['Main', 1440, 900, { view: 'add' }],
  'desktop-statistics': ['Main', 1440, 900, { view: 'stats' }], 'phone-statistics': ['Phone', 390, 844, { view: 'stats' }],
  'tablet-statistics': ['Pad', 1194, 834, { view: 'stats' }], 'tablet-portrait-statistics': ['Pad', 834, 1194, { view: 'stats', portrait: true }],
  'phone-browse': ['Phone', 390, 844, { view: 'browse' }], 'phone-card': ['Phone', 390, 844, { view: 'browse', sheet: true }], 'phone-add': ['Phone', 390, 844, { view: 'add' }],
  'tablet-browse': ['Pad', 1194, 834, { view: 'browse' }], 'tablet-add': ['Pad', 1194, 834, { view: 'add' }],
  'tablet-portrait-browse': ['Pad', 834, 1194, { view: 'browse', portrait: true }], 'tablet-portrait-add': ['Pad', 834, 1194, { view: 'add', portrait: true }],
};
const filled = (c) => `c.state.form=${JSON.stringify(c)}`;
const cloze = filled({ type: 'Cloze', deck: 'an', front: 'The [[mitochondria]] make most of the cell’s ATP.', back: '', note: 'Chapter 4', tags: 'cell' });
const basic = filled({ type: 'Basic', deck: 'jv', front: '猫', back: 'cat', note: 'ねこ', tags: 'noun' });
const extra = { 'desktop-add-basic': ['desktop-add', basic], 'desktop-add-cloze': ['desktop-add', cloze], 'tablet-add-basic': ['tablet-add', basic], 'phone-add-cloze': ['phone-add', cloze],
  'desktop-new-deck': ['desktop-decks', 'c.state.newDeckOpen=true;c.state.newDeck="Physics"'], 'desktop-done': ['desktop-question', 'c.state.queue=[]'],
  'phone-done': ['phone-question', 'c.state.queue=[]'], 'phone-new-deck': ['phone-decks', 'c.state.newDeckOpen=true'], 'phone-message': ['phone-decks', 'c.state.toast="Deck created"'], 'tablet-message': ['tablet-decks', 'c.state.toast="Deck created"'], 'desktop-message': ['desktop-decks', 'c.state.toast="Deck created"'], 'tablet-done': ['tablet-question', 'c.state.queue=[]'] };
mkdirSync(out, { recursive: true });
const jobs = [...Object.entries(boards).map(([n, b]) => [n, b, '']), ...Object.entries(extra).map(([n, [b, js]]) => [n, boards[b], js])];
async function render([name, [file, w, h, props], js]) {
  const text = readFileSync(`${root}/design/artboards/${file}.dc.html`, 'utf8');
  let style = /<style>([\s\S]*?)<\/style>/.exec(text)[1];
  for (const [blob, font] of Object.entries(fonts)) style = style.replace(`/_blob/${blob}`, `file://${root}/shared/ui/src/commonMain/composeResources/font/xcalibur_inter_${font}.ttf`);
  const body = /<\/helmet>([\s\S]*?)<\/x-dc>/.exec(text)[1].replace(/<(\/?)(table|thead|tbody|tr|td|th)\b/g,'<$1x-$2');
  const script = /<script type="text\/x-dc"[^>]*>([\s\S]*?)<\/script>/.exec(text)[1];
  const html = `<!doctype html><meta charset=utf-8><style>${style} *{animation:none!important;transition:none!important}</style><template id=t>${body}</template><div id=app></div><script>${runtime}\n${script}\nconst c=new Component(${JSON.stringify(props)});${js};walk(document.getElementById('t').content,c.renderVals(),document.getElementById('app'));</script>`;
  writeFileSync(`${out}/${name}.html`, html);
  // A profile of its own, or the browsers would wait for each other.
  const flags = ['--headless', '--no-sandbox', '--disable-gpu', '--hide-scrollbars', '--allow-file-access-from-files', `--user-data-dir=${out}/profile-${name}`, `--window-size=${w},${h}`, `--screenshot=${out}/${name}.png`];
  await new Promise((done) => execFile(chrome, [...flags, `file://${out}/${name}.html`], { timeout: 60000 }, (error) => { console.log(name, error ? error.message : 'ok'); done(); }));
  rmSync(`${out}/profile-${name}`, { recursive: true, force: true });
}
const waiting = jobs.filter(([name]) => name.includes(only));
await Promise.all(Array.from({ length: 4 }, async () => { while (waiting.length) await render(waiting.shift()); }));
