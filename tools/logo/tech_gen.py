import os; exec(open(os.path.join(os.path.dirname(__file__), 'tech.py')).read())
BLUE='url(#gb)'; NAVY='#0E1A3A'; ACC='#FF5A4E'; CYAN='#22D3EE'
DEFS='''<linearGradient id="gb" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#5B9BFF"/><stop offset="1" stop-color="#1F5EFF"/></linearGradient>
<linearGradient id="gc" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#22D3EE"/><stop offset="1" stop-color="#3B7BFF"/></linearGradient>
<linearGradient id="tile" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#3B7BFF"/><stop offset="1" stop-color="#1546D9"/></linearGradient>
<linearGradient id="tiled" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#16244D"/><stop offset="1" stop-color="#070E22"/></linearGradient>'''

def facet(bar, fold, acc=None, t=10.5, gap=2.4, w=42, h=58, c=7):
    """T1: faceted S — straight runs in one tone, the folded corners in another."""
    pts=s_line(w,h,c,t)
    polys=ribbon(pts,t,gap,end_cuts=((1,-1.2),(1,-1.2)))
    out=''
    for k,p in enumerate(polys):
        fill = fold if k%2==1 else bar
        if acc and k==4: fill=acc
        out+=P(p,fill)
    return out

def zig(light, dark, acc=None, t=12.5, gap=2.8):
    """T2: S as a folded ribbon: three slanted strips joined by triangular folds."""
    pts=[(78,30),(70,30),(44,30),(33,44),(42,54),(66,54),(75,64),(64,78),(31,78)]
    polys=ribbon(pts,t,gap,end_cuts=((1,-1.6),(1,-1.6)))
    out=''
    for k,p in enumerate(polys):
        fill = dark if k in (2,4,6) else light
        if k==0: fill = acc or light
        out+=P(p,fill)
    return out

def pixel(fg, acc=None, dim=None):
    """T1: S drawn on a pixel grid, like a digital readout; the red pixel is the one caught."""
    rows=[".XXXX","X....","X....",".XXX.","....X","....X","XXXX."]
    s=7.6; gap=1.7; cell=s+gap; W=5*cell-gap; H=7*cell-gap
    x0=54-W/2; y0=54-H/2; out=''
    fade={(0,4),(6,0)}  # terminals trail off, like a signal
    for r,row in enumerate(rows):
        for c,ch in enumerate(row):
            if ch!='X': continue
            col=fg; op=''
            if acc and (r,c)==(3,2): col=acc
            elif (r,c) in fade: op=' opacity="0.55"'
            out+=f'<rect x="{x0+c*cell:.2f}" y="{y0+r*cell:.2f}" width="{s}" height="{s}" rx="1.9" fill="{col}"{op}/>'
    return out

def circuit(fg, acc, t=7.5):
    """T3: S as a circuit trace with nodes at both ends."""
    pts=s_line(40,54,11,t)
    d='M'+' L'.join(f'{x:.2f},{y:.2f}' for x,y in pts)
    out=f'<path d="{d}" stroke="{fg}" stroke-width="{t}" fill="none" stroke-linejoin="miter" stroke-linecap="butt"/>'
    (xa,ya),(xb,yb)=pts[0],pts[-1]
    for (x,y),col in (((xa+1,ya),acc),((xb-1,yb),fg)):
        out+=f'<circle cx="{x:.2f}" cy="{y:.2f}" r="6.4" fill="{col}"/><circle cx="{x:.2f}" cy="{y:.2f}" r="2.6" fill="TILEBG"/>'
    # side traces branching off the spine
    out+=f'<path d="M63,54 L63,46 L71,46" stroke="{fg}" stroke-width="3" fill="none" opacity="0.55"/>'
    out+=f'<circle cx="73" cy="46" r="2.4" fill="{fg}" opacity="0.55"/>'
    out+=f'<path d="M45,54 L45,62 L37,62" stroke="{fg}" stroke-width="3" fill="none" opacity="0.55"/>'
    out+=f'<circle cx="35" cy="62" r="2.4" fill="{fg}" opacity="0.55"/>'
    return out

