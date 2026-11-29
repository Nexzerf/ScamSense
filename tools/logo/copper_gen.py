import os; exec(open(os.path.join(os.path.dirname(__file__), 'tech.py')).read())
# Metallic copper: one sheen running across all light faces, a darker one across the folds.
CU = '''<linearGradient id="cuL" gradientUnits="userSpaceOnUse" x1="24" y1="24" x2="86" y2="86">
<stop offset="0" stop-color="#C9784A"/><stop offset="0.35" stop-color="#F2AE82"/><stop offset="0.5" stop-color="#FFD7BA"/><stop offset="0.68" stop-color="#E39466"/><stop offset="1" stop-color="#A9562F"/></linearGradient>
<linearGradient id="cuD" gradientUnits="userSpaceOnUse" x1="86" y1="24" x2="24" y2="86">
<stop offset="0" stop-color="#8C4528"/><stop offset="0.5" stop-color="#5A2A1A"/><stop offset="1" stop-color="#7A3A22"/></linearGradient>
<linearGradient id="cuS" gradientUnits="userSpaceOnUse" x1="20" y1="30" x2="90" y2="80">
<stop offset="0" stop-color="#B8653A"/><stop offset="0.45" stop-color="#F0A576"/><stop offset="0.55" stop-color="#FFD2B0"/><stop offset="1" stop-color="#9A4C2A"/></linearGradient>
<linearGradient id="tileCu" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#E8996B"/><stop offset="0.5" stop-color="#C46A3F"/><stop offset="1" stop-color="#8E4528"/></linearGradient>
<linearGradient id="tileDark" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#2A1C17"/><stop offset="1" stop-color="#120B09"/></linearGradient>'''
L='url(#cuL)'; D='url(#cuD)'; S='url(#cuS)'

def inset(poly, d):
    """Shrink a convex polygon by d on every edge (leaves even gaps between facets)."""
    n=len(poly)
    area=sum(poly[i][0]*poly[(i+1)%n][1]-poly[(i+1)%n][0]*poly[i][1] for i in range(n))
    sgn=1 if area>0 else -1
    lines=[]
    for i in range(n):
        a,b=poly[i],poly[(i+1)%n]; dd=norm(sub(b,a)); nn=(-dd[1]*sgn, dd[0]*sgn)
        lines.append((add(a,mul(nn,d)),dd))
    return [inter(lines[i-1][0],lines[i-1][1],lines[i][0],lines[i][1]) for i in range(n)]

# 3-D folded S: peaked top, slanted spine, V-shaped bottom (30-degree isometric planes).
ISO_FACETS=[  # (polygon in a 0..100 x 0..130 design grid, tone)
 ([(0,26),(50,0),(50,25),(24,39)],'L'),     # top, lit
 ([(50,0),(100,26),(100,52),(50,25)],'D'),  # top, shadow side
 ([(0,26),(24,39),(0,54)],'M'),             # left wall
 ([(24,39),(100,76),(72,90),(0,54)],'L'),   # spine
 ([(72,90),(100,76),(100,102)],'D'),        # right wall
 ([(0,76),(50,104),(50,130),(0,102)],'D'),  # bottom, shadow side
 ([(50,104),(72,90),(100,102),(50,130)],'L'),  # bottom, lit
]
def iso(light, dark, mid=None, gap=1.3, size=58):
    s=size/130; out=''
    tone={'L':light,'D':dark,'M':mid or dark}
    for poly,t in ISO_FACETS:
        pts=[(54+(x-50)*s, 54+(y-65)*s) for x,y in poly]
        out+=P(inset(pts,gap),tone[t])
    return out

def zig(light, dark, tip=None, t=12.5, gap=2.8):
    pts=[(78,30),(70,30),(44,30),(33,44),(42,54),(66,54),(75,64),(64,78),(31,78)]
    polys=ribbon(pts,t,gap,end_cuts=((1,-1.6),(1,-1.6)))
    out=''
    for k,p in enumerate(polys):
        fill = dark if k in (2,4,6) else light
        if k==0: fill = tip or light
        out+=P(p,fill)
    return out

