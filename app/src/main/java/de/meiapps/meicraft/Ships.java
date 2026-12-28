package de.meiapps.meicraft;

import java.io.*;
import java.util.*;

/** One helm tag per vessel. Original blocks stay reserved like lift parts.
 * The helm is the common pivot for the hull, deck and passengers. */
final class Ships {
    static final int LIMIT=320;
    static final int[][] DIR={{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
    final Map<Integer,Hull> all=new LinkedHashMap<>();
    boolean fullMap;
    final BitSet hidden=new BitSet();
    static void require(boolean ok,String message){if(!ok)throw new IllegalArgumentException(message);}
    static int key(int x,int y,int z){return (y<<20)|(x<<10)|z;}
    static int x(int p){return p>>10&1023;}
    static int y(int p){return p>>>20;}
    static int z(int p){return p&1023;}
    static int near(int p,int[] d){return key(x(p)+d[0],y(p)+d[1],z(p)+d[2]);}
    static boolean tag(String s){return s.startsWith("mech_C")&&s.length()>6&&"ghijklmnopqrstuvwxyz0123456789-_".indexOf(s.charAt(6))>=0;}
    static Hull scan(World w,int a,int b,int c){
        require(w.solid(a,b,c),"Einen festen Steuerblock anvisieren");
        Hull h=new Hull(key(a,b,c));
        ArrayDeque<Integer> q=new ArrayDeque<>();q.add(h.helm);h.parts.add(h.helm);
        boolean afloat=false;
        while(!q.isEmpty()){
            int p=q.remove(),i=x(p),j=y(p),k=z(p);
            require(j>0&&i>0&&k>0&&i<w.width-1&&k<w.depth-1,"Mit Boden oder Weltrand verbunden");
            require(!w.machines.occupied(w,i,j,k)&&w.tracks.get(w,i,j,k)==null&&
                w.mechanics.at(w,i,j,k)==null&&!w.art.marks.containsKey(w.idx(i,j,k)),"Mechanik oder Markierung im Rumpf");
            for(int[] d:DIR){
                int u=i+d[0],v=j+d[1],t=k+d[2];
                if(w.get(u,v,t)==10&&v<=j)afloat=true;
                if(w.solid(u,v,t)&&h.parts.add(key(u,v,t))){
                    require(h.parts.size()<=LIMIT,"Fest mit dem Ufer verbunden oder zu groß. Steg trennen!");
                    q.add(key(u,v,t));
                }
            }
        }
        require(afloat,"Kein Kontakt zum Wasser");
        h.encode();
        return h;
    }
    static float wrap(float r){return (float)Math.IEEEremainder(r,Math.PI*2);}
    static final class Hull {
        final int helm;
        final Set<Integer> parts=new LinkedHashSet<>();
        // Confirmed pose is kept separate from the on-screen pose, including on the pilot's device.
        float dx,dz,angle,ox,oz,yaw,cos=1,sin,speed,bow=Float.NaN;
        int pilot;
        long until;
        String original;
        float blend;
        Hull(int helm){this.helm=helm;}
        void pose(float a,float b,float r){
            ox=a;oz=b;yaw=wrap(r);cos=(float)Math.cos(yaw);sin=(float)Math.sin(yaw);
        }
        float cx(){return x(helm)+.5f+ox;}
        float cz(){return z(helm)+.5f+oz;}
        float px(int p){return cx()+cos*(x(p)-x(helm))+sin*(z(p)-z(helm));}
        float pz(int p){return cz()-sin*(x(p)-x(helm))+cos*(z(p)-z(helm));}
        float localX(float a,float c){return x(helm)+.5f+cos*(a-cx())-sin*(c-cz());}
        float localZ(float a,float c){return z(helm)+.5f+sin*(a-cx())+cos*(c-cz());}
        boolean at(float a,int b,float c){
            return parts.contains(key((int)Math.floor(localX(a,c)),b,(int)Math.floor(localZ(a,c))));
        }
        Hull copy(){
            Hull h=new Hull(helm);h.parts.addAll(parts);
            h.pose(ox,oz,yaw);h.dx=ox;h.dz=oz;h.angle=yaw;h.bow=bow;
            h.pilot=pilot;h.until=until;return h;
        }
        boolean wet(World w,int p){
            float a=px(p),c=pz(p);
            for(int[] d:DIR){
                if(parts.contains(near(p,d)))continue;
                int u=(int)Math.floor(a+cos*d[0]+sin*d[2]),t=(int)Math.floor(c-sin*d[0]+cos*d[2]);
                if(w.get(u,y(p)+d[1],t)==10)return true;
            }
            return false;
        }
        boolean activeMotor(World w,int p){return w.get(x(p),y(p),z(p))==Materials.EMBER&&wet(w,p);}
        int thrust(World w){
            int n=0;for(int p:parts)if(activeMotor(w,p)&&++n==12)break;
            return n;
        }
        // Separating axes of the ship cell and the world cell.
        boolean overlaps(float a,float c,float half){
            float r=.4999f+half*(Math.abs(cos)+Math.abs(sin));
            return Math.abs(a*cos-c*sin)<r&&Math.abs(a*sin+c*cos)<r;
        }
        // One block per metre. At 100 blocks a motor still adds 1 m/s.
        float forwardLimit(World w){
            return 2f+Math.min(12f,10f*thrust(w)/(float)Math.sqrt(parts.size()));
        }
        boolean fits(World w){
            if(w.online&&!w.ships.fullMap&&Math.hypot(ox,oz)>56)return false;
            boolean water=false;
            float radius=.5f*(Math.abs(cos)+Math.abs(sin))-.0001f;
            for(int p:parts){
                float a=px(p),c=pz(p);int b=y(p);
                for(int u=(int)Math.floor(a-radius);u<=Math.floor(a+radius);u++)
                    for(int t=(int)Math.floor(c-radius);t<=Math.floor(c+radius);t++){
                        if(!overlaps(u+.5f-a,t+.5f-c,.5f))continue;
                        if(u<=0||t<=0||u>=w.width-1||t>=w.depth-1)return false;
                        int k=w.idx(u,b,t),block=w.get(u,b,t);
                        if((block!=0&&block!=10&&!parts.contains(key(u,b,t)))||w.machines.reserved.get(k))return false;
                        if(block==10||w.get(u,b-1,t)==10)water=true;
                    }
                if(!water&&wet(w,p))water=true;
                for(Hull other:w.ships.all.values())if(other.helm!=helm&&other.at(a,b,c))return false;
            }
            return water;
        }
        boolean deck(float a,float b,float c){
            float feet=b-1.6f;
            int top=Math.round(feet);
            return Math.abs(feet-top)<.075f&&at(a,top-1,c);
        }
        boolean hit(float a,float b,float c){
            float i=localX(a,c),k=localZ(a,c);
            for(int u=(int)Math.floor(i-.28f);u<=Math.floor(i+.28f);u++)
                for(int j=(int)Math.floor(b-1.6f);j<=Math.floor(b+.15f);j++)
                    for(int t=(int)Math.floor(k-.28f);t<=Math.floor(k+.28f);t++)
                        if(parts.contains(key(u,j,t)))return true;
            return false;
        }
        // Rotate a standing passenger about the same pivot as the deck.
        boolean move(World w,float a,float b,float r,boolean validate){
            boolean carry=deck(w.x,w.y,w.z);
            float oldX=ox,oldZ=oz,oldYaw=yaw,rx=w.x-cx(),rz=w.z-cz();
            float turn=wrap(r-yaw);
            pose(a,b,r);
            if(validate&&!fits(w)){pose(oldX,oldZ,oldYaw);return false;}
            if(carry){
                float cs=(float)Math.cos(turn),sn=(float)Math.sin(turn);
                float nx=cx()+cs*rx+sn*rz,nz=cz()-sn*rx+cs*rz;
                if(!w.collides(nx,w.y,nz)){w.x=nx;w.z=nz;w.yaw=wrap(w.yaw+turn);}
                else if(validate){pose(oldX,oldZ,oldYaw);return false;}
            }
            if(hit(w.x,w.y,w.z))w.machines.escape(w);
            return true;
        }
        boolean drive(World w,float dt,float forward,float steer,float swipe){
            float goal=forward*(forward<0?2:forwardLimit(w));
            float turn=swipe-steer*dt*1.65f;
            int steps=Math.max(1,(int)Math.ceil(Math.max(dt/.012f,Math.abs(turn)*100)));
            float step=dt/steps;
            boolean clear=true;
            for(int i=0;i<steps;i++){
                float change=step*(goal==0?9:7);
                speed+=Math.max(-change,Math.min(change,goal-speed));
                float r=yaw+turn/steps;
                float course=r+bow;
                float a=ox-(float)Math.sin(course)*speed*step,b=oz-(float)Math.cos(course)*speed*step;
                if(!move(w,a,b,r,true)){
                    clear=false;speed=0;
                    if(turn==0||!move(w,ox,oz,r,true))break;
                }
            }
            return clear;
        }
        String encode(){
            int a=999,b=999,c=999,u=0,v=0,t=0;
            for(int p:parts){
                a=Math.min(a,x(p));b=Math.min(b,y(p));c=Math.min(c,z(p));
                u=Math.max(u,x(p));v=Math.max(v,y(p));t=Math.max(t,z(p));
            }
            int l=u-a+1,m=v-b+1,n=t-c+1;
            require(l<=24&&m<=16&&n<=24&&l*m*n<=LIMIT,"Zu groß · Länge × Breite × Höhe maximal 320");
            byte[] mask=new byte[(l*m*n+7)/8];
            for(int p:parts){int i=((y(p)-b)*n+z(p)-c)*l+x(p)-a;mask[i/8]|=1<<(i%8);}
            java.nio.ByteBuffer buf=java.nio.ByteBuffer.allocate(35+mask.length);
            buf.put((byte)11).put((byte)(a-x(helm))).put((byte)(b-y(helm))).put((byte)(c-z(helm)));
            buf.put((byte)l).put((byte)m).put((byte)n).putFloat(dx).putFloat(dz).putFloat(angle).putFloat(bow);
            buf.putInt(pilot).putLong(until).put(mask);
            return "mech_"+Base64.getUrlEncoder().withoutPadding().encodeToString(buf.array());
        }
    }
    static Hull decode(World w,int helm,String value)throws IOException{
        try{
            require(value.length()<=145&&tag(value),"Schiff");
            java.nio.ByteBuffer buf=java.nio.ByteBuffer.wrap(Base64.getUrlDecoder().decode(value.substring(5)));
            int version=buf.get();
            require(version==10||version==11,"Version");
            int a=x(helm)+buf.get(),b=y(helm)+buf.get(),c=z(helm)+buf.get();
            int l=buf.get(),m=buf.get(),n=buf.get();
            require(l>0&&m>0&&n>0&&l<=24&&m<=16&&n<=24&&l*m*n<=LIMIT,"Größe");
            Hull h=new Hull(helm);h.original=value;
            if(version==10){h.dx=buf.getShort();h.dz=buf.getShort();}
            else{
                h.dx=buf.getFloat();h.dz=buf.getFloat();h.angle=buf.getFloat();h.bow=buf.getFloat();
                require(Float.isFinite(h.angle)&&!Float.isInfinite(h.bow),"Winkel");
            }
            h.pose(h.dx,h.dz,h.angle);h.pilot=buf.getInt();h.until=buf.getLong();
            byte[] mask=new byte[(l*m*n+7)/8];buf.get(mask);
            require(buf.remaining()==(version==10?mask.length:0),"Länge");
            for(int i=0;i<l*m*n;i++)if((mask[i/8]&(1<<(i%8)))!=0){
                int u=a+i%l,v=b+i/(n*l),t=c+i/l%n,p=key(u,v,t);
                require(v>0&&w.contains(u,v,t)&&h.px(p)>=0&&h.pz(p)>=0&&h.px(p)<w.width&&h.pz(p)<w.depth,"Position");
                h.parts.add(p);
            }
            require(h.parts.contains(helm),"Steuerblock");
            Set<Integer> left=new HashSet<>(h.parts);left.remove(helm);
            ArrayDeque<Integer> q=new ArrayDeque<>();q.add(helm);
            while(!q.isEmpty()){int p=q.remove();for(int[] d:DIR)if(left.remove(near(p,d)))q.add(near(p,d));}
            require(left.isEmpty(),"Rumpf");
            if(version==11)require(value.equals(h.encode()),"Kodierung");
            return h;
        }catch(RuntimeException e){throw new IOException("Ungültiges Schiff",e);}
    }
    void update(World w,int helm,String value)throws IOException{
        Hull old=all.get(helm);
        if(!tag(value)&&old==null)return;
        Hull next=tag(value)?decode(w,helm,value):null;
        if(next!=null&&old!=null){
            if(value.equals(old.original))return;
            next.pose(old.ox,old.oz,old.yaw);next.speed=old.speed;
            next.blend=.32f;
        }
        if(next==null)all.remove(helm);else all.put(helm,next);
        if(old==null||next==null||!next.parts.equals(old.parts)){
            hidden.clear();
            for(Hull h:all.values())for(int p:h.parts)hidden.set(w.idx(x(p),y(p),z(p)));
            w.machines.dirty=true;w.machines.rebuild(w);
        }
    }
    boolean occupied(World w,int i,int j,int k){
        if(all.isEmpty())return false;
        if(w.contains(i,j,k)&&hidden.get(w.idx(i,j,k)))return true;
        for(Hull h:all.values())if(h.at(i+.5f,j,k+.5f))return true;
        return false;
    }
    boolean collides(float a,float b,float c){
        for(Hull h:all.values())if(h.hit(a,b,c))return true;
        return false;
    }
    Hull aboard(World w){
        for(Hull h:all.values())if(h.deck(w.x,w.y,w.z))return h;return null;
    }
    void step(World w,float dt,int local){
        for(Hull h:all.values()){
            if(h.helm==local||h.blend<=0)continue;
            float f=Math.min(1,dt/h.blend);
            h.move(w,h.ox+(h.dx-h.ox)*f,h.oz+(h.dz-h.oz)*f,h.yaw+wrap(h.angle-h.yaw)*f,false);
            h.blend=Math.max(0,h.blend-dt);
        }
    }
    void write(DataOutputStream out)throws IOException{
        out.writeInt(all.size());
        for(Hull h:all.values()){out.writeInt(h.helm);out.writeUTF(h.copy().encode());}
    }
    void read(DataInputStream in,World w)throws IOException{
        int count=in.readInt();if(count<0||count>4096)throw new IOException("Schiffslimit");
        while(count-->0){
            int p=in.readInt();String s=in.readUTF();Hull h=decode(w,p,s);
            for(int q:h.parts)if(!w.solid(x(q),y(q),z(q))||hidden.get(w.idx(x(q),y(q),z(q))))
                throw new IOException("Rumpf beschädigt");
            update(w,p,s);
        }
    }
}
