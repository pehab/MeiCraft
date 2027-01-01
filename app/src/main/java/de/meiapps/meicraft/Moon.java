package de.meiapps.meicraft;

import java.io.*;
import java.util.zip.CRC32;

/** A paired local save has two normal, independently validated world payloads. */
final class Moon {
    static final int TERRAIN=15, MAGIC=0x4d45494d, GROUND=17;
    static final long SALT=0x4d4f4f4e335fff29L;
    static final float GRAVITY=3.35f;
    static String label(World w,int type){
        if(w.moon){
            if(type==Materials.POLISHED)return "Mondstein · polierter Basalt";
            if(type==Materials.CRYSTAL)return "Mondkristall";
        }
        return World.NAMES[type];
    }
    static int hash(long seed,int x,int z){
        long n=seed+x*0x632be59bd9b4e019L+z*0x9e3779b97f4a7c15L;
        n=(n^(n>>>30))*0xbf58476d1ce4e5b9L;
        n=(n^(n>>>27))*0x94d049bb133111ebL;
        return (int)(n^(n>>>31))&Integer.MAX_VALUE;
    }
    static int height(long seed,int x,int z){
        double pad=Math.hypot(x-48,z-48);
        if(pad<=11)return GROUND;
        double h=2.2*Math.sin(x*.113+seed%17)+1.4*Math.cos(z*.17)+Math.sin((x+z)*.27);
        int sx=Math.floorDiv(x,26),sz=Math.floorDiv(z,26);
        for(int i=sx-1;i<=sx+1;i++)for(int j=sz-1;j<=sz+1;j++){
            int v=hash(seed,i,j);
            double distance=Math.hypot(x-(26*i+6+v%14),z-(26*j+6+(v/14)%14));
            int radius=5+(v/196)%7;
            double r=distance/radius;
            if(r<1)h-=(1-r*r)*radius*.56;
            if(Math.abs(distance-radius)<2)h+=1.8*(1-Math.abs(distance-radius)*.5);
        }
        return Math.max(6,GROUND+(int)Math.round(h*Math.min(1,(pad-11)/9)));
    }
    static World tile(long seed,int ox,int oz){
        World w=World.emptyOnlineTile(seed);w.moon=true;w.terrainVersion=2;
        for(int x=0;x<World.W;x++)for(int z=0;z<World.D;z++){
            int a=x+ox,c=z+oz,top=height(seed,a,c);
            for(int y=0;y<=top;y++){
                int v=hash(seed+y*371L,a,c)%1000;
                int type=y==0?3:y==top?(v<120?Materials.BASALT:Materials.POLISHED):
                    v<18?Materials.CRYSTAL:v<38?13:v<61?Materials.COAL_ORE:v<70?Materials.EMBER:Materials.BASALT;
                if(y==top&&Math.abs(a-48)<=4&&Math.abs(c-48)<=4)
                    type=Math.max(Math.abs(a-48),Math.abs(c-48))==4?11:7;
                w.blocks[w.idx(x,y,z)]=(byte)type;
            }
            // Return rocket and a two-wheel rover, ready to register or rebuild.
            int dx=a-48,dz=c-48;
            if(Math.abs(dx)<=1&&Math.abs(dz)<=1){
                if(dx!=0&&dz!=0)w.set(x,18,z,Materials.COAL);
                w.set(x,19,z,dx==0&&dz==1?Materials.EMBER:9);
                if(dx==0&&dz==1){w.set(x,20,z,8);w.set(x,21,z,8);w.set(x,22,z,14);}
            }
            if(dx==6&&Math.abs(dz)<=1){
                if(dz!=0)w.set(x,18,z,Materials.COAL);
                w.set(x,19,z,dz==1?Materials.EMBER:9);
            }
            if(dx==-6&&Math.abs(dz)<=1)w.set(x,18,z,Materials.COAL);
        }
        w.x=48.5f;w.z=48.5f;w.y=height(seed,ox+48,oz+48)+2.61f+(ox==0&&oz==0?2:0);
        w.forge.initialize(w);
        return w;
    }
    static World cross(World from)throws IOException{
        if(from.online||from.moon&&from.partner==null)throw new IOException("Keine Verbindung zur Heimatwelt");
        byte[] source=from.singleSave();
        World.decode(source);
        World to;
        if(from.partner==null){
            to=tile(from.seed^SALT,0,0);to.online=false;to.story=from.story;
            to.progress.onlineTools=false;to.flying=false;to.nature.cavesAdded=true;
            to.survival.enemiesEnabled=false;
        }else to=World.singleLoad(from.partner,true);
        to.partner=source;to.moon=!from.moon;
        OnlineInventory.apply(to.progress,from.progress);
        return to;
    }
    static byte[] pack(World active,byte[] current)throws IOException{
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(data)){
            out.writeInt(MAGIC);out.writeByte(1);out.writeBoolean(active.moon);
            out.writeInt(current.length);out.write(current);out.write(active.partner);
            CRC32 crc=new CRC32();crc.update(data.toByteArray());out.writeInt((int)crc.getValue());
        }
        return data.toByteArray();
    }
    static World unpack(byte[] data,boolean local)throws IOException{
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(data));
        if(in.readInt()!=MAGIC||in.readUnsignedByte()!=1)throw new IOException("Unbekannte Mondreise");
        CRC32 crc=new CRC32();crc.update(data,0,data.length-4);
        boolean moon=in.readBoolean();int n=in.readInt();
        if(n<=0||n>=in.available()-4)throw new IOException("Unvollständige Mondreise");
        byte[] current=new byte[n],other=new byte[in.available()-n-4];
        in.readFully(current);in.readFully(other);
        if(in.readInt()!=(int)crc.getValue())throw new IOException("Mondreise beschädigt");
        World w=World.singleLoad(current,local),partner=World.singleLoad(other,local);
        if(w.story!=partner.story||(w.seed^SALT)!=partner.seed)throw new IOException("Die Welten gehören nicht zusammen");
        w.partner=other;w.moon=moon;
        return w;
    }
}
