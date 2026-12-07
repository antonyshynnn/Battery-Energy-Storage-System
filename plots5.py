import csv, numpy as np, matplotlib; matplotlib.use("Agg"); import matplotlib.pyplot as plt
plt.rcParams["font.family"]="DejaVu Serif"; plt.rcParams["font.size"]=9
MON=["січ","лют","бер","кві","тра","чер","лип","сер","вер","жов","лис"]
# --- сезонність цін
rows=list(csv.reader(open("data/oree_year/mkt.csv")))[1:]
P=np.array([[float(x) for x in r[1:]] for r in rows])/1000; mo=np.array([int(r[0][5:7]) for r in rows])
mid=[P[mo==m][:,10:15].mean() for m in range(1,12)]; ev=[P[mo==m][:,17:23].mean() for m in range(1,12)]; avg=[P[mo==m].mean() for m in range(1,12)]
fig,ax=plt.subplots(figsize=(7.2,3.3)); x=np.arange(11)
ax.plot(x,ev,"o-",color="#b22222",label="вечір (18:00–23:00)"); ax.plot(x,avg,"s--",color="#555",label="середнє за добу"); ax.plot(x,mid,"^-",color="#1f4e9c",label="день (11:00–15:00)")
ax.fill_between(x,mid,ev,color="#f2c6c6",alpha=.4); ax.set_xticks(x); ax.set_xticklabels(MON); ax.set_ylabel("Ціна РДН, грн/кВт·год"); ax.grid(alpha=.3); ax.legend(fontsize=8)
plt.tight_layout(); plt.savefig("out/figs/y_season.png",dpi=200); plt.close()
# --- добовий план
D=list(csv.reader(open("out/results/y6_day.csv"),delimiter=";"))[1:]
days=sorted({r[0] for r in D},key=lambda s:-int(s)==0)
fig,axs=plt.subplots(2,2,figsize=(8.2,5),sharex=True,gridspec_kw={"height_ratios":[1,1.5]})
import datetime
for j,dd in enumerate(["118","14"]):
    R=[r for r in D if r[0]==dd]; h=np.arange(24); pr=[float(r[2]) for r in R]
    date=datetime.date(2026,1,1)+datetime.timedelta(days=int(dd))
    axs[0,j].step(h,pr,where="post",color="#444"); axs[0,j].set_title(date.strftime("%d.%m.%Y"),fontsize=9); axs[0,j].grid(alpha=.3)
    for k,(c,l) in enumerate([("#e08a2c","порогова"),("#999","ДП без зносу"),("#1f4e9c","запропонований метод")]):
        axs[1,j].plot(np.arange(25),[0.5]+[float(r[4+k]) for r in R],color=c,label=l,lw=1.8)
    axs[1,j].axhspan(0.2,0.8,color="#d9ead3",alpha=.5); axs[1,j].set_xlabel("Година доби"); axs[1,j].grid(alpha=.3); axs[1,j].set_ylim(0,1.05)
axs[0,0].set_ylabel("Ціна, грн/кВт·год"); axs[1,0].set_ylabel("SoC"); axs[1,1].legend(fontsize=7,loc="lower right")
plt.tight_layout(); plt.savefig("out/figs/y_day.png",dpi=200); plt.close()
# --- місячна економія
M=list(csv.reader(open("out/results/y1_monthly.csv"),delimiter=";"))[1:]
fig,ax=plt.subplots(figsize=(7.2,3.3)); w=0.2
for k,(sc,c,l) in enumerate([("Стаціонарна LFP, κ0=1,0","#1f4e9c","LFP, κ₀ = 1,0"),("Стаціонарна LFP, κ0=2,0","#4a86c8","LFP, κ₀ = 2,0"),("Стаціонарна LFP, κ0=3,3","#9bb7d8","LFP, κ₀ = 3,3"),("River Pro, вартість пакета","#e08a2c","River Pro (пакет)")]):
    v=[float(r[2]) for r in M if r[0]==sc]; ax.bar(np.arange(11)+(k-1.5)*w,v,w,color=c,label=l)
ax.axhline(0,color="k",lw=.6); ax.set_xticks(range(11)); ax.set_xticklabels(MON); ax.set_ylabel("Економія за місяць, грн"); ax.grid(alpha=.3,axis="y"); ax.legend(fontsize=7,ncol=2)
plt.tight_layout(); plt.savefig("out/figs/y_monthly.png",dpi=200); plt.close()
