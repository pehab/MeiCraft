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
        System.out.println("Boat tests passed");
    }
}
