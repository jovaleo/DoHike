import sys,math,collections,os
TIPI={'cable_car':'funivia','gondola':'ovovia','chair_lift':'seggiovia','mixed_lift':'seggiovia'}
K=111320.0
gr=collections.defaultdict(set)
for f in sys.argv[1:]:
    for l in open(f,encoding='utf-8'):
        t,tag,pp=l.rstrip('\n').split('\t'); d=dict(x.split('=',1) for x in tag.split(';') if '=' in x)
        if d['aerialway'] not in TIPI: continue
        p=tuple(tuple(map(float,x.split(','))) for x in pp.split())
        if len(p)<2 or p[0]==p[-1]: continue
        gr[TIPI[d['aerialway']],d.get('name',''),d.get('ref','')].add((t,p))
def xy(p,c): return ((p[1])*c*K,p[0]*K)
def dseg(p,a,b):
    vx,vy=b[0]-a[0],b[1]-a[1]; q=vx*vx+vy*vy; t=0 if q==0 else max(0,min(1,((p[0]-a[0])*vx+(p[1]-a[1])*vy)/q))
    return math.hypot(p[0]-a[0]-t*vx,p[1]-a[1]-t*vy)
def dlin(p,L): return min(dseg(p,L[i],L[i+1]) for i in range(len(L)-1))
def snel(L,tol):
    if len(L)<3: return L
    i=max(range(1,len(L)-1),key=lambda i:dseg(L[i],L[0],L[-1]))
    if dseg(L[i],L[0],L[-1])<=tol: return [L[0],L[-1]]
    return snel(L[:i+1],tol)[:-1]+snel(L[i:],tol)
ris=[];strani=0
for (tipo,nome,ref),pezzi in gr.items():
    pezzi=sorted(pezzi); c=math.cos(math.radians(pezzi[0][1][0][0])); P=[[xy(q,c) for q in p] for _,p in pezzi]
    # unisce i pezzi di riquadri diversi che si sovrappongono
    par=list(range(len(P)))
    def r(i):
        while par[i]!=i: i=par[i]
        return i
    for i in range(len(P)):
        for j in range(i):
            if pezzi[i][0]==pezzi[j][0]: continue
            a,b=P[i],P[j]
            if min(math.hypot(u[0]-v[0],u[1]-v[1]) for u in (a[0],a[-1]) for v in b)>9000: continue
            if min(dlin(a[0],b),dlin(a[-1],b),dlin(b[0],a),dlin(b[-1],a))<3: par[r(i)]=r(j)
    comp=collections.defaultdict(list)
    for i in range(len(P)): comp[r(i)].append(P[i])
    for L in comp.values():
        # allunga la linea dai capi, saltando le parti già coperte
        L.sort(key=lambda p:-math.hypot(p[0][0]-p[-1][0],p[0][1]-p[-1][1])); lin=L.pop(0); mosso=True
        while L and mosso:
            mosso=False
            for p in L:
                da,db=dlin(p[0],lin),dlin(p[-1],lin)
                if da<4 and db<4: L.remove(p); mosso=True; break
                if min(dlin(lin[0],p),dlin(lin[-1],p))<4 or min(da,db)<4:
                    q=p if da<=db else p[::-1]   # q parte da dentro
                    fuori=[x for x in q if dlin(x,lin)>=4]
                    if math.hypot(q[-1][0]-lin[0][0],q[-1][1]-lin[0][1])<math.hypot(q[-1][0]-lin[-1][0],q[-1][1]-lin[-1][1]): lin=fuori[::-1]+lin
                    else: lin=lin+fuori
                    L.remove(p); mosso=True; break
        strani+=len(L)
        lin=snel(lin,4); lung=sum(math.dist(lin[i],lin[i+1]) for i in range(len(lin)-1))
        if lung<60: continue
        ris.append((tipo,nome,ref,[(y/K,x/c/K) for x,y in lin],lung))
ris.sort(key=lambda r:(round(r[3][0][0],1),r[3][0][1],r[1]))
with open('impianti.txt','w',encoding='utf-8') as o:
    for t,n,rf,L,lu in ris: o.write('\t'.join([t,n.replace('\t',' '),' '.join(f'{a:.5f},{b:.5f}' for a,b in L)])+'\n')

print(len(ris),'impianti, pezzi non uniti',strani,os.path.getsize('impianti.txt'),'byte'); print(collections.Counter(r[0] for r in ris))
print('più lunghi',[(r[0],r[1],round(r[4])) for r in sorted(ris,key=lambda r:-r[4])[:8]]); print('punti max',max(len(r[3]) for r in ris),'zigzag',sum(1 for r in ris if r[4]>1.3*math.dist(xy(r[3][0],.7),xy(r[3][-1],.7))))
