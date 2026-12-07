import csv, numpy as np, matplotlib; matplotlib.use("Agg"); import matplotlib.pyplot as plt
plt.rcParams["font.family"]="DejaVu Serif"; plt.rcParams["font.size"]=9
rd=lambda f:list(csv.reader(open("out/results/"+f),delimiter=";"))[1:]
# sweep
S=rd("y2_sweep.csv")
fig,ax=plt.subplots(1,2,figsize=(8.2,3.3))
st=[r for r in S if r[0]=="stat"]; rp=[r for r in S if r[0]=="rp"]
ax[0].plot([float(r[2]) for r in st],[float(r[4]) for r in st],"o--",color="#888",label="до врахування зносу")
ax[0].plot([float(r[2]) for r in st],[float(r[3]) for r in st],"s-",color="#1f4e9c",label="чиста економія")
ax[0].plot([float(r[2]) for r in st],[float(r[7]) for r in st],"^:",color="#b22222",ms=4,label="оракул")
ax[0].axhline(0,color="k",lw=.6); ax[0].set_title("Стаціонарна 5 кВт·год",fontsize=9); ax[0].set_xlabel("κ₀, грн/кВт·год"); ax[0].set_ylabel("Економія за 314 діб, грн"); ax[0].grid(alpha=.3); ax[0].legend(fontsize=7)
ax[1].plot([float(r[2]) for r in rp],[float(r[4]) for r in rp],"o--",color="#888")
ax[1].plot([float(r[2]) for r in rp],[float(r[3]) for r in rp],"s-",color="#e08a2c"); ax[1].axhline(0,color="k",lw=.6)
ax[1].set_title("RIVER Pro 0,72 кВт·год",fontsize=9); ax[1].set_xlabel("κ₀, грн/кВт·год"); ax[1].grid(alpha=.3)
plt.tight_layout(); plt.savefig("out/figs/y_sweep.png",dpi=200); plt.close()
# houses
H=rd("y3_houses.csv"); hs=sorted({int(r[0]) for r in H})
fig,ax=plt.subplots(figsize=(7.2,3.3)); w=0.26
for k,(st,c,l) in enumerate([("Порогова","#e08a2c","порогова"),("ДП без","#999","ДП без зносу"),("Запропонований","#1f4e9c","запропонований метод")]):
    v=[float([r for r in H if int(r[0])==h and r[2]=="2.00" and r[3].startswith(st)][0][4]) for h in hs]
    ax.bar(np.arange(len(hs))+(k-1)*w,v,w,color=c,label=l)
ax.axhline(0,color="k",lw=.6); ax.set_xticks(range(len(hs))); ax.set_xticklabels([f"№{h}\n{[r for r in H if int(r[0])==h][0][1]} Вт" for h in hs],fontsize=8)
ax.set_ylabel("Економія за 314 діб, грн"); ax.set_title("κ₀ = 2,0 грн/кВт·год, стаціонарна система",fontsize=9); ax.grid(alpha=.3,axis="y"); ax.legend(fontsize=7)
plt.tight_layout(); plt.savefig("out/figs/y_houses.png",dpi=200); plt.close()
# outage
O=rd("y5_outage.csv"); fig,ax=plt.subplots(1,2,figsize=(8.2,3.4))
for j,(sc,t) in enumerate([("River Pro","RIVER Pro"),("Стаціонарна","Стаціонарна LFP, κ₀=2")]):
    R=[r for r in O if r[0].startswith(sc)]; tot=float(R[0][6])
    for r in R:
        v=r[1]; x=100*float(r[4])/tot; y=float(r[3])
        if v.startswith("Метод із відомим"): continue
        m={"Без":("k","o"),"Порогова":("#e08a2c","s"),"Завжди":("#b22222","D"),"Метод без":("#1f4e9c","o"),"Метод зі":("#6a3d9a","v")}
        key=[k for k in m if v.startswith(k)][0]; ax[j].scatter(x,y,c=m[key][0],marker=m[key][1],s=40,zorder=3)
        ax[j].annotate(v.replace("Метод без урахування відключень","метод, без резерву").replace("Метод зі сталим резервом 50 %","сталий резерв 50 %").replace("(rule-based)",""),(x,y),fontsize=6.5,xytext=(4,4),textcoords="offset points")
    K=[r for r in R if r[1].startswith("Метод із відомим")]
    ax[j].plot([100*float(r[4])/tot for r in K],[float(r[3]) for r in K],"-o",color="#1f4e9c",ms=4,label="метод із графіком, w_res=1…30")
    ax[j].set_title(t,fontsize=9); ax[j].set_xlabel("Покриття відключень, %"); ax[j].grid(alpha=.3); ax[j].legend(fontsize=6.5,loc="lower right")
    lo=min(float(r[3]) for r in R if not r[1].startswith("Завжди")); ax[j].set_ylim(lo*1.15-100,max(float(r[3]) for r in R)*1.2+200)
ax[0].set_ylabel("Економія на цінах, грн")
plt.tight_layout(); plt.savefig("out/figs/y_outage.png",dpi=200); plt.close()
# ablation
A=rd("y4_ablation.csv"); sc=sorted({r[0] for r in A},key=lambda s:s[0]!="R"); V=[r[1] for r in A if r[0]==sc[0]]
fig,ax=plt.subplots(1,2,figsize=(8.2,3.3))
for j,s in enumerate(sc):
    v=[float(r[2]) for r in A if r[0]==s]; ax[j].barh(range(6),v,color=["#1f4e9c"]+["#9bb7d8"]*5); ax[j].set_yticks(range(6)); ax[j].set_yticklabels(V if j==0 else [] ,fontsize=7); ax[j].invert_yaxis(); ax[j].axvline(0,color="k",lw=.6); ax[j].set_title(s,fontsize=9); ax[j].set_xlabel("Економія за 314 діб, грн"); ax[j].grid(alpha=.3,axis="x")
plt.tight_layout(); plt.savefig("out/figs/y_ablation.png",dpi=200); plt.close()
