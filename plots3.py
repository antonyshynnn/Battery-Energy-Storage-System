import numpy as np, csv, matplotlib; matplotlib.use("Agg"); import matplotlib.pyplot as plt
plt.rcParams["font.family"]="DejaVu Serif"; plt.rcParams["font.size"]=10
rows=list(csv.reader(open("data/oree/mkt.csv")))[1:]
P=np.array([[float(x) for x in r[1:]] for r in rows])/1000
h=np.arange(1,25)
fig,ax=plt.subplots(figsize=(7.2,3.6))
ax.fill_between(h,np.percentile(P,10,axis=0),np.percentile(P,90,axis=0),color="#9bb7d8",alpha=.5,label="10–90-й процентилі")
ax.plot(h,P.mean(0),"o-",color="#1f4e9c",label="середнє")
ax.plot(h,np.median(P,axis=0),"s--",color="#e08a2c",ms=4,label="медіана")
ax.set_xlabel("Година доби"); ax.set_ylabel("Ціна РДН, грн/кВт·год"); ax.grid(alpha=.3); ax.legend(fontsize=8); ax.set_xticks([1,4,7,10,13,16,19,22,24])
plt.tight_layout(); plt.savefig("out/figs/real_profile.png",dpi=200); plt.close()
def rd(f):
    r=list(csv.reader(open(f),delimiter=";"))[1:]; return np.array([[float(x) for x in a] for a in r])
S=rd("out/results/e11_sweep.csv"); R=rd("out/results/e11_rp.csv")
# синтетичні
syn=[(0.67,1431/76*365*0+0)]
fig,ax=plt.subplots(figsize=(7.2,3.6))
ax.plot(S[:,1],S[:,2],"o-",color="#1f4e9c",label="стаціонарна 5 кВт·год (запропонований метод)")
ax.plot(S[:,1],S[:,4],"x:",color="#777",label="оракул")
ax.plot(R[:,1],R[:,2],"s-",color="#e08a2c",label="RIVER Pro (запропонований метод)")
ax.axhline(0,color="k",lw=.8); ax.set_xlabel("Питома вартість зносу κ₀, грн/кВт·год"); ax.set_ylabel("Економія за 71 добу, грн"); ax.grid(alpha=.3); ax.legend(fontsize=8)
plt.tight_layout(); plt.savefig("out/figs/real_sweep.png",dpi=200); plt.close()
print("mean evening/midday", P[:,17:23].mean(), P[:,10:15].mean(), "share<=0.1 UAH/kWh",(P<=0.1).mean())
