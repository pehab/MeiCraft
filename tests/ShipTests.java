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
    public static void main(String[] args)throws Exception{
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
