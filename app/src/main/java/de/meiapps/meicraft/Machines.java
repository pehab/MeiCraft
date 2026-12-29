package de.meiapps.meicraft;

import java.io.*;
import java.util.*;
import de.meiapps.meicraft.Mechanics.Block;

/** Local poses derived from one immutable journal record per control block. */
final class Machines {
    static final int LIFT=0,X=1,Y=2,Z=3;
    static final float TAU=(float)(2*Math.PI);
    static final class Rig {
        final Block[] buttons,parts;
        final int axis,rate,target,layout;
        final Gondolas cabins;
        final float start;
        final long epoch;
        final boolean running;
        final float[] px,py,pz;
        float pose,cos=1,sin;
        boolean active;
        Rig(Block[] buttons,Block[] parts,int axis,int rate,int target,float start,long epoch,boolean running){
            this(buttons,parts,axis,rate,target,start,epoch,running,0);
        }
        Rig(Block[] buttons,Block[] parts,int axis,int rate,int target,float start,long epoch,boolean running,int layout){
            this.layout=layout;
            this.buttons=buttons;this.parts=parts;this.axis=axis;this.rate=rate;this.target=target;
            this.start=start;this.epoch=epoch;this.running=running;
            if(axis<0||axis>3||Math.abs(rate)>3||rate==0||!Float.isFinite(start)||Math.abs(start)>48||epoch<0||
               parts.length<1||parts.length>25||buttons.length<(lift()?2:1)||buttons.length>(lift()?6:1)||target<0||target>=buttons.length)
                throw new IllegalArgumentException("Ungültiger Antrieb");
            Set<String> used=new HashSet<>();
            for(Block[] group:new Block[][]{parts,buttons})for(Block b:group){
                Mechanics.valid(b);
                if(!used.add(b.key()))throw new IllegalArgumentException("Jeden Block nur einmal auswählen");
            }
            Block p=parts[0],base=buttons[0];
            for(Block b:parts){
                if(lift()?(b.y!=p.y||Math.abs(b.x-p.x)>4||Math.abs(b.z-p.z)>4):
                    Math.max(Math.abs(b.x-p.x),Math.max(Math.abs(b.y-p.y),Math.abs(b.z-p.z)))>7)
                    throw new IllegalArgumentException("Block zu weit vom Drehpunkt oder von der Plattform entfernt");
            }
            for(int i=0;i<buttons.length;i++){
                Block b=buttons[i];
                if(Math.abs(b.x-p.x)>10||Math.abs(b.z-p.z)>10)throw new IllegalArgumentException("Schalter höchstens 10 Blöcke entfernt setzen");
                if(lift()){
                    if(p.y+b.y-base.y<1||p.y+b.y-base.y>World.H-3)throw new IllegalArgumentException("Etage außerhalb der Welt");
                    for(int j=0;j<i;j++)if(buttons[j].y==b.y)throw new IllegalArgumentException("Nur ein Rufschalter je Höhe");
                }
            }
            cabins=layout==0?null:new Gondolas(axis,parts,layout);
            px=new float[parts.length];py=new float[parts.length];pz=new float[parts.length];
            setPose(start);
        }
        boolean lift(){return axis==0;}
        int floor(int i){return buttons[i].y-buttons[0].y;}
        // Stops are stored in construction order, which can differ from height order.
        int adjacentStop(int direction){
            int best=-1;
            float distance=Float.POSITIVE_INFINITY;
            for(int i=0;i<buttons.length;i++){
                float gap=(floor(i)-pose)*direction;
                if(gap>.001f&&gap<distance){best=i;distance=gap;}
            }
            return best;
        }
        float position(long now){
            if(!running)return start;
            double seconds=Math.max(0,now-epoch)/1000d;
            if(cabins!=null)return cabins.angle(start,rate,seconds);
            if(!lift())return (float)((start+seconds*rate*TAU/24)%TAU);
            float distance=floor(target)-start;
            return start+Math.copySign(Math.min(Math.abs(distance),(float)seconds*Math.abs(rate)*1.5f),distance);
        }
        boolean moving(long now){return running&&(!lift()||Math.abs(position(now)-floor(target))>.001f);}
        Rig command(long now,int goal,int speed,boolean run){
            return new Rig(buttons,parts,axis,speed,goal,position(now),now,run,layout);
        }
        Rig retrofit(int value,long time){
            return new Rig(buttons,parts,axis,rate,target,0,time,false,value);
        }
        void setPose(float value){
            if(cabins!=null)cabins.pose(parts[0],value);
            pose=value;cos=lift()?1:(float)Math.cos(value);sin=lift()?0:(float)Math.sin(value);
            Block pivot=parts[0];
            for(int i=0;i<parts.length;i++){
                Block b=parts[i];float x=b.x-pivot.x,y=b.y-pivot.y,z=b.z-pivot.z;
                px[i]=pivot.x+.5f+rx(x,y,z);
                py[i]=pivot.y+.5f+ry(x,y,z)+(lift()?value:0);
                pz[i]=pivot.z+.5f+rz(x,y,z);
            }
        }
        float rx(float x,float y,float z){return axis==Y?x*cos+z*sin:axis==Z?x*cos-y*sin:x;}
        float ry(float x,float y,float z){return axis==X?y*cos-z*sin:axis==Z?x*sin+y*cos:y;}
        float rz(float x,float y,float z){return axis==X?y*sin+z*cos:axis==Y?z*cos-x*sin:z;}
        // Separating axes for the rotating square cross-section and the player box.
        boolean square(float a,float b,float ha,float hb){
            float c=Math.abs(cos),s=Math.abs(sin),extent=(c+s)*.5f;
            return Math.abs(a)<ha+extent&&Math.abs(b)<hb+extent&&
                Math.abs(a*cos+b*sin)<.5f+c*ha+s*hb&&Math.abs(b*cos-a*sin)<.5f+s*ha+c*hb;
        }
        boolean intersects(int i,float x,float y,float z){
            float a=x-px[i],b=y-.725f-py[i],c=z-pz[i];
            if(Math.abs(a)>1||Math.abs(b)>1.59f||Math.abs(c)>1)return false;
            if(axis==X)return Math.abs(a)<.78f&&square(b,c,.875f,.28f);
            if(axis==Z)return Math.abs(c)<.78f&&square(a,b,.28f,.875f);
            return Math.abs(b)<1.375f&&square(c,a,.28f,.28f);
        }
        int support(float x,float y,float z){
            for(int i=0;i<parts.length;i++)if(y>py[i]+1.5f&&intersects(i,x,y-.09f,z)&&!intersects(i,x,y+.015f,z))return i;
            return -1;
        }
        int index(Block b){for(int i=0;i<buttons.length;i++)if(buttons[i].key().equals(b.key()))return i;return -1;}
        String label(){
            Block b=buttons[0];
            return (lift()?"Aufzug":cabins!=null?"Riesenrad":"Drehmotor "+" XYZ".charAt(axis))+" · "+b.x+" / "+b.y+" / "+b.z;
        }
        // Keep the 25-block, six-stop configuration within the 140-character journal limit.
        String encode(){
            ByteArrayOutputStream buf=new ByteArrayOutputStream();
            try(DataOutputStream out=new DataOutputStream(buf)){
                out.writeByte(7);out.writeByte(axis);out.writeByte(rate);out.writeByte(target);out.writeBoolean(running);
                out.writeFloat(start);out.writeLong(epoch);out.writeByte(buttons.length);out.writeByte(parts.length);
                Block base=buttons[0],p=parts[0];
                for(int i=1;i<buttons.length;i++)relative(out,buttons[i],base);
                relative(out,p,base);
                for(int i=1;i<parts.length;i++){
                    Block b=parts[i];
                    out.writeByte((b.x-p.x+7)*16+b.z-p.z+7);
                    if(!lift())out.writeByte(b.y-p.y);
                    out.writeByte(b.type);
                }
                if(layout!=0)out.writeByte(layout);
            }catch(IOException impossible){throw new AssertionError(impossible);}
            return "mech_"+Base64.getUrlEncoder().withoutPadding().encodeToString(buf.toByteArray());
        }
        static void relative(DataOutputStream out,Block b,Block base)throws IOException{
            out.writeByte(b.x-base.x);out.writeByte(b.y-base.y);out.writeByte(b.z-base.z);out.writeByte(b.type);
        }
        static Block relative(DataInputStream in,Block base)throws IOException{
            return new Block(base.x+in.readByte(),base.y+in.readByte(),base.z+in.readByte(),in.readUnsignedByte());
        }
        static Rig decode(Block base,String tag)throws IOException{
            try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(Base64.getUrlDecoder().decode(tag.substring(5))))){
                if(in.readByte()!=7)throw new IOException("Unbekannter Antrieb");
                int axis=in.readByte(),rate=in.readByte(),goal=in.readByte();boolean run=in.readBoolean();
                float start=in.readFloat();long epoch=in.readLong();
                Block[] controls=new Block[in.readUnsignedByte()],parts=new Block[in.readUnsignedByte()];
                controls[0]=base;
                for(int i=1;i<controls.length;i++)controls[i]=relative(in,base);
                Block p=parts[0]=relative(in,base);
                for(int i=1;i<parts.length;i++){
                    int code=in.readUnsignedByte();
                    parts[i]=new Block(p.x+(code>>4)-7,p.y+(axis==0?0:in.readByte()),p.z+(code&15)-7,in.readUnsignedByte());
                }
                Rig rig=new Rig(controls,parts,axis,rate,goal,start,epoch,run,in.available()==0?0:in.readByte());
                if(!rig.encode().equals(tag))throw new IOException("Ungültiger Antrieb");
                return rig;
            }catch(RuntimeException invalid){throw new IOException("Fehlerhafte Antriebsdaten",invalid);}
        }
    }

    final Map<Integer,Rig> rigs=new LinkedHashMap<>();
    final BitSet hidden=new BitSet(),reserved=new BitSet(),controls=new BitSet();
    long now;
    boolean dirty,meshDirty;
    int checked=-1;
    static boolean tag(String value){return value.startsWith("mech_Bw");}
    static int key(World w,Block b){return w.idx(b.x,b.y,b.z);}
    void update(World w,Block anchor,String value)throws IOException{
        int k=key(w,anchor);Rig old=rigs.get(k);
        if(tag(value)){
            if(old!=null&&old.encode().equals(value))return;
            Rig next=Rig.decode(anchor,value);
            if(old!=null&&old.active&&next.layout==old.layout)next.setPose(old.pose);
            rigs.put(k,next);dirty=true;
        }else if(rigs.remove(k)!=null)dirty=true;
    }
    Rig button(int x,int y,int z){
        for(Rig r:rigs.values())if(r.active)for(Block b:r.buttons)if(x==b.x&&y==b.y&&z==b.z)return r;
        return null;
    }
    // A pressure plate directly under a call button is the optional floor door sensor.
    boolean docked(Mechanics.Link link){
        for(Rig r:rigs.values())if(r.active&&r.lift()&&!r.moving(now))
            for(int i=0;i<r.buttons.length;i++)if(Math.abs(r.pose-r.floor(i))<.001f){
                Block b=r.buttons[i];
                for(Block plate:link.buttons)if(plate.x==b.x&&plate.z==b.z&&plate.y+1==b.y)return true;
            }
        return false;
    }
    Rig riding(World w){
        for(Rig r:rigs.values())if(r.active&&(r.support(w.x,w.y,w.z)>=0||r.cabins!=null&&r.cabins.support(w.x,w.y,w.z)>=0))return r;
        return null;
    }
    boolean collides(float x,float y,float z){
        for(Rig r:rigs.values())if(r.active){
            if(r.cabins!=null&&r.cabins.hit(x,y,z))return true;
            for(int i=0;i<r.parts.length;i++)if(r.intersects(i,x,y,z))return true;
        }
        return false;
    }
    boolean occupied(World w,int x,int y,int z){
        return w.atlas.reserved(x,y,z)||w.pets.reserved(x,y,z)||w.ships.occupied(w,x,y,z)||w.contains(x,y,z)&&(controls.get(w.idx(x,y,z))||reserved.get(w.idx(x,y,z)));
    }
    // Reserve swept volumes at configuration time. No terrain is erased or copied.
    Set<Integer> validate(World w,Rig r){
        Set<Integer> own=new HashSet<>(),path=new HashSet<>();
        for(Block[] group:new Block[][]{r.buttons,r.parts})for(Block b:group){
            if(w.get(b.x,b.y,b.z)!=b.type||w.mechanics.at(w,b.x,b.y,b.z)!=null||w.tracks.get(w,b.x,b.y,b.z)!=null||w.art.marks.containsKey(key(w,b))||w.art.reserved(b.x,b.y,b.z))
                throw new IllegalArgumentException("Block verändert oder bereits belegt");
            if(group==r.parts)own.add(key(w,b));
        }
        Block pivot=r.parts[0];
        if(r.lift()){
            int low=0,high=0;
            for(int i=1;i<r.buttons.length;i++){low=Math.min(low,r.floor(i));high=Math.max(high,r.floor(i));}
            for(Block b:r.parts)for(int h=low;h<=high+2;h++)path.add(w.idx(b.x,b.y+h,b.z));
        }else{
            for(Block b:r.parts){
                int dx=b.x-pivot.x,dy=b.y-pivot.y,dz=b.z-pivot.z;
                double u=Math.abs(r.axis==X?dy:dx),v=Math.abs(r.axis==Z?dy:dz);
                double outer=Math.hypot(u+.5,v+.5),inner=Math.hypot(Math.max(0,u-.5),Math.max(0,v-.5));
                int radius=(int)Math.ceil(outer);
                for(int i=-radius;i<=radius;i++)for(int j=-radius;j<=radius;j++){
                    if(Math.hypot(Math.max(0,Math.abs(i)-.5),Math.max(0,Math.abs(j)-.5))>=outer||
                       Math.hypot(Math.abs(i)+.5,Math.abs(j)+.5)<=inner)continue;
                    int x=r.axis==X?b.x:pivot.x+i,y=r.axis==Y?b.y:pivot.y+(r.axis==X?i:j),z=r.axis==Z?b.z:pivot.z+j;
                    if(!w.contains(x,y,z)||y==0)throw new IllegalArgumentException("Drehkreis außerhalb der Welt");
                    path.add(w.idx(x,y,z));
                }
            }
        }
        if(r.cabins!=null)r.cabins.reserve(w,pivot,path);
        for(Block b:r.buttons)if(occupied(w,b.x,b.y,b.z))throw new IllegalArgumentException("Schalter bereits belegt");
        for(int k:path){
            if(reserved.get(k)||controls.get(k))throw new IllegalArgumentException("Hier bewegt sich bereits ein Antrieb");
            if(!own.contains(k)&&w.blocks[k]!=0)throw new IllegalArgumentException("Weg blockiert bei "+k%w.width+" / "+k/w.width/w.depth+" / "+k/w.width%w.depth);
        }
        return path;
    }
    void validateReplacement(World w,Rig old,Rig next){
        if(next==null||old.layout==next.layout)return;
        Machines others=new Machines();
        for(Rig r:rigs.values())if(r!=old&&r.active){
            for(int k:others.validate(w,r))others.reserved.set(k);
            for(Block b:r.buttons)others.controls.set(key(w,b));
        }
        others.validate(w,next);
        if(next.cabins!=null&&next.cabins.hit(w.x,w.y,w.z))throw new IllegalArgumentException("Bitte zuerst aus dem Gondelbereich treten");
    }
    void rebuild(World w){
        if(!dirty&&checked==w.revision)return;
        checked=w.revision;dirty=false;
        if(w.ships.all.isEmpty()&&rigs.isEmpty()&&hidden.isEmpty()&&controls.isEmpty())return;
        BitSet before=(BitSet)hidden.clone();hidden.clear();reserved.clear();controls.clear();
        for(Rig r:rigs.values()){
            try{
                for(int k:validate(w,r))reserved.set(k);
                for(Block b:r.parts)hidden.set(key(w,b));
                for(Block b:r.buttons)controls.set(key(w,b));
                r.active=true;
            }catch(IllegalArgumentException blocked){r.active=false;}
        }
        hidden.or(w.ships.hidden);
        if(!before.equals(hidden))meshDirty=true;
    }
    void step(World w,long time){
        now=time;rebuild(w);
        for(Rig r:rigs.values()){
            if(!r.active)continue;
            float next=r.position(now),old=r.pose;
            if(next==old)continue;
            Gondolas g=r.cabins;
            int cabin=g==null||w.flying?-1:g.support(w.x,w.y,w.z);
            if(cabin>=0){
                float dx=w.x-g.x[cabin],dz=w.z-g.z[cabin];
                r.setPose(next);
                float nx=g.x[cabin]+dx,ny=g.y[cabin]+1.61f,nz=g.z[cabin]+dz;
                if(!w.collides(nx,ny,nz)){w.x=nx;w.y=ny;w.z=nz;}
                else if(collides(w.x,w.y,w.z))escape(w);
                continue;
            }
            int rider=w.flying?-1:r.support(w.x,w.y,w.z);
            float x=w.x,y=w.y,z=w.z;
            if(rider>=0){
                x-=r.px[rider];y-=r.py[rider];z-=r.pz[rider];
                if(r.axis==Y){
                    float c=(float)Math.cos(next-old),s=(float)Math.sin(next-old),dx=x;
                    x=c*x+s*z;z=c*z-s*dx;
                }
            }
            r.setPose(next);
            if(rider>=0){
                x+=r.px[rider];y+=r.py[rider];z+=r.pz[rider];
                if(r.axis==X||r.axis==Z){
                    // Follow the changing upper surface of the turning block.
                    y=r.py[rider]+1.6f;
                    while(y<r.py[rider]+2.36f&&r.intersects(rider,x,y,z))y+=.02f;
                }
                if(!w.collides(x,y,z)){w.x=x;w.y=y;w.z=z;}
            }
            if(collides(w.x,w.y,w.z))escape(w);
        }
    }
    void escape(World w){
        for(int h=1;h<=40;h++)for(int[] d:Mechanics.DIRECTIONS){
            float x=w.x+d[0]*h*.05f,y=w.y+d[1]*h*.05f,z=w.z+d[2]*h*.05f;
            if(!w.collides(x,y,z)){w.x=x;w.y=y;w.z=z;return;}
        }
    }
    void write(DataOutputStream out,World w)throws IOException{
        out.writeLong(now);out.writeInt(rigs.size());
        for(Rig r:rigs.values()){out.writeInt(key(w,r.buttons[0]));out.writeUTF(r.encode());}
    }
    void read(DataInputStream in,World w)throws IOException{
        now=in.readLong();int n=in.readInt();
        if(n<0||n>256||now<0)throw new IOException("Ungültige Antriebsliste");
        for(int i=0;i<n;i++){
            int k=in.readInt();if(k<0||k>=w.blocks.length)throw new IOException("Antrieb außerhalb der Welt");
            update(w,new Block(k%w.width,k/w.width/w.depth,k/w.width%w.depth,w.blocks[k]),in.readUTF());
        }
        rebuild(w);for(Rig r:rigs.values())r.setPose(r.position(now));
    }
}
