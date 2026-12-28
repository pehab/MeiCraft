package de.meiapps.meicraft;

/** A personal boat. Boarding never replaces a water block or changes the save format. */
final class Boat {
    static final float EYE=1.84f;
    volatile boolean active;
    float speed,heading;
    int power;
    int capacity(World w){
        return w.story||w.online?Math.min(4,w.progress.inventory[15]):4;
    }
    void shift(World w,int delta){
        if(!active)return;
        power=Math.max(0,Math.min(capacity(w),power+delta));
    }
    float limit(){return 5+power*3;}
    int water;
    String notice="";
    // A ship's stored blocks and building clearance are not physical obstacles.
    // Infer displaced water only over real water, without modifying the world.
    boolean hidden(World w,int x,int y,int z){
        return w.contains(x,y,z)&&w.ships.hidden.get(w.idx(x,y,z));
    }
    boolean afloat(World w,int x,int z){
        int y=water;
        while(hidden(w,x,y,z))y--;
        return w.get(x,y,z)==10;
    }
    boolean hull(World w,float x,int y,float z){
        for(Ships.Hull h:w.ships.all.values())if(h.at(x,y,z))return true;
        return false;
    }
    boolean fits(World w,float x,float z,float yaw){
        float sin=(float)Math.sin(yaw),cos=(float)Math.cos(yaw);
        // Sample bow, stern and both gunwales, including clearance under bridges.
        for(int i=-3;i<=3;i++)for(int j=-1;j<=1;j++){
            float side=j*(Math.abs(i)==3?.35f:.59f),along=i*.44f;
            float px=x+side*cos+along*sin,pz=z-side*sin+along*cos;
            int a=(int)Math.floor(px),b=(int)Math.floor(pz);
            if(!afloat(w,a,b))return false;
            for(int y=water;y<=water+2;y++){
                if(y>water&&w.get(a,y,b)!=0&&!hidden(w,a,y,b))return false;
                if(!w.ships.all.isEmpty()&&hull(w,px,y,pz))return false;
                if(w.contains(a,y,b)){
                    int k=w.idx(a,y,b);
                    if(w.machines.controls.get(k)||w.machines.reserved.get(k))return false;
                }
            }
        }
        return !w.collides(x,water+1+EYE,z);
    }
    void launch(World w,int x,int y,int z){
        if(active||w.tracks.ride.active()||w.get(x,y,z)!=10)throw new IllegalArgumentException("Freies Wasser anvisieren");
        // The targeting ray passes through a stored keel to the water underneath.
        while(y<World.SEA&&hidden(w,x,y+1,z))y++;
        float a=x+.5f,b=z+.5f,h=y+1+EYE;
        if(Math.hypot(w.x-a,w.z-b)>4||Math.abs(w.y-h)>3||!w.clearLine(w.x,w.y,w.z,a,h,b,true))
            throw new IllegalArgumentException("Näher ans Wasser gehen");
        water=y;heading=w.yaw;
        if(!fits(w,a,b,heading))throw new IllegalArgumentException("Mehr Platz auf dem Wasser nötig");
        w.x=a;w.y=h;w.z=b;w.pitch=-.32f;speed=0;power=0;notice="";active=true;
    }
    void leave(){active=false;speed=0;power=0;notice="";}
    void tick(World w,float dt,float forward,float steer){
        if(!fits(w,w.x,w.z,heading)){leave();notice="Wasserweg blockiert · ausgestiegen";return;}
        float yaw=(float)Math.IEEEremainder(w.yaw-steer*dt*1.65f,Math.PI*2);
        if(fits(w,w.x,w.z,yaw))heading=yaw;
        w.yaw=heading;notice="";
        power=Math.min(power,capacity(w));
        float target=forward*(forward<0?2.5f:limit());
        float change=dt*(target<speed&&speed>5?16:forward==0?3.5f:6+power*2);
        speed+=Math.max(-change,Math.min(change,target-speed));
        float distance=speed*dt;
        int steps=Math.max(1,(int)Math.ceil(Math.abs(distance)/.1f));
        float dx=-(float)Math.sin(heading)*distance/steps,dz=-(float)Math.cos(heading)*distance/steps;
        for(int i=0;i<steps;i++){
            if(!fits(w,w.x+dx,w.z+dz,heading)){speed=0;notice="Ufer · zurücksetzen";break;}
            w.x+=dx;w.z+=dz;
        }
    }
}
