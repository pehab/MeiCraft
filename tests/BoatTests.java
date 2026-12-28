package de.meiapps.meicraft;

public final class BoatTests {
    static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    static World river(){
        World w=World.emptyOnlineTile(777);w.online=false;w.story=false;
        for(int x=20;x<30;x++)for(int z=10;z<80;z++)w.set(x,12,z,10);
        w.x=24.5f;w.z=60.5f;w.y=15;return w;
    }
    static void berth(boolean submerged,boolean online)throws Exception{
        World w=river();w.online=online;
        int bottom=submerged?11:13;
        for(int x=22;x<=26;x++)for(int z=40;z<=48;z++){
            w.set(x,10,z,10);
            for(int y=bottom;y<=14;y++)w.set(x,y,z,9);
        }
        for(int y=15;y<=26;y++)w.set(24,y,44,9);
        Ships.Hull h=Ships.scan(w,24,14,44);
        w.ships.update(w,h.helm,h.encode());
        h=w.ships.all.get(h.helm);Boat boat=w.boat;boat.water=12;
        check(!boat.fits(w,24.5f,44.5f,0),"occupied berth");
        check(h.move(w,0,-18,0,true),"big ship leaves");
        check(w.machines.occupied(w,24,14,44),"original blocks still protected");
        check(boat.fits(w,24.5f,44.5f,0),"old berth is navigable");
        check(!boat.fits(w,24.5f,26.5f,0),"real ship still blocks");
        boat.launch(w,24,12,60);
        for(int i=0;i<100;i++)boat.tick(w,.05f,1,0);
        check(boat.active&&w.z<40,"cross old berth");
        for(int i=0;i<80;i++)boat.tick(w,.05f,1,0);
        check(w.z>30&&boat.speed==0,"stop at actual bow");
        boat.leave();w.x=24.5f;w.z=46.5f;w.y=14.85f;
        boat.launch(w,24,submerged?10:12,44);
        check(boat.water==12&&w.y==13+Boat.EYE,"launch at original water level");
        check(w.get(24,14,44)==9,"preserve stored ship");
    }
    public static void main(String[] args)throws Exception{
        berth(false,false);berth(true,true);
        World shoal=river();
        shoal.set(24,12,44,9);
        Ships.Hull block=Ships.scan(shoal,24,12,44);
        shoal.ships.update(shoal,block.helm,block.encode());
        block=shoal.ships.all.get(block.helm);
        check(block.move(shoal,0,-12,.4f,true),"move waterline block");
        shoal.boat.water=12;
        check(!shoal.boat.fits(shoal,24.5f,44.5f,0),"no water below hidden block");
        check(!shoal.boat.fits(shoal,24.5f,32.5f,0),"rotated hull at waterline");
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
