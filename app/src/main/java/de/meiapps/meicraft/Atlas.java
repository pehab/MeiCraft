package de.meiapps.meicraft;

import java.io.*;
import java.util.*;

final class Atlas {
    static final String[] ICONS={"★","⚑","◆","⌂","⚓","♥"};
    static final int[] COLORS={0xffffcd44,0xfffc6759,0xff68e5ff,0xff9bed6b,0xffe6a1ff,0xffffffff};
    static final String[] ARROWS={"↑","↗","→","↘","↓","↙","←","↖"};
    static String arrow(double dx,double dz,float yaw){
        return ARROWS[(int)Math.round((Math.atan2(dx,-dz)+yaw)*4/Math.PI)&7];
    }
    static final String PREFIX="mech_Map_";
    final Map<Integer,Pin> shared=new LinkedHashMap<>();
    boolean reserved(int x,int y,int z){
        return y==2&&x>=0&&z>=0&&x<96&&z<96&&shared.containsKey(z*96+x);
    }
    void metadata(World w,int x,int y,int z,String tag)throws IOException{
        if(y!=2||x>=96||z>=96)return;
        int cell=z*96+x;
        if(!tag.startsWith(PREFIX)){shared.remove(cell);return;}
        Pin p=Pin.decode(tag,w.width);
        if(p.owner==0)throw new IOException("Fehlender Kartenbesitzer");
        shared.put(cell,p);
    }
    static final class Pin {
        final long owner;
        final int x,z,icon,color;
        final String name;
        Pin(long owner,int x,int z,int icon,int color,String name){
            if(x<0||z<0||x>=384||z>=384||icon<0||icon>=ICONS.length||color<0||color>=COLORS.length)
                throw new IllegalArgumentException("Ungültige Markierung");
            this.owner=owner;this.x=x;this.z=z;this.icon=icon;this.color=color;this.name=Pets.clean(name);
        }
        String encode(){
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(DataOutputStream d=new DataOutputStream(bytes)){
                d.writeLong(owner);d.writeShort(x);d.writeShort(z);d.writeByte(icon);d.writeByte(color);d.writeUTF(name);
            }catch(IOException e){throw new IllegalStateException(e);}
            return PREFIX+Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
        }
        static Pin decode(String data,int width)throws IOException{
            if(!data.startsWith(PREFIX)||data.length()>145)throw new IOException("Kartenformat");
            try(DataInputStream d=new DataInputStream(new ByteArrayInputStream(Base64.getUrlDecoder().decode(data.substring(PREFIX.length()))))){
                Pin p=new Pin(d.readLong(),d.readUnsignedShort(),d.readUnsignedShort(),d.readUnsignedByte(),d.readUnsignedByte(),d.readUTF());
                if(p.x>=width||p.z>=width||!p.encode().equals(data))throw new IOException("Kartenpunkt außerhalb der Welt");
                return p;
            }catch(IllegalArgumentException e){throw new IOException(e);}
        }
    }

    // One snapshot per opening. Unloaded sectors use the same height field as generation.
    static int[] pixels(World w,Set<Integer> ready,long seed,int[] colors){
        if(ready!=null)ready=new HashSet<>(ready);
        int n=w.width,area=n*n;
        // Only retain the top visible voxel per column instead of a second full world.
        byte[] top=new byte[area],levels=new byte[area];
        synchronized(w){
            for(int i=0;i<area;i++){
                if(ready!=null&&!ready.contains((i%n)/96+(i/n)/96*(n/96)))continue;
                for(int h=World.H-1;h>=0;h--){
                    int k=h*area+i;
                    if(w.blocks[k]!=0&&!w.machines.hidden.get(k)){top[i]=w.blocks[k];levels[i]=(byte)h;break;}
                }
            }
        }
        int[] out=new int[area],north=new int[n];
        for(int z=0;z<n;z++)for(int x=0;x<n;x++){
            int i=z*n+x,h=World.H-1,type=0;
            boolean preview=ready!=null&&!ready.contains(x/96+z/96*(n/96));
            if(preview){
                h=OnlineTerrain.height(seed,x,z,w.terrainVersion);
                type=h<World.SEA?10:OnlineTerrain.surface(seed,x,z,h,w.terrainVersion);
                h=Math.max(h,World.SEA);
            }else{h=levels[i];type=top[i]&255;}
            int c=type==0?0xff234957:colors[type];
            int shade=(preview?190:236)+(z==0?0:Math.max(-46,Math.min(18,(h-north[x])*15)));
            north[x]=h;
            out[i]=0xff000000|(((c>>16)&255)*shade/255<<16)|(((c>>8)&255)*shade/255<<8)|(c&255)*shade/255;
        }
        return out;
    }
}
