package de.meiapps.meicraft;

/** One village in the starting sector. All paths use the shared world clock. */
final class Village {
    static final String[] JOB={"Bäuerin","Fischer","Händlerin","Handwerker"};
    static final String[] NAME={"Mila","Finn","Lina","Ben"};
    static final int[] COLOR={0x659731,0x327db2,0xa7528e,0xb25428};
    static final int FIRST=2110;
    // payment, quantity, reward, quantity. Second half are optional delivery requests.
    static final int[][] DEAL={{2,4,1,2},{4,4,8,1},{5,3,7,3},{3,5,9,3},
        {5,6,6,8},{9,8,22,2},{8,4,11,2},{7,8,23,4}};
    static final String[] HELP={"Für meinen Garten brauche ich Holz.","Bring mir Bretter für den Steg.",
        "Mein Laden braucht neue Fenster.","Ich baue einen Ofen aus Ziegeln."};
    static String trade(Story stock,int i){
        int[] d=DEAL[i];
        if(stock.inventory[d[0]]<d[1])return "Du brauchst "+d[1]+" "+World.NAMES[d[0]];
        if(!stock.add(d[2],d[3]))return "Kein Platz im Vorrat";
        stock.inventory[d[0]]-=d[1];
        return "Danke! Du bekommst "+d[3]+" "+World.NAMES[d[2]]+".";
    }
    static final class Person {
        float x,y,z,walk,yaw;
        boolean visible,home,detour;
    }
    final Person[] people={new Person(),new Person(),new Person(),new Person()};
    final int x,z;
    int floor;
    final Furniture.Item[] beds=new Furniture.Item[4];
    long nextCheck;
    Village(boolean shared){x=shared?48:24;z=shared?24:48;}
    static boolean sheltered(World w,Furniture.Item b){
        if(b.kind!=Furniture.BED||b.hull(w)!=null||!b.clear(w)||w.get(b.x,b.y+2,b.z)!=0)return false;
        for(int h=3;h<=8;h++)if(w.solid(b.x,b.y+h,b.z))return true;
        return false;
    }
    void locate(World w){
        // The starting sector's original elevation is independent of edits and load order.
        if(floor<=1){
            if(w.online){
                int h=OnlineTerrain.height(w.seed,x,z,w.terrainVersion);
                floor=Math.max(World.SEA+1,Math.min(World.H-8,h));
            }else{
                for(int y=World.H-8;y>=World.SEA+1;y--){
                    if(w.get(x,y,z)==23&&w.get(x,y-1,z)==11){floor=y;break;}
                    // Older local saves have no separate elevation. Check the original doorways.
                    int matches=0;
                    for(int dx=-4;dx<=4;dx+=8)for(int dz=-5;dz<=5;dz+=10)
                        if(w.get(x+dx,y,z+dz)==9&&w.get(x+dx,y+3,z+dz)==11)matches++;
                    if(matches>=2){floor=y;break;}
                }
            }
        }
        java.util.Arrays.fill(beds,null);
        for(Furniture.Item b:w.home.all.values()){
            if(b.kind!=Furniture.BED||!b.on||b.finish>=4||!sheltered(w,b))continue;
            Furniture.Item old=beds[b.finish];
            if(old==null||w.idx(b.x,b.y,b.z)<w.idx(old.x,old.y,old.z))beds[b.finish]=b;
        }
    }
    static boolean clear(World w,int px,int py,int pz){
        return py>1&&py+1<World.H&&w.solid(px,py-1,pz)&&w.get(px,py,pz)==0&&w.get(px,py+1,pz)==0;
    }
    boolean alternative(World w,Person p,int index){
        int cx=(int)p.x,cz=(int)p.z;
        for(int r=1;r<=4;r++)for(int dx=-r;dx<=r;dx++)for(int dz=-r;dz<=r;dz++){
            if(Math.abs(dx)+Math.abs(dz)!=r)continue;
            int px=cx+dx,pz=cz+dz;
            if(!clear(w,px,floor+1,pz)||w.home.all.containsKey(w.idx(px,floor,pz)))continue;
            boolean taken=false;
            for(int j=0;j<index;j++)if(people[j].visible&&(int)people[j].x==px&&(int)people[j].z==pz)taken=true;
            if(taken)continue;
            p.x=px+.5f;p.z=pz+.5f;p.walk=0;return true;
        }
        return false;
    }
    String report(World w){
        StringBuilder out=new StringBuilder("Dorf · Markt X ").append(x).append(" / Z ").append(z)
            .append(" · Boden ").append(floor).append(w.weather.dark(w)?" · Nacht":" · Tag");
        if(w.get(x,floor,z)!=23||w.get(x,floor-1,z)!=11)out.append(" · Marktmitte verändert oder noch nicht geladen");
        for(int i=0;i<people.length;i++){
            Person p=people[i];
            out.append("\n").append(NAME[i]).append(" · ").append(!p.visible?"Platz fehlt oder Bereich lädt":
                p.detour?"Ausweichplatz":p.home?(beds[i]!=null?"am eigenen Bett":"im Dorfhaus"):"unterwegs");
            out.append(" · X ").append((int)p.x).append(" / Y ").append((int)p.y).append(" / Z ").append((int)p.z);
        }
        return out.toString();
    }
    void tick(World w,long now){
        if(now>=nextCheck||nextCheck-now>500){locate(w);nextCheck=now+500;}
        float t=w.online?w.weather.solarTime:w.story?w.survival.time:
            Math.floorMod(now+Math.floorMod(w.seed,480000L)+335000L,480000L)*.0015f;
        boolean night=w.weather.dark(w);
        for(int i=0;i<4;i++){
            Person p=people[i];
            int dir=i<2?-1:1;
            float offset=(i%2==0?-4:4);
            p.home=night;
            p.walk=0;
            if(night&&beds[i]!=null){
                Furniture.Item b=beds[i];p.x=b.x+.5f;p.z=b.z+.5f;p.y=b.y+1.45f;p.yaw=b.angle(null);
            }else{
                float phase=(t+8*i)%60;
                float distance=night?6:phase<6?6-phase*.7f:phase<36?1.8f:phase<42?1.8f+(phase-36)*.7f:6;
                p.x=x+offset+.5f;p.z=z+.5f+dir*distance;p.y=floor+1;
                p.yaw=(dir<0)^(phase>=36&&phase<42&&!night)?(float)Math.PI:0;
                if(!night&&(phase<6||phase>=36&&phase<42))p.walk=(float)Math.sin(t*7)*.095f;
            }
            int px=(int)p.x,py=(int)p.y,pz=(int)p.z;
            p.visible=clear(w,px,py,pz);
            p.detour=!p.visible&&floor>1&&!(night&&beds[i]!=null)&&alternative(w,p,i);
            p.visible|=p.detour;
        }
    }
    boolean near(World w,int i){
        Person p=people[i];
        float dx=p.x-w.x,dz=p.z-w.z;
        return p.visible&&dx*dx+dz*dz<25&&Math.abs(w.y-p.y-1.6f)<2.5f&&w.clearLine(w.x,w.y,w.z,p.x,p.y+1.4f,p.z);
    }
    void build(World w){
        int h=World.H-6;
        while(h>World.SEA+1&&(!w.solid(x,h,z)||w.get(x,h,z)==6||w.get(x,h,z)==5))h--;
        floor=Math.min(h,World.H-8);
        Adventure.Build a=new Adventure.Build(w,x,z,0);a.floor=floor;
        a.box(-10,1,-10,10,World.H-1-floor,10,0);
        a.box(-10,2-floor,-10,10,-1,10,2);
        a.box(-10,0,-10,10,0,10,1);
        a.box(-10,0,-1,10,0,1,4);a.box(-1,0,-10,1,0,10,4);
        a.put(0,0,0,23);a.put(0,-1,0,11);
        for(int i=0;i<4;i++){
            int u=i%2==0?-4:4,d=i<2?-1:1,v=d*7;
            a.box(u-2,0,v-2,u+2,3,v+2,9);
            a.box(u-1,1,v-1,u+1,3,v+1,0);
            a.box(u,1,v-2*d,u,2,v-2*d,0);
            a.put(u,3,v-2*d,11);
            for(int j=-1;j<=1;j+=2){
                a.put(u+2*j,2,v,8);
                a.put(u+j,2,v-2*d,8);
                a.box(u+2*j,1,d*2,u+2*j,1,d*2,5);
            }
            for(int j=0;j<3;j++)a.box(u-2+j,4+j,v-2,u+2-j,4+j,v+2,i%2==0?7:19);
            a.box(u-2,0,Math.min(d,v-2*d),u+2,0,Math.max(d,v-2*d),9);
            a.box(u-1,1,0,u+1,1,0,9);
            a.put(u,2,0,i%2==0?11:20);
        }
        a.box(-9,0,-8,-7,0,-3,2);
        for(int j=-8;j<=-3;j++){a.put(-8,0,j,10);if(j%2==0)a.put(-9,1,j,6);}
        a.box(7,0,-8,9,0,-3,10);
        a.box(7,1,6,8,1,8,7);a.put(8,2,7,19);
        a.box(-9,1,6,-8,1,7,9);a.put(-9,2,7,8);
        w.forge.initialize(w);
    }
}
