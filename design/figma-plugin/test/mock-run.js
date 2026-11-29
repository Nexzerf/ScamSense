// Runs code.js against a permissive mock of the Figma Plugin API to catch runtime mistakes
// (unknown icons or variants, calls on undefined, bad node lookups). Not a visual test.
const fs = require('fs');
let nextId = 1;
const byId = new Map();
function node(type, name) {
  const n = { id: `${nextId++}:1`, type, name: name || type, children: [], parent: null, fills: [], strokes: [], x: 0, y: 0, width: 100, height: 100, reactions: [], layoutMode: 'NONE' };
  Object.assign(n, {
    appendChild(c) { if (!c) throw new Error('appendChild(undefined) on ' + this.name); if (c.parent) c.parent.children.splice(c.parent.children.indexOf(c), 1); this.children.push(c); c.parent = this; },
    insertChild(i, c) { this.appendChild(c); },
    remove() { if (this.parent) this.parent.children.splice(this.parent.children.indexOf(this), 1); this.parent = null; },
    resize(w, h) { if (!(w >= 0 && h >= 0)) throw new Error('bad resize ' + w + 'x' + h + ' on ' + this.name); this.width = w; this.height = h; },
    resizeWithoutConstraints(w, h) { this.resize(w, h); },
    findOne(p) { for (const c of this.children) { if (p(c)) return c; const r = c.findOne(p); if (r) return r; } return null; },
    findAll(p) { const out = []; for (const c of this.children) { if (!p || p(c)) out.push(c); out.push(...c.findAll(p)); } return out; },
    createInstance() { if (this.type !== 'COMPONENT') throw new Error('createInstance on ' + this.type + ' ' + this.name); const i = clone(this); i.type = 'INSTANCE'; i.mainComponent = this; return i; },
    addComponentProperty(name, kind, def) { if (kind === 'INSTANCE_SWAP' && !byId.has(def)) throw new Error('INSTANCE_SWAP default not a node: ' + def); return name + '#' + nextId++; },
    setProperties(p) { for (const [k, v] of Object.entries(p)) { if (v === undefined) throw new Error('setProperties undefined for ' + k + ' on ' + this.name); if (k.startsWith('undefined')) throw new Error('bad property key ' + k); } },
    async setReactionsAsync(r) { for (const re of r) for (const a of re.actions) if (a.type === 'NODE' && !byId.has(a.destinationId)) throw new Error('reaction to unknown node ' + a.destinationId); this.reactions = r; },
    setBoundVariable(k, v) { if (!v || !v.id) throw new Error('setBoundVariable without variable on ' + this.name); },
    async setTextStyleIdAsync(id) { if (!id) throw new Error('text style id missing'); },
    async setEffectStyleIdAsync(id) { if (!id) throw new Error('effect style id missing'); },
  });
  Object.defineProperty(n, 'characters', { get() { return this._c || ''; }, set(v) { if (typeof v !== 'string') throw new Error('characters not string'); this._c = v; this.width = v.length * 8; this.height = 20; }, configurable: true, enumerable: false });
  byId.set(n.id, n);
  return n;
}
function clone(src) {
  const c = node(src.type, src.name);
  for (const k of ['width', 'height', 'layoutMode']) c[k] = src[k];
  for (const ch of src.children) c.appendChild(clone(ch));
  return c;
}
const page = node('PAGE', 'Page 1');
const variables = new Map(), collections = [];
global.figma = {
  root: { children: [page] },
  currentPage: page,
  createPage() { if (this.root.children.length >= 3) throw new Error('page limit'); const p = node('PAGE'); this.root.children.push(p); return p; },
  async setCurrentPageAsync(p) { this.currentPage = p; },
  async loadFontAsync() {},
  createFrame() { const n = node('FRAME'); figma.currentPage.appendChild(n); return n; },
  createComponent() { const n = node('COMPONENT'); figma.currentPage.appendChild(n); return n; },
  createText() { const n = node('TEXT'); figma.currentPage.appendChild(n); return n; },
  createEllipse() { const n = node('ELLIPSE'); figma.currentPage.appendChild(n); return n; },
  createRectangle() { const n = node('RECTANGLE'); figma.currentPage.appendChild(n); return n; },
  createSection() { const n = node('SECTION'); figma.currentPage.appendChild(n); return n; },
  createNodeFromSvg(svg) { if (!/viewBox/.test(svg)) throw new Error('svg without viewBox'); const f = node('FRAME', 'svg'); for (const m of svg.match(/<path /g) || []) f.appendChild(node('VECTOR')); if (!f.children.length) throw new Error('svg with no paths'); figma.currentPage.appendChild(f); return f; },
  combineAsVariants(nodes, parent) { const s = node('COMPONENT_SET'); for (const n of nodes) { if (n.type !== 'COMPONENT') throw new Error('combine non-component'); s.appendChild(n); } parent.appendChild(s); return s; },
  createTextStyle() { const s = { id: 'S:' + nextId++, name: '', fontName: {}, fontSize: 0, lineHeight: { value: 0 } }; return s; },
  createEffectStyle() { return { id: 'E:' + nextId++ }; },
  viewport: { scrollAndZoomIntoView() {} },
  closePlugin(msg) { console.log('closePlugin:', msg); figma._closed = msg; },
  variables: {
    createVariableCollection(name) { const c = { id: 'C' + nextId++, name, modes: [{ modeId: 'm1', name: 'Mode 1' }], variableIds: [], renameMode() {}, addMode() { throw new Error('Limited to 1 modes only'); } }; collections.push(c); return c; },
    createVariable(name, col, type) { const v = { id: 'VariableID:' + nextId++, name, resolvedType: type, valuesByMode: {}, scopes: [], setValueForMode(m, val) { this.valuesByMode[m] = val; } }; col.variableIds.push(v.id); variables.set(v.id, v); return v; },
    setBoundVariableForPaint(p, f, v) { if (!v || !v.id) throw new Error('paint bound to missing variable'); return Object.assign({}, p, { boundVariables: { color: v.id } }); },
    async getLocalVariableCollectionsAsync() { return collections; },
    async getVariableByIdAsync(id) { return variables.get(id); },
  },
};
const code = fs.readFileSync(__dirname + '/../code.js', 'utf8');
new Function(code)();
setTimeout(() => {
  const msg = figma._closed || '(not closed)';
  const frames = figma.root.children[0].children.filter(n => n.type === 'FRAME' && /^\d\d · /.test(n.name));
  const reactions = [...byId.values()].filter(n => n.reactions && n.reactions.length).length;
  console.log('pages:', figma.root.children.map(p => p.name).join(' | '));
  console.log('screens:', frames.length, '· nodes with reactions:', reactions);
  if (!/สร้างเสร็จแล้ว/.test(msg) || frames.length !== 30) { console.error('FAILED'); process.exit(1); }
  console.log('OK');
}, 500);
