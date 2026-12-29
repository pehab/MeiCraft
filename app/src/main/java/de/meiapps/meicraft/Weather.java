package de.meiapps.meicraft;

/** Server-adjusted clock online. No weather packets or block mutations. */
final class Weather {
    float cloud,rain,drift,fall;
    float dusk;
    boolean rainbow,magic,active;
    void tick(long seed,long now){
        long phase=Math.floorMod(now+Math.floorMod(seed,480000L),480000L);
        active=true;
        dusk=fade(phase,65000,210000,35000);
        rainbow=phase>=390000;
        magic=rainbow&&Math.floorMod(Math.floorDiv(now+Math.floorMod(seed,480000L),480000L),3)==0;
        cloud=fade(phase,215000,450000,45000);
        rain=fade(phase,315000,390000,12000);
        drift=Math.floorMod(now,90000L)/90000f;
        fall=Math.floorMod(now,800L)/800f;
    }
    static float fade(long time,long begin,long end,long transition){
        float t=Math.max(0,Math.min(1,Math.min(time-begin,end-time)/(float)transition));
        return t*t*(3-2*t);
    }
    boolean exposed(World w,int x,int y,int z){
        if(!w.contains(x,y,z))return false;
        for(int j=y;j<World.H;j++)
            if(w.get(x,j,z)!=0&&!w.ships.hidden.get(w.idx(x,j,z)))return false;
        return true;
    }
}
