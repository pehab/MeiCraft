package de.meiapps.meicraft;

import java.io.*;
import java.util.*;

/** One helm tag per vessel. Original blocks stay reserved like lift parts.
 * Offsets are measured in world cells. Cargo has its own layer, never a fluid source. */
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
    static boolean tag(String s){return s.startsWith("mech_C")&&s.length()>6&&"ghijklmnopqrstuv".indexOf(s.charAt(6))>=0;}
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
        // Only sources placed on deck are cargo. Do not collect neighbouring pools or streams.
        for(int p:h.parts){
            int i=x(p),j=y(p)+1,k=z(p);
            while(w.get(i,j,k)==15&&!w.nature.stream(i,j,k)&&!w.nature.spring(i,j,k)){
                require(!w.machines.occupied(w,i,j,k),"Ladung bereits belegt");
                h.lava.add(key(i,j++,k));
                require(h.parts.size()+h.lava.size()<=LIMIT,"Schiff mit Ladung zu groß");
            }
        }
        h.encode();
        return h;
    }
    static final class Hull {
        final int helm;
        final Set<Integer> parts=new LinkedHashSet<>(),lava=new LinkedHashSet<>();
        int dx,dz,pilot;
        long until;
        float ox,oz;
        Hull(int helm){this.helm=helm;}
        Hull copy(){
            Hull h=new Hull(helm);h.parts.addAll(parts);h.lava.addAll(lava);
            h.dx=dx;h.dz=dz;h.ox=ox;h.oz=oz;h.pilot=pilot;h.until=until;return h;
        }
        boolean contains(int p){return parts.contains(p)||lava.contains(p);}
        boolean adjacent(int p){for(int[] d:DIR)if(parts.contains(near(p,d)))return true;return false;}
        boolean wet(World w,int p,int a,int b){
            for(int[] d:DIR){
                int q=near(p,d);
                if(!contains(q)&&w.get(x(p)+a+d[0],y(p)+d[1],z(p)+b+d[2])==10)return true;
            }
            return false;
        }
        boolean activeMotor(World w,int p){
            return w.get(x(p),y(p),z(p))==Materials.EMBER&&wet(w,p,Math.round(ox),Math.round(oz));
        }
        int thrust(World w){
            int n=0;
            for(int p:parts)if(activeMotor(w,p)&&++n==12)break;
            return n;
        }
        void loadDeck(World w){
            for(int p:lava)require(w.get(x(p),y(p),z(p))==15&&!w.ships.hidden.get(w.idx(x(p),y(p),z(p))),"Ladung geändert");
            for(int p:lava)w.set(x(p),y(p),z(p),0);
        }
        boolean supported(int p){
            if(adjacent(p))return true;
            for(int j=y(p)-1;j>0;j--){
                int below=key(x(p),j,z(p));
                if(parts.contains(below))return true;
                if(!lava.contains(below))return false;
            }
            return false;
        }
        boolean fits(World w,int a,int b){
            // A nearby online player must always have the helm's region in view.
            if(w.online&&!w.ships.fullMap&&Math.hypot(a,b)>56)return false;
            boolean water=false;
            for(int p:parts){
                if(!clear(w,p,a,b))return false;
                int u=x(p)+a,v=y(p),t=z(p)+b;
                if(w.get(u,v-1,t)==10||w.get(u,v,t)==10||wet(w,p,a,b))water=true;
            }
            for(int p:lava)if(!clear(w,p,a,b))return false;
            return water;
        }
        boolean clear(World w,int p,int a,int b){
            int u=x(p)+a,v=y(p),t=z(p)+b;
            if(u<=0||t<=0||u>=w.width-1||t>=w.depth-1||v<=0||v>=World.H)return false;
            if(!parts.contains(key(u,v,t))&&(w.solid(u,v,t)||w.get(u,v,t)==15&&!(a==0&&b==0&&lava.contains(p))||w.machines.reserved.get(w.idx(u,v,t))))return false;
            for(Hull other:w.ships.all.values())if(other.helm!=helm&&other.contains(key(u-other.dx,v,t-other.dz)))return false;
            return true;
        }
        Hull cargo(World w,int p,boolean add){
            Hull h=copy();
            if(add){
                require(!contains(p)&&supported(p)&&clear(w,p,dx,dz),"Lava direkt am freien Rumpf anbringen");
                h.lava.add(p);
            }else{
                require(h.lava.remove(p),"Kein Lavablock");
                for(int q:h.lava)require(h.supported(q),"Zuerst die obere Lava entladen");
            }
            h.encode();return h;
        }
        boolean deck(float a,float b,float c){
            float feet=b-1.6f;
            int top=Math.round(feet);
            return Math.abs(feet-top)<.075f&&parts.contains(key((int)Math.floor(a-ox),top-1,(int)Math.floor(c-oz)));
        }
        boolean hit(float a,float b,float c){
            for(int i=(int)Math.floor(a-ox-.28f);i<=Math.floor(a-ox+.28f);i++)
                for(int j=(int)Math.floor(b-1.6f);j<=Math.floor(b+.15f);j++)
                    for(int k=(int)Math.floor(c-oz-.28f);k<=Math.floor(c-oz+.28f);k++)
                        if(parts.contains(key(i,j,k)))return true;
            return false;
        }
        // Two occupancy masks in at most 104 bytes, within the existing journal limit.
        String encode(){
            int a=999,b=999,c=999,u=0,v=0,t=0;
            for(int p:union()){
                a=Math.min(a,x(p));b=Math.min(b,y(p));c=Math.min(c,z(p));
                u=Math.max(u,x(p));v=Math.max(v,y(p));t=Math.max(t,z(p));
            }
            int l=u-a+1,m=v-b+1,n=t-c+1;
            require(l<=24&&m<=16&&n<=24&&l*m*n<=LIMIT,"Zu groß · Länge × Breite × Höhe maximal 320");
            java.nio.ByteBuffer buf=java.nio.ByteBuffer.allocate(23+2*((l*m*n+7)/8));
            buf.put((byte)10).put((byte)(a-x(helm))).put((byte)(b-y(helm))).put((byte)(c-z(helm)));
            buf.put((byte)l).put((byte)m).put((byte)n).putShort((short)dx).putShort((short)dz).putInt(pilot).putLong(until);
            for(Set<Integer> set:List.of(parts,lava)){
                byte[] mask=new byte[(l*m*n+7)/8];
                for(int p:set){int i=((y(p)-b)*n+z(p)-c)*l+x(p)-a;mask[i/8]|=1<<(i%8);}
                buf.put(mask);
            }
            return "mech_"+Base64.getUrlEncoder().withoutPadding().encodeToString(buf.array());
        }
        Set<Integer> union(){Set<Integer> set=new LinkedHashSet<>(parts);set.addAll(lava);return set;}
    }
    static Hull decode(World w,int helm,String value)throws IOException{
        try{
            require(value.length()<=145&&tag(value),"Schiff");
            java.nio.ByteBuffer buf=java.nio.ByteBuffer.wrap(Base64.getUrlDecoder().decode(value.substring(5)));
            require(buf.get()==10,"Version");
            int a=x(helm)+buf.get(),b=y(helm)+buf.get(),c=z(helm)+buf.get();
            int l=buf.get(),m=buf.get(),n=buf.get();
            require(l>0&&m>0&&n>0&&l<=24&&m<=16&&n<=24&&l*m*n<=LIMIT,"Größe");
            Hull h=new Hull(helm);
            h.ox=h.dx=buf.getShort();h.oz=h.dz=buf.getShort();h.pilot=buf.getInt();h.until=buf.getLong();
            for(Set<Integer> set:List.of(h.parts,h.lava)){
                byte[] mask=new byte[(l*m*n+7)/8];buf.get(mask);
                for(int i=0;i<l*m*n;i++)if((mask[i/8]&(1<<(i%8)))!=0){
                    int u=a+i%l,v=b+i/(n*l),t=c+i/l%n;
                    require(v>0&&w.contains(u,v,t)&&w.contains(u+h.dx,v,t+h.dz),"Position");
                    set.add(key(u,v,t));
                }
            }
            require(h.parts.contains(helm)&&Collections.disjoint(h.parts,h.lava),"Steuerblock");
            Set<Integer> left=new HashSet<>(h.parts);left.remove(helm);
            ArrayDeque<Integer> q=new ArrayDeque<>();q.add(helm);
            while(!q.isEmpty()){int p=q.remove();for(int[] d:DIR)if(left.remove(near(p,d)))q.add(near(p,d));}
            require(left.isEmpty(),"Rumpf");
            for(int p:h.lava)require(h.supported(p),"Ladung");
            require(value.equals(h.encode()),"Kodierung");return h;
        }catch(RuntimeException e){throw new IOException("Ungültiges Schiff",e);}
    }
    void update(World w,int helm,String value)throws IOException{
        Hull old=all.get(helm);
        if(!tag(value)&&old==null)return;
        Hull next=tag(value)?decode(w,helm,value):null;
        if(next!=null&&old!=null){
            next.ox=old.ox;next.oz=old.oz;
            if(old.encode().equals(value))return;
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
        for(Hull h:all.values())if(h.contains(key(i-h.dx,j,k-h.dz))||
            h.contains(key(i-Math.round(h.ox),j,k-Math.round(h.oz))))return true;
        return false;
    }
    boolean collides(float a,float b,float c){
        for(Hull h:all.values())if(h.hit(a,b,c))return true;
        return false;
    }
    Hull aboard(World w){
        for(Hull h:all.values())if(h.deck(w.x,w.y,w.z))return h;return null;
    }
    void step(World w,float dt){
        for(Hull h:all.values()){
            float a=h.dx-h.ox,b=h.dz-h.oz;
            if(a==0&&b==0)continue;
            boolean carry=h.deck(w.x,w.y,w.z);
            float f=Math.min(1,dt*(2+Math.min(12,h.thrust(w)))/(float)Math.hypot(a,b));
            float oldX=h.ox,oldZ=h.oz;
            h.ox=f==1?h.dx:h.ox+a*f;h.oz=f==1?h.dz:h.oz+b*f;
            if(carry){
                float nx=w.x+(h.ox-oldX),nz=w.z+(h.oz-oldZ);
                if(!w.collides(nx,w.y,nz)){w.x=nx;w.z=nz;}
            }
            if(h.hit(w.x,w.y,w.z))w.machines.escape(w);
        }
    }
    void write(DataOutputStream out)throws IOException{
        out.writeInt(all.size());
        for(Hull h:all.values()){out.writeInt(h.helm);out.writeUTF(h.encode());}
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
