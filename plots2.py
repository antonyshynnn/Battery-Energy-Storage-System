import numpy as np, os
import matplotlib; matplotlib.use("Agg")
import matplotlib.pyplot as plt
plt.rcParams["font.family"]="DejaVu Serif"; plt.rcParams["font.size"]=9.5
R="out/results/"
def e5():
    rows=[]
    for l in open(R+"e5_scenarios.csv",encoding="utf-8").read().splitlines()[1:]:
        p=l.rsplit(",",5); rows.append((p[0],p[2],float(p[4])))
    return rows
rows=e5(); sc=[]; 
for r in rows:
    if r[0] not in sc: sc.append(r[0])
names=["Порогова (rule-based)","ДП без зносу (аналог LP/MPC)","Запропонований метод"]; cols=["#e69138","#777777","#1f4e9c"]
fig,ax=plt.subplots(figsize=(8.6,4.4)); w=0.26
for j,n in enumerate(names):
    ys=[next(x[2] for x in rows if x[0]==s and x[1]==n) for s in sc]
    b=ax.bar(np.arange(len(sc))+(j-1)*w,ys,w,color=cols[j],label=n)
ax.set_yscale("symlog",linthresh=100); ax.axhline(0,color="k",lw=.8)
ax.set_xticks(range(len(sc))); ax.set_xticklabels([s.replace(", ",",\n").replace("Стаціонарна LFP 5 кВт·год","Стац. LFP\n5 кВт·год") for s in sc],fontsize=7.8)
ax.set_ylabel("Економія відносно «без накопичувача», грн\n(76 діб, симлог-шкала)"); ax.legend(fontsize=8,loc="lower right"); ax.grid(alpha=.3,axis="y")
plt.tight_layout(); plt.savefig("out/figs/scen.png",dpi=200); plt.close()
# ablation
VAR=["Повна модель","Без зон зносу (g = 1)","Без календарної складової","Лінійний ККД, знос є","Нелінійний ККД, без зносу","Лінійний ККД, без зносу"]
ab={}
for l in open(R+"e6_ablation.csv",encoding="utf-8").read().splitlines()[1:]:
    for v in VAR:
        k=","+v+","
        if k in l: sc_=l.split(k)[0]; ab.setdefault(sc_,{})[v]=float(l.split(k)[1].split(",")[1])
fig,ax=plt.subplots(figsize=(8.2,4.2)); ks=list(ab); w=0.38
for i,k in enumerate(ks):
    ax.bar(np.arange(len(VAR))+(i-.5)*w,[ab[k][v] for v in VAR],w,label=k,color=["#1f4e9c","#e69138"][i])
ax.set_yscale("symlog",linthresh=100); ax.axhline(0,color="k",lw=.8); ax.set_xticks(range(len(VAR))); ax.set_xticklabels([v.replace(", ",",\n").replace("Без календарної складової","Без календарної\nскладової").replace("Без зон зносу (g = 1)","Без зон зносу\n(g = 1)") for v in VAR],fontsize=7.6)
ax.set_ylabel("Економія, грн за 76 діб (симлог)"); ax.legend(fontsize=8); ax.grid(alpha=.3,axis="y"); plt.tight_layout(); plt.savefig("out/figs/ablation.png",dpi=200); plt.close()
print("ok")
