// Renders the legacy launcher PNGs and the 512 px store icon from the SVGs.
const { chromium } = require('playwright'); const fs = require('fs'); const path = require('path');
const here = __dirname, root = path.join(here, '..', '..'), res = path.join(root, 'app/src/main/res');
const dens = { mdpi: 48, hdpi: 72, xhdpi: 96, xxhdpi: 144, xxxhdpi: 192 };
(async () => {
  const b = await chromium.launch();
  const shot = async (svgFile, px, out) => {
    const p = await b.newPage({ viewport: { width: px, height: px } });
    const svg = fs.readFileSync(path.join(here, svgFile), 'utf8').replace(/width="512" height="512"/, `width="${px}" height="${px}"`);
    await p.setContent(`<html><body style="margin:0;background:transparent">${svg}</body></html>`);
    await p.screenshot({ path: out, omitBackground: true, clip: { x: 0, y: 0, width: px, height: px } });
    await p.close();
  };
  for (const [d, px] of Object.entries(dens)) {
    await shot('icon_square.svg', px, path.join(res, `mipmap-${d}`, 'ic_launcher.png'));
    await shot('icon_round.svg', px, path.join(res, `mipmap-${d}`, 'ic_launcher_round.png'));
  }
  await shot('icon_square.svg', 512, path.join(root, 'docs/brand/scamsense-icon-512.png'));
  await b.close();
})();
