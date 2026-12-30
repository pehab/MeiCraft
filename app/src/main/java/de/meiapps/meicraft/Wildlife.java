package de.meiapps.meicraft;

import java.util.ArrayList;

/** A small, deterministic habitat per 12 x 12 patch. Tamed animals replace their wild counterparts. */
final class Wildlife {
    static final int SHEEP=0,HARE=1,DUCK=2,DOG=3,CAT=4;
    static final class Animal {
        final int kind,x,y,z,dx,dz,length,offset;
        float px,py,pz,yaw,stride,graze,joy;
        Pets.Pet pet;
        String name(){return kind>=Habitats.FISH?Habitats.NAMES[kind-Habitats.FISH]:kind==DOG?"Hund":kind==CAT?"Katze":kind==DUCK?"Ente":kind==HARE?"Hase":"Schaf";}
        Animal(int kind,int x,int y,int z,int dx,int dz,int length,int offset){
            this.kind=kind;this.x=x;this.y=y;this.z=z;this.dx=dx;this.dz=dz;this.length=length;this.offset=offset;
        }
        void pose(long now){
            int travel=length*1200,half=travel+2400;
            int phase=(int)Math.floorMod(now+offset,2L*half);
            boolean returning=phase>=half;
            int local=phase%half;
            float distance=Math.min(local,travel)/1200f;
            if(returning)distance=length-distance;
            px=x+.5f+dx*distance;pz=z+.5f+dz*distance;
            float turn=Math.max(0,local-travel-1600)/800f;
            yaw=(float)(Math.atan2(-dx,-dz)+(returning?1+turn:turn)*Math.PI);
            stride=local<travel?(float)Math.sin(local*Math.PI/300):0;
            graze=local>travel&&turn==0?(float)Math.sin((local-travel)*Math.PI/1600):0;
            py=y+1+(kind==DUCK?-.12f+.035f*(float)Math.sin(phase*.004):kind==HARE?.24f*Math.abs(stride):0);
            if(kind>=Habitats.FISH)Habitats.pose(this,now);
        }
    }
    final ArrayList<Animal> nearby=new ArrayList<>();
    int cx=-1,cz=-1,revision;
    long checked,petTime;
    Animal friend,bow;
    int conditions=-1;
    Animal target(World w){
        if(w.boat.active||w.tracks.ride.active())return null;
        double cp=Math.cos(w.pitch),vx=-Math.sin(w.yaw)*cp,vy=Math.sin(w.pitch),vz=-Math.cos(w.yaw)*cp;
        Animal best=null;double score=1;
        for(Animal a:nearby){
            float y=a.py+(a.kind==SHEEP?.5f:a.kind==Habitats.CHAMELEON?.28f:.35f);
            double dx=a.px-w.x,dy=y-w.y,dz=a.pz-w.z,d2=dx*dx+dy*dy+dz*dz;
            if(d2>16)continue;
            double t=dx*vx+dy*vy+dz*vz,miss=d2-t*t;
            if(t<=0||miss>.48||miss+.02*t>=score||!w.clearLine(w.x,w.y,w.z,a.px,y,a.pz,true))continue;
            best=a;score=miss+.02*t;
        }
        return best;
    }
    String pet(World w,long now){
        Animal a=target(w);if(a==null)return null;
        return stroke(a,now);
    }
    String stroke(Animal a,long now){
        friend=a;petTime=now;
        if(a.kind>=Habitats.FISH)return Habitats.GREETINGS[a.kind-Habitats.FISH];
        if(a.kind==CAT)return "Schnurr …";
        if(a.kind==DOG)return "Wuff! Der Hund wedelt mit dem Schwanz.";
        return a.kind==DUCK?"Quak! Die Ente freut sich.":a.kind==HARE?"Der Hase hüpft vor Freude!":"Mäh! Das Schaf mag dich.";
    }
    void tick(World w,long now){
        int patchX=(int)w.x/12,b=(int)w.z/12;
        boolean dark=w.weather.dark(w);
        int state=(dark?1:0)+(w.weather.rain>.7f?2:0)+(w.weather.rainbow?4:0)+(w.weather.magic?8:0);
        if(state!=conditions||patchX!=cx||b!=cz||now<checked||now-checked>=2000||revision!=w.revision&&now-checked>=250){
            conditions=state;cx=patchX;cz=b;revision=w.revision;checked=now;nearby.clear();
            for(int i=Math.max(0,patchX-2);i<=patchX+2&&i*12<w.width;i++)
                for(int j=Math.max(0,b-2);j<=b+2&&j*12<w.depth;j++)find(w,i,j);
            bow=w.weather.rainbow?Habitats.endpoint(w):null;
            if(w.weather.magic&&bow!=null&&!w.pets.all.containsKey(Zoo.FIRST))nearby.add(bow);
            if(w.weather.active){
                Zoo.trees(w,this);
                int limit=nearby.size()+7;
                for(int r=0;r<=2;r++)for(int i=patchX-r;i<=patchX+r;i++)for(int j=b-r;j<=b+r;j++){
                    if(nearby.size()>=limit||Math.max(Math.abs(i-patchX),Math.abs(j-b))!=r||
                        i<0||j<0||i*12>=w.width||j*12>=w.depth)continue;
                    Habitats.find(w,this,i,j,dark);
                }
            }
        }
        nearby.removeIf(a->a.pet!=null);
        for(Pets.Pet p:w.pets.all.values()){
            if(p.owner==w.pets.local)p.leader(w.x,w.y,w.z,now);
            boolean follows=p.mode==Pets.FOLLOW&&p.seen!=0&&Math.abs(now-p.seen)<2500;
            if(Math.abs((follows?p.leaderX:p.x)-w.x)>32||Math.abs((follows?p.leaderZ:p.z)-w.z)>32)continue;
            p.pose(w,now);
            if(p.model.py>=0)nearby.add(p.model);
        }
        if(now-petTime>=2200||now<petTime)friend=null;
        for(Animal a:nearby){
            if(a.pet==null){
                if(a.kind==Habitats.CHAMELEON)Zoo.climb(w,a,now);
                else a.pose(now);
            }
            a.joy=0;
            if(friend==null||friend.x!=a.x||friend.y!=a.y||friend.z!=a.z||friend.kind!=a.kind)continue;
            float t=(now-petTime)/2200f;
            a.joy=(float)Math.sin(t*Math.PI);
            if(a.kind==Habitats.CHAMELEON||a.kind==Habitats.FISH)continue;
            float facing=(float)Math.atan2(a.px-w.x,a.pz-w.z);
            a.yaw+=(float)Math.IEEEremainder(facing-a.yaw,Math.PI*2)*Math.min(1,a.joy*3);
            float bounce=Math.abs((float)Math.sin(t*Math.PI*5))*a.joy;
            a.py+=bounce*(a.kind==HARE?.42f:a.kind==DUCK?.12f:.08f);
            a.graze=a.kind==SHEEP?bounce*.7f:0;
        }
    }
    static boolean clear(World w,int x,int y,int z,int ground){
        return w.get(x,y,z)==ground&&w.get(x,y+1,z)==0&&w.get(x,y+2,z)==0
            &&w.tracks.get(w,x,y,z)==null&&!w.machines.occupied(w,x,y+1,z);
    }
    static int species(long seed,int i,int j,boolean water){
        // Independent rolls keep sparse habitats stable across reloads.
        int chance=(int)Math.floorMod(Materials.hash(seed,i,73,j),100L);
        if(water)return chance<80?DUCK:-1;
        if(chance>=60)return -1;
        int kind=(int)Math.floorMod(Materials.hash(seed,i,97,j),100L);
        int species=kind<45?SHEEP:kind<85?HARE:kind<95?DOG:CAT;
        // Thin out only existing wild hares and dogs (45 instead of 60 rolls).
        if((species==HARE||species==DOG)&&chance>=45)return -1;
        return species;
    }
    void find(World w,int i,int j){
        if(w.pets.all.containsKey(Pets.id(i*12,j*12)))return;
        long seed=Materials.hash(w.seed,i,0,j);
        for(int k=0;k<16;k++){
            long h=Materials.hash(seed,k,1,1);
            int dx=(int)(h&1),dz=1-dx;
            int x=i*12+(int)((h>>>1)%(12-5*dx)),z=j*12+(int)((h>>>12)%(12-5*dz));
            int y=World.H-1;
            while(y>0&&w.get(x,y,z)==0)y--;
            int ground=w.get(x,y,z);
            if(y==0||ground!=1&&ground!=10)continue;
            int count=0;
            while(count<6&&clear(w,x+dx*count,y,z+dz*count,ground))count++;
            if(count<3)continue;
            int kind=species(w.seed,i,j,ground==10);
            if(kind<0)return;
            nearby.add(new Animal(kind,x,y,z,dx,dz,count-1,(int)(h&65535)));
            return;
        }
    }
}
