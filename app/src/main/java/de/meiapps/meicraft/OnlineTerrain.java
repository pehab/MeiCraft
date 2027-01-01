package de.meiapps.meicraft;

/** Protocol 3 terrain: every feature depends on world coordinates, never tile order or size. */
public final class OnlineTerrain {
    private OnlineTerrain() {}

    private static long hash(long seed,int x,int y,int z,int salt) {
        long value=seed ^ x*0x632be59bd9b4e019L ^ y*0x9e3779b97f4a7c15L ^ z*0x85157af5d66d3e27L ^ salt*0x94d049bb133111ebL;
        value=(value^(value>>>30))*0xbf58476d1ce4e5b9L;
        value=(value^(value>>>27))*0x94d049bb133111ebL;
        return value^(value>>>31);
    }
    private static double unit(long value) {return (value>>>11)*0x1.0p-53;}
    private static double smooth(double low,double high,double value) {
        double t=Math.max(0,Math.min(1,(value-low)/(high-low)));return t*t*(3-2*t);
    }
    private static double noise(long seed,double x,double z,int salt) {
        int ix=(int)Math.floor(x),iz=(int)Math.floor(z);
        double u=smooth(0,1,x-ix),v=smooth(0,1,z-iz);
        double north=unit(hash(seed,ix,0,iz,salt))*(1-u)+unit(hash(seed,ix+1,0,iz,salt))*u;
        double south=unit(hash(seed,ix,0,iz+1,salt))*(1-u)+unit(hash(seed,ix+1,0,iz+1,salt))*u;
        return north*(1-v)+south*v;
    }

