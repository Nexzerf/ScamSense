// ScamSense – finishes the "ScamSense — App UI & Prototype" Figma file.
// Safe to run more than once: every step checks before changing anything.
//  1. History screen: filter-chip dots take their risk colour.
//  2. Result screen + CheckRow/ListRow components: long text wraps inside its row.
//  3. Components page: sections sized to their contents, side by side.
//  4. Screens page: a title above each row of screens and a "how to present" note.
//  5. Foundations page: colour swatches (bound to the variables) and the type ramp.

const FONT = 'IBM Plex Sans Thai';
const log = [];

async function nodeById(id) { return figma.getNodeByIdAsync(id); }
async function colourVar(name) {
  const cols = await figma.variables.getLocalVariableCollectionsAsync();
  const col = cols.find(c => c.name === 'ScamSense / Color');
  if (!col) return null;
  for (const id of col.variableIds) { const v = await figma.variables.getVariableByIdAsync(id); if (v && v.name === name) return v; }
  return null;
}
function bound(v) { return figma.variables.setBoundVariableForPaint({ type: 'SOLID', color: { r: 0, g: 0, b: 0 } }, 'color', v); }
function autoLayout(dir, name, gap) {
  const f = figma.createFrame(); f.name = name; f.layoutMode = dir; f.itemSpacing = gap || 0;
  f.primaryAxisSizingMode = 'AUTO'; f.counterAxisSizingMode = 'AUTO'; f.fills = []; return f;
}
async function text(chars, style, size, v) {
  await figma.loadFontAsync({ family: FONT, style });
  const t = figma.createText(); t.fontName = { family: FONT, style }; t.fontSize = size; t.characters = chars;
  if (v) t.fills = [bound(v)];
  return t;
}
function pageNamed(prefix) { return figma.root.children.find(p => p.name.indexOf(prefix) >= 0); }

async function screensPage() {
  const page = pageNamed('App screens'); if (!page) { log.push('Screens page not found'); return; }
  await figma.setCurrentPageAsync(page);
  for (const s of ['SemiBold', 'Regular', 'Medium']) await figma.loadFontAsync({ family: FONT, style: s });
  const danger = await colourVar('risk/danger'), warn = await colourVar('risk/warning'), safe = await colourVar('risk/safe');
  const on = await colourVar('on-surface'), onV = await colourVar('on-surface-variant');

  const history = page.findOne(n => n.type === 'FRAME' && n.name === '07 · History');
  const filters = history && history.findOne(n => n.name === 'Filters');
  if (filters) for (const chip of filters.children) {
    const label = chip.findOne(n => n.type === 'TEXT'); const dot = chip.findOne(n => n.name === 'Dot');
    if (!label || !dot) continue;
    const c = label.characters.indexOf('อันตราย') === 0 ? danger : label.characters.indexOf('น่าสงสัย') === 0 ? warn : label.characters.indexOf('ความเสี่ยงต่ำ') === 0 ? safe : null;
    if (c) { dot.fills = [bound(c)]; log.push('dot: ' + label.characters); }
  }
  const result = page.findOne(n => n.type === 'FRAME' && n.name === '05 · Result – danger');
  if (result) for (const info of result.findAll(n => n.type === 'FRAME' && n.name === 'Info')) {
    const t = info.findOne(n => n.type === 'TEXT');
    if (t) { t.layoutSizingHorizontal = 'FILL'; t.textAutoResize = 'HEIGHT'; log.push('info row wraps'); }
  }
  if (!page.findOne(n => n.type === 'TEXT' && n.name === 'Row title')) {
    const rows = [[0, 'เปิดแอป → ตรวจข้อความ → ผลการตรวจ'], [1100, 'ประวัติ · ตั้งค่า · ป้องกันสายโทร · ตั้งค่าการฟังสายทีละขั้น'], [2200, 'ตรวจก่อนโอนเงิน (4 ขั้น) · เตือนเต็มจอเมื่อเจอสายมิจฉาชีพ']];
    for (const [y, title] of rows) { const t = await text(title, 'SemiBold', 28, on); t.name = 'Row title'; t.x = 0; t.y = y - 70; }
    const note = await text('กด ▶ Present แล้วเลือก Flow: 1 เปิดแอป · 2 ตรวจก่อนโอนเงิน · 3 ตั้งค่าป้องกันสายโทร · 4 สายมิจฉาชีพ  |  ปุ่ม แถว แท็บ สวิตช์ และชิปกดได้จริง · หน้าโหลดไปหน้าหลักเอง · กำลังตรวจไปหน้าผลเอง · เตือนเต็มจอวางสายเองใน 4 วินาที', 'Regular', 18, onV);
    note.name = 'How to present'; note.x = 0; note.y = -130; note.resize(2811, note.height); note.textAutoResize = 'HEIGHT';
    log.push('row titles + note');
  }
}

