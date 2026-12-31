package de.meiapps.meicraft;

/** A zoo resident has a permanent enclosure anchor, independent of wild habitat IDs. */
final class Zoo {
    static final int FIRST=24*24, LIMIT=64, CELLS=96*96/LIMIT;
    static final int[] DX={1,0,-1,0},DZ={0,1,0,-1};
    static boolean known(long book,int kind){
        return kind>=0&&kind<=Habitats.CHAMELEON&&(book&Discovery.bit(Habitats.entry(kind)))!=0;
    }
    static String tip(int kind){
        if(kind==Habitats.FISH)return "Auf Wasser im Aquarium schauen";
        if(kind==Habitats.CHAMELEON)return "Auf einen Holzstamm mit freier Seite schauen";
        if(kind==Wildlife.DUCK||kind==Habitats.TURTLE)return "Auf Boden oder Wasser schauen";
        return "Auf freien Boden im Gehege schauen";
    }
    static boolean validId(int id,int kind){
        return id>=FIRST&&id<FIRST+LIMIT&&kind>=0&&kind<=Habitats.CHAMELEON&&
            (id==FIRST)==(kind==Habitats.UNICORN);
    }
    static int free(World w,int kind){
        if(kind==Habitats.UNICORN){
            if(w.pets.all.containsKey(FIRST))throw new IllegalArgumentException("Das Einhorn lebt schon in diesem Zoo.");
            return FIRST;
        }
        for(int i=FIRST+1;i<FIRST+LIMIT;i++)if(!w.pets.all.containsKey(i))return i;
        throw new IllegalArgumentException("Der Zoo ist voll.");
    }
    static Pets.Pet place(World w,long book,int kind,int[] hit,Pets.Pet old){
        if(!known(book,kind)&&old==null)throw new IllegalArgumentException("Entdecke das Tier zuerst.");
        if(old!=null&&(old.mode!=Pets.ZOO||old.kind!=kind||old.owner!=w.pets.local||w.pets.all.get(old.id)!=old))
            throw new IllegalArgumentException("Bitte den Zoo neu öffnen.");
        if(hit==null)throw new IllegalArgumentException(tip(kind));
        int x=hit[0],y=hit[1],z=hit[2];
        if(kind==Habitats.CHAMELEON&&w.get(x,y,z)==5)
            while(y>1&&w.get(x,y-1,z)==5&&side(w,x,y-1,z)>=0)y--;
        if(!suitable(w,kind,x,y,z))throw new IllegalArgumentException(tip(kind));
        for(Pets.Pet p:w.pets.all.values())if(p!=old&&p.mode==Pets.ZOO&&p.x==x&&p.y==y&&p.z==z)
            throw new IllegalArgumentException("Hier wohnt schon ein Tier. Wähle den nächsten Block.");
        return new Pets.Pet(old==null?free(w,kind):old.id,kind,w.pets.local,
            old==null?Discovery.title(Habitats.entry(kind)):old.name,Pets.ZOO,x,y,z).copyAge(old);
    }
    // The same recipe provides both the placement checks and the illustrated guide.
    static final class Nursery {
        final String name;
        final int floor,block,plant;
        Nursery(String name,int floor,int block){this(name,floor,block,-1);}
        Nursery(String name,int floor,int block,int plant){
            this.name=name;this.floor=floor;this.block=block;this.plant=plant;
        }
        boolean farm(){return floor==0;}
        String icon(){return farm()?"garden0":plant>=0?"garden"+plant:"block"+block;}
        String need(){
            if(farm())return "Pflanze Weizen, Karotten, Kürbis oder Erdbeeren neben Wasser. Warte eine Stunde und ernte nicht.";
            if(plant==Garden.LILY)return "Pflanze über Mein Garten eine Seerose auf Wasser.";
            if(plant==Garden.BUSH)return "Pflanze über Mein Garten einen Strauch auf Gras oder Erde.";
            if(plant==Garden.FLOWER)return "Pflanze über Mein Garten Blumen auf Gras oder Erde.";
            return "Das Tier braucht in der Nähe mindestens einen Block "+World.NAMES[block]+".";
        }
        String space(){
            String on=farm()?"Boden":World.NAMES[floor];
            String extra=floor==5?"Eine Seite des Stamms muss frei sein.":floor==10?"Das Kleine schwimmt im Wasser.":
                "Lass darüber "+(floor==6?"drei":"zwei")+" Blöcke Luft.";
            return "Direkt neben dem gewählten Tier muss ein Platz frei sein ("+on+"). "+extra;
        }
        boolean ready(World w,Pets.Pet p,long now){
            if(block!=0){
                for(int x=p.x-5;x<=p.x+5;x++)for(int z=p.z-5;z<=p.z+5;z++)for(int y=p.y-1;y<=p.y+1;y++)
                    if(w.contains(x,y,z)&&w.get(x,y,z)==block)return true;
            }else for(Garden.Plot q:w.garden.plots.values()){
                if(Math.abs(q.x-p.x)>5||Math.abs(q.z-p.z)>5||Math.abs(q.y-p.y)>1||!q.valid(w))continue;
                if(farm()?q.kind<4&&q.wet(w)&&q.stage(w,now)==3:q.kind==plant)return true;
            }
            return false;
        }
    }
    static final Nursery[] NURSERY=new Nursery[Habitats.CHAMELEON+1];
    static {
        NURSERY[Wildlife.SHEEP]=new Nursery("Wölkchen",0,0);
        NURSERY[Wildlife.HARE]=new Nursery("Hoppel",0,0);
        NURSERY[Wildlife.DUCK]=new Nursery("Piep",0,0);
        NURSERY[Wildlife.DOG]=new Nursery("Wuffel",1,9);
        NURSERY[Wildlife.CAT]=new Nursery("Schnurri",9,5);
        NURSERY[Habitats.FISH]=new Nursery("Blubb",10,4);
        NURSERY[Habitats.BIRD]=new Nursery("Federchen",6,5);
        NURSERY[Habitats.FROG]=new Nursery("Quaki",1,10);
        NURSERY[Habitats.TURTLE]=new Nursery("Krümel",4,10);
        NURSERY[Habitats.FIREFLY]=new Nursery("Fünkchen",1,0,Garden.FLOWER);
        NURSERY[Habitats.RAIN_FROG]=new Nursery("Tropfen",1,0,Garden.LILY);
        NURSERY[Habitats.CAMEL]=new Nursery("Düne",4,0,Garden.BUSH);
        NURSERY[Habitats.FOX]=new Nursery("Flocke",12,5);
        NURSERY[Habitats.CHAMELEON]=new Nursery("Klecks",5,6);
    }
    static boolean breedable(int kind){return kind>=0&&kind<NURSERY.length&&NURSERY[kind]!=null;}
    static Pets.Pet offspring(World w,Pets.Pet p,long now){
        if(p.mode!=Pets.ZOO||!breedable(p.kind)||p.owner!=w.pets.local||w.pets.all.get(p.id)!=p||
            p.remaining(now)>0||!suitable(w,p.kind,p.x,p.y,p.z))throw new IllegalArgumentException("Wähle ein erwachsenes Tier im Gehege.");
        Nursery nursery=NURSERY[p.kind];
        boolean pair=false;
        for(Pets.Pet q:w.pets.all.values()){
            if(q==p||q.kind!=p.kind||q.mode!=Pets.ZOO||q.owner!=p.owner||
                Math.abs(q.x-p.x)>5||Math.abs(q.z-p.z)>5||Math.abs(q.y-p.y)>1)continue;
            if(q.remaining(now)>0)throw new IllegalArgumentException("Lass zuerst das Kleine groß werden. Noch "+Garden.timeLeft(q.remaining(now))+".");
            if(suitable(w,q.kind,q.x,q.y,q.z))pair=true;
        }
        if(!pair)throw new IllegalArgumentException("Ein zweites eigenes Tier derselben Art muss in der Nähe sein.");
        if(!nursery.ready(w,p,now))throw new IllegalArgumentException(nursery.need());
        for(int i=0;i<4;i++){
            int x=p.x+DX[i],z=p.z+DZ[i];
            if(!w.contains(x,p.y,z))continue;
            if((nursery.floor!=0&&w.get(x,p.y,z)!=nursery.floor)||!suitable(w,p.kind,x,p.y,z)||w.garden.plots.containsKey(w.idx(x,p.y,z)))continue;
            boolean taken=false;
            for(Pets.Pet q:w.pets.all.values())if(q.mode==Pets.ZOO&&q.x==x&&q.y==p.y&&q.z==z)taken=true;
            if(!taken)return new Pets.Pet(free(w,p.kind),p.kind,p.owner,
                nursery.name,Pets.ZOO,x,p.y,z).ageFrom(now);
        }
        throw new IllegalArgumentException(nursery.space());
    }
    static boolean suitable(World w,int kind,int x,int y,int z){
        if(y<1||!w.contains(x,y,z)||w.machines.hidden.get(w.idx(x,y,z))||w.ships.hidden.get(w.idx(x,y,z)))return false;
        int b=w.get(x,y,z);
        if(kind==Habitats.CHAMELEON)return b==5&&side(w,x,y,z)>=0;
        if(kind==Habitats.FISH)return b==10;
        if(b==10&&kind!=Wildlife.DUCK&&kind!=Habitats.TURTLE)return false;
        if(b==0||b==15||b==Materials.EMBER)return false;
        int space=kind==Habitats.BIRD?3:2;
        if(y+space>=World.H)return false;
        for(int i=1;i<=space;i++)if(w.get(x,y+i,z)!=0||w.machines.occupied(w,x,y+i,z))return false;
        return true;
    }
    static int side(World w,int x,int y,int z){
        int best=-1,length=0;
        for(int i=0;i<4;i++){
            int n=0;
            while(n<5&&w.get(x,y+n,z)==5&&w.contains(x+DX[i],y+n,z+DZ[i])&&w.get(x+DX[i],y+n,z+DZ[i])==0)n++;
            if(n>length){length=n;best=i;}
        }
        return best;
    }
    static void climb(World w,Wildlife.Animal a,long now){
        int x=a.x,y=a.y,z=a.z,i=side(w,x,y,z);
        if(i<0){a.py=-100;return;}
        int n=1;
        while(n<5&&w.get(x,y+n,z)==5&&w.get(x+DX[i],y+n,z+DZ[i])==0)n++;
        double phase=Math.floorMod(now+a.offset,9600L)*Math.PI/4800;
        a.px=x+.5f+DX[i]*.66f;a.pz=z+.5f+DZ[i]*.66f;
        a.py=y+.09f+(n-.85f)*(.5f-.5f*(float)Math.cos(phase));
        a.yaw=(float)Math.atan2(DX[i],DZ[i]);a.stride=(float)Math.sin(phase*8);
        a.graze=(float)Math.cos(phase);
    }
    static void trees(World w,Wildlife animals){
        if(w.terrainVersion!=4)return;
        // Look for low, reachable trunks with a canopy in the oasis belt.
        int cx=(int)w.x,cz=(int)w.z,count=0;
        for(int radius=0;radius<=24;radius++)for(int x=cx-radius;x<=cx+radius;x++)
            for(int z=cz-radius;z<=cz+radius;z+=Math.abs(x-cx)==radius?1:2*radius){
                if(!w.contains(x,1,z)||OnlineTerrain.oasis(w.seed,x,z)>15)continue;
                for(int y=13;y<=26;y++){
                    if(w.get(x,y,z)!=5||w.get(x,y-1,z)!=1||w.get(x,y+1,z)!=5)continue;
                    int top=y+2;
                    while(top<y+8&&w.get(x,top,z)==5)top++;
                    if(w.get(x,top,z)!=6||side(w,x,y,z)<0)continue;
                    animals.nearby.add(new Wildlife.Animal(Habitats.CHAMELEON,x,y,z,0,0,0,x*31+z));
                    if(++count==2)return;
                    break;
                }
            }
    }
    // A straight patrol stops before walls, drops, glass or the edge of water.
    static void pose(World w,Pets.Pet p,long now){
        Wildlife.Animal a=p.model;
        if(p.last==0||p.rangeRevision!=w.revision||now<p.last||now-p.last>=500){
            p.last=now;p.rangeRevision=w.revision;
            p.visible=suitable(w,p.kind,p.x,p.y,p.z);
            p.lo=0;p.hi=0;p.dx=1;p.dz=0;
            if(p.visible&&p.kind!=Habitats.CHAMELEON)patrol(w,p);
        }
        if(!p.visible){a.py=-100;return;}
        if(p.kind==Habitats.CHAMELEON)climb(w,a,now);
        else{
            int lo=p.lo,hi=p.hi,dx=p.dx,dz=p.dz;
            double phase=Math.floorMod(now+p.id*1031L,14000L)*Math.PI/7000;
            float offset=(hi-lo)*.5f-(hi+lo)*.5f*(float)Math.cos(phase);
            a.px=p.x+.5f+dx*offset;a.pz=p.z+.5f+dz*offset;a.py=p.y+1;
            a.yaw=(float)Math.atan2(-dx,-dz)+(phase>Math.PI?(float)Math.PI:0);
            a.stride=lo+hi==0?0:(float)Math.sin(phase*16);a.graze=0;
            if(p.kind>=Habitats.FISH)Habitats.pose(a,now);
            else if(p.kind==Wildlife.DUCK&&w.get((int)a.px,p.y,(int)a.pz)==10)a.py-=.12f;
            else if(p.kind==Wildlife.HARE)a.py+=.22f*Math.abs(a.stride);
        }
        p.px=a.px;p.py=a.py;p.pz=a.pz;
    }
    static void patrol(World w,Pets.Pet p){
        for(int axis=0;axis<2;axis++){
            int u=1-axis,v=axis,l=0,h=0;
            for(int i=1;i<=3&&suitable(w,p.kind,p.x-u*i,p.y,p.z-v*i);i++)l++;
            for(int i=1;i<=3&&suitable(w,p.kind,p.x+u*i,p.y,p.z+v*i);i++)h++;
            if(l+h>p.lo+p.hi){p.lo=l;p.hi=h;p.dx=u;p.dz=v;}
        }
    }
}
