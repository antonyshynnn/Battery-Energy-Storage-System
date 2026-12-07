import pandas as pd, sys, os
n=sys.argv[1]
df=pd.read_csv(f"/mnt/user-data/uploads/House_{n}.csv",usecols=["Time","Aggregate"],parse_dates=["Time"])
df=df.set_index("Time")["Aggregate"]
h=df.resample("1h").mean()
cnt=df.resample("1h").count()
out=pd.DataFrame({"w":h,"n":cnt})
out.to_csv(f"/home/claude/bess/data/refit/House_{n}_hourly.csv")
print(n,len(df),out.index.min(),out.index.max(),flush=True)