    /** Shared elevation field, also evaluated outside a tile for slopes and tree canopies. */
    public static int height(long seed,int x,int z) {
        double continent=noise(seed,x/110.,z/110.,1);
        double hills=noise(seed,x/38.,z/38.,2);
        double ridge=1-Math.abs(2*noise(seed,x/90.,z/90.,3)-1);
        double mountains=smooth(.38,.76,noise(seed,x/150.,z/150.,4));
        double h=14+continent*7+(hills-.5)*5+mountains*(9+ridge*15);
        h+=(noise(seed,x/13.,z/13.,5)-.5)*(1+mountains*3);
        double lake=1-smooth(.23,.38,noise(seed,x/78.,z/78.,6));
        h=h*(1-lake)+8.5*lake;
        // A continuous warped contour creates winding rivers through several tiles.
        double warp=(noise(seed,x/100.,z/100.,7)-.5)*22;
        double river=1-smooth(.022,.065,Math.abs(noise(seed,(x+warp)/68.,(z-warp)/68.,8)-.5));
        h=h*(1-river)+10*river;
        // One global, gentle starting clearing, not a new clearing in every loaded tile.
        double distance=Math.hypot(x-48.5,z-48.5);
        double natural=smooth(10,25,distance);h=17*(1-natural)+h*natural;
        return Math.max(6,Math.min(World.H-6,(int)Math.round(h)));
    }
    static int height(long seed,int x,int z,int terrain){
        if(terrain==Horizon.MOSAIC)return Horizon.height(seed,x,z);
        if(terrain<=2)return height(seed,x,z);
        double start=Math.hypot(x-48,z-48);
        double h;
        if(terrain==3){
            // Island centers 80 blocks apart leave continuous deep sailing lanes.
            int i=Math.floorDiv(x-8,80),j=Math.floorDiv(z-8,80);
            boolean home=i==0&&j==0;
            double dx=x-48-i*80,dz=z-48-j*80;
            double radius=home?20:13+7*unit(hash(seed,i,0,j,61));
            double coast=radius+5*(noise(seed,x/12.,z/12.,62)-.5)-Math.hypot(dx,dz);
            h=7+noise(seed,x/18.,z/18.,63)+Math.max(0,Math.min(14,coast*.86+4));
        }else if(terrain==4){
            double oasis=oasis(seed,x,z);
            h=9+smooth(4,12,oasis)*(6+6*noise(seed,x/17.,z/23.,64)+1.4*Math.sin(x*.32+z*.13));
        }else{
            double ridge=1-Math.abs(2*noise(seed,x/37.,z/37.,65)-1);
            h=10+ridge*ridge*28+5*noise(seed,x/14.,z/14.,66);
        }
        double t=smooth(7,16,start);
        return (int)Math.round(Math.min(41,17+(h-17)*t));
    }
    static double oasis(long seed,int x,int z){
        int i=Math.floorDiv(x,64),j=Math.floorDiv(z,64);
        double ox=19+23*unit(hash(seed,i,1,j,67)),oz=19+23*unit(hash(seed,i,2,j,68));
        if(i==0&&j==0){ox=24;oz=31;}
        return Math.hypot(x-64*i-ox,z-64*j-oz);
    }
    static int surface(long seed,int x,int z,int h,int terrain) {
        if(terrain==Horizon.MOSAIC&&x>218&&z<128&&h<26)return 4;
        if(terrain==4)return h>=14&&(oasis(seed,x,z)<14||Math.hypot(x-48,z-48)<7)?1:4;
        if(terrain==3)return h<=World.SEA+1?4:1;
        if(h<=World.SEA+1)return 4;
        if(h>=30+(int)(noise(seed,x/24.,z/24.,9)*3))return 12;
        int slope=Math.max(Math.abs(h-height(seed,x+1,z,terrain)),Math.abs(h-height(seed,x,z+1,terrain)));
        return h>=27||slope>=3?3:1;
    }
    private static boolean tree(long seed,int x,int z,int h,int terrain) {
        if(h<=World.SEA+1||h>=27||surface(seed,x,z,h,terrain)!=1||Math.hypot(x-48.5,z-48.5)<6)return false;
        return Math.abs(h-height(seed,x-1,z,terrain))<=1&&Math.abs(h-height(seed,x,z-1,terrain))<=1;
    }
    private static void leaf(World tile,int x,int y,int z) {
        if(tile.contains(x,y,z)&&tile.get(x,y,z)==0)tile.blocks[tile.idx(x,y,z)]=6;
    }
    public static World region(long seed,int sector,int side) {
        if((side!=2&&side!=3&&side!=4)||sector<0||sector>=side*side)throw new IllegalArgumentException("Invalid online region");
        return area(seed,sector%side*World.W,sector/side*World.D);
    }
    public static World region(long seed,int sector,int side,int terrain){
        if((side!=2&&side!=3&&side!=4)||sector<0||sector>=side*side)throw new IllegalArgumentException("Invalid online region");
        return area(seed,sector%side*World.W,sector/side*World.D,side==4&&terrain==10?Horizon.MOSAIC:terrain);
    }
    static World area(long seed,int x,int z){return area(seed,x,z,1);}
    static World area(long seed,int originX,int originZ,int terrain) {
        if(terrain==Moon.TERRAIN)return Moon.tile(seed,originX,originZ);
        boolean mosaic=terrain==Horizon.MOSAIC;
        if(mosaic)terrain=10;
        boolean village=terrain>=10&&terrain<=13;
        if(village)terrain-=4;
        boolean expedition=terrain>=6&&terrain<=9;
        if(expedition)terrain-=4;
        if(terrain<1||terrain>5)throw new IllegalArgumentException("Unsupported terrain version");
        if(mosaic)terrain=Horizon.MOSAIC;
        World tile=World.emptyOnlineTile(seed);tile.terrainVersion=terrain;
        for(int x=0;x<World.W;x++)for(int z=0;z<World.D;z++) {
            int gx=originX+x,gz=originZ+z,h=height(seed,gx,gz,terrain),top=surface(seed,gx,gz,h,terrain);
            for(int y=0;y<=Math.max(h,World.SEA);y++) {
                int block=y>h?10:y==h?top:y>h-4&&top!=3&&top!=12?2:3;
                if(y>=2&&y<h-3&&block==3) {
                    double ore=unit(hash(seed,gx,y,gz,10));
                    if(ore<.035)block=13;else if(y<9&&ore<.04)block=11;
                }
                tile.blocks[tile.idx(x,y,z)]=(byte)block;
            }
        }
        // Include roots outside the sampling window so crowns cross loading seams intact.
        // All trunks are placed before leaves, making overlaps independent of load order.
        for(int pass=0;pass<2;pass++)for(int cx=Math.floorDiv(originX-3,7);cx<=Math.floorDiv(originX+World.W+2,7);cx++)
            for(int cz=Math.floorDiv(originZ-3,7);cz<=Math.floorDiv(originZ+World.D+2,7);cz++) {
                long placement=hash(seed,cx,0,cz,11);
                if(unit(placement)>.62)continue;
                int gx=cx*7+(int)Math.floorMod(placement,5L)+1,gz=cz*7+(int)Math.floorMod(placement>>>8,5L)+1;
                int h=height(seed,gx,gz,terrain);if(!tree(seed,gx,gz,h,terrain))continue;
                int x=gx-originX,z=gz-originZ;
                if(pass==0){for(int y=h+1;y<=h+4;y++)if(tile.contains(x,y,z))tile.blocks[tile.idx(x,y,z)]=5;}
                else for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++)for(int dy=3;dy<=6;dy++)
                    if(Math.abs(dx)+Math.abs(dz)+(dy==6?2:0)<=4)leaf(tile,x+dx,h+dy,z+dz);
            }
        tile.x=48.5f;tile.z=48.5f;tile.y=height(seed,originX+48,originZ+48,terrain)+2.62f;
        if(terrain>=2)MaterialTerrain.decorate(tile,originX,originZ,true);
        if(mosaic)Horizon.falls(tile,originX,originZ);
        if(expedition)new Adventure(seed,true).build(tile,originX,originZ);
        else tile.forge.initialize(tile);
        if(village&&originX==0&&originZ==0)new Village(true).build(tile);
        return tile;
    }
}
