package de.meiapps.meicraft;

public final class WorldArtTests {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static WorldArt.Mark gate(World w,int x,boolean alongX,long stamp){
        for(int i=-2;i<=2;i++)for(int j=0;j<=4;j++)
            w.set(x+(alongX?i:0),40-j,40+(alongX?0:i),j==0&&i==0?20:j==0||j==4||Math.abs(i)==2?18:0);
        WorldArt.Mark m=w.art.frame(w,x,37,40,stamp);check(m!=null);
        w.art.put(w,m);return m;
    }
    static WorldArt.Mark flat(World w,int x,int y,int edge,long time){
        int ax=new int[]{0,0,-2,2}[edge],az=new int[]{-2,2,0,0}[edge];
        for(int i=-2;i<=2;i++)for(int j=-2;j<=2;j++){
            boolean rim=Math.max(Math.abs(i),Math.abs(j))==2;
            w.set(x+i,y,40+j,i==ax&&j==az?20:rim?18:0);
        }
        WorldArt.Mark m=w.art.frame(w,x+1,y,39,time);
        check(m!=null&&m.face==-3-edge&&m.centerX()==x+.5f&&m.centerZ()==40.5f&&m.onRing(x+ax,y,40+az));
        check(!m.onRing(x,y,40));w.art.put(w,m);return m;
    }
    static void horizontal(long now)throws Exception{
        for(int edge=0;edge<4;edge++){
            World w=World.emptyOnlineTile(777);w.online=false;
            WorldArt.Mark floor=flat(w,20,30,edge,now);
            WorldArt.Mark wall=gate(w,50,true,now+1);
            w.art.refresh(w,now);check(w.art.pairs.get(floor)==wall);
            World copy=World.decode(w.encode());check(copy.art.pairs.size()==2);
            w.x=20.5f;w.z=40.5f;w.y=32;
            check(w.art.travel(w,0,-19,0)==20&&w.art.exitZ==-19&&w.art.exitY==0);
            check(w.art.travel(w)==0);
            w.z=40.8f;check(w.art.travel(w,0,0,-6)==20&&w.art.exitY==-6&&w.y<30);
            check(w.art.travel(w)==0);
            w.y=30.4f;check(w.art.travel(w,0,5,0)==20&&w.art.exitZ==5);
            w.set(40-floor.x,30,80-floor.z,0);
            w.art.refresh(w,now);check(w.art.gates.size()==1);
        }
        World w=World.emptyOnlineTile(55);w.online=false;
        flat(w,10,20,0,now);flat(w,10,40,1,now+1);w.art.refresh(w,now);
        w.x=10.5f;w.z=40.5f;
        for(int i=0;i<3;i++){
            w.y=22;check(w.art.travel(w,0,-20,0)==20&&w.art.exitY==-20&&w.y<40);
            check(w.art.travel(w)==0);
        }
        for(int x=9;x<=11;x++)for(int z=39;z<=41;z++)w.set(x,39,z,3);
        w.y=22;check(w.art.travel(w,0,-12,0)==20&&w.art.exitY==12&&w.y>42);
        check(w.art.travel(w)==0);
        for(int x=9;x<=11;x++)for(int z=39;z<=41;z++)w.set(x,41,z,3);
        w.y=22;check(w.art.travel(w,0,-12,0)==-1&&w.y==22);
    }
    static WorldArt.Mark rectangle(World w,int x,int face,int width,int height,int left,long now){
        WorldArt.Mark shape=new WorldArt.Mark(x,30,40,20,face,now,0,"",0,width,height,left);
        for(int i=-left-1;i<=width-left;i++)for(int j=0;j<=height+1;j++)
            w.set(shape.atX(i,j),shape.atY(j),shape.atZ(i,j),i==0&&j==0?20:shape.rim(i,j)?18:0);
        return w.art.frame(w,shape.atX(-left,height),shape.atY(height),shape.atZ(-left,height),now);
    }
    static void sizes(long now)throws Exception{
        World w=World.emptyOnlineTile(777);
        for(int face=-1;face>=-6;face--)for(int width=1;width<=10;width++)for(int height=1;height<=10;height++){
            if(width*height<2)continue;
            java.util.Arrays.fill(w.blocks,(byte)0);
            int left=width-1;
            WorldArt.Mark m=rectangle(w,40,face,width,height,left,now);
            check(m!=null&&m.face==face&&m.width==width&&m.height==height&&m.left==left);
            check(m.onRing(m.atX(-width,height+1),m.atY(height+1),m.atZ(-width,height+1)));
            check(!m.onRing(m.atX(0,1),m.atY(1),m.atZ(0,1)));
            String tag=m.bound(123).encode();
            check(WorldArt.special(tag));
            w.art.update(w,40,30,40,20,tag);
            WorldArt.Mark restored=w.art.marks.get(w.idx(40,30,40));
            check(restored.valid(w)&&restored.owner==123&&restored.encode().equals(tag));
        }
        w=World.emptyOnlineTile(123);w.online=false;
        WorldArt.Mark small=rectangle(w,15,-1,2,1,0,now);
        WorldArt.Mark big=rectangle(w,50,-3,10,10,4,now+1);
        w.art.put(w,small);w.art.put(w,big);w.art.refresh(w,now);
        check(w.art.pairs.get(small)==big);
        World copy=World.decode(w.encode());check(copy.art.pairs.size()==2);
        for(int x=46;x<=55;x++)for(int z=41;z<=50;z++)if(x!=46||z!=50)w.set(x,29,z,3);
        w.x=16.5f;w.y=30.61f;w.z=41.29f;
        check(!w.collides(w.x,w.y,w.z)&&w.art.travel(w,0,0,-5)==20);
        check(w.x==46.5f&&w.z==50.5f&&w.art.exitY==-5);
        check(w.art.travel(w)==0);
        w.y=31.5f;check(w.art.travel(w,0,-13,0)==20&&w.art.exitZ==-13);
        w.set(45,30,51,0);w.art.refresh(w,now);
        check(w.art.gates.size()==1&&w.art.pairs.isEmpty());
        for(int size:new int[]{1,11}){
            w=World.emptyOnlineTile(99);
            for(int i=0;i<size+2;i++)for(int j=0;j<3;j++)
                if(i==0||j==0||i==size+1||j==2)w.set(20+i,30-j,40,i==1&&j==0?20:18);
            check(w.art.frame(w,21,29,40,now)==null);
        }
    }
    public static void main(String[] args)throws Exception{
        World w=new World(22);long now=System.currentTimeMillis();
        sizes(now);horizontal(now);
        WorldArt.Mark a=gate(w,10,true,now),b=gate(w,30,false,now+1),c=gate(w,50,true,now+2),d=gate(w,70,true,now+3);
        w.art.refresh(w,now);check(w.art.pairs.get(a)==b&&!w.art.pairs.containsKey(c)&&!w.art.pairs.containsKey(d));
        w.x=10.5f;w.z=40.7f;w.y=38.61f;
        for(int side:new int[]{29,31})for(int z=39;z<=41;z++)w.set(side,38,z,3);
        check(w.art.travel(w)==-1&&w.x==10.5f);
        w.set(29,38,40,0);
        for(int floor:new int[]{0,10,15,3}){
            w.z=42;w.art.travel(w);w.x=10.5f;w.z=40.7f;w.y=38.61f;
            w.set(29,36,40,floor);
            check(w.art.travel(w)==20&&w.x==29.5f&&w.y==38.61f&&w.z==40.5f);
        }
        w.z=42;w.art.travel(w);w.x=10.5f;w.z=40.7f;
        w.set(29,37,40,3);
        check(w.art.travel(w)==20&&w.y==39.61f);
        w.z=42;w.art.travel(w);w.x=10.5f;w.z=40.7f;w.y=38.61f;
        w.set(29,37,40,10);
        check(w.art.travel(w)==20&&w.x==29.5f&&!w.collides(w.x,w.y,w.z));
        w.x=30.5f;check(w.art.travel(w)==0);
        w.set(30,38,42,0);w.art.refresh(w,now);check(w.art.pairs.get(a)==c);
        w.set(8,38,38,3);
        WorldArt.Mark tag=new WorldArt.Mark(8,38,38,3,5,now,42,"Mia 🐱",15);
        w.art.put(w,tag);
        World copy=World.decode(w.encode());check(copy.art.gates.size()==3&&copy.art.pairs.size()==2);
        check(copy.art.marks.get(copy.idx(8,38,38)).name.equals(tag.name));
        copy.art.refresh(copy,now+WorldArt.DAY);check(copy.art.marks.size()==3);
        w.set(8,38,38,0);check(w.art.marks.size()==3);
        for(WorldArt.Mark mark:new WorldArt.Mark[]{a,b,tag}){
            String key=mark.encode();check(WorldArt.special(key));
            OnlineChange event=new OnlineChange(1,0,10,40,40,20,false,OnlineWorld.randomId(),"","actor",key);
            check(OnlineChange.decode(event.encode(),"actor").nature.equals(key));
        }
        System.out.println("WorldArtTests OK");
    }
}
