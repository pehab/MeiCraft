package de.meiapps.meicraft;

import java.util.ArrayList;

/** A small, deterministic habitat per 12 x 12 patch. No network writes or saved entities. */
final class Wildlife {
    static final int SHEEP=0,HARE=1,DUCK=2;
    static final class Animal {
        final int kind,x,y,z,dx,dz,length,offset;
        float px,py,pz,yaw,stride,graze;
        Animal(int kind,int x,int y,int z,int dx,int dz,int length,int offset){
            this.kind=kind;this.x=x;this.y=y;this.z=z;this.dx=dx;this.dz=dz;this.length=length;this.offset=offset;
        }
        void pose(long now){
            int travel=length*1200,half=travel+2400;
            int phase=(int)Math.floorMod(now+offset,2L*half);
            boolean returning=phase>=half;
            int local=phase%half;
            float distance=Math.min(local,travel)/1200f;
            if(returning)distance=length-distance;
            px=x+.5f+dx*distance;pz=z+.5f+dz*distance;
            float turn=Math.max(0,local-travel-1600)/800f;
            yaw=(float)(Math.atan2(-dx,-dz)+(returning?1+turn:turn)*Math.PI);
            stride=local<travel?(float)Math.sin(local*Math.PI/300):0;
            graze=local>travel&&turn==0?(float)Math.sin((local-travel)*Math.PI/1600):0;
            py=y+1+(kind==DUCK?-.12f+.035f*(float)Math.sin(phase*.004):kind==HARE?.24f*Math.abs(stride):0);
        }
    }
    final ArrayList<Animal> nearby=new ArrayList<>();
    int cx=-1,cz=-1,revision;
    long checked;
    void tick(World w,long now){
        int a=(int)w.x/12,b=(int)w.z/12;
        if(a!=cx||b!=cz||now<checked||now-checked>=2000||revision!=w.revision&&now-checked>=250){
            cx=a;cz=b;revision=w.revision;checked=now;nearby.clear();
            for(int i=Math.max(0,a-2);i<=a+2&&i*12<w.width;i++)
                for(int j=Math.max(0,b-2);j<=b+2&&j*12<w.depth;j++)find(w,i,j);
        }
        for(Animal animal:nearby)animal.pose(now);
    }
    static boolean clear(World w,int x,int y,int z,int ground){
        return w.get(x,y,z)==ground&&w.get(x,y+1,z)==0&&w.get(x,y+2,z)==0
            &&w.tracks.get(w,x,y,z)==null&&!w.machines.occupied(w,x,y+1,z);
    }
    void find(World w,int i,int j){
        long seed=Materials.hash(w.seed,i,0,j);
        for(int k=0;k<16;k++){
            long h=Materials.hash(seed,k,1,1);
            int dx=(int)(h&1),dz=1-dx;
            int x=i*12+(int)((h>>>1)%(12-5*dx)),z=j*12+(int)((h>>>12)%(12-5*dz));
            int y=World.H-1;
            while(y>0&&w.get(x,y,z)==0)y--;
            int ground=w.get(x,y,z);
            if(y==0||ground!=1&&ground!=10)continue;
            int count=0;
            while(count<6&&clear(w,x+dx*count,y,z+dz*count,ground))count++;
            if(count<3)continue;
            nearby.add(new Animal(ground==10?DUCK:(int)(seed&1),x,y,z,dx,dz,count-1,(int)(h&65535)));
            return;
        }
    }
}
