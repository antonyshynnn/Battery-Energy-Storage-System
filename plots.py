import csv, numpy as np, os
import matplotlib; matplotlib.use("Agg")
import matplotlib.pyplot as plt
plt.rcParams["font.family"]="DejaVu Serif"; plt.rcParams["font.size"]=10
os.makedirs("out/figs",exist_ok=True)
R="out/results/"
# E3: day
rows=list(csv.reader(open(R+"e3_day.csv",encoding="utf-8")))
day=rows[0][1]; hdr=rows[1]; d=np.array([[float(x) for x in r] for r in rows[2:]])
fig,ax=plt.subplots(2,1,figsize=(7.6,6),sharex=True)
h=d[:,0]
ax[0].step(h,d[:,1],where="post",color="#b22222"); ax[0].set_ylabel("Ціна $c_t$, грн/кВт·год"); ax[0].grid(alpha=.3)
ax2=ax[0].twinx(); ax2.step(h,d[:,2],where="post",color="#777",ls="--"); ax2.set_ylabel("Навантаження $L_t$, Вт")
ax[0].set_title("Доба з найвищою ціною: ціна та навантаження",fontsize=10)
ax[1].axhspan(20,80,color="#d9ead3",alpha=.5,label="вікно 20–80 %")
ax[1].plot(np.r_[0,h+1],np.r_[50,d[:,4]*100],"o-",color="#1f4e9c",label="запропонований метод (ДП)")
ax[1].plot(np.r_[0,h+1],np.r_[50,d[:,3]*100],"s--",color="#e69138",label="порогова стратегія")
ax[1].plot(np.r_[0,h+1],np.r_[50,d[:,6]*100],"^:",color="#555",label="ДП без зносу (лінійна модель)")
ax[1].set_ylabel("SoC, %"); ax[1].set_xlabel("Година доби"); ax[1].set_ylim(0,105); ax[1].grid(alpha=.3); ax[1].legend(fontsize=8,loc="lower left")
plt.tight_layout(); plt.savefig("out/figs/day.png",dpi=200); plt.close()
# value function heatmap
v=np.array([[float(x) for x in r] for r in list(csv.reader(open(R+"e3_value.csv")))[1:]])
ts=sorted(set(v[:,0])); ss=sorted(set(v[:,1])); M=np.zeros((len(ss),len(ts)))
for t,s,val in v: M[ss.index(s),ts.index(t)]=val
fig,ax=plt.subplots(figsize=(7.2,4.2)); im=ax.imshow(M,origin="lower",aspect="auto",extent=[0,24,ss[0]*100,ss[-1]*100],cmap="viridis")
ax.axhline(20,color="w",ls="--",lw=.8); ax.axhline(80,color="w",ls="--",lw=.8)
ax.set_xlabel("Година доби $t$"); ax.set_ylabel("SoC, %"); ax.set_title("Функція цінності $V_t(SoC)$, грн (мінімальні майбутні витрати)",fontsize=10); plt.colorbar(im,label="грн")
plt.tight_layout(); plt.savefig("out/figs/value.png",dpi=200); plt.close()
# E2 sensitivity
rows=list(csv.DictReader(open(R+"e2_sensitivity.csv",encoding="utf-8")))
strat=[]; 
for r in rows:
    if r["strategy"] not in strat: strat.append(r["strategy"])
fig,ax=plt.subplots(figsize=(7.4,4.4))
sty={"Порогова (rule-based)":("#e69138","s--"),"ДП без зносу та з лінійним ККД (аналог LP/MPC)":("#555","^:"),"Запропонований метод (ДП; повна модель)":("#1f4e9c","o-"),"Оракул (ідеальний прогноз)":("#38761d","x-")}
for s_ in strat:
    if s_ not in sty: continue
    xs=[float(r["kappa0"]) for r in rows if r["strategy"]==s_]; ys=[float(r["saving_vs_nobat"]) for r in rows if r["strategy"]==s_]
    ax.plot(xs,ys,sty[s_][1],color=sty[s_][0],label=s_.replace(" (аналог LP/MPC)",""))
ax.axhline(0,color="k",lw=.8); ax.set_xscale("log"); ax.set_xlabel("Питома вартість зносу $\\kappa_0$, грн/кВт·год (лог. шкала)"); ax.set_ylabel("Економія відносно «без накопичувача», грн за 76 діб")
ax.set_ylim(-1500,300); ax.grid(alpha=.3); ax.legend(fontsize=7.5,loc="lower left"); plt.tight_layout(); plt.savefig("out/figs/sens.png",dpi=200); plt.close()
# E4
if os.path.exists(R+"e4_breakeven.csv"):
    rows=list(csv.DictReader(open(R+"e4_breakeven.csv")))
    fig,ax=plt.subplots(figsize=(6.8,4)); x=[float(r["mean_peak_price"]) for r in rows]; y=[float(r["breakeven_kappa0"]) for r in rows]
    ax.plot(x,y,"o-",color="#1f4e9c")
    for r in rows: ax.annotate(f'{float(r["scarcity_prob"]):.0%}',(float(r["mean_peak_price"]),float(r["breakeven_kappa0"])),textcoords="offset points",xytext=(4,5),fontsize=8)
    ax.set_xlabel("Середня вечірня ціна (17–23 год), грн/кВт·год"); ax.set_ylabel("Беззбиткова питома вартість зносу $\\kappa_0$, грн/кВт·год"); ax.grid(alpha=.3)
    ax.set_title("Умова доцільності циклювання (підписи: частка «дефіцитних» діб)",fontsize=9.5); plt.tight_layout(); plt.savefig("out/figs/breakeven.png",dpi=200); plt.close()
print("ok")
