package de.meiapps.meicraft;
import de.meiapps.meicraft.Machines.Rig;
import de.meiapps.meicraft.Mechanics.Block;
import java.util.*;

public final class MachineTests {
    static int checks;
    static void check(boolean ok,String name){checks++;if(!ok)throw new AssertionError(name);}
    static World empty(){World w=World.emptyOnlineTile(777);w.online=false;w.story=false;return w;}
    static Block block(World w,int x,int y,int z){w.set(x,y,z,7);return new Block(x,y,z,7);}
    static void apply(World w,Rig r)throws Exception{
        String tag=r.encode();
        check(tag.matches("mech_[A-Za-z0-9_-]{20,140}")&&Machines.tag(tag),"journal tag");
        OnlineChange c=new OnlineChange(1,0,10,10,10,7,false,OnlineWorld.randomId(),"","child",tag);
        check(OnlineChange.decode(c.encode(),"child").nature.equals(tag),"journal roundtrip");
        w.machines.update(w,r.buttons[0],tag);w.machines.rebuild(w);
    }
    static void elevator()throws Exception{
        World w=empty();Block[] parts=new Block[25],stops=new Block[6];
        for(int i=0;i<25;i++)parts[i]=block(w,20+i%5,10,20+i/5);
        for(int i=0;i<6;i++)stops[i]=block(w,19,11+4*i,20);
        Rig lift=new Rig(stops,parts,0,2,0,0,0,false);
        Rig mixed=new Rig(new Block[]{stops[2],stops[5],stops[0],stops[3],stops[1],stops[4]},parts,0,2,0,0,0,false);
        check(mixed.adjacentStop(-1)==4&&mixed.adjacentStop(1)==3,"adjacent stops by height");
        mixed.setPose(mixed.floor(1));
        check(mixed.adjacentStop(1)==-1&&mixed.adjacentStop(-1)==5,"highest stop");
        mixed.setPose(mixed.floor(2));
        check(mixed.adjacentStop(-1)==-1&&mixed.adjacentStop(1)==4,"lowest stop");
        w.set(24,22,24,3);
        try{w.machines.validate(w,lift);throw new AssertionError("blocked shaft");}catch(IllegalArgumentException expected){}
        w.set(24,22,24,0);w.machines.validate(w,lift);
        apply(w,lift);
        w.x=21.5f;w.z=21.5f;w.y=12.61f;
        check(w.machines.riding(w)!=null&&w.collides(w.x,w.y-.05f,w.z),"solid platform");
        Mechanics.Link door=new Mechanics.Link(block(w,19,10,20),List.of(block(w,18,10,20)),1,1,false,"Tor",true,List.of(new Block(19,10,20,7)),0);
        check(w.machines.docked(door),"automatic door at start");
        apply(w,lift.command(0,3,2,true));
        w.machines.step(w,2000);
        check(!w.machines.docked(door)&&Math.abs(w.y-18.61f)<.01f,"halfway with rider");
        check(!w.collides(w.x,12,w.z),"no phantom platform");
        w=World.decode(w.encode());w.machines.step(w,4500);
        check(Math.abs(w.y-24.61f)<.01f,"arrives after reload");
        check(w.machines.riding(w)!=null,"ride persists");
        apply(w,w.machines.riding(w).command(4500,0,2,true));
        w.machines.step(w,8500);check(w.machines.docked(door)&&Math.abs(w.y-12.61f)<.01f,"return");
        w.machines.update(w,stops[0],"user");w.machines.rebuild(w);
        check(w.machines.hidden.isEmpty()&&w.get(20,10,20)==7,"remove restores blocks");
    }
    static void motors()throws Exception{
        for(int axis=1;axis<=3;axis++){
            World w=empty();Block[] parts={block(w,30,20,30),block(w,axis==1?30:32,axis==1?22:20,30)};
            Block button=block(w,25,20,30);
            Rig wheel=new Rig(new Block[]{button},parts,axis,2,0,0,0,true);
            w.machines.validate(w,wheel);apply(w,wheel);
            w.x=32.5f;w.z=30.5f;w.y=22.61f;
            for(int t=0;t<=3000;t+=20)w.machines.step(w,t);
            Rig r=w.machines.rigs.values().iterator().next();
            check(r.active&&Math.abs(r.pose-Math.PI/2)<.001,"quarter revolution");
            if(axis==2)check(Math.abs(w.x-30.5f)<.01&&Math.abs(w.z-28.5f)<.01,"carousel carries player");
            if(axis==1)check(Math.abs(r.pz[1]-32.5f)<.01,"X axis");
            if(axis==3)check(Math.abs(r.py[1]-22.5f)<.01,"Z axis");
            Rig stopped=r.command(3000,0,-2,false);
            check(stopped.position(6000)==r.pose,"paused motor");
            check(Math.abs(stopped.command(6000,0,-2,true).position(9000))<.001,"reverse");
        }
        World w=empty();Block[] ring=new Block[25];
        for(int i=0;i<25;i++)ring[i]=block(w,35+i%5,22,35+i/5);
        apply(w,new Rig(new Block[]{block(w,27,22,35)},ring,2,3,0,0,0,true));
    }
    static void wheels()throws Exception{
        for(int axis:new int[]{Machines.X,Machines.Z})for(int count:new int[]{4,-6,8}){
            World w=empty();Block p=block(w,30,22,30),b=block(w,23,20,23);
            Rig motor=new Rig(new Block[]{b},new Block[]{p,block(w,30,17,30)},axis,2,0,0,0,false);
            apply(w,motor);
            Rig wheel=motor.retrofit(count,0);
            w.machines.validateReplacement(w,w.machines.button(b.x,b.y,b.z),wheel);
            apply(w,wheel.command(0,0,2,true));
            Gondolas g=w.machines.rigs.get(w.idx(b.x,b.y,b.z)).cabins;
            w.x=g.x[0];w.y=g.y[0]+1.61f;w.z=g.z[0];
            float x=w.x,y=w.y,z=w.z;
            w.machines.step(w,3900);check(w.y==y,"boarding stop");
            int end=24000+4000*Math.abs(count);
            for(int t=4000;t<=end;t+=50){
                w.machines.step(w,t);
                if(w.machines.riding(w)==null||w.collides(w.x,w.y,w.z))throw new AssertionError("rider at "+t);
            }
            check(Math.abs(w.x-x)+Math.abs(w.y-y)+Math.abs(w.z-z)<.002,"full revolution");
            World copy=World.decode(w.encode());check(copy.machines.riding(copy).layout==count,"cabin save");
            Rig running=wheel.command(0,0,2,true);
            Rig reverse=running.command(5200,0,-2,true);
            check(Math.abs(reverse.position(5200)-running.position(5200))<.001,"smooth reversal");
            check(Math.abs(reverse.position(5250))<Math.abs(reverse.position(5200)),"reverse direction");
            check(motor.encode().equals(wheel.retrofit(0,0).encode()),"old motor format retained");
        }
    }
    public static void main(String[] args)throws Exception{elevator();motors();wheels();System.out.println("PASS: "+checks+" lift and motor checks");}
}
