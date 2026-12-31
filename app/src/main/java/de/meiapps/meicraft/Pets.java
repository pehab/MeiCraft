package de.meiapps.meicraft;

import java.io.*;
import java.util.*;

/** One animal per natural habitat. Only explicit commands are persisted. */
final class Pets {
    static final long GROWTH=36L*60*60*1000;
    static final int FOLLOW=0,WAIT=1,ROAM=2,ZOO=3;
    static final String[] MODES={"Folgen","Warten","Freilaufen","Im Zoo"};
    final Map<Integer,Pet> all=new LinkedHashMap<>();
    // Natural stone at depth 1 in the start sector carries only the journal
    // metadata. Keep it unchanged and skip mechanisms and non-stone cells.
    final BitSet homes=new BitSet();
    long local=1;
    boolean reserved(int x,int y,int z){
        return y==1&&x>=0&&z>=0&&x<96&&z<96&&homes.get(z*96+x);
    }
    void metadata(World w,int x,int y,int z,String value)throws IOException{
        if(y!=1||x>=96||z>=96)return;
        int cell=z*96+x;
        if(!tag(value)){
            if(homes.get(cell)){
                all.values().removeIf(p->p.slot==cell);homes.clear(cell);w.wildlife.cx=-1;
            }
            return;
        }
        Pet p=decode(w,value);
        if(p.id!=(p.mode==ZOO?Zoo.FIRST+cell/Zoo.CELLS:id(x/cellSize(w)*12,z/cellSize(w)*12)))throw new IOException("Ungültiger Tierplatz");
        p.slot=cell;homes.set(cell);install(w,p);
    }
    static long owner(String uid){
        long h=1469598103934665603L;
        for(int i=0;i<uid.length();i++)h=(h^uid.charAt(i))*1099511628211L;
        return h==0?1:h;
    }
    static int cellSize(World w){return w.width>288?3:4;}
    // Existing 24 by 24 habitats and slots 576..639 for the zoo keep their identities.
    static int id(int x,int z){
        int i=x/12,j=z/12;
        return i<24&&j<24?i+24*j:1024+i+32*j;
    }
    static int column(int id){return id>=1024?(id-1024)%32:id%24;}
    static int row(int id){return id>=1024?(id-1024)/32:id/24;}
    static String clean(String s){
        String n=s.trim();
        if(n.isEmpty()||n.length()>16||n.codePoints().anyMatch(c->Character.isISOControl(c)||Character.getType(c)==Character.FORMAT||Character.getType(c)==Character.SURROGATE))
            throw new IllegalArgumentException("Bitte einen Namen mit 1 bis 16 Zeichen wählen");
        return n;
    }
    static final class Pet {
        final int id,kind,mode,x,y,z;
        final long owner;
        final String name;
        final Wildlife.Animal model;
        int slot=-1;
        float px,py,pz,heading,step;
        long last,seen,born;
        boolean legacyAge;
        Pet ageFrom(long time){born=time;return this;}
        Pet copyAge(Pet old){
            if(old!=null){born=old.born;legacyAge=old.legacyAge;}
            return this;
        }
        long duration(){return legacyAge?600000L:GROWTH;}
        long remaining(long now){return born==0?0:Math.max(0,duration()-Math.max(0,now-born));}
        float size(long now){
            long left=remaining(now);
            return left==0?1f:Math.min(.999999f,1f-.55f*left/duration());
        }
        int rangeRevision,lo,hi,dx,dz;
        boolean visible;
        float leaderX,leaderY,leaderZ;
        Pet(int id,int kind,long owner,String name,int mode,int x,int y,int z){
            this.id=id;this.kind=kind;this.owner=owner;this.name=clean(name);this.mode=mode;
            this.x=x;this.y=y;this.z=z;px=x+.5f;py=y+1;pz=z+.5f;
            model=mode==ZOO?new Wildlife.Animal(kind,x,y,z,0,0,0,id):
                new Wildlife.Animal(kind,column(id)*12,0,row(id)*12,0,0,0,id);
            model.pet=this;
        }
        Pet change(long who,String next,int command){
            if(who!=owner)throw new IllegalArgumentException("Das Tier gehört jemand anderem");
            if((command==ZOO)!=(mode==ZOO))throw new IllegalArgumentException("Unpassender Tierbefehl");
            boolean keep=command==mode;
            return new Pet(id,kind,owner,next,command,keep?x:(int)px,keep?y:Math.round(py)-1,keep?z:(int)pz).copyAge(this);
        }
        String encode(){
            try{
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                DataOutputStream d=new DataOutputStream(bytes);
                d.writeByte(21);d.writeShort(id);d.writeByte(kind);d.writeLong(owner);d.writeByte(mode);
                d.writeShort(x);d.writeByte(y);d.writeShort(z);d.writeUTF(name);if(born!=0){d.writeLong(born);if(!legacyAge)d.writeByte(3);}
                return "mech_"+Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
            }catch(IOException impossible){throw new AssertionError(impossible);}
        }
        void leader(float a,float b,float c,long now){
            leaderX=a;leaderY=b;leaderZ=c;seen=now;
        }
        int floor(World w,int a,int b,int c){
            for(int r=0;r<=3;r++)for(int s=0;s<(r==0?1:2);s++){
                int j=b+(s==0?r:-r);
                if(j<1||j>=World.H-1||!w.contains(a,j,c))continue;
                int t=w.get(a,j,c);
                if(t!=0&&t!=15&&t!=Materials.EMBER&&!w.machines.hidden.get(w.idx(a,j,c))&&
                    w.get(a,j+1,c)==0&&w.get(a,j+2,c)==0&&!w.machines.occupied(w,a,j+1,c))return j;
            }
            return -1;
        }
        void pose(World w,long now){
            if(mode==ZOO){Zoo.pose(w,this,now);return;}
            float dt=last==0?0:Math.min(.1f,Math.max(0,now-last)/1000f);last=now;
            float a=x+.5f,c=z+.5f;int b=y;
            boolean follow=mode==FOLLOW&&seen!=0&&Math.abs(now-seen)<2500;
            if(follow){
                double angle=id*2.4;
                a=leaderX+1.55f*(float)Math.sin(angle);c=leaderZ+1.55f*(float)Math.cos(angle);
                b=Math.round(leaderY-2.6f);
            }else if(mode==ROAM){
                double phase=(Math.floorMod(now,30000L)/30000.0)*Math.PI*2+id;
                a+=3*(float)Math.sin(phase*2);c+=3*(float)Math.cos(phase);
            }
            float dx=a-px,dz=c-pz,dist=(float)Math.hypot(dx,dz);
            int ground=floor(w,(int)px,Math.round(py)-1,(int)pz);
            if(ground<0||dist>10||Math.abs(py-b-1)>5){
                for(int r=0;r<25;r++){
                    int u=(int)Math.floor(a)+(r+12)%5-2,v=(int)Math.floor(c)+(r+12)%25/5-2;
                    int j=floor(w,u,b,v);
                    if(j>=0){px=u+.5f;pz=v+.5f;py=j+1;ground=j;break;}
                }
            }else if(dist>.08f){
                heading=(float)Math.atan2(-dx,-dz);
                float rate=Math.min(1,dt*(follow?Math.min(16,3+dist*1.6f):1.6f)/dist);
                for(int i=0;i<3;i++){
                    float nx=px+(i==2?0:dx*rate),nz=pz+(i==1?0:dz*rate);
                    int j=floor(w,(int)Math.floor(nx),ground,(int)Math.floor(nz));
                    if(j<0||Math.abs(j-ground)>1||nx==px&&nz==pz)continue;
                    px=nx;pz=nz;ground=j;step+=dt*12;break;
                }
            }
            if(ground<0){model.py=-100;return;}
            py+=(ground+1-py)*Math.min(1,dt*12);
            boolean wet=w.get((int)px,ground,(int)pz)==10;
            model.px=px;model.pz=pz;model.yaw=heading;model.graze=0;
            model.stride=dist>.08f?(float)Math.sin(step):0;
            model.py=py+(wet?-.15f:kind==Wildlife.HARE?.18f*Math.abs(model.stride):0);
        }
    }
    static boolean tag(String value){return value.startsWith("mech_FQ")||value.startsWith("mech_FR")||value.startsWith("mech_FS")||value.startsWith("mech_FT");}
    static Pet decode(World w,String value)throws IOException{
        try{
            if(value.length()>145||!tag(value))throw new IOException("Haustierdaten");
            DataInputStream d=new DataInputStream(new ByteArrayInputStream(Base64.getUrlDecoder().decode(value.substring(5))));
            if(d.readByte()!=21)throw new IOException("Haustierformat");
            int id=d.readUnsignedShort(),kind=d.readUnsignedByte();long owner=d.readLong();int mode=d.readUnsignedByte();
            int x=d.readUnsignedShort(),y=d.readUnsignedByte(),z=d.readUnsignedShort();
            Pet p=new Pet(id,kind,owner,d.readUTF(),mode,x,y,z);
            if(d.available()==8||d.available()==9){
                p.born=d.readLong();
                p.legacyAge=d.available()==0;
                if(p.legacyAge?kind>Wildlife.DUCK:d.readUnsignedByte()!=3)throw new IOException("Tieralter");
                if(p.born<=0||p.born>9999999999999L||mode!=ZOO||!Zoo.breedable(kind))throw new IOException("Tieralter");
            }
            boolean valid=mode==ZOO?Zoo.validId(id,kind):
                kind<=Wildlife.CAT&&mode<=ROAM&&w.contains(column(id)*12,1,row(id)*12)&&id==id(column(id)*12,row(id)*12);
            if(!valid||owner==0||!w.contains(x,y,z)||y<1||!p.encode().equals(value))throw new IOException("Haustierdaten");
            return p;
        }catch(IllegalArgumentException ex){throw new IOException("Haustierdaten",ex);}
    }
    void install(World w,Pet p){
        Pet old=all.put(p.id,p);
        if(old!=null&&p.mode!=ZOO){
            p.px=old.px;p.py=old.py;p.pz=old.pz;p.heading=old.heading;
        }
        w.wildlife.cx=-1;
    }
    void write(DataOutputStream out)throws IOException{
        out.writeInt(all.size());for(Pet p:all.values())out.writeUTF(p.encode());
    }
    void read(DataInputStream in,World w)throws IOException{
        int count=in.readInt();if(count<0||count>64+Zoo.LIMIT)throw new IOException("Haustierzahl");
        while(count-->0){
            Pet p=decode(w,in.readUTF());if(all.put(p.id,p)!=null)throw new IOException("Doppeltes Haustier");
        }
    }
}
