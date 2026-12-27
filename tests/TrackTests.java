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
    public static void main(String[] args)throws Exception{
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
