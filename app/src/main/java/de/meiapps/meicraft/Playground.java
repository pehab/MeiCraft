package de.meiapps.meicraft;

import java.util.*;
import static de.meiapps.meicraft.Furniture.*;

/** Fixtures are part of the world. Riders, games and clocks belong to the current player. */
final class Playground {
    static final int JUMP=0,SLIDE=1,SWING=2,GOAL=3,START=4,CHECK=5,END=6,LIFT=7;
    static final String[] NAMES={"Trampolin","Wasserrutsche","Schaukel","Tor","Start","Kontrollpunkt","Ziel","Seilbahn"};
    static final String[] GROUP={"Rot","Blau","Grün","Gelb"};
    static final int[] COLORS={0xe94749,0x459bf5,0x45c989,0xffcb32};
    final ArrayList<Item> items=new ArrayList<>();
    final Map<Item,Item> pairs=new HashMap<>();
    final Set<Item> passed=new HashSet<>();
    boolean dirty;
    Item ride,to,start,respawn;
    Item moving;
    Item destination(World w,Item p,int x,int y,int z){
        require(valid(w,p),"Bitte das Spielgerät neu auswählen.");
        Item next=w.home.make(w,x,y,z,PLAY,p.finish,p.turn).style(p.finish,p.turn,p.on,0);
        w.home.validate(w,null,next);
        if(!line(p.finish))return next;
        link(w);
        Playground preview=new Playground();
        preview.items.addAll(items);
        preview.changed(p,next);
        preview.link(w);
        Item partner=pairs.get(p);
        if(partner!=null){
            require(preview.pairs.get(next)==partner,"Die Stationen müssen verbunden bleiben. Maximal 48 Blöcke, nicht zu steil.");
            if(p.finish==SLIDE)require((p.y>partner.y)==(next.y>partner.y),"Der Start muss über dem Ende bleiben.");
        }
        for(Item other:pairs.keySet()){
            if(other!=p&&other!=partner)
                require(preview.pairs.get(other)==pairs.get(other),"Hier würde sich eine andere Bahn ändern.");
        }
        return next;
    }
    void relocate(World w,Item p,Item next){
        require(!w.online,"Online über das Weltjournal versetzen.");
        w.home.install(w,w.idx(p.x,p.y,p.z),null);
        w.home.install(w,w.idx(next.x,next.y,next.z),next);
        w.revision++;
    }
    float elapsed,limit,countdown,hide,burst=-1,fx,fy,fz;
    int total,score;
    float bx,by,bz,vx,vy,vz,cool;
    boolean ball;
    volatile boolean seeking;
    String notice="",result="";
    static String name(Item p){return p.finish==LIFT&&p.on?"Sessellift":NAMES[p.finish];}
    static boolean line(int k){return k==SLIDE||k==LIFT;}
    static float distance(Item a,Item b){
        float x=a.x-b.x,y=a.y-b.y,z=a.z-b.z;
        return (float)Math.sqrt(x*x+y*y+z*z);
    }
    void changed(Item old,Item next){
        if(old!=null&&old.kind==PLAY){items.remove(old);dirty=true;}
        if(next!=null&&next.kind==PLAY){items.add(next);dirty=true;}
    }
    void link(World w){
        if(!dirty)return;
        dirty=false;pairs.clear();
        items.sort(Comparator.comparingInt(p->w.idx(p.x,p.y,p.z)));
        for(Item p:items){
            if(!line(p.finish)||pairs.containsKey(p))continue;
            Item best=null;float min=48.01f;
            for(Item q:items){
                if(q==p||p.finish!=q.finish||p.on!=q.on||p.turn!=q.turn||pairs.containsKey(q)||
                    Math.max(Math.abs(p.x-q.x),Math.abs(p.z-q.z))<2||p.finish==SLIDE&&p.y==q.y)continue;
                float d=distance(p,q);
                if(d<min&&Math.abs(q.y-p.y)<=Math.max(Math.abs(p.x-q.x),Math.abs(p.z-q.z))){min=d;best=q;}
            }
            if(best!=null){pairs.put(p,best);pairs.put(best,p);}
        }
    }
    static boolean near(World w,Item p,float r){
        return Math.abs(w.x-p.x-.5f)<r&&Math.abs(w.z-p.z-.5f)<r&&Math.abs(w.y-p.y-2.61f)<1.6f;
    }
    static boolean valid(World w,Item p){return p!=null&&w.home.all.get(w.idx(p.x,p.y,p.z))==p&&p.clear(w)&&p.hull(w)==null;}
    static float grade(Item p,Item q,float t){
        // Keep the rider above both platform edges until the full body clears the block.
        float margin=.81f/Math.max(Math.abs(q.x-p.x),Math.abs(q.z-p.z));
        if(p.y>q.y)return Math.max(0,(t-margin)/(1-margin));
        if(p.y<q.y)return Math.min(1,t/(1-margin));
        return t;
    }
    static float rise(Item p,float t){
        if(p.finish==SLIDE)return .09f;
        return .09f+(p.on?1.1f:1.55f)*4*t*(1-t);
    }
    boolean place(World w,float x,float y,float z){
        if(w.collides(x,y,z))return false;
        w.x=x;w.y=y;w.z=z;return true;
    }
    String board(World w,Item p){
        link(w);
        if(!valid(w,p)||!near(w,p,2.5f))return "Geh näher an die Station.";
        Item q=pairs.get(p);
        if(p.finish!=SWING){
            if(!line(p.finish)||!valid(w,q))return "Zweite Station derselben Farbe in höchstens 48 Blöcken nötig.";
            if(p.finish==SLIDE&&q.y>=p.y)return "Starte oben an der Rutsche.";
        }
        if(!w.clearLine(w.x,w.y,w.z,p.x+.5f,p.y+2.7f,p.z+.5f)||
            !place(w,p.x+.5f,p.y+2.7f,p.z+.5f))return "Einstieg blockiert";
        ride=p;to=q;elapsed=0;
        limit=q==null?0:Math.max(1,distance(p,q)/(p.finish==SLIDE?9:p.on?3:5));
        w.flying=false;
        return name(p)+" · Springen zum Aussteigen";
    }
    void leave(){ride=to=null;}
    boolean move(World w,float dt){
        if(ride==null)return false;
        link(w);
        Item p=ride,q=to;
        if(!valid(w,p)||q!=null&&(!valid(w,q)||pairs.get(p)!=q)){leave();return false;}
        int n=Math.max(1,(int)Math.ceil(dt/.009f));
        for(int i=0;i<n;i++){
            elapsed+=dt/n;
            float x=p.x+.5f,y=p.y+2.61f,z=p.z+.5f;
            if(q==null){
                float angle=.84f*(float)Math.sin(elapsed*2.35);
                float swing=1.85f*(float)Math.sin(angle);
                if((p.turn&1)==0)z+=swing;else x+=swing;
                y+=.13f+1.85f*(1-(float)Math.cos(angle));
            }else{
                float t=Math.min(1,elapsed/limit);
                if(p.finish==SLIDE)t=t*(.35f+.65f*t);
                x+=(q.x-p.x)*t;z+=(q.z-p.z)*t;y+=(q.y-p.y)*grade(p,q,t)+rise(p,t);
            }
            if(Math.abs(x-w.x)+Math.abs(y-w.y)+Math.abs(z-w.z)>1||!place(w,x,y,z)){
                leave();notice="Weg blockiert";break;
            }
            if(q!=null&&elapsed>=limit){leave();notice="Angekommen";break;}
        }
        return true;
    }
    boolean bounce(World w){
        for(Item p:items)if(p.finish==JUMP&&near(w,p,.55f)&&Math.abs(w.y-p.y-2.61f)<.22f&&valid(w,p))return true;
        return false;
    }
    String race(World w,Item p){
        if(!valid(w,p)||p.finish!=START||!near(w,p,1.3f))return "Stell dich auf den Start.";
        boolean end=false;int count=0;
        for(Item q:items)if(q.turn==p.turn&&valid(w,q)){
            if(q.finish==END)end=true;
            if(q.finish==CHECK)count++;
        }
        if(!end)return "Setze ein Ziel in derselben Farbe.";
        start=respawn=p;total=count;passed.clear();countdown=3;result="";hide=0;
        return "Auf die Plätze!";
    }
    void stopRace(){start=respawn=null;passed.clear();}
    void raceTick(World w,float dt){
        if(!valid(w,start)){notice="Start entfernt";stopRace();return;}
        float before=countdown;countdown-=dt;
        if(before>0&&!near(w,start,1.4f)){notice="Frühstart! Geh zum Start zurück.";stopRace();return;}
        if(countdown>0)return;
        if(before>0)notice="Los!";
        int needed=0;boolean finish=false;
        for(Item p:items)if(p.turn==start.turn&&valid(w,p)){
            if(p.finish==CHECK){
                needed++;
                if(near(w,p,1.05f)&&passed.add(p)){respawn=p;notice="Kontrollpunkt "+passed.size()+" von "+total;}
            }
            if(p.finish==END&&near(w,p,1.05f))finish=true;
        }
        if(needed!=total||!items.containsAll(passed)){notice="Strecke geändert";stopRace();return;}
        if(finish&&passed.size()==total){
            result=String.format(Locale.GERMANY,"Ziel! %.2f Sekunden",-countdown);
            notice=result;stopRace();fire(w);
        }
    }
    void fire(World w){
        fx=w.x-6*(float)Math.sin(w.yaw);fz=w.z-6*(float)Math.cos(w.yaw);fy=w.y;burst=0;
    }
    boolean spawnBall(World w){
        float x=w.x-1.6f*(float)Math.sin(w.yaw),z=w.z-1.6f*(float)Math.cos(w.yaw);
        if(blocked(w,x,w.y-.8f,z)||!w.clearLine(w.x,w.y,w.z,x,w.y-.8f,z))return false;
        bx=x;by=w.y-.8f;bz=z;vx=vy=vz=0;ball=true;cool=.35f;return true;
    }
    static boolean blocked(World w,float x,float y,float z){
        for(int a=-1;a<=1;a+=2)for(int b=-1;b<=1;b+=2)for(int c=-1;c<=1;c+=2)
            if(w.solid((int)Math.floor(x+a*.21f),(int)Math.floor(y+b*.21f),(int)Math.floor(z+c*.21f)))return true;
        return false;
    }
    void football(World w,float dt){
        cool-=dt;
        float dx=bx-w.x,dz=bz-w.z;
        if(cool<=0&&dx*dx+dz*dz<1.12f&&Math.abs(by-w.y+1.2f)<1){
            vx=-10*(float)Math.sin(w.yaw);vz=-10*(float)Math.cos(w.yaw);vy=2.6f;cool=.4f;
        }
        int n=Math.max(1,(int)Math.ceil(dt/.012f));
        float h=dt/n;
        for(int i=0;i<n;i++){
            float ox=bx,oz=bz;
            vy=Math.max(-16,vy-12*h);
            if(!blocked(w,bx+vx*h,by,bz))bx+=vx*h;else vx*=-.58f;
            if(!blocked(w,bx,by,bz+vz*h))bz+=vz*h;else vz*=-.58f;
            if(!blocked(w,bx,by+vy*h,bz))by+=vy*h;
            else{vy=Math.abs(vy)<.7f?0:-vy*.48f;vx*=1-2*h;vz*=1-2*h;}
            if(by<0||bx<0||bz<0||bx>=w.width||bz>=w.depth){ball=false;return;}
            for(Item p:items)if(p.finish==GOAL&&by>p.y+1&&by<p.y+2.86f&&valid(w,p)){
                boolean side=(p.turn&1)!=0;
                float old=side?ox-p.x-.5f:oz-p.z-.5f,now=side?bx-p.x-.5f:bz-p.z-.5f;
                if((old<0)!=(now<0)&&Math.abs(side?bz-p.z-.5f:bx-p.x-.5f)<1.32f){
                    ball=false;notice="Tor! Treffer "+(++score);fire(w);return;
                }
            }
        }
    }
    void tick(World w,float dt){
        link(w);
        if(hide>0){hide=Math.max(0,hide-dt);if(hide==0)notice="Ich komme!";}
        if(start!=null)raceTick(w,dt);
        if(ball)football(w,dt);
        if(burst>=0&&(burst+=dt)>3)burst=-1;
    }
}
