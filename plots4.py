import csv, matplotlib; matplotlib.use("Agg"); import matplotlib.pyplot as plt
plt.rcParams["font.family"]="DejaVu Serif"; plt.rcParams["font.size"]=9
rows=list(csv.reader(open("out/results/e12_outage.csv"),delimiter=";"))[1:]
sc=sorted({r[0] for r in rows},key=lambda x:x)
fig,axs=plt.subplots(1,2,figsize=(8.2,3.6))
lab={"Без накопичувача":"без накопичувача","Порогова (rule-based)":"порогова","Завжди повний заряд":"завжди повний","Метод без урахування відключень":"метод, w=0","Метод із відомим графіком":"метод, відомий графік","Метод зі сталим резервом 50 %":"метод, резерв 50 %"}
for ax,s in zip(axs,["River Pro, вартість пакета","Стаціонарна LFP, κ0=2,0"]):
    R=[r for r in rows if r[0]==s]
    known=[(float(r[4]),float(r[3]),r[2]) for r in R if r[1]=="Метод із відомим графіком"]
    ax.plot([k[0] for k in known],[k[1] for k in known],"o-",color="#1f4e9c",label="метод, відомий графік (w = 1…30)")
    for x,y,w in known: ax.annotate("w="+w,(x,y),textcoords="offset points",xytext=(4,-10),fontsize=7)
    for r in R:
        if r[1]=="Метод із відомим графіком": continue
        c={"Без накопичувача":"k","Порогова (rule-based)":"#e08a2c","Завжди повний заряд":"#b22222","Метод без урахування відключень":"#2e8b57","Метод зі сталим резервом 50 %":"#8a4fa8"}[r[1]]
        ax.scatter(float(r[4]),max(float(r[3]),-2150) if "LFP" in s else float(r[3]),color=c,s=40,zorder=3,label=lab[r[1]])
    if "LFP" in s:
        ax.set_ylim(-2200,500); ax.annotate("«завжди повний»: −8 032 грн\n(за межами шкали)",(144,-2150),fontsize=7,ha="right",color="#b22222")
    ax.axhline(0,color="k",lw=.6); ax.set_title(s,fontsize=9); ax.set_xlabel("Віддано під час відключень, кВт·год"); ax.grid(alpha=.3)
axs[0].set_ylabel("Економія за 71 добу, грн"); axs[1].legend(fontsize=6.5,loc="center left")
plt.tight_layout(); plt.savefig("out/figs/outage.png",dpi=200)
