package de.meiapps.meicraft;

/** A personal boat. Boarding never replaces a water block or changes the save format. */
final class Boat {
    static final float EYE=1.84f;
    volatile boolean active;
    float speed,heading;
    int water;
    String notice="";
    boolean fits(World w,float x,float z,float yaw){
        float sin=(float)Math.sin(yaw),cos=(float)Math.cos(yaw);
        // Sample bow, stern and both gunwales, including clearance under bridges.
        for(int i=-3;i<=3;i++)for(int j=-1;j<=1;j++){
            float side=j*(Math.abs(i)==3?.35f:.59f),along=i*.44f;
            int a=(int)Math.floor(x+side*cos+along*sin),b=(int)Math.floor(z-side*sin+along*cos);
            if(w.get(a,water,b)!=10)return false;
            for(int y=water+1;y<=water+2;y++)
                if(w.get(a,y,b)!=0||w.machines.occupied(w,a,y,b))return false;
        }
        return !w.collides(x,water+1+EYE,z);
    }
    void launch(World w,int x,int y,int z){
        if(active||w.tracks.ride.active()||w.get(x,y,z)!=10)throw new IllegalArgumentException("Freies Wasser anvisieren");
        float a=x+.5f,b=z+.5f,h=y+1+EYE;
        if(Math.hypot(w.x-a,w.z-b)>4||Math.abs(w.y-h)>3||!w.clearLine(w.x,w.y,w.z,a,h,b))
            throw new IllegalArgumentException("Näher ans Wasser gehen");
        water=y;heading=w.yaw;
        if(!fits(w,a,b,heading))throw new IllegalArgumentException("Mehr Platz auf dem Wasser nötig");
        w.x=a;w.y=h;w.z=b;w.pitch=-.32f;speed=0;notice="";active=true;
    }
    void leave(){active=false;speed=0;notice="";}
    void tick(World w,float dt,float forward,float steer){
        if(!fits(w,w.x,w.z,heading)){leave();notice="Wasserweg blockiert · ausgestiegen";return;}
        float yaw=(float)Math.IEEEremainder(w.yaw-steer*dt*1.65f,Math.PI*2);
        if(fits(w,w.x,w.z,yaw))heading=yaw;
        w.yaw=heading;notice="";
        float target=forward*(forward<0?2.5f:5f);
        float change=dt*(forward==0?3.5f:6);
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
