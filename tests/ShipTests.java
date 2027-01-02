package de.meiapps.meicraft;
import static de.meiapps.meicraft.Ships.*;
public final class ShipTests {
    static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}
    static void reject(Runnable r){try{r.run();throw new AssertionError("Should reject");}catch(IllegalArgumentException good){}}
    static World sea(){
        World w=World.emptyOnlineTile(123);w.online=w.story=false;
        for(int i=10;i<60;i++)for(int k=10;k<60;k++)w.set(i,12,k,10);
        for(int i=20;i<=24;i++)for(int k=20;k<=26;k++)w.set(i,13,k,9);
        w.x=22.5f;w.z=23.5f;w.y=15.61f;w.flying=false;return w;
    }
    static void speedTest(int side,int engines,float expected){
        World w=World.emptyOnlineTile(777);w.online=w.story=false;
        for(int i=10;i<60;i++)for(int k=1;k<80;k++)w.set(i,12,k,10);
        for(int i=0;i<side*side;i++)w.set(20+i%side,13,50+i/side,i<engines?Materials.EMBER:9);
        Hull h=scan(w,20,13,50);h.bow=0;
        check(h.parts.size()==side*side,"actual block count");
        for(int i=0;i<125;i++)check(h.drive(w,.02f,1,0,0),"speed test course");
        check(Math.abs(h.speed*3.6f-expected)<.01f,"speed for "+side+"x"+side+" with "+engines+" engines");
        for(int i=0;i<125;i++)h.drive(w,.02f,-1,0,0);
        check(Math.abs(h.speed+2)<.01f,"reverse speed");
    }
    static Hull channel(World w,int left,int right){
        Hull h=scan(w,22,13,23);
        w.ships.all.put(h.helm,h);h.bow=0;
        for(int z=10;z<60;z++){
            w.set(left,13,z,3);w.set(right,13,z,3);
        }
        return h;
    }
    static void maneuver()throws Exception{
        World w=sea();Hull h=channel(w,19,25);
        for(int i=0;i<100;i++){
            h.drive(w,.02f,1,.6f,0);
            check(h.fits(w)&&h.deck(w.x,w.y,w.z),"safe in exact-width channel");
        }
        check(h.oz < -3&&Math.abs(h.yaw)<.001f&&Math.abs(h.ox)<.001f,"blocked rotation keeps forward travel");
        for(int x=20;x<=24;x++)w.set(x,13,14,3);
        for(int i=0;i<100;i++)h.drive(w,.02f,1,0,0);
        check(h.blockedMessage().contains("Stein")&&h.blockedMessage().contains("Z 14"),"show actual obstruction");
        OnlineDiagnostics log=new OnlineDiagnostics();
        String stop=h.stopDetail(w,"Vorwärts");
        log.shipStop(stop);log.shipStop(stop);
        String report=log.report();
        check(report.contains("Vorwärts · Blockiert · Stein")&&report.contains("Wasser ja")&&report.contains("aktive Motoren 0")&&
            report.indexOf(stop)==report.lastIndexOf(stop)&&report.contains("Fehler: 0"),"diagnostic without HTTP error or duplicate");
        for(int i=1;i<=5;i++)log.shipStop("Testfahrt "+i);
        check(!log.report().contains(stop)&&log.report().contains("Testfahrt 5"),"bounded log");
        check(h.oz>=-5.001f&&h.oz< -4.95f&&h.speed==0,"bow stops at wall");
        for(int i=0;i<50;i++)h.drive(w,.02f,-1,.4f,0);
        check(h.oz> -3.5f&&h.fits(w),"reverse while steering against wall");

        w=sea();h=channel(w,19,29);
        for(int i=0;i<30;i++){
            h.drive(w,.02f,0,1,0);
            check(h.fits(w)&&h.deck(w.x,w.y,w.z),"turn off bank without clipping");
        }
        check(h.ox>0&&h.yaw<-.2f,"pivot with room on far side");
        w=sea();h=channel(w,19,25);
        h.drive(w,.05f,0,1,0);
        check(h.ox==0&&h.yaw==0,"never force a pivot through a second wall");

        w=sea();h=channel(w,17,26);
        check(h.move(w,0,0,-.24f,true),"angle toward bank");
        for(int i=0;i<150;i++){
            h.drive(w,.02f,1,0,0);
            check(h.fits(w)&&h.deck(w.x,w.y,w.z),"glancing contact never clips");
        }
        check(h.ox>0&&h.ox<.42f&&h.oz< -5,"slide along bank");

        w=sea();h=channel(w,17,26);
        check(h.move(w,.79f,0,-.06f,true),"shallow approach");
        for(int i=0;i<120;i++)h.drive(w,.02f,1,0,0);
        check(Math.abs(h.yaw)<.01f&&h.oz< -4,"straighten in channel");
        check(Hull.rudder(.1f)==0&&Hull.rudder(.25f)<.1f&&Hull.rudder(1)==1,"fine steering");
        h.speed=7;
        for(int i=0;i<25;i++)h.drive(w,.02f,0,0,0);
        check(h.speed==0,"brake within half a second at 7 m/s");
    }
    static void pirate()throws Exception{
        World w=World.emptyOnlineTile(777);w.online=w.story=false;
        for(int i=5;i<90;i++)for(int k=5;k<90;k++)w.set(i,12,k,10);
        for(int i=35;i<=45;i++)for(int k=32;k<=63;k++)for(int j=13;j<=18;j++)
            if(i==35||i==45||k==32||k==63||j==13||j==18)w.set(i,j,k,9);
        for(int j=19;j<=41;j++)w.set(40,j,48,9);
        for(int i=32;i<=48;i++)for(int j=23;j<=39;j++)if(i!=40)w.set(i,j,48,12);
        w.x=40.5f;w.y=20.61f;w.z=53.5f;w.flying=false;
        Hull rig=scan(w,40,18,53);String data=rig.encode();
        check(rig.parts.size()==1327&&large(data)&&data.matches("mech_[A-Za-z0-9_-]{20,140}"),"pirate ship tag");
        OnlineChange c=new OnlineChange(1,0,40,18,53,9,false,OnlineWorld.randomId(),"","parent",data);
        check(OnlineChange.decode(c.encode(),"parent").nature.equals(data),"large journal codec");
        w.set(32,23,48,0);w.set(33,22,48,12);
        try{decode(w,rig.helm,data);throw new AssertionError("altered sail");}catch(java.io.IOException ok){}
        w.set(32,23,48,12);w.set(33,22,48,0);
        w.ships.update(w,rig.helm,data);
        Hull h=w.ships.aboard(w);check(h!=null&&h.parts.equals(rig.parts),"on deck");
        h.prepareSurface(w);int faces=0;
        for(int mask:h.faces)faces+=Integer.bitCount(mask&63);
        check(faces>0&&faces<4*h.parts.size(),"hidden faces");
        check(h.move(w,2,1,.1f,true),"turn with mast");
        World copy=World.decode(w.encode());Hull arrived=copy.ships.aboard(copy);
        check(arrived!=null&&arrived.parts.equals(h.parts)&&arrived.yaw==h.yaw,"save large ship");
        World online=World.onlineSpace(123,3);
        int helm=key(172,18,87);
        online.ships.pending.put(helm,data);
        java.util.List<Integer> ids=new java.util.ArrayList<>();ids.add(1);
        online.ships.includeTiles(ids,3);check(ids.contains(4),"load stern across sector boundary");
        for(int p:rig.parts)online.set(x(p)+132,y(p),z(p)+34,9);
        online.ships.finishLoading(online);
        check(online.ships.all.get(helm).parts.size()==rig.parts.size(),"full online ship");
        // Submerged keel and wet stern motors, spanning x=192 like the family ship.
        World bay=World.onlineSpace(888,3);
        for(int i=145;i<237;i++)for(int k=25;k<90;k++)for(int j=8;j<=12;j++)bay.set(i,j,k,10);
        for(int p:rig.parts)bay.set(z(p)+145,y(p)-2,x(p)+15,9);
        for(int k=50;k<=60;k++)bay.set(209,11,k,Materials.EMBER);
        Hull boat=scan(bay,198,16,55);boat.bow=(float)Math.PI/2;
        bay.ships.update(bay,boat.helm,boat.encode());
        Hull onlineBoat=bay.ships.all.get(boat.helm);
        bay.x=198.5f;bay.y=Math.nextDown(18.6f);bay.z=55.5f;
        check(onlineBoat.thrust(bay)==11&&onlineBoat.fits(bay)&&bay.ships.aboard(bay)==onlineBoat,"submerged motors and pilot");
        check(onlineBoat.drive(bay,.04f,1,0,0)&&onlineBoat.ox<0,"start with feet at deck tolerance");
        check(!bay.collides(bay.x,bay.y,bay.z)&&bay.ships.aboard(bay)==onlineBoat,"pilot on top of deck");
        for(int i=0;i<20;i++)check(onlineBoat.drive(bay,.02f,-1,0,0),"reverse out");
        check(onlineBoat.ox>0&&onlineBoat.drive(bay,.04f,0,1,0)&&onlineBoat.yaw<0,"turn away");
        // The stored location is empty when another vessel has moved away.
        World docks=sea();
        docks.set(22,13,16,9);
        Hull small=scan(docks,22,13,16),raft=scan(docks,22,13,23);
        docks.ships.update(docks,small.helm,small.encode());
        docks.ships.update(docks,raft.helm,raft.encode());
        small=docks.ships.all.get(small.helm);raft=docks.ships.all.get(raft.helm);
        check(!raft.move(docks,0,-4,0,true)&&raft.blockedMessage().contains("Anderes Schiff"),"occupied berth");
        check(small.move(docks,9,0,0,true)&&raft.move(docks,0,-4,0,true),"vacated berth");
        check(!raft.move(docks,9,-4,0,true),"ship at actual location");
        World limit=World.emptyOnlineTile(125);limit.set(10,12,10,10);
        for(int i=10;i<74;i++)for(int k=10;k<74;k++)limit.set(i,13,k,9);
        check(scan(limit,10,13,10).parts.size()==4096,"maximum raft");
        limit.set(10,14,10,9);reject(()->scan(limit,10,13,10));
    }
    static void busRide(int length,int stride,boolean solid)throws Exception{
        World w=World.emptyOnlineTile(777);w.online=w.story=false;
        for(int x=14;x<34;x++)for(int z=5;z<80;z++){
            int y=10+Math.min(4,Math.max(0,(55-z)/stride));
            for(int j=solid?6:y;j<=y;j++)w.set(x,j,z,j==y?7:3);
        }
        for(int x=20;x<=22;x++)for(int z=65-length/2;z<=65+length/2;z++){
            if(x!=21&&Math.abs(z-65)==length/2)w.set(x,11,z,Materials.COAL);
            w.set(x,12,z,x==20&&z==65?Materials.EMBER:9);
        }
        w.x=21.5f;w.y=14.61f;w.z=65.5f;
        Hull car=scan(w,21,12,65,true);car.bow=0;
        w.ships.update(w,car.helm,car.encode());car=w.ships.aboard(w);
        World guest=World.decode(w.encode());guest.z+=1;
        // Deliver a new confirmed position to the passenger every 300 ms.
        for(int i=1;i<=3000;i++){
            boolean moved=car.drive(w,.02f,1,0,0);
            if(!moved&&stride==1)return;
            check(moved&&car.deck(w.x,w.y,w.z),"driver on ramp");
            if(i%15==0){
                guest.ships.update(guest,car.helm,car.copy().encode());
                for(int j=0;j<12;j++)guest.ships.step(guest,.02f,-1);
                check(guest.ships.aboard(guest)!=null&&Math.abs(guest.z-car.cz()-1)<.01f,"guest on ramp");
            }
            if(car.cz()<17){
                check(stride>1&&Math.abs(car.lift-4)<.01,"bus on upper level");
                return;
            }
        }
        throw new AssertionError("bus did not reach upper level");
    }
    static void roverTerrain()throws Exception{
        for(boolean online:new boolean[]{false,true}){
            World w=Moon.tile(713,0,0);w.online=online;
            w.x=54.5f;w.z=48.5f;w.y=21.61f;
            Hull rover=scan(w,54,19,48,true);rover.bow=0;
            w.ships.update(w,rover.helm,rover.encode());rover=w.ships.aboard(w);
            check(rover!=null,"board generated rover");
            for(int type=1;type<World.NAMES.length;type++){
                if(type==10||type==15)continue;
                for(int z=40;z<=45;z++)w.set(54,18,z,type);
                for(int i=1;i<=60;i++)check(rover.move(w,0,-i*.1f,0,true),"rover climbs "+World.NAMES[type]+" at "+i+" "+rover.blockedMessage());
                check(Math.abs(rover.lift-1)<.01f,"all wheels on upper surface");
                for(int i=59;i>=0;i--)check(rover.move(w,0,-i*.1f,0,true),"rover descends "+World.NAMES[type]);
                check(Math.abs(rover.lift)<.01f,"back on lunar ground");
            }
            for(int z=40;z<=45;z++)w.set(54,18,z,z==44?Materials.BASALT:0);
            for(int i=1;i<=65;i++)check(rover.move(w,0,-i*.1f,0,true),"single basalt bump "+i);
            check(rover.move(w,0,0,0,true),"return to pad");
            w.set(54,19,44,Materials.BASALT);
            check(!rover.move(w,0,-3,0,true),"two blocks are a wall");
            w.set(54,19,44,0);w.set(54,18,44,0);
            for(int liquid:new int[]{10,15}){
                w.set(54,17,44,liquid);w.set(54,16,44,0);
                check(!rover.move(w,0,-3,0,true),"liquid cannot support a wheel");
            }
        }
    }
    static void roads()throws Exception{
        World w=World.emptyOnlineTile(777);w.online=w.story=false;
        for(int x=14;x<34;x++)for(int z=5;z<60;z++){
            int y=10+Math.min(4,Math.max(0,(40-z)/3));
            w.set(x,y,z,z%2==0?7:Materials.POLISHED);
        }
        for(int x=20;x<=22;x++)for(int z=42;z<=46;z++){
            if(x!=21&&z%4==2)w.set(x,11,z,Materials.COAL);
            w.set(x,12,z,x==20&&z==44?Materials.EMBER:9);
        }
        w.x=21.5f;w.y=14.61f;w.z=44.5f;
        Hull car=scan(w,21,12,44,true);car.bow=0;
        w.ships.update(w,car.helm,car.encode());car=w.ships.aboard(w);
        for(int i=1;i<=220;i++){
            check(car.move(w,0,-i*.1f,0,true),"climb "+i+" "+car.blockedMessage());
            check(car.deck(w.x,w.y,w.z),"rider climbing");
            if(i==100){
                check(car.gz<-.2f&&car.lift>0,"tilt");
                Hull saved=World.decode(w.encode()).ships.all.get(car.helm);
                check(saved.lift==car.lift&&saved.gz==car.gz&&saved.deck(w.x,w.y,w.z),"slope reload");
            }
        }
        check(Math.abs(w.y-18.61f)<.01f,"bridge");
        for(int i=219;i>=0;i--)check(car.move(w,0,-i*.1f,0,true),"reverse "+i+" "+car.blockedMessage());
        check(Math.abs(w.y-14.61f)<.01f,"back at base");
        for(int x=17;x<26;x++)for(int z=38;z<=42;z++)w.set(x,16,z,7);
        check(car.move(w,0,-4,0,true)&&car.lift==0,"under bridge");
        w.set(21,13,38,3);
        check(!car.move(w,0,-5,0,true)&&car.lift==0,"low ceiling");
        w.set(21,13,38,0);
        for(int z=35;z<38;z++)w.set(20,12,z,7);
        check(!car.move(w,0,-6,0,true),"two high ledge");
    }
    static void transport()throws Exception{
        World w=World.emptyOnlineTile(777);w.online=w.story=false;
        for(int x=14;x<34;x++)for(int z=10;z<33;z++)w.set(x,10,z,3);
        for(int x=20;x<=22;x++)for(int z=18;z<=22;z++){
            if(x!=21&&z%4==2)w.set(x,11,z,Materials.COAL);
            w.set(x,12,z,x==20&&z==20?Materials.EMBER:9);
        }
        w.x=21.5f;w.y=14.61f;w.z=20.5f;
        Hull car=scan(w,21,12,20,true);car.bow=0;
        check(car.parts.size()==19&&car.thrust(w)==1,"wheels separate road from chassis");
        w.ships.update(w,car.helm,car.encode());car=w.ships.aboard(w);
        check(car.road&&car.drive(w,.1f,1,0,0)&&w.z<20.5f,"road drive");
        check(!car.move(w,0,-10,0,true),"no driving over cliffs");
        Hull parked=car.copy();parked.anchored=true;
        w.ships.update(w,parked.helm,parked.encode());
        World copy=World.decode(w.encode());
        Hull brake=copy.ships.all.get(parked.helm);
        check(brake.road&&brake.anchored&&!brake.drive(copy,.1f,1,0,0),"parking brake reload");
        World ocean=sea();ocean.set(22,14,24,5);ocean.set(22,15,24,12);
        Hull boat=scan(ocean,22,13,23);boat.bow=0;
        check(boat.forwardLimit(ocean)>2,"snow sail with tailwind");
        boat.bow=(float)Math.PI;
        check(boat.forwardLimit(ocean)==2,"headwind");
        boat.anchored=true;
        check(decode(ocean,boat.helm,boat.encode()).anchored&&!boat.drive(ocean,.1f,1,0,0),"anchor");
    }
    static void cabin()throws Exception{
        World w=sea();
        Furniture.Item chair=w.home.make(w,23,13,23,Furniture.CHAIR,3,0);
        int k=w.idx(23,13,23);w.home.install(w,k,chair);
        Hull h=scan(w,22,13,23);
        w.ships.update(w,h.helm,h.encode());h=w.ships.all.get(h.helm);
        h.pose(3,1,(float)Math.PI/2);
        check(chair.hull(w)==h&&Math.abs(chair.px(h)-25.5f)<.01f&&Math.abs(chair.pz(h)-23.5f)<.01f,"chair rotates with deck");
        w.home.seat=k;
        check(w.home.sit(w,false)&&Math.abs(w.x-25.5f)<.01f,"sit on deck");
        check(!w.home.sit(w,true)&&w.home.seat<0,"stand up");
        w.x=25.5f;w.z=23.5f;w.pitch=-1.55f;
        int[] hit=w.home.target(w);
        check(hit!=null&&hit[0]==23&&hit[1]==13&&hit[2]==23,"select chair on moved hull");
    }
    static void liveRide()throws Exception{
        World w=sea();w.online=true;
        Hull h=scan(w,22,13,23);h.bow=0;
        h.pilot=h.pilotToken("captain",23.5f,23.5f);h.until=18000;
        w.ships.update(w,h.helm,h.encode());h=w.ships.all.get(h.helm);
        String saved=h.encode();
        check(!h.preview("guest",10100,10100,23.5f,w.y,22.5f,0),"passenger cannot steer");
        check(!h.preview("captain",9100,10100,23.5f,w.y,22.5f,0),"expired sample");
        check(!h.preview("captain",10100,10100,23.5f,w.y,4,0),"ignore outlier");
        check(h.preview("captain",10100,10100,23.5f,w.y,22.5f,0),"fast raft sample");
        w.ships.step(w,.05f,-1,10150);
        check(w.z<23.2f&&w.z>22.5f&&h.ox==0&&h.encode().equals(saved),"passenger starts before journal update");
        w.ships.step(w,.08f,-1,10230);
        check(Math.abs(w.z-22.5f)<.01f,"same deck");
        w.ships.step(w,.2f,-1,10800);
        check(w.z==23.5f,"return to confirmed position after lost signal");
        Trail trail=w.ships.trail;Rider guest=new Rider();float[] p=new float[4];
        trail.sample(h,11000);
        check(guest.project(trail,h,11000,11000,22.5f,w.y,24.5f,p),"rider anchor");
        h.pose(0,-5,0);trail.sample(h,11400);
        check(guest.project(trail,h,11200,11400,22.5f,w.y,24.5f,p)&&p[2]==19.5f,"delayed rider follows fast raft");
        check(!guest.project(trail,h,11500,11500,32,w.y,24.5f,p),"walk off");
    }
    static World launchPad(){
        World w=World.emptyOnlineTile(110);w.online=w.story=false;
        for(int x=17;x<=23;x++)for(int z=17;z<=23;z++)w.set(x,10,z,7);
        for(int x=19;x<=21;x++)for(int z=19;z<=21;z++){
            if(x!=20&&z!=20)w.set(x,11,z,Materials.COAL);
            w.set(x,12,z,x==20&&z==21?Materials.EMBER:9);
        }
        for(int y=13;y<=15;y++)w.set(20,y,21,y==15?14:8);
        w.x=20.5f;w.z=20.5f;w.y=14.61f;
        return w;
    }
    static Hull rocket(World w){return scan(w,20,12,20,false,true,false,true);}
    static void rockets()throws Exception{
        check(!Rocket.outside(Rocket.IGNITION,false)&&Rocket.outside(Rocket.SPACE,false),"lift off before exterior");
        check(Rocket.journey(Rocket.SPACE,true)==0&&Rocket.journey(Rocket.LEG,true)==1,"arrival at destination");
        check(Rocket.journey(6000,false)==1&&Rocket.journey(Rocket.APPROACH,false)==0,"test flight returns");
        check(Rocket.outside(1000,true)&&!Rocket.outside(1000,false)&&!Rocket.outside(0,true),"landing camera");
        check(Rocket.outside(Rocket.LEG,true)&&Rocket.journey(Rocket.LEG-1,true)==1,
                "destination stays in view during transfer");
        check(Rocket.journey(Rocket.LEG-1000,false)<Rocket.journey(Rocket.LEG,false),
                "test flight approaches home again");
        World w=launchPad();
        w.set(20,15,21,9);reject(()->rocket(w));w.set(20,15,21,14);
        w.set(20,12,21,9);reject(()->rocket(w));w.set(20,12,21,Materials.EMBER);
        w.set(19,10,19,0);reject(()->rocket(w));w.set(19,10,19,7);
        Hull pad=rocket(w);
        w.ships.update(w,pad.helm,pad.encode());
        Hull h=w.ships.aboard(w);
        check(h.rocket!=null&&!h.plane()&&!h.helicopter&&h.air,"unique rocket format");
        reject(()->h.rocket.launch(w,h,10000,false));
        w.set(20,22,20,7);reject(()->h.rocket.launch(w,h,10000,true));w.set(20,22,20,0);
        w.story=true;reject(()->h.rocket.launch(w,h,10000,true));
        w.progress.inventory[Materials.COAL]=1;
        Hull next=h.rocket.launch(w,h,10000,true);
        Rocket.fuel(w.progress,h,next);
        check(w.progress.inventory[Materials.COAL]==0,"one fuel per launch");
        String tag=next.encode();
        w.ships.update(w,h.helm,tag);
        Hull launched=w.ships.aboard(w);
        reject(()->launched.rocket.launch(w,launched,11000,true));
        w.ships.step(w,.05f,-1,14999);
        check(launched.lift==0&&launched.flight&&w.ships.occupied(w,20,23,20),"countdown protects route");
        World guest=launchPad();guest.x=19.5f;guest.ships.update(guest,h.helm,tag);
        for(long time=15000;time<=20000;time+=50)w.ships.step(w,.05f,-1,time);
        guest.ships.step(guest,.05f,-1,20000);
        check(launched.lift==14&&Math.abs(guest.y-w.y)<.001f&&guest.y>28&&guest.ships.aboard(guest)!=null,"same altitude on late receipt");
        World reopened=World.decode(w.encode());
        check(Math.abs(reopened.y-14.61f)<.001f&&reopened.ships.aboard(reopened).until==0&&launched.lift==14,"snapshot grounds crew without stopping flight");
        guest.ships.step(guest,.05f,-1,30000);
        w.ships.step(w,.05f,-1,27000);
        check(!launched.flight&&guest.ships.aboard(guest).lift==0&&launched.lift==0&&Math.abs(w.y-14.61f)<.001f,"both land without pilot");
    }
    static void helicopters()throws Exception{
        World w=World.emptyOnlineTile(777);w.story=w.online=false;
        for(int i=14;i<28;i++)for(int k=10;k<50;k++)w.set(i,11,k,3);
        for(int i=19;i<=21;i++)for(int k=29;k<=31;k++){
            if(i!=20)w.set(i,12,k,Materials.COAL);
            w.set(i,13,k,9);
        }
        w.set(20,14,31,9);w.set(20,15,31,9);
        reject(()->scan(w,20,13,30,false,true,true));
        w.set(20,13,31,Materials.EMBER);
        reject(()->scan(w,20,13,30,false,true,true));
        w.set(20,16,31,14);
        w.set(22,17,31,3);
        reject(()->scan(w,20,13,30,false,true,true));
        w.set(22,17,31,0);
        Hull h=scan(w,20,13,30,false,true,true);h.bow=0;
        w.x=19.5f;w.z=30.5f;w.y=15.61f;
        w.ships.update(w,h.helm,h.encode());h=w.ships.all.get(h.helm);
        check(h.helicopter&&h.landed(w)&&!h.plane()&&h.rotor==key(20,16,31),"skids on stone and rotor");
        check(w.ships.occupied(w,22,17,31),"rotor clearance reserved");
        check(h.fly(w,1,1)&&Math.abs(w.y-18.61f)<.01f&&!h.landed(w),"take off vertically with passenger");
        float height=h.lift;
        check(h.fly(w,1,0)&&h.lift==height,"hover");
        w.set(22,21,31,3);
        check(!h.fly(w,1,1)&&h.lift<4,"blade cannot pass through roof");
        w.set(22,21,31,0);
        Hull saved=World.decode(w.encode()).ships.all.get(h.helm);
        check(saved.helicopter&&saved.rotor==h.rotor&&saved.lift==h.lift,"restore helicopter");
        Hull remote=h.copy();remote.lift=5;remote.anchored=true;
        w.ships.update(w,h.helm,remote.encode());w.ships.step(w,.25f,-1);
        h=w.ships.all.get(h.helm);
        check(h.helicopter&&h.anchored&&Math.abs(w.y-20.61f)<.01f,"online passenger follows rotorcraft");
        h.anchored=false;
        for(int i=0;i<50;i++)check(h.drive(w,.02f,1,0,0),"forward flight");
        h.drive(w,.5f,0,0,0);
        check(h.speed==0&&h.oz<-3,"brake above landing area");
        check(h.fly(w,2,-1)&&h.landed(w)&&Math.abs(w.y-15.61f)<.01f,"land away from origin");
    }
    static void airplanes()throws Exception{
        World w=World.emptyOnlineTile(777);w.story=w.online=false;
        for(int i=14;i<28;i++)for(int k=5;k<80;k++)w.set(i,11,k,7);
        w.x=21.5f;w.z=65.5f;w.y=15.61f;
        for(int k=63;k<=67;k++)w.set(21,13,k,k==63?Materials.EMBER:9);
        w.set(21,12,64,Materials.COAL);w.set(21,12,66,Materials.COAL);
        reject(()->scan(w,21,13,65,true,true));
        for(int i=19;i<=23;i++)w.set(i,13,65,9);
        w.set(21,11,64,Materials.BASALT);
        reject(()->scan(w,21,13,65,true,true));
        w.set(21,11,64,7);
        Hull h=scan(w,21,13,65,true,true);
        w.ships.update(w,h.helm,h.encode());h=w.ships.all.get(h.helm);
        check(h.plane()&&h.onRunway(w)&&h.propeller==key(21,13,63),"runway and nose");
        check(h.fly(w,.2f,1)&&h.lift==0,"no vertical takeoff");
        for(int i=0;i<80;i++){
            check(h.drive(w,.025f,1,0,0)&&h.fly(w,.025f,1),"runway takeoff");
        }
        check(h.lift>2&&w.y>17&&w.z<57,"climb with passenger");
        Hull copy=World.decode(w.encode()).ships.all.get(h.helm);
        check(copy.plane()&&copy.takeoff==h.takeoff&&copy.lift==h.lift,"plane save and restore");
        float height=h.lift;
        h.speed=0;h.fly(w,.1f,1);
        check(h.lift<height,"loss of lift");
        for(int i=0;i<80;i++)check(h.fly(w,.025f,-1),"land");
        check(h.onRunway(w)&&Math.abs(h.lift)<.002,"level landing");
    }
    static void airships()throws Exception{
        World w=World.emptyOnlineTile(777);w.story=w.online=false;
        w.x=21.5f;w.z=23.5f;w.y=15.61f;
        w.set(21,13,23,9);w.set(22,13,23,9);
        reject(()->scan(w,21,13,23,false,true));
        w.set(22,14,23,Materials.CRYSTAL);
        Hull balloon=scan(w,21,13,23,false,true);balloon.bow=0;
        check(balloon.forwardLimit(w)==0,"balloon hovers");
        w.set(22,13,23,Materials.EMBER);
        Hull h=scan(w,21,13,23,false,true);h.bow=0;
        w.ships.update(w,h.helm,h.encode());h=w.ships.all.get(h.helm);
        check(h.air&&h.forwardLimit(w)>0,"airship engine");
        check(h.climb(w,1,1)&&Math.abs(w.y-18.61f)<.01f,"rider ascends");
        check(h.climb(w,1,0)&&Math.abs(h.lift-3)<.001f,"hover");
        w.horizon.setting=4;
        World saved=World.decode(w.encode());
        check(saved.horizon.setting==4&&Math.abs(saved.ships.all.get(h.helm).lift-3)<.001f,"save season and height");
        check(saved.ships.aboard(saved).nearHelm(saved),"resume helm three blocks above original deck");
        Hull remote=h.copy();remote.lift=5;
        w.ships.update(w,h.helm,remote.encode());w.ships.step(w,.1f,-1);
        check(w.ships.aboard(w).nearHelm(w),"helm during altitude synchronization");
        w.ships.step(w,.15f,-1);
        h=w.ships.all.get(h.helm);
        check(Math.abs(w.y-20.61f)<.01f,"online passenger follows vertical movement");
        w.set(22,21,23,9);
        check(!h.climb(w,1,1)&&Math.abs(h.lift-6)<.001f,"ceiling");
        w.set(21,11,23,9);
        check(!h.climb(w,3,-1)&&Math.abs(h.lift+1)<.001f,"land on platform");
        check(h.climb(w,.5f,1)&&h.drive(w,.3f,1,0,0)&&h.oz<0,"fly forward");
        check(h.move(w,7,-5,.9f,true)&&h.climb(w,1,-1),"turn and descend beyond platform");
        check(w.ships.aboard(w)==h&&h.nearHelm(w),"steer below original height");
        w.y+=2;check(!h.nearHelm(w),"wrong deck height");
        w.y-=2;w.x+=3;check(!h.nearHelm(w),"too far from helm");
    }
    public static void main(String[] args)throws Exception{
        rockets();helicopters();airplanes();airships();
        for(int length:new int[]{2,4,6,8,10,12})for(int stride:new int[]{1,3,4,5,6}){
            busRide(length,stride,true);
            busRide(length,stride,false);
        }
        roverTerrain();roads();transport();cabin();liveRide();
        pirate();
        maneuver();
        speedTest(3,0,7.2f);
        speedTest(3,2,31.2f);
        speedTest(5,2,21.6f);
        speedTest(10,2,14.4f);
        speedTest(15,2,12f);
        speedTest(5,12,50.4f);
        World legacy=sea();
        check(World.decode(legacy.encode()).ships.all.isEmpty(),"legacy save without ships");
        World w=sea();w.set(19,13,19,3);
        Hull hull=scan(w,22,13,23);
        check(hull.parts.size()==35,"only face connections");
        w.set(19,13,20,9);
        for(int y=1;y<=12;y++)w.set(19,y,19,3);
        w.blocks[w.idx(19,0,19)]=3;
        reject(()->scan(w,22,13,23));
        w.set(19,13,20,0);
        reject(()->scan(w,30,12,30));
        Hull old=decode(w,hull.helm,"mech_Cv4A_QUBBwAAAAAAAAAAAAAAAAAAAAD_____BwAAAAAA");
        check(old.parts.equals(hull.parts),"read 1.9.1 raft");
        w.set(19,13,19,0);
        w.set(20,13,23,Materials.EMBER);
        check(hull.thrust(w)==1,"ember on water");
        w.set(20,12,23,0);check(hull.thrust(w)==0,"engine loses water");w.set(20,12,23,10);
        w.set(23,13,23,Materials.EMBER);check(hull.thrust(w)==2,"two engines");
        float before=hull.forwardLimit(w);
        w.set(21,14,21,9);
        check(scan(w,22,13,23).forwardLimit(w)<before,"superstructure adds weight");
        w.set(21,14,21,0);
        w.set(23,13,23,9);
        w.set(20,14,23,15);
        check(scan(w,22,13,23).parts.equals(hull.parts),"loose lava stays behind");
        w.ships.update(w,hull.helm,hull.encode());
        Hull h=w.ships.aboard(w);h.bow=0;
        check(w.collides(w.x,w.y-.1f,w.z),"deck");
        check(w.machines.hidden.cardinality()==35,"source hidden");
        check(!w.set(20,13,20,0),"source reserved");
        w.set(25,13,21,3);
        check(!h.move(w,1,0,0,true)&&h.ox==0,"shore");
        w.set(25,13,21,0);
        for(int i=0;i<80;i++){
            float z=w.z;
            check(h.drive(w,1f/60,1,0,0),"clear water");
            check(w.z<z&&w.z>=z-h.forwardLimit(w)/60f-.0001f&&w.y==15.61f,"continuous motion without vertical jump");
        }
        check(Math.abs(w.x-22.5f)<.001f&&w.ships.aboard(w)==h,"straight course");
        float start=w.x;
        for(int i=0;i<50;i++)check(h.drive(w,1f/60,1,1,0),"curve");
        check(w.x>start+1&&h.yaw < -1.3f&&Math.abs(w.yaw-h.yaw)<.001f,"turn into curve");
        check(h.px(key(22,13,20))>h.cx()+2.8f,"bow turns right");
        check(h.hit(h.px(key(22,13,20)),14,h.pz(key(22,13,20))),"rotated collision");
        World copy=World.decode(w.encode());Hull arrived=copy.ships.aboard(copy);
        check(arrived!=null&&arrived.yaw==h.yaw&&arrived.ox==h.ox,"save fractional pose");
        w.x=34;h.drive(w,.05f,1,0,0);check(w.x==34,"walk off");
        w.ships.update(w,h.helm,"user");check(w.machines.hidden.isEmpty(),"unregister");
        World peer=sea();peer.online=true;peer.ships.update(peer,h.helm,hull.encode());
        peer.x+=1;
        Hull turn=hull.copy();turn.angle=(float)Math.PI/2;turn.dx=1;
        peer.ships.update(peer,h.helm,turn.encode());
        for(int i=0;i<20;i++)peer.ships.step(peer,.02f,-1);
        check(Math.abs(peer.x-23.5f)<.001&&Math.abs(peer.z-22.5f)<.001,"passenger rotates around helm");
        check(h.encode().matches("mech_[A-Za-z0-9_-]{20,140}"),"journal size");
        Hull max=new Hull(key(10,13,10));
        for(int i=10;i<26;i++)for(int k=10;k<30;k++)max.parts.add(key(i,13,k));
        check(decode(w,max.helm,max.encode()).parts.size()==320,"max size");
        OnlineChange c=new OnlineChange(1,0,10,13,10,9,false,OnlineWorld.randomId(),"","parent",max.encode());
        check(OnlineChange.decode(c.encode(),"parent").nature.equals(max.encode()),"journal codec");
        System.out.println("Ship tests passed");
    }
}
