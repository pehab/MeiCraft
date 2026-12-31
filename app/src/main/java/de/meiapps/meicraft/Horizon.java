package de.meiapps.meicraft;

/** Geography for large new mixed worlds and presentation-only seasons. */
final class Horizon {
    static final int MOSAIC=14;
    static final String[] MONTHS={"Aus","Frühling","Sommer","Herbst","Winter","Automatisch"};
    static final long PERIOD=30*60*1000L;
    int setting=-1,season;
    static int seasonAt(int choice,long now){
        if(choice==5)return 1+(int)Math.floorMod(Math.floorDiv(now,PERIOD),4L);
        return choice>=1&&choice<=4?choice:0;
    }
    static double blend(double a,double b,double t){
        t=Math.min(1,Math.max(0,t));return a+(b-a)*t*t*(3-2*t);
    }
    static int height(long seed,int x,int z){
        int plains=OnlineTerrain.height(seed,x,z);
        if(x<112&&z<112)return plains;
        double river=riverX(seed,z);
        double h=blend(plains,OnlineTerrain.height(seed,x,z,4),(x-198)/65.);
        h=blend(h,OnlineTerrain.height(seed,x,z,5),(z-130)/75.);
        double coast=z-260-21*Math.sin((x+Math.floorMod(seed,80L))*.032);
        h=blend(h,OnlineTerrain.height(seed,x,z,3),(coast+25)/48);
        double bank=Math.abs(x-river);
        h=blend(8,h,(bank-4)/13);
        // High spring and rock shelf west of the lower basin.
        double range=Math.max(Math.abs(x-267),Math.abs(z-211));
        h=blend(z<211?27:9,h,(range-7)/9);
        return (int)Math.round(h);
    }
    static double riverX(long seed,int z){
        double course=157+18*Math.sin(z*.036+Math.floorMod(seed,18L))+6*Math.cos(z*.077);
        // Keep the channel between the seeded adventure sites and their shorelines.
        double bend=blend(160,139,(z-50)/60.);
        return blend(bend,course,(z-180)/55.);
    }
    static void falls(World tile,int ox,int oz){
        for(int gx=265;gx<=269;gx++)for(int gz=205;gz<=211;gz++){
            int x=gx-ox,z=gz-oz;
            if(!tile.contains(x,12,z))continue;
            for(int y=gz==211?13:27;y<World.H;y++)
                tile.blocks[tile.idx(x,y,z)]=(byte)(y<=27?10:0);
        }
    }
    static int collection(String name){
        for(int i=0;i<Adventure.PRIZES.length;i++)if(name.equals("★ "+Adventure.PRIZES[i]))return i;
        return -1;
    }
    static int shared(World w){
        int bits=0;
        for(Atlas.Pin pin:w.atlas.shared.values()){
            int k=collection(pin.name);
            if(k>=0&&pin.icon==0)bits|=1<<k;
        }
        return bits;
    }
}
