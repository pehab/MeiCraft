package de.meiapps.meicraft;

import java.util.Set;
import de.meiapps.meicraft.Mechanics.Block;

/** Level, gravity-hung cabins on the outside of an X or Z rotor. */
final class Gondolas {
    final int count,side,radius;
    final boolean alongX;
    final float[] x,y,z;
    static final float HALF=.92f,HEIGHT=2.06f;
    static final double WAIT=4;
    Gondolas(int axis,Block[] parts,int layout){
        alongX=axis==Machines.X;
        count=Math.abs(layout);side=Integer.signum(layout);
        if((!alongX&&axis!=Machines.Z)||(count!=4&&count!=6&&count!=8))
            throw new IllegalArgumentException("Gondeln brauchen eine X- oder Z-Achse");
        Block p=parts[0];double reach=0;
        for(Block b:parts){
            if(alongX?b.x!=p.x:b.z!=p.z)throw new IllegalArgumentException("Alle Radblöcke müssen in einer Ebene liegen");
            reach=Math.max(reach,Math.hypot(b.y-p.y,alongX?b.z-p.z:b.x-p.x));
        }
        radius=(int)Math.round(reach);
        if(radius<count/2+1)throw new IllegalArgumentException("Für "+count+" Gondeln braucht das Rad mindestens "+(count/2+1)+" Blöcke Radius");
        x=new float[count];y=new float[count];z=new float[count];
    }
    // A full segment starts and ends at rest. Invert smoothstep when a command
    // resumes between stations so stopping or reversing never snaps a cabin.
    float angle(float start,int rate,double seconds){
        double segment=Machines.TAU/(double)count,sign=Math.signum(rate);
        double initial=sign*start/segment;
        if(Math.abs(initial-Math.rint(initial))<.00001)initial=Math.rint(initial);
        double index=Math.floor(initial),fraction=initial-index;
        double travel=48d/(count*Math.abs(rate)),period=WAIT+travel;
        double offset=fraction==0?0:WAIT+travel*(.5-Math.sin(Math.asin(1-2*fraction)/3));
        double t=seconds+offset;
        double progress=Math.max(0,(t%period-WAIT)/travel);
        double step=index+Math.floor(t/period)+progress*progress*(3-2*progress);
        return (float)(sign*(step%count)*segment);
    }
    void pose(Block p,float angle){
        for(int i=0;i<count;i++){
            double t=angle+i*Machines.TAU/(double)count;
            float lateral=radius*(float)Math.sin(t);
            x[i]=p.x+.5f+(alongX?side*1.5f:lateral);
            z[i]=p.z+.5f+(alongX?-lateral:side*1.5f);
            y[i]=p.y-2-radius*(float)Math.cos(t);
        }
    }
    int support(float a,float b,float c){
        for(int i=0;i<count;i++)if(Math.abs(a-x[i])<HALF+.26f&&Math.abs(c-z[i])<HALF+.26f&&
            b-y[i]>=1.58f&&b-y[i]<1.7f)return i;
        return -1;
    }
    boolean hit(float a,float b,float c){
        for(int i=0;i<count;i++){
            float u=(alongX?a-x[i]:c-z[i])*side,v=Math.abs(alongX?c-z[i]:a-x[i]);
            if(Math.abs(u)>=HALF+.28f||v>=HALF+.28f)continue;
            float feet=b-1.6f-y[i],head=b+.15f-y[i];
            if(head<=-.16f||feet>=HEIGHT+.16f)continue;
            if(feet<0||head>HEIGHT||feet<.78f&&(v>HALF-.36f||u< -HALF+.36f))return true;
        }
        return false;
    }
    void reserve(World w,Block p,Set<Integer> path){
        for(int i=-radius;i<=radius;i++)for(int j=-radius;j<=radius;j++){
            if(i*i+j*j>(radius+.75)*(radius+.75))continue;
            int a=p.x+(alongX?0:i),b=p.y+j,c=p.z+(alongX?i:0);
            if(!w.contains(a,b,c)||b<1)throw new IllegalArgumentException("Rad außerhalb der Welt");
            path.add(w.idx(a,b,c));
        }
        // Entire annulus swept by a hanging cabin, including roof and boarding space.
        for(int h=-radius-2;h<=radius+2;h++)for(int k=-radius-3;k<=radius+1;k++){
            double near=Math.hypot(Math.max(0,Math.abs(h)-1.5),Math.max(0,Math.abs(k+1.5)-1.7));
            double far=Math.hypot(Math.abs(h)+1.5,Math.abs(k+1.5)+1.7);
            if(near>radius||far<radius)continue;
            for(int d=1;d<=2;d++){
                int a=p.x+(alongX?side*d:h),b=p.y+k,c=p.z+(alongX?h:side*d);
                if(!w.contains(a,b,c)||b<1)throw new IllegalArgumentException("Zu wenig Platz für die Gondeln");
                path.add(w.idx(a,b,c));
            }
        }
    }
}
