import math
def sub(a,b): return (a[0]-b[0],a[1]-b[1])
def add(a,b): return (a[0]+b[0],a[1]+b[1])
def mul(a,k): return (a[0]*k,a[1]*k)
def norm(a): l=math.hypot(*a); return (a[0]/l,a[1]/l)
def perp(d): return (-d[1],d[0])
def inter(p,d,q,e):
    # p + t d = q + s e
    den=d[0]*e[1]-d[1]*e[0]
    if abs(den)<1e-9: return q
    t=((q[0]-p[0])*e[1]-(q[1]-p[1])*e[0])/den
    return add(p,mul(d,t))
def ribbon(pts, t, gap, end_cuts=(None,None)):
    """Split a thick polyline into one polygon per segment, separated by `gap`.
    end_cuts: direction vectors of the cut line at the first/last point (None = square)."""
    n=len(pts); dirs=[norm(sub(pts[i+1],pts[i])) for i in range(n-1)]
    h=t/2; L=[];Rr=[]
    for i in range(n):
        if i==0 or i==n-1:
            d=dirs[0] if i==0 else dirs[-1]; nrm=perp(d)
            cut=end_cuts[0] if i==0 else end_cuts[1]
            if cut is None:
                L.append(add(pts[i],mul(nrm,h))); Rr.append(sub(pts[i],mul(nrm,h)))
            else:
                c=norm(cut)
                L.append(inter(add(pts[i],mul(nrm,h)),d,pts[i],c)); Rr.append(inter(sub(pts[i],mul(nrm,h)),d,pts[i],c))
        else:
            d0,d1=dirs[i-1],dirs[i]
            n0,n1=perp(d0),perp(d1)
            L.append(inter(add(pts[i-1],mul(n0,h)),d0,add(pts[i],mul(n1,h)),d1))
            Rr.append(inter(sub(pts[i-1],mul(n0,h)),d0,sub(pts[i],mul(n1,h)),d1))
    polys=[]
    for k in range(n-1):
        d=dirs[k]
        g0=0 if k==0 else gap/2; g1=0 if k==n-2 else gap/2
        # move the shared joint line apart along each segment's direction
        a=add(L[k],mul(d,g0)); b=add(L[k+1],mul(d,-g1)); c=add(Rr[k+1],mul(d,-g1)); e=add(Rr[k],mul(d,g0))
        polys.append([a,b,c,e])
    return polys
def P(poly,fill,extra=''):
    return '<polygon points="'+' '.join(f'{x:.2f},{y:.2f}' for x,y in poly)+f'" fill="{fill}" {extra}/>'

# Centre-line of a chamfered (octagonal) S, 108-unit icon grid, glyph ~ 30..78 x 24..84
def s_line(w=40,h=54,c=10,t=11):
    x0=54-w/2+t/2; x1=54+w/2-t/2; y0=54-h/2+t/2; y1=54+h/2-t/2; ym=54
    return [(x1,y0),(x0+c,y0),(x0,y0+c),(x0,ym-c),(x0+c,ym),(x1-c,ym),(x1,ym+c),(x1,y1-c),(x1-c,y1),(x0,y1)]
