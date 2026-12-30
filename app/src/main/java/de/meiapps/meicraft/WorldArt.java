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
        final int width,height,left; // left is the number of open columns before the address stone
        Mark(int x,int y,int z,int type,int face,long time,long owner,String name,int color){
            this(x,y,z,type,face,time,owner,name,color,3,3,1);
        }
        Mark(int x,int y,int z,int type,int face,long time,long owner,String name,int color,int width,int height,int left){
            if(width<1||width>10||height<1||height>10||width*height<2||left<0||left>=width)
                throw new IllegalArgumentException("Ungültige Portalgröße");
            this.width=width;this.height=height;this.left=left;
            this.x=x;this.y=y;this.z=z;this.type=type;this.face=face;this.time=time;this.owner=owner;this.name=name;this.color=color;
        }
        boolean framed;
        Mark frame(boolean enabled){framed=enabled;return this;}
        boolean gate(){return face<0;}
        boolean alongX(){return face==-1;}
        boolean flat(){return face<=-3;}
        // Offset in frame space: i along the address edge, j towards the opposite edge.
        static int stepX(int face,int i,int j){
            switch(face){case -1:case -3:case -4:return i;case -5:return j;case -6:return -j;default:return 0;}
        }
        static int stepZ(int face,int i,int j){
            switch(face){case -2:case -5:case -6:return i;case -3:return j;case -4:return -j;default:return 0;}
        }
        int atX(int i,int j){return x+stepX(face,i,j);}
        int atY(int j){return flat()?y:y-j;}
        int atZ(int i,int j){return z+stepZ(face,i,j);}
        int right(){return width-left;}
        int minX(){return Math.min(atX(-left,1),atX(right()-1,height));}
        int minZ(){return Math.min(atZ(-left,1),atZ(right()-1,height));}
        int spanX(){return face==-2?1:face<=-5?height:width;}
        int spanZ(){return face==-1?1:face==-3||face==-4?height:width;}
        float centerX(){return minX()+spanX()*.5f;}
        float centerZ(){return minZ()+spanZ()*.5f;}
        boolean rim(int i,int j){return i==-left-1||i==right()||j==0||j==height+1;}
        boolean onRing(int a,int b,int c){
            int i=(a-x)*stepX(face,1,0)+(c-z)*stepZ(face,1,0);
            int j=flat()?(a-x)*stepX(face,0,1)+(c-z)*stepZ(face,0,1):y-b;
            return i>=-left-1&&i<=right()&&j>=0&&j<=height+1&&rim(i,j)
                &&a==atX(i,j)&&b==atY(j)&&c==atZ(i,j);
        }
        Mark bound(long stamp){return new Mark(x,y,z,type,face,time,stamp,name,color,width,height,left);}
        boolean valid(World w){
            if(w.get(x,y,z)!=type)return false;
            if(!gate())return true;
            for(int i=-left-1;i<=right();i++)for(int j=0;j<=height+1;j++){
                if(i==0&&j==0)continue;
                int expected=rim(i,j)?Materials.COAL:0;
                if(w.get(atX(i,j),atY(j),atZ(i,j))!=expected)return false;
            }
            return true;
        }
        String encode()throws IOException{
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(DataOutputStream out=new DataOutputStream(bytes)){
                boolean sized=gate()&&(width!=3||height!=3||left!=1);
                out.writeByte(sized?9:gate()?5:framed?22:6);out.writeByte(face);out.writeLong(time);out.writeLong(owner);out.writeByte(color);out.writeUTF(name);
                if(sized){out.writeByte(width);out.writeByte(height);out.writeByte(left);}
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
    // Marker versions 5, 6 and 9 use the same bounded journal field as switches (1–4).
    static boolean special(String tag){return tag.startsWith("mech_Fg")||tag.startsWith("mech_Cf")||tag.startsWith("mech_Bg")||tag.startsWith("mech_Bf");}
    void update(World w,int x,int y,int z,int type,String tag)throws IOException{
        int k=w.idx(x,y,z);
        if(marks.remove(k)!=null)dirty=true;
        if(!special(tag))return;
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(Base64.getUrlDecoder().decode(tag.substring(5))))){
            int version=in.readUnsignedByte(),face=in.readByte();
            long time=in.readLong(),owner=in.readLong();int color=in.readUnsignedByte();
            String name=in.readUTF();
            Mark m=version==9?new Mark(x,y,z,type,face,time,owner,name,color,in.readUnsignedByte(),in.readUnsignedByte(),in.readUnsignedByte())
                :new Mark(x,y,z,type,face,time,owner,name,color).frame(version==22);
            if(!w.contains(x,y,z)||type<=0||type>=World.NAMES.length||Nature.liquid(type)||m.color>=16||m.time<0||m.time>Long.MAX_VALUE-DAY||
                (version==5||version==9?(face>-1||face< -6)||type==Materials.COAL||!m.name.isEmpty():version!=6&&version!=22||face<0||face>=6||!OnlineWorld.playerName(m.name).equals(m.name))||in.read()!=-1)throw new IOException("Ungültige Blockmarkierung");
            put(w,m);
        }catch(IllegalArgumentException ex){throw new IOException("Ungültige Blockmarkierung",ex);}
    }
    void put(World w,Mark m){marks.put(w.idx(m.x,m.y,m.z),m);dirty=true;if(!w.online)w.revision++;}
    Mark frame(World w,int x,int y,int z,long now){
        if(!w.contains(x,y,z)||w.get(x,y,z)!=0)return null;
        // Walk from the water target to the first non-air cell in each direction.
        for(int axis=-1;axis>=-6;axis--){
            int left=gap(w,x,y,z,axis,-1,0),right=gap(w,x,y,z,axis,1,0);
            int above=gap(w,x,y,z,axis,0,-1),below=gap(w,x,y,z,axis,0,1);
            int width=left+right+1,height=above+below+1;
            if(width>10||height>10||width*height<2)continue;
            for(int i=-left;i<=right;i++){
                int a=x+Mark.stepX(axis,i,-above-1),b=axis<=-3?y:y+above+1,c=z+Mark.stepZ(axis,i,-above-1);
                if(!w.solid(a,b,c)||w.get(a,b,c)==Materials.COAL)continue;
                Mark m=new Mark(a,b,c,w.get(a,b,c),axis,now,0,"",0,width,height,left+i);
                if(m.valid(w))return m;
            }
        }
        return null;
    }
    static int gap(World w,int x,int y,int z,int face,int di,int dj){
        for(int n=1;n<=10;n++){
            if(w.get(x+Mark.stepX(face,di*n,dj*n),face<=-3?y:y-dj*n,z+Mark.stepZ(face,di*n,dj*n))!=0)return n-1;
        }
        return 10;
    }
    boolean reserved(int x,int y,int z){
        for(Mark gate:gates)if(gate.onRing(x,y,z))return true;
        return false;
    }
    void changed(World w,int x,int y,int z){
        if(marks.isEmpty())return;
        if(marks.remove(w.idx(x,y,z))!=null)dirty=true;
        if(marks.values().removeIf(m->m.gate()&&Math.abs(x-m.x)<=11&&Math.abs(z-m.z)<=11&&Math.abs(y-m.y)<=11&&!m.valid(w)))dirty=true;
    }
    void refresh(World w,long now){
        if(!dirty&&now<expiry&&(checked==w.revision||marks.isEmpty()||!w.online))return;
        checked=w.revision;dirty=false;expiry=Long.MAX_VALUE;
        gates.clear();pairs.clear();
        Iterator<Mark> it=marks.values().iterator();
        while(it.hasNext()){
            Mark m=it.next();
            if(!m.gate()&&!m.framed&&now>=m.time+DAY){it.remove();continue;}
            if(m.gate()){if(m.valid(w))gates.add(m);}
            else if(!m.framed)expiry=Math.min(expiry,m.time+DAY);
        }
        gates.sort(Comparator.comparingLong((Mark m)->m.time).thenComparingInt(m->w.idx(m.x,m.y,m.z)));
        Mark[] first=new Mark[World.NAMES.length];
        for(Mark m:gates){
            Mark a=first[m.type];
            if(a==null)first[m.type]=m;
            else if(!pairs.containsKey(a)){pairs.put(a,m);pairs.put(m,a);}
        }
    }
    // Visit every cell from the middle out, including both middle cells for even spans.
    static int middle(int n,int span){
        return span/2+(n%2==0?n/2:-(n+1)/2);
    }
    float exitX,exitY,exitZ;

    int travel(World w){return travel(w,0,0,0);}

    // Test the whole body against horizontal planes, including feet and head.
    // Called after each physics substep, so a fast fall cannot skip the opening.
    int travel(World w,float vx,float vy,float vz){
        for(Mark a:gates){
            float dx=w.x-a.centerX(),dz=w.z-a.centerZ();
            int sign;
            float speed;
            if(a.flat()){
                float plane=a.y+.5f;
                if(Math.abs(dx)>a.spanX()*.5f||Math.abs(dz)>a.spanZ()*.5f||w.y-1.6f>plane||w.y+.15f<plane)continue;
                sign=vy==0?(w.y-.725f>=plane?-1:1):(vy<0?-1:1);
                speed=Math.abs(vy);
            }else{
                float distance=a.alongX()?dz:dx;
                if(Math.abs(a.alongX()?dx:dz)>a.width*.5f)continue;
                // The head cannot enter a one-block slit. Trigger at the lip when feet meet it.
                if(a.height==1){
                    if(Math.abs(distance)>.81f||w.y-1.6f<a.y-1.02f||w.y-1.6f>=a.y)continue;
                }else if(Math.abs(distance)>.39f||w.y<a.y-a.height||w.y>=a.y)continue;
                sign=distance>0?-1:1;
                speed=Math.abs(a.alongX()?vz:vx);
            }
            if(locked)return 0;
            Mark b=pairs.get(a);if(b==null)continue;
            locked=true;
            exitX=exitY=exitZ=0;
            for(int side:new int[]{sign,-sign}){
                if(b.flat()){
                    // Place the player's entire body beyond the portal slab.
                    float eye=b.y+(side>0?2.61f:-.16f);
                    for(int i=0;i<b.spanX();i++)for(int j=0;j<b.spanZ();j++){
                        float x=b.minX()+.5f+middle(i,b.spanX()),z=b.minZ()+.5f+middle(j,b.spanZ());
                        if(w.collides(x,eye,z))continue;
                        w.x=x;w.y=eye;w.z=z;
                        exitY=side*speed;
                        return b.type;
                    }
                }else{
                    for(int i=0;i<b.width;i++)for(int up=0;up<Math.max(1,b.height-1);up++){
                        int offset=middle(i,b.width)-b.left;
                        float x=b.x+(b.alongX()?offset:side)+.5f,z=b.z+(b.alongX()?side:offset)+.5f;
                        float eye=b.y-b.height+up+1.61f;
                        if(w.collides(x,eye,z))continue;
                        w.x=x;w.y=eye;w.z=z;w.pitch=0;
                        w.yaw=(float)(b.alongX()?(side>0?Math.PI:0):-side*Math.PI/2);
                        if(b.alongX())exitZ=side*speed;else exitX=side*speed;
                        if(!a.flat())exitY=vy;
                        return b.type;
                    }
                }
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
