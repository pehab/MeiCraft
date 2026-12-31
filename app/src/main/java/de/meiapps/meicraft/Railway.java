package de.meiapps.meicraft;

import java.util.*;
import static de.meiapps.meicraft.Tracks.*;

/** A reversible train follows a chain of mutually connected track segments.
 * Only the consist, departure and freight travel over the journal. */
final class Railway {
    static final int DWELL=8000;
    static final float GAP=1.65f;
    static final class Train {
        final long epoch;
        final int coaches,vans,block,amount;
        Train(long time,int people,int freight,int load,int quantity){
            check(time>0&&time<10000000000000L&&people>=0&&freight>=0&&people+freight<=5&&
                quantity>=0&&quantity<=freight*100&&load>=0&&load<World.NAMES.length&&
                !Nature.liquid(load)&&(load==0)==(quantity==0),"Ungültige Zugdaten");
            epoch=time;coaches=people;vans=freight;block=load;amount=quantity;
        }
        Train transfer(Story inventory,int type,int delta){
            check(type>0&&type<World.NAMES.length&&!Nature.liquid(type)&&(block==0||block==type)&&
                (delta==1||delta==10||delta==-1||delta==-10),"Nur eine feste Blocksorte pro Zug");
            check(inventory.inventory[type]>=delta&&inventory.inventory[type]-delta<=1000000,"Bestand prüfen");
            Train next=new Train(epoch,coaches,vans,amount+delta==0?0:type,amount+delta);
            inventory.inventory[type]-=delta;return next;
        }
        int cars(){return 1+coaches+vans;}
    }
    static void check(boolean ok,String message){if(!ok)throw new IllegalArgumentException(message);}
    static final class Car {
        float x,y,z,yaw;
        void at(List<Node> path,float pos){
            int i=Math.max(0,Math.min(path.size()-1,(int)Math.floor(pos+.5f)));
            Node n=path.get(i);
            boolean forward=i==0?n.b==path.get(1):n.a==path.get(i-1);
            float t=.5f+(forward?1:-1)*(pos-i);
            x=n.x(t);y=n.y(t);z=n.z(t);yaw=n.yaw(t,forward?1:-1);
        }
    }
    static final class Line {
        final Node base;
        final int key;
        final List<Node> path=new ArrayList<>(),stops=new ArrayList<>();
        final List<Float> marks=new ArrayList<>();
        final Car[] cars;
        int cycle;
        Node waiting;
        float speed;
        boolean reverse;
        long sampled=Long.MIN_VALUE;
        Line(World w,Node start,Train train){
            base=start;key=w.idx(start.x,start.y,start.z);
            check(start.kind==STATION&&start.degree==1,"Beginne an einer Endstation mit genau einem Anschluss.");
            Node prev=null,n=start;
            Set<Node> seen=new HashSet<>();
            float span=(train.cars()-1)*GAP;
            while(n!=null){
                check(seen.add(n)&&path.size()<1024&&n.kind<JUMP,"Für Züge eine Strecke ohne Achterbahnelemente bauen.");
                check(prev==null||prev==n.a||prev==n.b,"Weiche in Fahrtrichtung stellen.");
                path.add(n);
                if(n.kind==STATION){stops.add(n);marks.add(path.size()-1f);}
                Node next=prev==n.a?n.b:n.a;prev=n;n=next;
            }
            check(prev!=start&&prev.kind==STATION,"Am anderen Ende fehlt eine Station.");
            check(path.size()-1>span+1,"Die Strecke ist zu kurz für so viele Wagen.");
            marks.set(0,span/2);marks.set(marks.size()-1,path.size()-1-span/2);
            cars=new Car[train.cars()];for(int i=0;i<cars.length;i++)cars[i]=new Car();
            for(int i=1;i<marks.size();i++){
                float gap=marks.get(i)-marks.get(i-1);
                check(gap>=1,"Haltestelle zu dicht an der Endstation.");
                cycle+=2*(DWELL+duration(gap));
            }
        }
        static int duration(float gap){return 900+Math.round(gap*250);}
        void sample(long now){
            if(sampled==now)return;
            sampled=now;
            long time=Math.floorMod(Math.max(0,now-base.train.epoch),cycle);
            int i=0,dir=1;
            waiting=null;speed=0;
            float pos=0;
            while(true){
                pos=marks.get(i);reverse=dir<0;
                if(time<DWELL){waiting=stops.get(i);break;}
                time-=DWELL;
                float delta=marks.get(i+dir)-pos;
                int ms=duration(Math.abs(delta));
                if(time<ms){
                    float t=(float)time/ms;
                    pos+=delta*t*t*(3-2*t);
                    speed=6000*Math.abs(delta)*t*(1-t)/ms;break;
                }
                time-=ms;i+=dir;
                if(i==marks.size()-1)dir=-1;
            }
            for(int j=0;j<cars.length;j++)cars[j].at(path,pos+GAP*((cars.length-1)*.5f-j));
        }
    }
    final Map<Node,Line> stations=new HashMap<>();
    final Map<Integer,Line> lines=new LinkedHashMap<>();
    void rebuild(World w){
        stations.clear();lines.clear();
        List<Node> bases=new ArrayList<>();
        for(Node n:w.tracks.stations)if(n.train!=null)bases.add(n);
        bases.sort(Comparator.comparingInt(n->w.idx(n.x,n.y,n.z)));
        Set<Node> used=new HashSet<>();
        for(Node b:bases)try{
            Line line=new Line(w,b,b.train);
            if(!Collections.disjoint(line.path,used))continue;
            used.addAll(line.path);lines.put(line.key,line);
            for(Node station:line.stops)stations.put(station,line);
        }catch(IllegalArgumentException incomplete){/* Re-link when missing rails arrive. */}
    }
    // Render a passenger at the current position of the same car instead of trailing it.
    boolean project(long stamp,long now,float x,float y,float z,float[] out){
        if(now-stamp>800||stamp>now+150)return false;
        for(Line line:lines.values()){
            line.sample(stamp);
            int match=-1;
            for(int i=0;i<=line.base.train.coaches;i++){
                Car c=line.cars[i];
                if(Math.abs(c.y+EYE-y)<.2f&&Math.hypot(c.x-x,c.z-z)<.7f){match=i;break;}
            }
            line.sample(now);
            if(match>=0){
                Car c=line.cars[match];out[0]=c.x;out[1]=c.y+EYE;out[2]=c.z;return true;
            }
        }
        return false;
    }
    void board(World w,Node station,int car,long now){
        w.tracks.link(w);
        Line line=stations.get(station);
        check(line!=null&&car>=0&&car<=line.base.train.coaches,"Zug neu auswählen");
        line.sample(now);
        check(line.waiting==station&&Math.hypot(w.x-station.x-.5,w.z-station.z-.5)<=5&&Math.abs(w.y-station.y-2.6)<3,
            "An der Station auf den Zug warten.");
        Tracks.Ride ride=w.tracks.ride;
        ride.node=station;ride.train=line.key;ride.car=car;ride.pan=ride.tilt=0;ride.trainEpoch=line.base.train.epoch;
        ride.airborne=false;ride.speed=0;
        move(w,now);
    }
    void move(World w,long now){
        Tracks.Ride ride=w.tracks.ride;
        Line line=lines.get(ride.train);
        if(line==null||line.base.train.epoch!=ride.trainEpoch||ride.car>line.base.train.coaches){
            ride.stop("Zug oder Strecke geändert");return;
        }
        line.sample(now);
        Car c=line.cars[ride.car];
        if(w.collides(c.x,c.y+EYE,c.z)){ride.stop("Strecke blockiert");return;}
        w.x=c.x;w.y=c.y+EYE;w.z=c.z;
        ride.speed=line.speed;ride.heading=c.yaw+(line.reverse?(float)Math.PI:0);ride.incline=0;
        ride.camera(w);
    }
}