async function componentsPage() {
  const page = pageNamed('Components'); if (!page) { log.push('Components page not found'); return; }
  await figma.setCurrentPageAsync(page);
  for (const s of ['SemiBold', 'Medium', 'Regular']) await figma.loadFontAsync({ family: FONT, style: s });
  for (const n of page.findAll(n => (n.type === 'COMPONENT_SET' && n.name === 'CheckRow') || (n.type === 'COMPONENT' && n.name === 'ListRow'))) {
    for (const t of n.findAll(x => x.type === 'TEXT')) t.textAutoResize = 'HEIGHT';
    log.push('wrap: ' + n.name);
  }
  const sections = page.children.filter(n => n.type === 'SECTION');
  for (const s of sections) {
    let w = 0, h = 0; for (const c of s.children) { w = Math.max(w, c.x + c.width); h = Math.max(h, c.y + c.height); }
    s.resizeWithoutConstraints(Math.max(s.width, w + 40), Math.max(s.height, h + 40));
  }
  const icons = sections.find(s => s.name.indexOf('Icons') === 0), brand = sections.find(s => s.name === 'Brand');
  let x = 0;
  for (const s of sections.filter(s => s !== brand).sort((a, b) => a.x - b.x)) { s.x = x; s.y = 0; x += s.width + 80; }
  if (icons && brand) { brand.x = icons.x; brand.y = icons.y + icons.height + 60; }
  log.push('sections laid out');
}

async function foundationsPage() {
  const page = pageNamed('Foundations'); if (!page) { log.push('Foundations page not found'); return; }
  await figma.setCurrentPageAsync(page);
  if (page.children.length) { log.push('Foundations already built'); return; }
  const cols = await figma.variables.getLocalVariableCollectionsAsync();
  const col = cols.find(c => c.name === 'ScamSense / Color'); if (!col) { log.push('colour variables not found'); return; }
  const vars = []; for (const id of col.variableIds) { const v = await figma.variables.getVariableByIdAsync(id); if (v) vars.push(v); }
  const on = vars.find(v => v.name === 'on-surface'), onV = vars.find(v => v.name === 'on-surface-variant');
  const root = autoLayout('VERTICAL', 'Foundations', 40);
  root.paddingLeft = root.paddingRight = root.paddingTop = root.paddingBottom = 48; root.cornerRadius = 24;
  root.fills = [{ type: 'SOLID', color: { r: 1, g: 1, b: 1 } }];
  root.appendChild(await text('ScamSense · Foundations', 'Bold', 40, on));
  root.appendChild(await text('สีและตัวอักษรตรงกับโค้ดแอป (ui/theme/Color.kt, Type.kt) · ฟอนต์ IBM Plex Sans Thai · สีความเสี่ยงใช้บอกระดับความเสี่ยงเท่านั้น', 'Regular', 18, onV));
  const groups = [['Brand & surfaces', n => n.indexOf('/') < 0], ['Risk (ใช้บอกความเสี่ยงเท่านั้น)', n => n.indexOf('risk/') === 0], ['Scam alert & logo', n => n.indexOf('alert/') === 0 || n.indexOf('brand/') === 0]];
  for (const [title, pred] of groups) {
    root.appendChild(await text(title, 'SemiBold', 22, on));
    const grid = autoLayout('HORIZONTAL', title, 16); grid.layoutWrap = 'WRAP'; grid.counterAxisSpacing = 20; grid.primaryAxisSizingMode = 'FIXED'; grid.resize(1100, 10);
    for (const v of vars.filter(v => pred(v.name))) {
      const cell = autoLayout('VERTICAL', v.name, 6);
      const sw = figma.createRectangle(); sw.resize(120, 72); sw.cornerRadius = 14; sw.fills = [bound(v)];
      sw.strokes = [{ type: 'SOLID', color: { r: 0.9, g: 0.91, b: 0.93 } }]; sw.strokeWeight = 1; cell.appendChild(sw);
      const val = v.valuesByMode[Object.keys(v.valuesByMode)[0]];
      const hex = '#' + [val.r, val.g, val.b].map(c => Math.round(c * 255).toString(16).padStart(2, '0')).join('').toUpperCase();
      cell.appendChild(await text(v.name, 'Medium', 13, on)); cell.appendChild(await text(hex, 'Regular', 12, onV));
      grid.appendChild(cell);
    }
    root.appendChild(grid);
  }
  root.appendChild(await text('Typography', 'SemiBold', 22, on));
  const ramp = autoLayout('VERTICAL', 'Type ramp', 14);
  for (const st of await figma.getLocalTextStylesAsync()) {
    const r = autoLayout('HORIZONTAL', st.name, 24); r.counterAxisAlignItems = 'CENTER';
    const meta = await text(st.name + '\n' + st.fontSize + '/' + Math.round(st.lineHeight.value) + ' · ' + st.fontName.style, 'Regular', 12, onV);
    meta.resize(200, meta.height); meta.textAutoResize = 'HEIGHT'; r.appendChild(meta);
    await figma.loadFontAsync(st.fontName);
    const sample = figma.createText(); await sample.setTextStyleIdAsync(st.id); sample.characters = 'หยุด! สายนี้คือมิจฉาชีพ ScamSense 1441'; sample.fills = [bound(on)];
    r.appendChild(sample); ramp.appendChild(r);
  }
  root.appendChild(ramp);
  log.push('foundations built');
}

(async () => {
  try {
    await screensPage();
    await componentsPage();
    await foundationsPage();
    const first = pageNamed('App screens'); if (first) await figma.setCurrentPageAsync(first);
    figma.closePlugin('ScamSense: done (' + log.length + ' steps) — ' + log.slice(0, 4).join(', '));
  } catch (e) {
    figma.closePlugin('ScamSense: stopped — ' + (e && e.message ? e.message : e));
  }
})();