def tile(g, bg, size, rx=0.23, mask='sq', tilebg='#1F5EFF'):
    clip = f'<rect width="108" height="108" rx="{108*rx:.1f}"/>' if mask=='sq' else '<circle cx="54" cy="54" r="54"/>'
    g=g.replace('TILEBG',tilebg)
    return f'<svg width="{size}" height="{size}" viewBox="0 0 108 108"><defs>{DEFS}<clipPath id="m{mask}">{clip}</clipPath></defs><g clip-path="url(#m{mask})"><rect width="108" height="108" fill="{bg}"/>{g}</g></svg>'

V={
 'T1':('Pixel S','S บนตารางพิกเซลแบบจอดิจิทัล ปลายสองข้างจางลงเหมือนสัญญาณ พิกเซลแดงคือจุดที่ตรวจจับได้',
   lambda m: {'blue':pixel('#FFFFFF',ACC),'white':pixel('url(#gb)',ACC),'dark':pixel('#7FB2FF',ACC),'mono':pixel('#3A3F4A')}[m]),
 'T2':('Ribbon S','ริบบิ้นพับเป็นตัว S แถบเฉียงกับรอยพับสองโทนแบบภาพอ้างอิง ปลายแหลมสีแดงคือสายที่ถูกจับ',
   lambda m: {'blue':zig('#FFFFFF','#AFC4FF',ACC),'white':zig(BLUE,NAVY,ACC),'dark':zig('url(#gc)','#2B3E73',ACC),'mono':zig('#3A3F4A','#3A3F4A')}[m]),
 'T3':('Circuit S','S เป็นลายวงจร มีจุดต่อที่ปลาย สื่อระบบที่ตรวจสายอยู่ตลอด',
   lambda m: {'blue':circuit('#FFFFFF',ACC),'white':circuit('#1F5EFF',ACC),'dark':circuit('#7FB2FF',ACC),'mono':circuit('#3A3F4A','#3A3F4A')}[m]),
}
def cols():
    out=''
    for k,(name,desc,fn) in V.items():
        big=tile(fn('white'),'#FFFFFF',220)
        row1=tile(fn('blue'),'url(#tile)',120,tilebg='#2A63F0')+tile(fn('dark'),'url(#tiled)',120,tilebg='#0F1A38')
        small=''.join(tile(fn('blue'),'url(#tile)',s,tilebg='#2A63F0') for s in (64,48,32))
        small+=tile(fn('mono'),'#DDE2EA',64,mask='c',tilebg='#DDE2EA')
        out+=f'<div class="col"><div class="tag">{k}</div><h2>{name}</h2><p>{desc}</p><div class="big">{big}</div><div class="row">{row1}</div><div class="row">{small}</div><div class="cap">พื้นขาว · ไอคอนสีฟ้า · โหมดมืด · ขนาดเล็ก · ธีมระบบ</div></div>'
    return out
html=f'''<!doctype html><html><head><meta charset="utf-8"><style>
body{{margin:0;background:#F4F5F7;font-family:'Noto Sans Thai',sans-serif;color:#141821}}
.wrap{{padding:40px 44px}} h1{{font-size:30px;margin:0 0 6px}} .sub{{color:#5b6372;margin:0 0 28px;font-size:16px}}
.grid{{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:24px}} .col{{background:#fff;border-radius:28px;padding:26px;min-width:0}}
.tag{{display:inline-block;background:#E6EEFF;color:#1F5EFF;font-weight:700;border-radius:10px;padding:2px 10px}}
h2{{margin:10px 0 4px;font-size:22px}} p{{margin:0 0 18px;color:#5b6372;font-size:14px;min-height:40px}}
.big{{display:flex;justify-content:center;margin-bottom:14px}} .row{{display:flex;gap:12px;align-items:center;justify-content:center;margin-top:12px}}
.cap{{text-align:center;font-size:12px;color:#8a92a0;margin-top:10px}}
</style></head><body><div class="wrap"><h1>ScamSense: ตัว S แนว Technology</h1><p class="sub">ทรงเรขาคณิต เหลี่ยมคม แบ่งชิ้นสองโทนแบบภาพอ้างอิง ใช้สีน้ำเงินของแอป</p>
<div class="grid">{cols()}</div></div></body></html>'''
open('board.html','w').write(html)
