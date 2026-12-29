package de.meiapps.meicraft;

/** Server-adjusted clock online. No weather packets or block mutations. */
final class Weather {
    float cloud,rain,drift,fall;
    float dusk;
    // The shared sky advances independently of the offline survival simulation.
    float solarTime;
    boolean onlineNight(){return solarTime>=Survival.NIGHT&&solarTime<Survival.DAWN;}
    String phase(){
        return solarTime<Survival.DUSK?"Tag":solarTime<Survival.NIGHT?"Abend":onlineNight()?"Nacht":"Morgen";
    }
    float onlineShade(){return fade((long)(solarTime*1000),450000,720000,30000);}
    float light(World w){
        if(w.online)return 1-.64f*onlineShade();
        return w.story?w.survival.daylight():1-.38f*dusk;
    }
    boolean dark(World w){
        return w.online?onlineNight():w.story?w.survival.night():dusk>.6f;
    }
    boolean rainbow,magic,active;
    void tick(long seed,long now){
        long phase=Math.floorMod(now+Math.floorMod(seed,480000L),480000L);
        solarTime=Math.floorMod(now+Math.floorMod(seed,720000L),720000L)/1000f;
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
