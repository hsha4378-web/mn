"""Numbers of the houses. Players name houses and own them online by number, so what stood at a place in the file as it was before keeps its number there."""
import math
def keep(H,drop,L,old,R=8):
    """H: houses of the open map, drop: numbers of those that are gone, L: what is new, old: the houses.json of the update before. Gives the whole list."""
    out=list(H)
    for i in drop:out[i]=None
    free=set(drop)|set(range(len(H),max(len(old),len(H))));G={}
    for i in free:
        if i<len(old) and old[i]:G.setdefault((int(old[i][0]//R),int(old[i][1]//R)),[]).append(i)
    P=[]
    for j,h in enumerate(L):
        a,b=int(h[0]//R),int(h[1]//R)
        for u in(a-1,a,a+1):
            for v in(b-1,b,b+1):
                for i in G.get((u,v),()):
                    d=math.hypot(old[i][0]-h[0],old[i][1]-h[1])
                    if d<R:P.append((d,i,j))
    at={};done=set()
    for d,i,j in sorted(P):
        if i in free and j not in done:at[i]=L[j];free.discard(i);done.add(j)
    rest=[h for j,h in enumerate(L) if j not in done]
    # numbers nobody had come first, so that a name given to a house that is gone does not turn up elsewhere sooner than needed
    order=sorted(free,key=lambda i:(i>=len(H),bool(i<len(old) and old[i]),i))
    for h in rest:
        if order:at[order.pop(0)]=h
        else:at[max(max(at,default=0),len(out)-1,len(old)-1)+1]=h
    n=max(list(at)+[len(out)-1])+1;out+=[None]*(n-len(out))
    for i,h in at.items():out[i]=h
    return out
