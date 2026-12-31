package de.meiapps.meicraft;

import static de.meiapps.meicraft.Tracks.*;
public final class TrackTests {
    static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    static World empty(){World w=World.emptyOnlineTile(777);w.online=false;w.story=false;return w;}
    static Node add(World w,int x,int y,int z,int kind){
        w.set(x,y,z,3);w.tracks.validate(w,x,y,z);
        Node n=new Node(x,y,z,kind,0);w.tracks.set(w,n);return n;
    }
    static void run(World w,Node start){
        w.tracks.ride.start(w,start,-1);
        for(int i=0;i<200&&w.tracks.ride.active();i++)w.tracks.ride.tick(w,.05f);
        check(!w.tracks.ride.active(),"ride ended");
    }
    static void transport()throws Exception{
        World w=empty();
        for(int i=10;i<=30;i++)add(w,i,12,15,i%10==0?STATION:RAIL);
        w.tracks.link(w);
        Node origin=w.tracks.get(w,10,12,15);
        Railway.Train train=new Railway.Train(10000,1,1,0,0);
        w.progress.inventory[5]=12;
        train=train.transfer(w.progress,5,10);
        check(w.progress.inventory[5]==2&&train.amount==10,"load freight");
        Node start=origin.with(train);w.tracks.set(w,start);w.tracks.link(w);
        check(!w.mine(10,12,15),"train base protected");
        Railway.Line line=w.tracks.railway.stations.get(start);check(line!=null&&line.cars.length==3,"coupled cars");
        line.sample(11000);check(line.waiting==start&&line.speed==0,"dwell at origin");
        World saved=World.decode(w.encode());
        Node peer=saved.tracks.get(saved,10,12,15);
        check(peer.train.amount==10&&peer.encode().equals(start.encode()),"reload and journal");
        w.x=saved.x=10.5f;w.y=saved.y=14.6f;w.z=saved.z=15.5f;
        w.tracks.railway.board(w,start,0,11000);saved.tracks.railway.board(saved,peer,1,11000);
        w.tracks.railway.move(w,20000);saved.tracks.railway.move(saved,20000);
        check(Math.abs(w.x-saved.x-Railway.GAP)<.01f&&w.x>14&&line.speed>0,"two passengers follow same timetable");
        float[] passenger=new float[3];
        check(w.tracks.railway.project(20000,20200,saved.x,saved.y,saved.z,passenger)&&passenger[0]>saved.x,"shared passenger catches up");
        line.sample(23000);check(line.waiting!=null&&line.waiting.x==20,"automatic intermediate stop");
        line.sample(34000);check(line.waiting!=null&&line.waiting.x==30&&line.reverse,"other terminus");
        line.sample(10000+line.cycle);check(line.waiting==start,"return trip");
        check(peer.train.transfer(saved.progress,5,-10).amount==0&&saved.progress.inventory[5]==12,"unload");
        w.tracks.remove(w,15,12,15);w.tracks.link(w);
        w.tracks.railway.move(w,35000);check(!w.tracks.ride.active(),"broken route releases rider");
        check(w.tracks.get(w,10,12,15).train.amount==10,"broken route retains goods");
    }
    static void coaster(int kind,int dir,boolean power)throws Exception{
        World w=empty();
        Node n=new Node(45,18,45,kind,dir);
        w.set(n.x,n.y,n.z,3);
        Node start=null,end=null;
        for(int i=1;i<=12;i++){
            Node approach=add(w,n.x-i*n.fx(),n.y,n.z-i*n.fz(),i==12?STATION:power?POWER:RAIL);
            if(i==12)start=approach;
            Node after=add(w,n.outX()+i*n.fx(),n.outY(),n.outZ()+i*n.fz(),i==12?STATION:RAIL);
            if(i==12)end=after;
        }
        w.tracks.validatePiece(w,n);
        w.tracks.update(w,n.x,n.y,n.z,n.encode());w.tracks.link(w);
        n=w.tracks.get(w,n.x,n.y,n.z);
        check(n.a!=null&&n.b!=null,"ports connected");
        for(Node port:new Node[]{n.a,n.b}){
            float t=port==n.a?0:1,u=port.a==n?0:1;
            check(Math.abs(n.x(t)-port.x(u))<.001&&Math.abs(n.y(t)-port.y(u))<.001&&Math.abs(n.z(t)-port.z(u))<.001,"continuous exit");
        }
        World copy=World.decode(w.encode());
        check(copy.tracks.get(copy,n.x,n.y,n.z).encode().equals(n.encode()),"reload loop");
        Tracks.Ride ride=w.tracks.ride;
        ride.start(w,start,-1);
        boolean entered=false,top=false,vertical=false;
        for(int i=0;i<1000&&ride.active();i++){
            ride.tick(w,.016f);
            if(ride.node!=n)continue;
            if(!entered){ride.look(w,.6f,.2f);entered=true;}
            float[] v=ride.view;
            check(Math.abs(v[0]*v[3]+v[1]*v[4]+v[2]*v[5])<.001,"camera stays orthogonal");
            top|=v[4]<-.9f;vertical|=Math.abs(ride.frame.fy)>.98f;
        }
        check(entered&&ride.notice.equals("Station erreicht"),"ride "+kind+" "+dir+" "+ride.notice+" "+w.x+"/"+w.z);
        Node dest=power||kind==DROP?end:start;
        check(Math.abs(w.x-dest.x-.5f)<.01f&&Math.abs(w.z-dest.z-.5f)<.01f,"destination "+kind);
        if(kind==DROP)check(vertical,"vertical drop");
        else check(power==top,"loop inversion or rollback");
        int x=(int)n.x(.5f),y=(int)n.y(.5f),z=(int)n.z(.5f);
        w.set(x,y,z,3);
        try{w.tracks.validatePiece(w,n);throw new AssertionError("obstruction missed");}
        catch(IllegalArgumentException expected){}
    }
    static void park()throws Exception{
        for(int dir=0;dir<4;dir++){
            for(int kind=LOOP8;kind<=LOOP16;kind++)coaster(kind,dir,true);
            coaster(DROP,dir,false);
        }
        coaster(LOOP8,0,false);
        World w=empty();Node start=add(w,10,10,10,STATION);
        for(int i=1;i<=7;i++)add(w,10+i,9+i,10,LIFT);
        add(w,18,16,10,BANK);add(w,18,16,11,STATION);
        w.tracks.link(w);
        Frame f=new Frame();f.at(w.tracks.get(w,18,16,10),.5f,1);
        check(f.uy<.7f&&f.uz>0,"bank leans inward");
        run(w,start);check(w.z>11,"lift climbs");
    }
    public static void main(String[] args)throws Exception{
        park();
        transport();
        World shared=empty();
        Mechanics.Block button=new Mechanics.Block(44,44,60,14);
        Mechanics.Block[] moving={new Mechanics.Block(49,44,60,7),new Mechanics.Block(50,44,60,9)};
        shared.set(44,44,60,14);shared.set(49,44,60,7);shared.set(50,44,60,9);
        Machines.Rig motor=new Machines.Rig(new Mechanics.Block[]{button},moving,Machines.Y,2,0,0,1000,true);
        shared.machines.update(shared,button,motor.encode());shared.machines.step(shared,4000);
        boolean blocked=false;
        try{shared.tracks.validate(shared,44,44,60);}catch(IllegalArgumentException ex){blocked=true;}
        check(blocked,"active motor excludes track");
        shared.machines.update(shared,button,"user");
        shared.tracks.validate(shared,44,44,60);
        World w=empty();Node station=add(w,10,10,10,STATION);
        for(int i=11;i<=16;i++)add(w,i,10,10,i<14?POWER:RAIL);
        for(int i=11;i<=16;i++)add(w,16,10,i,i==16?STATION:BRAKE);
        run(w,station);
        check(Math.abs(w.z-16.5f)<.01f&&w.tracks.ride.notice.equals("Station erreicht"),"corner and brake");
        World copy=World.decode(w.encode());
        check(copy.tracks.nodes.size()==13&&!copy.tracks.ride.active(),"save");
        copy.set(11,10,10,0);check(copy.tracks.nodes.size()==12,"mine");
        Node sw=add(w,13,10,10,SWITCH);add(w,13,10,11,RAIL);w.tracks.link(w);
        check(sw.pairs()==3&&sw.b.z==11,"switch");
        Node other=sw.toggle();w.tracks.update(w,13,10,10,other.encode());w.tracks.link(w);
        check(w.tracks.get(w,13,10,10).b.x==12,"toggle");
        w.tracks.update(w,13,10,10,"user");check(w.tracks.get(w,13,10,10)==null,"erase");
        for(boolean powered:new boolean[]{false,true}){
            w=empty();station=add(w,10,10,10,STATION);
            for(int i=11;i<18;i++)add(w,i,i-1,10,powered?POWER:RAIL);
            add(w,18,16,10,STATION);run(w,station);
            check(Math.abs(w.x-(powered?18.5f:10.5f))<.01f,"climb or roll back "+w.x);
        }
        w=empty();station=add(w,10,10,10,STATION);add(w,11,10,10,JUMP);
        for(int i=14;i<=21;i++)add(w,i,10,10,i==21?STATION:RAIL);
        w.x=10.5f;w.z=13.5f;w.y=12.61f;
        check(w.tracks.nearby(w)==station,"board from side");
        w.set(10,12,12,3);
        check(w.tracks.nearby(w)==null,"no boarding through walls");
        w.set(10,12,12,0);
        w.z=14.5f;check(w.tracks.nearby(w)==null,"outside range");
        w.z=10.5f;w.y=16;check(w.tracks.nearby(w)==null,"different floor");
        w.y=12.61f;
        Tracks.Ride ride=w.tracks.ride;
        ride.start(w,station,-1);ride.look(w,1.5f,.5f);
        ride.tick(w,.25f);
        check(ride.airborne&&ride.vx>5&&Math.abs(ride.vz)<.001f,"jump follows track, not camera");
        check(Math.abs(w.yaw-ride.heading-1.5f)<.001f&&Math.abs(w.pitch-ride.incline-.5f)<.001f,"keep view in flight");
        for(int i=0;i<100&&ride.active();i++)ride.tick(w,.05f);
        check(!ride.active()&&w.x>21,"jump and land while looking sideways");
        run(w,station);check(w.x>21&&ride.pan==0&&ride.tilt==0,"reset view on boarding");
        w.set(17,12,10,3);run(w,station);check(w.x<17&&!w.collides(w.x,w.y,w.z),"blocked");
        System.out.println("Track tests passed");
    }
}
