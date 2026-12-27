package de.meiapps.meicraft;

public final class WorldArtTests {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static WorldArt.Mark gate(World w,int x,boolean alongX,long stamp){
        for(int i=-2;i<=2;i++)for(int j=0;j<=4;j++)
            w.set(x+(alongX?i:0),40-j,40+(alongX?0:i),j==0&&i==0?20:j==0||j==4||Math.abs(i)==2?18:0);
        WorldArt.Mark m=w.art.frame(w,x,37,40,stamp);check(m!=null);
        w.art.put(w,m);return m;
    }
    public static void main(String[] args)throws Exception{
        World w=new World(22);long now=System.currentTimeMillis();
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