def circuit(fg, node, hole, t=7.5):
    pts=s_line(40,54,11,t)
    d='M'+' L'.join(f'{x:.2f},{y:.2f}' for x,y in pts)
    out=f'<path d="{d}" stroke="{fg}" stroke-width="{t}" fill="none" stroke-linejoin="miter"/>'
    (xa,ya),(xb,yb)=pts[0],pts[-1]
    for (x,y),col in (((xa+1,ya),node),((xb-1,yb),fg)):
        out+=f'<circle cx="{x:.2f}" cy="{y:.2f}" r="6.4" fill="{col}"/><circle cx="{x:.2f}" cy="{y:.2f}" r="2.6" fill="{hole}"/>'
    for d2,c in (("M63,54 L63,46 L71,46",(73,46)),("M45,54 L45,62 L37,62",(35,62))):
        out+=f'<path d="{d2}" stroke="{fg}" stroke-width="3" fill="none" opacity="0.6"/><circle cx="{c[0]}" cy="{c[1]}" r="2.4" fill="{fg}" opacity="0.6"/>'
    return out

def tile(g, bg, size, mask='sq'):
    clip = '<rect width="108" height="108" rx="24.8"/>' if mask=='sq' else '<circle cx="54" cy="54" r="54"/>'
    return f'<svg width="{size}" height="{size}" viewBox="0 0 108 108"><defs>{CU}<clipPath id="m{mask}">{clip}</clipPath></defs><g clip-path="url(#m{mask})"><rect width="108" height="108" fill="{bg}"/>{g}</g></svg>'

V={
 'C1':('Isometric S','S สามมิติแบบภาพอ้างอิง ผิวหน้ารับแสงเป็นทองแดงเงา ด้านข้างเป็นเงาเข้ม แยกชิ้นด้วยร่องบาง ๆ',
   {'white':iso(L,D,'#B5603A'),'dark':iso(L,'#6B3420','#9C4E2E'),'copper':iso('#FFF4EC','#E7A47E','#F6CDB0'),'mono':iso('#3A3F4A','#3A3F4A')}),
 'C2':('Ribbon S','ริบบิ้นพับเป็นตัว S (T2 เดิม) ในโทนทองแดง ปลายแหลมด้านบนสว่างเป็นจุดที่ถูกจับ',
   {'white':zig(L,D,'#FFB07A'),'dark':zig(L,'#6B3420','#FFC79E'),'copper':zig('#FFF4EC','#F3C3A2','#FFFFFF'),'mono':zig('#3A3F4A','#3A3F4A')}),
 'C3':('Circuit S','S ลายวงจร (T3 เดิม) สีทองแดงเหมือนลายทองแดงบนแผงวงจรจริง',
   {'white':circuit(S,'#E8875A','#FFFFFF'),'dark':circuit(S,'#FFB07A','#1C120E'),'copper':circuit('#FFF4EC','#FFFFFF','#C46A3F'),'mono':circuit('#3A3F4A','#3A3F4A','#DDE2EA')}),
}
cols=''
for k,(name,desc,m) in V.items():
    big=tile(m['white'],'#FFFFFF',220)
    row=tile(m['dark'],'url(#tileDark)',120)+tile(m['copper'],'url(#tileCu)',120)
    small=''.join(tile(m['dark'],'url(#tileDark)',s) for s in (64,48,32))+tile(m['mono'],'#DDE2EA',64,mask='c')
    cols+=f'<div class="col"><div class="tag">{k}</div><h2>{name}</h2><p>{desc}</p><div class="big">{big}</div><div class="row">{row}</div><div class="row">{small}</div><div class="cap">พื้นขาว · พื้นเข้ม · พื้นทองแดง · ขนาดเล็ก · ธีมระบบ</div></div>'
html=f'''<!doctype html><html><head><meta charset="utf-8"><style>
body{{margin:0;background:#F6F2EF;font-family:'Noto Sans Thai',sans-serif;color:#1E1512}}
.wrap{{padding:40px 44px}} h1{{font-size:30px;margin:0 0 6px}} .sub{{color:#6E5F58;margin:0 0 28px;font-size:16px}}
.grid{{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:24px}} .col{{background:#fff;border-radius:28px;padding:26px;min-width:0}}
.tag{{display:inline-block;background:#FBE7DA;color:#A9562F;font-weight:700;border-radius:10px;padding:2px 10px}}
h2{{margin:10px 0 4px;font-size:22px}} p{{margin:0 0 18px;color:#6E5F58;font-size:14px;min-height:40px}}
.big{{display:flex;justify-content:center;margin-bottom:14px}} .row{{display:flex;gap:12px;align-items:center;justify-content:center;margin-top:12px}}
.cap{{text-align:center;font-size:12px;color:#9A8A82;margin-top:10px}}
</style></head><body><div class="wrap"><h1>ScamSense: ตัว S โทนทองแดง</h1><p class="sub">ส้มทองแดงแบบโลหะ มีแสงเงาไล่ไปทั้งตัว ไม่ใช้โล่</p>
<div class="grid">{cols}</div></div></body></html>'''
open(os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','..','docs','logo-concepts-copper.html'),'w').write(html)
