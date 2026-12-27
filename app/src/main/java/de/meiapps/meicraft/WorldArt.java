package de.meiapps.meicraft;

import java.io.*;
import java.util.*;

/** Two non-solid block mechanisms. Anchor is the address stone or the painted block. */
final class WorldArt {
    static final long DAY=86400000L;
    static final int[] COLORS={0xffffffff,0xffffda47,0xffff902c,0xffff4242,0xffff81be,0xffe64aff,0xffae80ff,0xff697aff,
        0xff2e9aff,0xff50efff,0xff25d9b8,0xff4cdc58,0xffbdff57,0xffbf865b,0xffa7b2c4,0xff393e50};
    static final int[][] NORMAL={{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
    static final class Mark {
        final int x,y,z,type,face,color;
        final long time,owner;
        final String name;
        Mark(int x,int y,int z,int type,int face,long time,long owner,String name,int color){
            this.x=x;this.y=y;this.z=z;this.type=type;this.face=face;this.time=time;this.owner=owner;this.name=name;this.color=color;
        }
        boolean gate(){return face<0;}
        boolean alongX(){return face==-1;}
        boolean onRing(int a,int b,int c){
            int i=alongX()?a-x:c-z,j=y-b;
            return (alongX()?c==z:a==x)&&j>=0&&j<=4&&Math.abs(i)<=2&&
                (Math.abs(i)==2||j==0||j==4);
        }
        Mark bound(long stamp){return new Mark(x,y,z,type,face,time,stamp,name,color);}
        boolean valid(World w){
            if(w.get(x,y,z)!=type)return false;
            if(!gate())return true;
            for(int i=-2;i<=2;i++)for(int j=0;j<=4;j++){
                if(i==0&&j==0)continue;
                int expected=Math.abs(i)==2||j==0||j==4?Materials.COAL:0;
                if(w.get(x+(alongX()?i:0),y-j,z+(alongX()?0:i))!=expected)return false;
            }
            return true;
        }
        String encode()throws IOException{
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(DataOutputStream out=new DataOutputStream(bytes)){
                out.writeByte(gate()?5:6);out.writeByte(face);out.writeLong(time);out.writeLong(owner);out.writeByte(color);out.writeUTF(name);
            }
            return "mech_"+Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
        }
    }
    final Map<Integer,Mark> marks=new HashMap<>();
    final List<Mark> gates=new ArrayList<>();
    final Map<Mark,Mark> pairs=new HashMap<>();
    int checked=-1;
    boolean dirty=true,locked;
    long expiry=Long.MAX_VALUE;
    // Marker versions 5 and 6 use the same bounded journal field as switches (1–4).
    static boolean special(String tag){return tag.startsWith("mech_Bg")||tag.startsWith("mech_Bf");}
    void update(World w,int x,int y,int z,int type,String tag)throws IOException{
        int k=w.idx(x,y,z);
        if(marks.remove(k)!=null)dirty=true;
        if(!special(tag))return;
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(Base64.getUrlDecoder().decode(tag.substring(5))))){
            int version=in.readUnsignedByte(),face=in.readByte();
            long time=in.readLong(),owner=in.readLong();int color=in.readUnsignedByte();
            Mark m=new Mark(x,y,z,type,face,time,owner,in.readUTF(),color);
            if(!w.contains(x,y,z)||type<=0||type>=World.NAMES.length||Nature.liquid(type)||m.color>=16||m.time<0||m.time>Long.MAX_VALUE-DAY||
                (version==5?(face!=-1&&face!=-2)||type==Materials.COAL||!m.name.isEmpty():version!=6||face<0||face>=6||!OnlineWorld.playerName(m.name).equals(m.name))||in.read()!=-1)throw new IOException("Ungültige Blockmarkierung");
            put(w,m);
        }catch(IllegalArgumentException ex){throw new IOException("Ungültige Blockmarkierung",ex);}
    }
    void put(World w,Mark m){marks.put(w.idx(m.x,m.y,m.z),m);dirty=true;if(!w.online)w.revision++;}
    Mark frame(World w,int x,int y,int z,long now){
        for(int axis=-1;axis>=-2;axis--)for(int i=-1;i<=1;i++)for(int j=1;j<=3;j++){
            int a=x+(axis==-1?i:0),b=y+j,c=z+(axis==-2?i:0);
            if(!w.solid(a,b,c)||w.get(a,b,c)==Materials.COAL)continue;
            Mark m=new Mark(a,b,c,w.get(a,b,c),axis,now,0,"",0);
            if(m.valid(w))return m;
        }
        return null;
    }
    boolean reserved(int x,int y,int z){
        for(Mark gate:gates)if(gate.onRing(x,y,z))return true;
        return false;
    }
    void changed(World w,int x,int y,int z){
        if(marks.isEmpty())return;
        if(marks.remove(w.idx(x,y,z))!=null)dirty=true;
        if(marks.values().removeIf(m->m.gate()&&Math.abs(x-m.x)<=2&&Math.abs(z-m.z)<=2&&y<=m.y&&y>=m.y-4&&!m.valid(w)))dirty=true;
    }
    void refresh(World w,long now){
        if(!dirty&&now<expiry&&(checked==w.revision||marks.isEmpty()||!w.online))return;
        checked=w.revision;dirty=false;expiry=Long.MAX_VALUE;
        gates.clear();pairs.clear();
        Iterator<Mark> it=marks.values().iterator();
        while(it.hasNext()){
            Mark m=it.next();
            if(!m.gate()&&now>=m.time+DAY){it.remove();continue;}
            if(m.gate()){if(m.valid(w))gates.add(m);}
            else expiry=Math.min(expiry,m.time+DAY);
        }
        gates.sort(Comparator.comparingLong((Mark m)->m.time).thenComparingInt(m->w.idx(m.x,m.y,m.z)));
        Mark[] first=new Mark[World.NAMES.length];
        for(Mark m:gates){
            Mark a=first[m.type];
            if(a==null)first[m.type]=m;
            else if(!pairs.containsKey(a)){pairs.put(a,m);pairs.put(m,a);}
        }
    }
    // Eye height is 1.6. A landing needs solid ground and two empty cells.
    int travel(World w){
        for(Mark a:gates){
            float dx=w.x-a.x-.5f,dz=w.z-a.z-.5f;
            if(Math.abs(a.alongX()?dz:dx)>.39f||Math.abs(a.alongX()?dx:dz)>1.5f||w.y<a.y-3||w.y>=a.y)continue;
            if(locked)return 0;
            Mark b=pairs.get(a);if(b==null)return 0;
            locked=true;
            int sign=(a.alongX()?dz:dx)>0?-1:1;
            for(int side:new int[]{sign,-sign})for(int offset:new int[]{0,-1,1})for(int down=0;down<=1;down++){
                int x=b.x+(b.alongX()?offset:side),z=b.z+(b.alongX()?side:offset),y=b.y-3-down;
                if(!w.solid(x,y-1,z)||Materials.burning(w,x,y-1,z)||w.get(x,y,z)!=0||w.get(x,y+1,z)!=0||w.collides(x+.5f,y+1.61f,z+.5f))continue;
                w.x=x+.5f;w.y=y+1.61f;w.z=z+.5f;w.pitch=0;
                w.yaw=(float)(b.alongX()?(side>0?Math.PI:0):-side*Math.PI/2);
                return b.type;
            }
            return -1;
        }
        locked=false;return 0;
    }
    void write(DataOutputStream out,World w)throws IOException{
        refresh(w,System.currentTimeMillis());out.writeInt(marks.size());
        for(Mark m:marks.values()){out.writeInt(w.idx(m.x,m.y,m.z));out.writeUTF(m.encode());}
    }
    void read(DataInputStream in,World w)throws IOException{
        int count=in.readInt();if(count<0||count>w.blocks.length)throw new IOException("Ungültige Anzahl");
        for(int i=0;i<count;i++){
            int k=in.readInt();if(k<0||k>=w.blocks.length)throw new IOException("Ungültige Position");
            update(w,k%w.width,k/w.width/w.depth,k/w.width%w.depth,w.blocks[k],in.readUTF());
        }
        refresh(w,System.currentTimeMillis());
    }
}
