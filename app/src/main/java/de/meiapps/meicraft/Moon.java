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
    // Keep the 4.0 baseline unchanged. A site is chosen from the seed only,
    // never relocated when players build over it or mine its contents.
    static final String[] FINDS={"Kristallgrotte","Vergessene Sonde","Sternenschmiede","Eislinse"};
    static final int[][] RELICS={{20,20,20,22},{14,11,14,22},{21,14,21,18},{22,12,22,22}};
    static final class Site {
        final int kind,x,z,floor,dx,dz;
        Site(int kind,int x,int z,int floor,int dx,int dz){
            this.kind=kind;this.x=x;this.z=z;this.floor=floor;this.dx=dx;this.dz=dz;
        }
        int a(int d,int side){return x+d*dx-side*dz;}
        int c(int d,int side){return z+d*dz+side*dx;}
        boolean inside(World w){
            int i=(int)Math.floor(w.x)-x,j=(int)Math.floor(w.z)-z;
            int d=i*dx+j*dz,s=j*dx-i*dz;
            return d>=3&&d<=4&&s>=0&&s<=1&&w.y>=floor+2.5f&&w.y<floor+4
                &&w.get(a(3,0),floor+1,c(3,0))==0&&w.get(a(4,1),floor+2,c(4,1))==0;
        }
        void add(java.util.List<ResourceRetrofit.Cell> cells,int d,int side,int h,int type){
            cells.add(new ResourceRetrofit.Cell(a(d,side),floor+h,c(d,side),type));
        }
        java.util.List<ResourceRetrofit.Cell> plan(World base,ResourceRetrofit.Space current,boolean local){
            // Include the entrance, roof, floor and a buffer around the chamber.
            for(int d=-2;d<=7;d++)for(int s=-3;s<=4;s++){
                int i=a(d,s),j=c(d,s);
                for(int y=1;y<World.H;y++){
                    if(current.get(i,y,j)!=base.get(i,y,j)||current.touched(i,y,j)
                        ||y>=floor&&y<=floor+4&&current.occupied(i,y,j))return java.util.Collections.emptyList();
                }
            }
            java.util.List<ResourceRetrofit.Cell> cells=new java.util.ArrayList<>();
            for(int d=1;d<=4;d++)for(int s=0;s<=(d>=3?1:0);s++)
                for(int h=1;h<=2;h++)add(cells,d,s,h,0);
            // Turn right to see the inlay. The mouth reveals only bare rock.
            for(int i=0;i<4;i++)add(cells,3+i%2,2,1+i/2,RELICS[kind][i]);
            // Online the entire cut and its treasure must fit one 16-cell transaction.
            if(local){
                for(int d=3;d<=5;d++)for(int s=-1;s<=1;s++){
                    if(s<0||d==5)for(int h=1;h<=2;h++)add(cells,d,s,h,0);
                    if(base.get(a(d,s),floor+4,c(d,s))!=0)add(cells,d,s,3,0);
                }
                add(cells,5,-1,0,11);
                add(cells,6,0,1,RELICS[kind][0]);
                add(cells,6,0,2,RELICS[kind][1]);
            }
            return cells;
        }
    }
    static Site[] sites(long seed){
        Site[] found=new Site[FINDS.length];
        int[] step={1,0,-1,0};
        for(int q=0;q<8;q++){
            // A flat quadrant gets a second chance elsewhere on this same moon.
            if(q>=4&&found[(q+hash(seed,93,27))&3]!=null)continue;
            int kind=(q+hash(seed,93,27))&3,best=-1;
            // Seek a rising slope with a walkable approach and a covered back wall.
            int count=q<4?3600:78*78*4;
            search: for(int n=0;n<count;n++){
                int k=(hash(seed,q,37)%3600+n*947)%3600;
                int x=9+48*(q%2)+k%30,z=9+48*(q/2)+(k/30)%30;
                if(q>=4){
                    k=(hash(seed,q,37)%count+n*947)%count;
                    x=9+k%78;z=9+(k/78)%78;
                    for(Site other:found)if(other!=null&&other.kind!=kind&&Math.hypot(x-other.x,z-other.z)<18)continue search;
                }
                if(Math.hypot(x-48,z-48)<23)continue;
                int dir=k/(count/4),dx=step[dir],dz=step[(dir+1)%4];
                int floor=height(seed,x,z);
                if(Math.abs(height(seed,x-dx,z-dz)-floor)>1)continue;
                Site site=new Site(kind,x,z,floor,dx,dz);
                int score=0;
                for(int d=1;d<=6;d++){
                    for(int s=d>=3?-1:0;s<=(d>=3?2:0);s++){
                        int rise=height(seed,site.a(d,s),site.c(d,s))-floor;
                        if(rise<Math.min(d,3)){score-=100;break;}
                        score+=Math.min(5,rise);
                    }
                    if(score<0)break;
                }
                if(score>best){found[kind]=site;best=score;}
                if(best>=80||q>=4&&best>=0)break;
            }
        }
        return found;
    }
    static void explore(World w){
        if(!w.moon||w.online)return;
        World base=tile(w.seed,0,0);
        ResourceRetrofit.Space local=new ResourceRetrofit.Space(){
            public int get(int x,int y,int z){return w.get(x,y,z);}
            public boolean occupied(int x,int y,int z){
                return Math.abs(w.x-x-.5f)<1&&Math.abs(w.z-z-.5f)<1&&Math.abs(w.y-y)<2.8f;
            }
            public boolean touched(int x,int y,int z){
                int k=w.idx(x,y,z);
                return w.ships.hidden.get(k)||w.machines.reserved.get(k)||w.art.marks.containsKey(k)
                    ||w.home.reserved(w,x,y,z)||w.tracks.nodes.containsKey(k)||w.garden.plots.containsKey(k)
                    ||w.mechanics.links.containsKey(k);
            }
        };
        for(Site site:w.moonSites())if(site!=null){
            for(ResourceRetrofit.Cell b:site.plan(base,local,true))w.set(b.x,b.y,b.z,b.type);
        }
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
        explore(to);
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
        explore(w);
        return w;
    }
}
