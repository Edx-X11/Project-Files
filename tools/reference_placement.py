#!/usr/bin/env python3
"""Reference values for the RBI Archive's Minecraft structure maths.

An independent re-implementation of Java's linear congruential generator (it doesn't use
java.util.Random), following the steps documented by the cubiomes library
(https://github.com/Cubitect/cubiomes, MIT). The Java tests compare against its output, which is saved
in src/test/resources/placement-vectors.csv.

    python3 tools/reference_placement.py > all-vectors.txt
"""
M=(1<<48)-1; K=0x5DEECE66D
def s64(x): x&=(1<<64)-1; return x-(1<<64) if x>>63 else x
def i32(x): x&=0xffffffff; return x-(1<<32) if x>>31 else x
class R:
    def __init__(s,seed): s.s=(seed^K)&M
    def next(s,b): s.s=(s.s*K+0xB)&M; return i32(s.s>>(48-b))
    def nextInt(s,n=None):
        if n is None: return s.next(32)
        if n&(-n)==n: return i32((n*s.next(31))>>31)
        while True:
            b=s.next(31); v=b%n
            if b-v+(n-1) < (1<<31): return v
    def nextFloat(s): return s.next(24)/float(1<<24)
T={'VILLAGE':(10387312,34,8,0),'PILLAGER_OUTPOST':(165745296,32,8,0),'DESERT_PYRAMID':(14357617,32,8,0),'JUNGLE_TEMPLE':(14357619,32,8,0),
'SWAMP_HUT':(14357620,32,8,0),'IGLOO':(14357618,32,8,0),'OCEAN_MONUMENT':(10387313,32,5,1),'WOODLAND_MANSION':(10387319,80,20,1),
'OCEAN_RUIN':(14357621,20,8,0),'SHIPWRECK':(165745295,24,4,0),'RUINED_PORTAL':(34222645,40,15,0),'ANCIENT_CITY':(20083232,24,8,0),
'TRAIL_RUINS':(83469867,34,8,0),'TRIAL_CHAMBERS':(94251327,34,12,0)}
def pos(name,seed,rx,rz):
    salt,sp,sep,tri=T[name]; r=R(s64(rx*341873128712+rz*132897987541+seed+salt)); rng=sp-sep
    if tri: x=(r.nextInt(rng)+r.nextInt(rng))//2; z=(r.nextInt(rng)+r.nextInt(rng))//2
    else: x=r.nextInt(rng); z=r.nextInt(rng)
    cx,cz=rx*sp+x,rz*sp+z
    if name=='PILLAGER_OUTPOST':
        a=cx>>4; b=cz>>4; rr=R(s64(i32(a ^ (b<<4)) ^ seed)); rr.nextInt()
        if rr.nextInt(5)!=0: return None
    return (cx,cz)
def slime(seed,x,z):
    v=s64(seed+i32(x*x*0x4c1906)+i32(x*0x5ac0db)+i32(z*z)*0x4307a7+i32(z*0x5f24f)) ^ 0x3ad8025f
    return R(s64(v)).nextInt(10)==0
def treasure(seed,x,z):
    return R(s64(x*341873128712+z*132897987541+seed+10387320)).nextFloat()<0.01
seeds=[0,1,12345,-4172144997902289642,8675309,-1,2151901553968352745,(1<<47)+12,-(1<<62)]
for sd in seeds:
    for n in T:
        for rx in range(-3,4):
            for rz in range(-3,4):
                p=pos(n,sd,rx,rz); print(f"S,{sd},{n},{rx},{rz},{p[0] if p else 'none'},{p[1] if p else 'none'}")
    for x in range(-50,51,7):
        for z in range(-50,51,3): print(f"L,{sd},{x},{z},{int(slime(sd,x,z))}")
    for x in range(-20,21):
        for z in range(-20,21):
            if treasure(sd,x,z): print(f"T,{sd},{x},{z}")
