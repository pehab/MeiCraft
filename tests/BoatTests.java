package de.meiapps.meicraft;

public final class BoatTests {
    static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    static World river(){
        World w=World.emptyOnlineTile(777);w.online=false;w.story=false;
        for(int x=20;x<30;x++)for(int z=10;z<80;z++)w.set(x,12,z,10);
        w.x=24.5f;w.z=60.5f;w.y=15;return w;
    }
    public static void main(String[] args)throws Exception{
        World w=river();Boat boat=w.boat;
        w.set(24,14,60,3);
        try{boat.launch(w,24,12,60);throw new AssertionError("bridge");}catch(IllegalArgumentException expected){}
        w.set(24,14,60,0);
        boat.launch(w,24,12,60);
        for(int i=0;i<60;i++)boat.tick(w,.05f,1,0);
        check(w.z<50&&w.y==13+Boat.EYE&&boat.speed==5,"floating forward");
        float before=w.z;
        for(int i=0;i<60;i++)boat.tick(w,.05f,-1,0);
        check(w.z>before,"reverse");
        boat.tick(w,.1f,0,1);check(w.yaw<0,"steer");
        boat.leave();check(!boat.active&&boat.speed==0,"exit");
        w.yaw=0;boat.launch(w,24,12,(int)w.z);
        for(int i=0;i<300;i++)boat.tick(w,.05f,1,0);
        check(w.z>=11.32f&&w.z<11.5f&&boat.speed==0,"shore");
        check(!World.decode(w.encode()).boat.active,"transient trip");
        w.set((int)w.x,12,(int)w.z,0);boat.tick(w,.05f,1,0);
        check(!boat.active,"lost water");
        for(int fuel=0;fuel<=5;fuel++){
            World lake=river();lake.story=true;lake.progress.inventory[15]=fuel;
            Boat ship=lake.boat;ship.launch(lake,24,12,60);ship.shift(lake,4);
            for(int i=0;i<40;i++)ship.tick(lake,.05f,1,0);
            check(ship.speed==5+3*Math.min(4,fuel),"power limit");
            check(lake.progress.inventory[15]==fuel,"retains lava");
            lake.set(24,13,22,3);
            ship.tick(lake,6,1,0);
            check(lake.z>=24.32f&&ship.speed==0,"avoid tunneling at full speed");
            lake.progress.inventory[15]=0;ship.tick(lake,.05f,0,0);
            check(ship.power==0,"inventory update");
        }
        World creative=river();creative.boat.launch(creative,24,12,60);
        creative.boat.shift(creative,4);check(creative.boat.power==4,"creative");
        creative.boat.shift(creative,-1);check(creative.boat.power==3,"shift down");
        System.out.println("Boat tests passed");
    }
}
