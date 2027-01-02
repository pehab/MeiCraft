package de.meiapps.meicraft;

import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Finite, deterministic creative world. No Android dependencies. */
public final class World {
    public static final int W=96,H=48,D=96,SEA=12;
    public static final String[] NAMES={"Luft","Gras","Erde","Stein","Sand","Holz","Laub","Ziegel","Glas","Bretter","Wasser","Leuchtstein","Schnee","Eisenerz","Eisenblock","Lava","Roheisen","Kohleerz","Kohleblock","Basalt","Kristall","Glutstein","Kristallglas","Polierter Basalt"};
    public final int width,depth;
    public final byte[] blocks;
    public long seed;
    boolean moon;
    private Moon.Site[] moonSites;
    Moon.Site[] moonSites(){
        if(moonSites==null)moonSites=Moon.sites(seed);
        return moonSites;
    }
    byte[] partner;
    public int terrainVersion=1;
    final MaterialReactions materials=new MaterialReactions();
    final Tracks tracks=new Tracks();
    final Ships ships=new Ships();
    final Boat boat=new Boat();
    final Discovery discovery=new Discovery();
    final Atlas atlas=new Atlas();
    Adventure adventure;
    Village village;
    static World settled(long seed,boolean story,int profile){
        World w=expedition(seed,story,profile);
        w.village=new Village(false);
        w.village.build(w);
        return w;
    }
    final Horizon horizon=new Horizon();
    final Playground play=new Playground();
    final Furniture home=new Furniture();
    final Garden garden=new Garden();
    final Pets pets=new Pets();
    final Wildlife wildlife=new Wildlife();
    final Weather weather=new Weather();
    final Machines machines=new Machines();
    final WorldArt art=new WorldArt();
    final Mechanics mechanics=new Mechanics();
    public float x=48.5f,y=27,z=48.5f,yaw=0,pitch=-.15f;
    public int selected=1;
    public boolean flying=true,story;
    public boolean online; // Never serialized into local saves.
    public final Story progress=new Story();
    public final Survival survival=new Survival();
    public final Nature nature=new Nature();
    public final Forge forge=new Forge();
    public int revision=1;
    public World(long seed){this(seed,false);}
    public World(long seed,boolean story){this(seed,story,true,1);}
    public static World fresh(long seed,boolean story){return new World(seed,story,true,Materials.TERRAIN);}
    World(long seed,boolean story,boolean caves){this(seed,story,caves,1);}
    static World expedition(long seed,boolean story,int profile){
        World w=fresh(seed,story,profile);
        w.adventure=new Adventure(seed,false);
        w.adventure.build(w,0,0);
        return w;
    }
    static World fresh(long seed,boolean story,int profile){return new World(seed,story,true,Materials.TERRAIN+profile);}
    World(long seed,boolean story,boolean caves,int terrain){this();int profile=Math.max(0,terrain-2);terrainVersion=terrain;this.seed=seed;this.story=story;flying=!story;selected=story?2:1;generate(profile);if(terrainVersion>=2)MaterialTerrain.decorate(this,0,0,false);nature.capture(this);survival.spawnX=x;survival.spawnZ=z;if(caves){nature.addCaves(this);if(story)Forge.ruin(this);}forge.initialize(this);}
    private World(){this(W,D);}
    private World(int width,int depth){this.width=width;this.depth=depth;blocks=new byte[width*H*depth];}
    static World onlineSpace(long seed,int side){if(side!=2&&side!=3&&side!=4)throw new IllegalArgumentException("Invalid online world size");World world=new World(W*side,D*side);world.seed=seed;world.online=true;world.story=true;world.progress.onlineTools=true;world.flying=false;world.selected=2;world.nature.flowEnabled=false;world.survival.enemiesEnabled=false;return world;}
    static World onlineSpace(long seed,int side,int terrain){World w=onlineSpace(seed,side);if(terrain==Moon.TERRAIN){w.moon=true;w.terrainVersion=2;return w;}w.terrainVersion=terrain>=10?terrain-8:terrain>=6?terrain-4:terrain;
        if(side==4&&terrain==10)w.terrainVersion=Horizon.MOSAIC;
        if(terrain>=10)w.village=new Village(true);
        if(terrain>=6)w.adventure=new Adventure(seed,true);
        return w;}
    static World emptyOnlineTile(long seed){World world=new World();world.seed=seed;world.online=true;world.story=true;world.progress.onlineTools=true;world.flying=false;world.selected=2;world.nature.flowEnabled=false;world.survival.enemiesEnabled=false;return world;}
    public int idx(int x,int y,int z){return (y*depth+z)*width+x;}
    public boolean contains(int x,int y,int z){return x>=0&&z>=0&&y>=0&&x<width&&z<depth&&y<H;}
    public static int index(int x,int y,int z){return (y*D+z)*W+x;}
    public int get(int x,int y,int z){return contains(x,y,z)?blocks[idx(x,y,z)]&255:0;}
    public static boolean inside(int x,int y,int z){return x>=0&&z>=0&&y>=0&&x<W&&z<D&&y<H;}
    public boolean set(int x,int y,int z,int type){if(!online&&contains(x,y,z)&&ships.hidden.get(idx(x,y,z)))return false;if(!contains(x,y,z)||y==0||type<0||type>=NAMES.length)return false;if(!online&&get(x,y,z)!=type){if(home.reserved(this,x,y,z)||tracks.hasTrain(this,x,y,z))return false;garden.plots.remove(idx(x,y,z));tracks.remove(this,x,y,z);mechanics.links.remove(idx(x,y,z));if(!machines.rigs.isEmpty()&&machines.rigs.remove(idx(x,y,z))!=null)machines.dirty=true;}blocks[idx(x,y,z)]=(byte)type;if(!online){art.changed(this,x,y,z);nature.changed(x,y,z);forge.changed(this,idx(x,y,z));materials.changed(idx(x,y,z));}revision++;return true;}
    public String miningProblem(int a,int b,int c){if(tracks.hasTrain(this,a,b,c))return "Bitte zuerst den Zug abkoppeln.";if(home.reserved(this,a,b,c))return "Bitte zuerst die Einrichtung entfernen.";if(machines.occupied(this,a,b,c))return "Bitte zuerst den Antrieb entfernen";int block=get(a,b,c);if(!contains(a,b,c)||b==0)return "Das Fundament bleibt stehen.";if(block==0)return "Hier ist kein Block.";if(story&&Nature.liquid(block))return "Mit leerem Eiseneimer eine Quelle aufnehmen: − antippen.";if(story&&!progress.canMine(block))return "Dafür brauchst du: "+Story.TOOLS[Story.needed(block)];return "";}
    public boolean mine(int a,int b,int c){if(!miningProblem(a,b,c).isEmpty())return false;int block=get(a,b,c),drop=block==1?2:block==Materials.COAL_ORE?Materials.COAL:block;if(story&&block==16){if(progress.iron>=1000000)return false;progress.iron++;forge.notice="1 Eisenbarren aus Roheisen gewonnen";}else if(story&&!progress.add(drop,1))return false;boolean ok=set(a,b,c,0);if(ok)materials.touch(idx(a,b,c));return ok;}
    public boolean place(int a,int b,int c,int block){if(home.reserved(this,a,b,c)||!contains(a,b,c)||b==0||get(a,b,c)!=0||block<=0||block>=NAMES.length||overlapsPlayer(a,b,c))return false;if(story&&(progress.inventory[block]<=0||Nature.liquid(block)&&progress.buckets>=1000000))return false;if(Nature.liquid(block)&&nature.active.cardinality()>=Nature.MAX_FLOW)return false;if(!set(a,b,c,block))return false;materials.touch(idx(a,b,c));if(block==6&&!online)nature.placedLeaves.set(idx(a,b,c));if(Nature.liquid(block))nature.source(a,b,c);if(story){progress.inventory[block]--;if(Nature.liquid(block))progress.buckets++;progress.placed=Math.min(1000000,progress.placed+1);if(block==8)progress.glassPlaced=Math.min(1000000,progress.glassPlaced+1);}return true;}
    public String scoopLava(int a,int b,int c){return scoopLiquid(a,b,c);}
    public String scoopLiquid(int a,int b,int c){
        int block=get(a,b,c);if(!Nature.liquid(block))return "Hier ist keine Flüssigkeit.";
        if(!contains(a,b,c)||b==0)return "Das Fundament bleibt stehen.";
        if(!story){set(a,b,c,0);return "Flüssigkeit entfernt";}
        if(nature.stream(a,b,c))return "Fließende Flüssigkeit: Suche den Quellblock.";
        if(progress.buckets<=0)return "Stelle an der Werkbank einen Eiseneimer her (3 Eisenbarren).";
        if(progress.inventory[block]>=1000000)return "Dein Vorrat ist voll.";
        // Natural water and marked underground springs refill. Placed sources are finite.
        boolean renewable=nature.spring(a,b,c)||block==10&&nature.levels[index(a,b,c)]==0;
        if(!renewable&&!set(a,b,c,0))return "Hier lässt sich keine Flüssigkeit aufnehmen.";
        progress.buckets--;progress.inventory[block]++;return (block==15?"Lavaeimer":"Wassereimer")+" gefüllt · Material auswählen, + zum Ausgießen";
    }
    public boolean touchesLava(float a,float eye,float c){
        for(int xx=(int)Math.floor(a-.28f);xx<=Math.floor(a+.28f);xx++)
         for(int yy=(int)Math.floor(eye-1.6f);yy<=Math.floor(eye+.15f);yy++)
          for(int zz=(int)Math.floor(c-.28f);zz<=Math.floor(c+.28f);zz++)if(get(xx,yy,zz)==15)return true;
        return false;
    }
    public boolean clearLine(float ax,float ay,float az,float bx,float by,float bz){
        return clearLine(ax,ay,az,bx,by,bz,false);
    }
    boolean clearLine(float ax,float ay,float az,float bx,float by,float bz,boolean boarding){
        float dx=bx-ax,dy=by-ay,dz=bz-az;int steps=Math.max(1,(int)Math.ceil(Math.sqrt(dx*dx+dy*dy+dz*dz)*8));
        for(int i=1;i<steps;i++){
            float t=(float)i/steps,px=ax+dx*t,pz=az+dz*t;
            int x=(int)Math.floor(px),y=(int)Math.floor(ay+dy*t),z=(int)Math.floor(pz);
            if(solid(x,y,z)&&(!boarding||!ships.hidden.get(idx(x,y,z))))return false;
            if(boarding&&boat.hull(this,px,y,pz))return false;
        }
        return true;
    }
    public boolean solid(int x,int y,int z){int b=get(x,y,z);return b!=0&&b!=10&&b!=15;}
    private double hash(int x,int z){long a=seed+x*374761393L+z*668265263L;a=(a^(a>>>13))*1274126177L;return (a&0xffff)/65535.;}
    private double noise(double x,double z){int a=(int)Math.floor(x),b=(int)Math.floor(z);double u=x-a,v=z-b;u=u*u*(3-2*u);v=v*v*(3-2*v);return (hash(a,b)*(1-u)+hash(a+1,b)*u)*(1-v)+(hash(a,b+1)*(1-u)+hash(a+1,b+1)*u)*v;}
    private void generate(int profile){
        int[][] top=new int[W][D];
        for(int a=0;a<W;a++)for(int c=0;c<D;c++){
            int h=profile==1?OnlineTerrain.height(seed,2*a-48,2*c-48,3):
                profile>0?OnlineTerrain.height(seed,a,c,profile+2):8+(int)(noise(a/23.,c/23.)*13+noise(a/8.,c/8.)*3);top[a][c]=h;
            for(int b=0;b<=Math.max(h,SEA);b++) blocks[index(a,b,c)]=(byte)(b>h?10:b==h&&profile>0?OnlineTerrain.surface(seed,a,c,h,profile+2):b==h?(h<=SEA+1?4:story&&h>=21?12:1):b>h-4?2:3);
        }
        if(story){
            Random ores=new Random(seed^47127);
            for(int a=0;a<W;a++)for(int c=0;c<D;c++)for(int b=2;b<top[a][c]-3;b++)if(get(a,b,c)==3){int roll=ores.nextInt(1000);if(roll<35)blocks[index(a,b,c)]=13;else if(b<9&&roll<40)blocks[index(a,b,c)]=11;}
        }
        Random r=new Random(seed^91238);
        for(int n=0;n<180;n++){int a=3+r.nextInt(W-6),c=3+r.nextInt(D-6),h=top[a][c];if(profile>0&&get(a,h,c)!=1||h<SEA+2||get(a,h,c)==15||get(a,h,c)==3||Math.abs(a-48)+Math.abs(c-48)<5)continue;
            for(int b=1;b<5;b++)blocks[index(a,h+b,c)]=5;
            for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++)for(int dy=3;dy<=6;dy++)if(Math.abs(dx)+Math.abs(dz)+(dy==6?2:0)<=4&&get(a+dx,h+dy,c+dz)==0)blocks[index(a+dx,h+dy,c+dz)]=6;
        }
        y=top[48][48]+3.5f;
        if(story){int best=Integer.MAX_VALUE;float spawnX=x,spawnY=y,spawnZ=z;for(int a=2;a<W-2;a++)for(int c=2;c<D-2;c++){int distance=Math.abs(a-48)+Math.abs(c-48);if(distance>=best||top[a][c]<=SEA+1||get(a,top[a][c],c)!=1)continue;float yy=top[a][c]+3.5f;if(!collides(a+.5f,yy,c+.5f)){best=distance;spawnX=a+.5f;spawnY=yy;spawnZ=c+.5f;}}x=spawnX;y=spawnY;z=spawnZ;}
    }
    public boolean collides(float a,float b,float c){
        if(a<.3f||a>width-.3f||c<.3f||c>depth-.3f||b<1.62f||b>H+16)return true;
        for(int xx=(int)Math.floor(a-.28f);xx<=Math.floor(a+.28f);xx++)for(int yy=(int)Math.floor(b-1.60f);yy<=Math.floor(b+.15f);yy++)for(int zz=(int)Math.floor(c-.28f);zz<=Math.floor(c+.28f);zz++)if(solid(xx,yy,zz)&&!machines.hidden.get(idx(xx,yy,zz)))return true;
        return adventure!=null&&adventure.blocked(this,a,b,c)||home.blocked(this,a,b,c)||!ships.all.isEmpty()&&ships.collides(a,b,c)||!machines.rigs.isEmpty()&&machines.collides(a,b,c);
    }
    public boolean overlapsPlayer(int a,int b,int c){return a+1>x-.28f&&a<x+.28f&&b+1>y-1.6f&&b<y+.15f&&c+1>z-.28f&&c<z+.28f;}
    public int[] ray(float distance){
        double dx=-Math.sin(yaw)*Math.cos(pitch),dy=Math.sin(pitch),dz=-Math.cos(yaw)*Math.cos(pitch);
        int a=(int)Math.floor(x),b=(int)Math.floor(y),c=(int)Math.floor(z),pa=a,pb=b,pc=c;
        int sx=dx>=0?1:-1,sy=dy>=0?1:-1,sz=dz>=0?1:-1;
        double tx=dx==0?1e20:((dx>0?a+1:a)-x)/dx,ty=dy==0?1e20:((dy>0?b+1:b)-y)/dy,tz=dz==0?1e20:((dz>0?c+1:c)-z)/dz;
        double ax=dx==0?1e20:Math.abs(1/dx),ay=dy==0?1e20:Math.abs(1/dy),az=dz==0?1e20:Math.abs(1/dz),t=0;
        while(t<=distance){if(get(a,b,c)!=0&&!machines.hidden.get(idx(a,b,c)))return new int[]{a,b,c,pa,pb,pc};pa=a;pb=b;pc=c;if(tx<=ty&&tx<=tz){a+=sx;t=tx;tx+=ax;}else if(ty<=tz){b+=sy;t=ty;ty+=ay;}else{c+=sz;t=tz;tz+=az;}}
        return null;
    }
    public byte[] encode()throws IOException{
        byte[] current=singleSave();
        return partner==null?current:Moon.pack(this,current);
    }
    byte[] singleSave()throws IOException{
        if(width!=W||depth!=D)throw new IOException("Online-Welten werden in Firebase gespeichert.");
        // Offline snapshots always put the rocket and its passengers back on the pad.
        Ships.Hull ride=ships.aboard(this);
        float savedY=ride!=null&&ride.rocket!=null?y-ride.lift:y;
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(new GZIPOutputStream(bytes))){out.writeInt(0x4d454943);garden.plots.values().removeIf(p->get(p.x,p.y,p.z)!=p.soil);boolean hasTrains=adventure!=null||tracks.trains(),hasRooms=hasTrains||!home.all.isEmpty(),hasGarden=hasRooms||!garden.plots.isEmpty(),hasPets=hasGarden||!pets.all.isEmpty(),hasShips=hasPets||!ships.all.isEmpty(),hasTracks=hasShips||!tracks.nodes.isEmpty(),hasRigs=hasTracks||!machines.rigs.isEmpty(),hasArt=hasRigs||!art.marks.isEmpty();out.writeInt((horizon.setting>=0?256:0)|(village!=null?19:adventure!=null?18:hasTrains?17:hasRooms?16:hasGarden?15:hasPets?14:hasShips?13:hasTracks?12:hasRigs?11:hasArt?10:9));if(horizon.setting>=0)out.writeByte(horizon.setting);out.writeLong(seed);out.writeInt(terrainVersion);out.writeFloat(x);out.writeFloat(savedY);out.writeFloat(z);out.writeFloat(yaw);out.writeFloat(pitch);out.writeInt(selected);out.writeBoolean(flying);out.writeInt(blocks.length);out.write(blocks);out.writeBoolean(story);out.writeInt(progress.chapter);out.writeInt(progress.iron);out.writeInt(progress.placed);out.writeInt(progress.glassPlaced);out.writeInt(progress.inventory.length);for(int count:progress.inventory)out.writeInt(count);out.writeInt(progress.buckets);out.writeBoolean(progress.sword);survival.write(out);nature.write(out);forge.write(out);nature.writeTrees(out,this);materials.write(out);mechanics.write(out);if(hasArt)art.write(out,this);if(hasRigs)machines.write(out,this);if(hasTracks)tracks.write(out,this);if(hasShips)ships.write(out);if(hasPets)pets.write(out);if(hasGarden)garden.write(this,out);if(hasRooms)home.write(this,out);if(hasTrains)tracks.writeTrains(out,this);}return bytes.toByteArray();
    }
    private static boolean validCount(int value){return value>=0&&value<=1000000;}
    public static World decode(byte[] bytes)throws IOException{return decode(bytes,false);}
    static World decodeLocal(byte[] bytes)throws IOException{return decode(bytes,true);}
    private static World decode(byte[] bytes,boolean local)throws IOException{
        if(bytes.length>=4&&java.nio.ByteBuffer.wrap(bytes).getInt()==Moon.MAGIC)return Moon.unpack(bytes,local);
        return singleLoad(bytes,local);
    }
    static World singleLoad(byte[] bytes,boolean local)throws IOException{
        World w=new World();try(DataInputStream in=new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(bytes)))){
            if(in.readInt()!=0x4d454943)throw new IOException("Unbekannter Spielstand");int format=in.readInt();
            // The season flag is independent of the optional adventure and village sections.
            if((format&256)!=0){
                format&=~256;
                w.horizon.setting=in.readUnsignedByte();
                if(w.horizon.setting>=Horizon.MONTHS.length)throw new IOException("Ungültige Jahreszeit");
            }
            if(format<1||format>19)throw new IOException("Unbekannte Speicher-Version");w.seed=in.readLong();if(format>=7){w.terrainVersion=in.readInt();if(w.terrainVersion<1||w.terrainVersion>5)throw new IOException("Unbekannte Landschaftsversion");}w.x=in.readFloat();w.y=in.readFloat();w.z=in.readFloat();w.yaw=in.readFloat();w.pitch=in.readFloat();w.selected=in.readInt();w.flying=in.readBoolean();
            if(!Float.isFinite(w.x)||!Float.isFinite(w.y)||!Float.isFinite(w.z)||!Float.isFinite(w.yaw)||!Float.isFinite(w.pitch)||w.x<.3f||w.x>W-.3f||w.z<.3f||w.z>D-.3f||w.y<1.62f||w.y>H+16||w.selected<1||w.selected>=(format<5?16:format<7?17:NAMES.length))throw new IOException("Ungültiger Spielstand");
            if(in.readInt()!=w.blocks.length)throw new IOException("Ungültige Weltgröße");in.readFully(w.blocks);for(byte b:w.blocks)if(b<0||b>=(format<5?16:format<7?17:NAMES.length))throw new IOException("Ungültiger Block");if(format>=2){w.story=in.readBoolean();w.progress.chapter=in.readInt();w.progress.iron=in.readInt();w.progress.placed=in.readInt();w.progress.glassPlaced=in.readInt();if(w.progress.chapter<0||w.progress.chapter>7||!validCount(w.progress.iron)||!validCount(w.progress.placed)||!validCount(w.progress.glassPlaced))throw new IOException("Ungültiger Story-Fortschritt");int count=in.readInt();if(count!=(format==2?15:format<5?16:format<7?17:w.progress.inventory.length))throw new IOException("Ungültiges Inventar");for(int i=0;i<count;i++){w.progress.inventory[i]=in.readInt();if(!validCount(w.progress.inventory[i]))throw new IOException("Ungültiger Vorrat");}if(w.story)w.flying=false;}
            if(format>=3){w.progress.buckets=in.readInt();w.progress.sword=in.readBoolean();if(!validCount(w.progress.buckets))throw new IOException("Ungültige Eimer");w.survival.read(in);}else{w.survival.spawnX=w.x;w.survival.spawnZ=w.z;}
            if(format>=4)w.nature.read(in,w,local);
            w.forge.initialize(w);if(format>=5)w.forge.read(in,w);
            if(format>=6)w.nature.readTrees(in,w);else w.nature.legacyTrees(w);
            if(format>=7)w.materials.read(in,w);
            if(format>=9)w.mechanics.read(in,w);
            if(format>=10)w.art.read(in,w);
            if(format>=11)w.machines.read(in,w);
            if(format>=12)w.tracks.read(in,w);
            if(format>=13)w.ships.read(in,w);
            if(format>=14)w.pets.read(in,w);
            if(format>=15)w.garden.read(w,in);
            if(format>=16)w.home.read(w,in);
            if(format>=17)w.tracks.readTrains(in,w);
            if(format>=19)w.village=new Village(false);
            if(format>=18)w.adventure=new Adventure(w.seed,false);
            if(in.read()!=-1)throw new IOException("Zusätzliche Daten");
        }return w;
    }
}

