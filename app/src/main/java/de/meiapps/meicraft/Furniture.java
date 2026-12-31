package de.meiapps.meicraft;

import java.io.*;
import java.util.*;

/** One fixture anchored to a floor cell, in the same local coordinates as a hull. */
final class Furniture {
    static final int BED=0,CHAIR=1,SOFA=2,TABLE=3,CUPBOARD=4,SHELF=5,DOOR=6,WINDOW=7,LAMP=8,RUG=9,CURTAIN=10,CHEST=11,TROPHY=12,PLAY=13;
    static final String[] NAMES={"Bett","Stuhl","Sofa","Tisch","Schrank","Regal","Tür","Fenster","Lampe","Teppich","Vorhang","Truhe","Schatzsockel","Spielgerät"};
    static final String[] FINISH={"Apfelholz","Birnenholz","Kirschholz","Rot","Blau","Grün","Violett","Weiß"};
    static final int[] COLORS={0xb48353,0xe1b979,0x9c4940,0xd54748,0x378ace,0x57b264,0x9860ca,0xfff0ce};
    static final String PREFIX="mech_Room_";
    final Map<Integer,Item> all=new LinkedHashMap<>();
    final Set<Integer> barriers=new HashSet<>();
    int seat=-1;
    long wakeUntil;
    static final class Item {
        final int x,y,z,base,kind,finish,turn;
        final boolean on;
        final long dawn;
        final int[] stock;
        Item(int x,int y,int z,int base,int kind,int finish,int turn,boolean on,long dawn,int[] stock){
            this.x=x;this.y=y;this.z=z;this.base=base;this.kind=kind;this.finish=finish;this.turn=turn;this.on=on;this.dawn=dawn;this.stock=stock;
        }
        Item style(int f,int t,boolean active,long morning){return new Item(x,y,z,base,kind,f,t,active,morning,stock);}
        int height(){return kind==PLAY?2:kind==DOOR||kind==CUPBOARD||kind==CURTAIN||kind==SHELF?2:1;}
        boolean seat(){return kind==CHAIR||kind==SOFA;}
        boolean barrier(){return (kind==DOOR||kind==WINDOW)&&!on;}
        int total(){int n=0;if(stock!=null)for(int count:stock)n+=count;return n;}
        Ships.Hull hull(World w){
            if(w.ships.all.isEmpty())return null;
            int key=Ships.key(x,y,z);
            for(Ships.Hull h:w.ships.all.values())if(h.parts.contains(key))return h;
            return null;
        }
        float py(Ships.Hull h){return y+(h==null?0:h.offset(px(h),pz(h)));}
        float px(Ships.Hull h){return h==null?x+.5f:h.px(Ships.key(x,y,z));}
        float pz(Ships.Hull h){return h==null?z+.5f:h.pz(Ships.key(x,y,z));}
        float angle(Ships.Hull h){return turn*1.57079633f+(h==null?0:h.yaw);}
        boolean clear(World w){
            if(y+height()>=World.H||w.get(x,y,z)!=base)return false;
            for(int j=1;j<=height();j++)if(w.get(x,y+j,z)!=0)return false;
            return true;
        }
        Item transfer(Story inventory,int block,int amount){
            require(kind==CHEST&&block>0&&block<stock.length&&!Nature.liquid(block)&&
                (amount==1||amount==-1||amount==10||amount==-10),"Nur feste Blöcke einlagern");
            require(stock[block]+amount>=0&&stock[block]+amount<=999,"Menge in der Truhe prüfen");
            require(inventory.inventory[block]>=amount&&inventory.inventory[block]-amount<=1000000,"Vorrat prüfen");
            int[] next=stock.clone();next[block]+=amount;
            inventory.inventory[block]-=amount;
            return new Item(x,y,z,base,kind,finish,turn,on,dawn,next);
        }
        String encode(){
            try{
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                DataOutputStream d=new DataOutputStream(bytes);
                d.writeByte(base);d.writeByte(kind);d.writeByte(finish);d.writeByte(turn);d.writeBoolean(on);d.writeLong(dawn);
                if(kind==CHEST)for(int i=1;i<stock.length;i++)d.writeShort(stock[i]);
                return PREFIX+Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
            }catch(IOException impossible){throw new AssertionError(impossible);}
        }
    }
    static void require(boolean ok,String msg){if(!ok)throw new IllegalArgumentException(msg);}
    Item make(World w,int x,int y,int z,int kind,int finish,int turn){
        require(kind!=TROPHY||finish>=0&&finish<Adventure.PRIZES.length,"Schatz auswählen");
        int id=w.idx(x,y,z);
        require(y>0&&w.solid(x,y,z)&&w.get(x,y,z)!=Materials.EMBER&&w.get(x,y,z)!=16,"Auf einen festen Boden schauen");
        require(all.size()<512&&!all.containsKey(id)&&!w.garden.plots.containsKey(id)&&!w.art.marks.containsKey(id)&&
            w.mechanics.at(w,x,y,z)==null&&w.tracks.get(w,x,y,z)==null&&!w.machines.controls.get(id)&&!w.machines.reserved.get(id)&&
            !w.pets.reserved(x,y,z)&&!w.atlas.reserved(x,y,z),"Dieser Boden ist schon belegt.");
        Item p=new Item(x,y,z,w.get(x,y,z),kind,finish,turn,kind==LAMP,0,kind==CHEST?new int[World.NAMES.length]:null);
        require(p.clear(w),"Über dem Boden fehlt Platz.");
        Ships.Hull h=p.hull(w);
        require(h==null||h.helm!=Ships.key(x,y,z),"Steuerblock frei lassen");
        return p;
    }
    void install(World w,int key,Item item){
        Item prev=item==null?all.remove(key):all.put(key,item);
        w.play.changed(prev,item);
        if(prev!=null&&prev.barrier())barriers.remove(key);
        if(item!=null&&item.barrier())barriers.add(key);
        if(item!=null&&item.kind==BED)wakeUntil=Math.max(wakeUntil,item.dawn);
        if(key==seat&&(item==null||!item.seat()))seat=-1;
    }
    void validate(World w,Item old,Item next){
        Item p=old==null?next:old;
        require(all.get(w.idx(p.x,p.y,p.z))==old&&w.get(p.x,p.y,p.z)==p.base,"Bitte Wohnen erneut öffnen.");
        if(next==null){require(old.total()==0,"Zuerst die Truhe leeren.");return;}
        require(next.clear(w),"Bitte den Platz darüber frei machen.");
        if(next.kind==PLAY)require(next.hull(w)==null,"Baue Spielgeräte auf festem Boden.");
        if(next.kind==BED&&next.on&&w.village!=null){
            require(Village.sheltered(w,next),"Über dem Bett müssen zwei Blöcke frei sein. Baue darüber ein Dach.");
            for(Item b:all.values())require(b==old||b.kind!=BED||!b.on||b.finish!=next.finish,"Dieser Bewohner hat schon ein Bett. Lass ihn dort zuerst ausziehen.");
        }
        if(next.barrier()){
            Ships.Hull h=p.hull(w);
            require(Math.abs(w.x-p.px(h))>.8f||Math.abs(w.z-p.pz(h))>.8f||w.y-1.6f>=p.py(h)+1+p.height()||
                w.y+.15f<=p.py(h)+1,"Geh erst einen Schritt zur Seite.");
        }
    }
    boolean reserved(World w,int x,int y,int z){
        if(all.isEmpty()||!w.contains(x,y,z))return false;
        for(int j=0;j<=2&&y>j;j++){
            Item p=all.get(w.idx(x,y-j,z));
            if(p!=null&&j<=p.height()&&(j==0||p.hull(w)==null))return true;
        }
        return false;
    }
    boolean blocked(World w,float x,float y,float z){
        if(barriers.isEmpty())return false;
        for(int key:barriers){
            Item p=all.get(key);
            Ships.Hull h=p.hull(w);
            if(y-1.6f>=p.py(h)+1+p.height()||y+.15f<=p.py(h)+1)continue;
            float a=h==null?x:h.localX(x,z),b=h==null?z:h.localZ(x,z);
            if(Math.abs(a-p.x-.5f)<((p.turn&1)==0?.78f:.36f)&&Math.abs(b-p.z-.5f)<((p.turn&1)==0?.36f:.78f))return true;
        }
        return false;
    }
    boolean sit(World w,boolean moving){
        if(seat<0)return false;
        Item p=all.get(seat);
        if(!moving&&p!=null&&p.seat()&&p.clear(w)){
            Ships.Hull h=p.hull(w);
            float x=p.px(h),z=p.pz(h);
            if(!w.collides(x,p.py(h)+2.61f,z)&&Math.abs(w.x-x)<7&&Math.abs(w.z-z)<7){
                w.x=x;w.z=z;w.y=p.py(h)+2.61f;return true;
            }
        }
        seat=-1;return false;
    }
    // Trace in the visible world, then return the supporting voxel in storage coordinates.
    int[] target(World w){
        double dx=-Math.sin(w.yaw)*Math.cos(w.pitch),dy=Math.sin(w.pitch),dz=-Math.cos(w.yaw)*Math.cos(w.pitch);
        for(int i=0;i<=120;i++){
            float a=(float)(w.x+i*.05*dx),c=(float)(w.z+i*.05*dz);
            int b=(int)Math.floor(w.y+i*.05*dy);
            for(Ships.Hull h:w.ships.all.values()){
                int x=(int)Math.floor(h.localX(a,c)),z=(int)Math.floor(h.localZ(a,c));
                int[] hit=trace(w,x,(int)Math.floor(w.y+i*.05*dy-h.offset(a,c)),z,h);if(hit!=null)return hit;
            }
            int[] hit=trace(w,(int)Math.floor(a),b,(int)Math.floor(c),null);if(hit!=null)return hit;
        }
        return null;
    }
    int[] trace(World w,int x,int y,int z,Ships.Hull h){
        if(!w.contains(x,y,z))return null;
        for(int j=1;j<=2&&y>j;j++){
            Item p=all.get(w.idx(x,y-j,z));
            if(p!=null&&p.height()>=j&&p.hull(w)==h&&p.clear(w))return new int[]{x,y-j,z};
        }
        if(h!=null)return h.parts.contains(Ships.key(x,y,z))?new int[]{x,y,z}:null;
        return w.solid(x,y,z)&&!w.ships.hidden.get(w.idx(x,y,z))?new int[]{x,y,z}:null;
    }
    void metadata(World w,int x,int y,int z,int base,String tag)throws IOException{
        int key=w.idx(x,y,z);
        if(!tag.startsWith(PREFIX)){if(!all.isEmpty())install(w,key,null);return;}
        try{
            DataInputStream d=new DataInputStream(new ByteArrayInputStream(Base64.getUrlDecoder().decode(tag.substring(PREFIX.length()))));
            int b=d.readUnsignedByte(),kind=d.readUnsignedByte(),f=d.readUnsignedByte(),t=d.readUnsignedByte();
            boolean on=d.readBoolean();long until=d.readLong();
            require(w.contains(x,y,z)&&y>0&&base==b&&b>0&&b<World.NAMES.length&&!Nature.liquid(b)&&kind<NAMES.length&&(kind!=TROPHY||f<Adventure.PRIZES.length)&&f<COLORS.length&&t<4&&
                until>=0&&until<10000000000000L&&(kind==BED||until==0),"Möbeldaten");
            int[] stock=null;
            if(kind==CHEST){
                stock=new int[World.NAMES.length];
                for(int i=1;i<stock.length;i++){
                    stock[i]=d.readUnsignedShort();
                    require(stock[i]<=999&&(!Nature.liquid(i)||stock[i]==0),"Truhendaten");
                }
            }
            Item p=new Item(x,y,z,b,kind,f,t,on,until,stock);
            require(y+p.height()<World.H&&tag.equals(p.encode()),"Möbelposition");
            install(w,key,p);
        }catch(IllegalArgumentException ex){throw new IOException("Möbeldaten",ex);}
    }
    void write(World w,DataOutputStream out)throws IOException{
        out.writeInt(all.size());
        for(Item p:all.values()){out.writeInt(w.idx(p.x,p.y,p.z));out.writeUTF(p.encode());}
    }
    void read(World w,DataInputStream in)throws IOException{
        int count=in.readInt();if(count<0||count>512)throw new IOException("Möbelanzahl");
        for(int i=0;i<count;i++){
            int b=in.readInt();if(b<0||b>=w.blocks.length||all.containsKey(b))throw new IOException("Möbelposition");
            metadata(w,b%w.width,b/w.width/w.depth,b/w.width%w.depth,w.blocks[b]&255,in.readUTF());
            if(!all.containsKey(b))throw new IOException("Möbel fehlen");
        }
    }
}
