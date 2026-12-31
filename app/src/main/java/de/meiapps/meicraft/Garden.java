package de.meiapps.meicraft;

import java.io.*;
import java.util.*;

/** One planting per supporting voxel. Only planting, harvest and removal are journal events. */
final class Garden {
    static String timeLeft(long ms){
        long minutes=(ms+59999)/60000;
        return minutes<60?minutes+" Min.":minutes/60+" Std. "+minutes%60+" Min.";
    }
    static final int TREE=4,FLOWER=7,BUSH=8,LILY=9,HIVE=10,WOOD=11;
    static final String[] NAMES={"Weizen","Karotten","Kürbis","Erdbeeren","Apfelbaum","Birnbaum","Kirschbaum","Blumen","Strauch","Seerose","Bienenstock","Apfelholz","Birnenholz","Kirschholz"};
    static final String[] GOODS={"Weizen","Karotten","Kürbisse","Erdbeeren","Äpfel","Birnen","Kirschen","","","","Honig","","",""};
    static final int[] COLOR={0xffd24b,0xff842e,0xe97523,0xee3156,0xe54132,0xcde446,0xab2044,0xff88ba,0x459845,0xffe6f4,0xffb335,0xb48353,0xe1b979,0x9c4940};
    static final String PREFIX="mech_Grow_";
    static final class Plot {
        final int x,y,z,kind,soil,basket;
        final long start;
        final boolean legacy;
        Plot(int x,int y,int z,int kind,int soil,long start,int basket){
            this(x,y,z,kind,soil,start,basket,false);
        }
        Plot(int x,int y,int z,int kind,int soil,long start,int basket,boolean legacy){
            this.legacy=legacy;
            this.x=x;this.y=y;this.z=z;this.kind=kind;this.soil=soil;this.start=start;this.basket=basket;
        }
        boolean tree(){return kind>=TREE&&kind<FLOWER;}
        boolean valid(World w){
            if(w.get(x,y,z)!=soil||w.ships.hidden.get(w.idx(x,y,z))||w.machines.hidden.get(w.idx(x,y,z)))return false;
            if(kind>=WOOD)return true;
            int height=tree()?3:1;
            if(y+height>=World.H)return false;
            for(int j=1;j<=height;j++)if(w.get(x,y+j,z)!=0||w.machines.occupied(w,x,y+j,z))return false;
            return true;
        }
        boolean wet(World w){
            for(int i=-2;i<=2;i++)for(int j=-2;j<=2;j++)
                if(w.get(x+i,y,z+j)==10||w.get(x+i,y-1,z+j)==10)return true;
            return false;
        }
        // A 2.x planting finishes on its original schedule. Harvest starts a new cycle.
        long dryDuration(){return (tree()?2:1)*(legacy?90000L:7200000L);}
        long remaining(World w,long now){
            return Math.max(0,dryDuration()/(wet(w)?2:1)-Math.max(0,now-start));
        }
        int stage(World w,long now){
            if(kind>=FLOWER&&kind!=HIVE)return 3;
            long age=Math.max(0,now-start);
            if(kind==HIVE)return w.garden.flowers(w,this)?(int)Math.min(3,age/30000):0;
            long dry=dryDuration();
            if(age>=dry)return 3;
            return (int)Math.min(3,age*3/(wet(w)?dry/2:dry));
        }
        Plot harvest(World w,long now){
            if(GOODS[kind].isEmpty()||!valid(w)||stage(w,now)<3)throw new IllegalArgumentException("Noch nicht reif");
            return new Plot(x,y,z,kind,soil,now,Math.min(9999,basket+1));
        }
        String encode(){
            return PREFIX+kind+"_"+soil+"_"+start+"_"+basket+(kind<FLOWER&&!legacy?"_3":"");
        }
    }
    final Map<Integer,Plot> plots=new LinkedHashMap<>();
    static boolean accepts(int k,int soil){
        if(k<0||k>=NAMES.length)return false;
        if(k>=WOOD)return soil==5||soil==9;
        if(k==LILY)return soil==10;
        return soil==1||soil==2||k==HIVE&&(soil==5||soil==9);
    }
    static String tip(int k){
        if(k>=WOOD)return "Schau auf Holz oder Bretter, um die Holzart zu wechseln.";
        if(k==HIVE)return "Stelle den Stock höchstens fünf Blöcke von Blumen entfernt auf.";
        if(k==LILY)return "Schau auf die Wasseroberfläche.";
        if(k>=FLOWER)return "Pflanze auf Gras oder Erde.";
        return "Pflanze auf Gras oder Erde. Mit Wasser in bis zu zwei Blöcken Abstand dauert es "+
            (k<TREE?"eine Stunde, ohne Wasser zwei.":"zwei Stunden, ohne Wasser vier.");
    }
    boolean flowers(World w,Plot p){
        for(Plot q:plots.values())if(q.kind==FLOWER&&Math.abs(q.x-p.x)<=5&&Math.abs(q.z-p.z)<=5&&Math.abs(q.y-p.y)<=2&&q.valid(w))return true;
        return false;
    }
    Plot plant(World w,int x,int y,int z,int k,long now){
        Plot p=new Plot(x,y,z,k,w.get(x,y,z),now,0);
        if(y<1||!accepts(k,p.soil))throw new IllegalArgumentException(tip(k));
        if(!p.valid(w))throw new IllegalArgumentException("Oben muss Platz frei sein.");
        if(plots.containsKey(w.idx(x,y,z)))throw new IllegalArgumentException("Schon bepflanzt");
        if(plots.size()>=512)throw new IllegalArgumentException("Der Garten ist voll.");
        return p;
    }
    void metadata(World w,int x,int y,int z,int soil,String tag)throws IOException{
        int key=w.idx(x,y,z);
        if(!tag.startsWith(PREFIX)){if(!plots.isEmpty())plots.remove(key);return;}
        try{
            String[] v=tag.substring(PREFIX.length()).split("_");
            int k=Integer.parseInt(v[0]);
            Plot p=new Plot(x,y,z,k,soil,Long.parseLong(v[2]),Integer.parseInt(v[3]),v.length==4);
            if(!w.contains(x,y,z)||y<1||!accepts(k,soil)||p.start<0||p.start>9999999999999L||p.basket<0||p.basket>9999||!tag.equals(p.encode()))throw new IOException("Gartendaten");
            plots.put(key,p);
        }catch(RuntimeException e){throw new IOException("Gartendaten",e);}
    }
    void write(World w,DataOutputStream out)throws IOException{
        out.writeInt(plots.size());
        for(Plot p:plots.values()){out.writeInt(w.idx(p.x,p.y,p.z));out.writeUTF(p.encode());}
    }
    void read(World w,DataInputStream in)throws IOException{
        int n=in.readInt();if(n<0||n>512)throw new IOException("Beetanzahl");
        for(int i=0;i<n;i++){
            int b=in.readInt();if(b<0||b>=w.blocks.length||plots.containsKey(b))throw new IOException("Beetposition");
            metadata(w,b%w.width,b/w.width/w.depth,b/w.width%w.depth,w.blocks[b]&255,in.readUTF());
            if(!plots.containsKey(b))throw new IOException("Beet fehlt");
        }
    }
}
