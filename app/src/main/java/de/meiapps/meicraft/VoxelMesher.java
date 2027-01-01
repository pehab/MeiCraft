package de.meiapps.meicraft;

import java.util.Arrays;

/** Pure geometry kernel. The caller owns the world lock and reuses this scratch buffer.
 * Indexed expansion is the exact ordered vertex stream of the original renderer, not a new LOD.
 */
final class VoxelMesher {
    static final int[][] N={{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
    static final float[][] F={
        {1,0,0,1,1,0,1,1,1,1,0,1}, {0,0,1,0,1,1,0,1,0,0,0,0},
        {0,1,0,0,1,1,1,1,1,1,1,0}, {0,0,1,0,0,0,1,0,0,1,0,1},
        {1,0,1,1,1,1,0,1,1,0,0,1}, {0,0,0,0,1,0,1,1,0,1,0,0}
    };
    static final float[] SHADE={.82f,.66f,1,.49f,.88f,.73f};
    static final int[] ORDER={0,1,2,0,2,3};
    float[] values=new float[8192];
    int size,growths;
    long visited,neighborChecks,heatLookups;
    private void add(float a,float b,float c,float u,float v,float l){
        if(size+6>values.length){values=Arrays.copyOf(values,values.length*2);growths++;}
        values[size++]=a;values[size++]=b;values[size++]=c;values[size++]=u;values[size++]=v;values[size++]=l;
    }
    void buildLegacyForComparison(World world,int cx,int cz){buildMode(world,cx,cz,-1);}
    void build(World world,int cx,int cz,boolean glassPass){buildMode(world,cx,cz,glassPass?1:0);}
    // Negative light codes are reserved for transparent water. The normal axis and
    // capped column depth fit exactly in mediump without increasing vertex size.
    private static float waterCode(byte[] blocks,java.util.BitSet hidden,int index,int layer,int face){
        int depth=1,step=face==2?-layer:layer;
        for(int i=index+step;depth<12&&i>=0&&i<blocks.length&&blocks[i]==10;i+=step){
            if(hidden!=null&&hidden.get(i))break;
            depth++;
        }
        int axis=face<2?1:face<4?0:2;
        return -(16*axis+depth);
    }
    private void buildMode(World world,int cx,int cz,int mode){
        if(cx<0||cz<0||(cx+1)*16>world.width||(cz+1)*16>world.depth)throw new IllegalArgumentException("Invalid mesh chunk");
        size=0;visited=0;neighborChecks=0;heatLookups=0;
        final java.util.BitSet hidden=world.machines.hidden.isEmpty()?null:world.machines.hidden;
        final byte[] blocks=world.blocks;final int width=world.width,depth=world.depth,layer=width*depth;
        final int x0=cx*16,z0=cz*16;
        for(int y=0;y<World.H;y++)for(int z=z0;z<z0+16;z++){
            int index=(y*depth+z)*width+x0;
            for(int x=x0;x<x0+16;x++,index++){
                visited++;int block=blocks[index]&255;
                if(block==0||hidden!=null&&hidden.get(index))continue;
                if(mode!=-1&&(mode==1)!=(block==10||Materials.glass(block)))continue;
                int exposed=0;
                for(int face=0;face<6;face++){
                    if(y==0&&face==3)continue;
                    neighborChecks++;
                    int neighbor;
                    switch(face){
                        case 0:neighbor=x+1<width?blocks[index+1]&255:0;break;
                        case 1:neighbor=x>0?blocks[index-1]&255:0;break;
                        case 2:neighbor=y+1<World.H?blocks[index+layer]&255:0;break;
                        case 3:neighbor=blocks[index-layer]&255;break;
                        case 4:neighbor=z+1<depth?blocks[index+width]&255:0;break;
                        default:neighbor=z>0?blocks[index-width]&255:0;
                    }
                    if(hidden!=null&&neighbor!=0&&hidden.get(index+N[face][0]+N[face][1]*layer+N[face][2]*width))neighbor=0;
                    if(neighbor==0||((neighbor==10||neighbor==15||(mode!=-1&&Materials.glass(neighbor)))&&block!=neighbor))exposed|=1<<face;
                }
                if(exposed==0)continue;
                // Buried blocks have no visible heat or UVs, so do not consult Forge.
                heatLookups++;float heat=world.forge.heat(x,y,z);
                for(int face=0;face<6;face++)if((exposed&(1<<face))!=0){
                    int tile=block>=17?Materials.tile(block):block==16?21:block==13?(heat>0?22:16):block==14?(heat>0?23:17):block==15?18:block;if(block==1)tile=face==2?1:face==3?2:13;if(block==5&&face>=2&&face<=3)tile=14;
                    if(world.moon&&mode!=-1){
                        if(block==Materials.POLISHED)tile=39;
                        if(block==Materials.CRYSTAL)tile=40;
                    }
                    float atlas=mode==-1?1024f:Materials.ATLAS_WIDTH;float u0=(tile*32+.5f)/atlas,u1=(tile*32+31.5f)/atlas;
                    float shade=Materials.luminous(block)||heat>0?1.2f:SHADE[face];
                    if(block==10&&mode==1)shade=waterCode(blocks,hidden,index,layer,face);
                    for(int corner=0;corner<4;corner++){float[] f=F[face];float u=(corner==0||corner==1)?u0:u1;float v=(corner==0||corner==3)?31.5f/32:.5f/32;add(x+f[corner*3],y+f[corner*3+1],z+f[corner*3+2],u,v,shade);}
                }
            }
        }
    }
}
