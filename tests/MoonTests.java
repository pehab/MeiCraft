package de.meiapps.meicraft;

import java.io.IOException;
import java.util.Arrays;

public final class MoonTests {
    static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    static void secrets()throws Exception{
        for(int n=0;n<16;n++){
            long seed=n*7542134235L;
            World base=Moon.tile(seed,0,0),w=Moon.tile(seed,0,0);
            w.online=false;w.story=false;w.nature.cavesAdded=true;
            Moon.Site[] sites=Moon.sites(seed);
            ResourceRetrofit.Space online=new ResourceRetrofit.Space(){
                public int get(int x,int y,int z){return base.get(x,y,z);}
                public boolean touched(int x,int y,int z){return false;}
                public boolean occupied(int x,int y,int z){return false;}
            };
            Moon.explore(w);
            for(Moon.Site site:sites){
                check(site!=null,"all four lunar sites");
                java.util.List<ResourceRetrofit.Cell> changes=site.plan(base,online,false);
                check(changes.size()==16,"one online transaction");
                java.util.Set<Integer> keys=new java.util.HashSet<>();
                for(ResourceRetrofit.Cell b:changes){
                    check(keys.add(w.idx(b.x,b.y,b.z)),"unique journal keys");
                    check(w.get(b.x,b.y,b.z)==b.type,"same entrance and inlay offline and online");
                }
                for(int d=0;d<=4;d++){
                    w.x=site.a(d,0)+.5f;w.z=site.c(d,0)+.5f;w.y=site.floor+2.61f;
                    check(!w.collides(w.x,w.y,w.z)&&w.solid((int)w.x,site.floor,(int)w.z),"walkable two-way path");
                    check(site.inside(w)==(d>=3),"discover only on entry");
                }
                check(w.get(site.a(3,2),site.floor+1,site.c(3,2))==Moon.RELICS[site.kind][0],"treasure");
                w.set(site.a(3,2),site.floor+1,site.c(3,2),0);
            }
            byte[] after=w.blocks.clone();Moon.explore(w);
            check(Arrays.equals(after,w.blocks),"no respawn after mining");
        }
        // Simulate a 4.0 pair with a player build in one prospective site.
        World home=World.settled(73,false,0),old=Moon.tile(home.seed^Moon.SALT,0,0);
        old.online=false;old.story=false;old.nature.cavesAdded=true;old.progress.onlineTools=false;
        Moon.Site s=Moon.sites(old.seed)[0];old.set(s.x,33,s.z,8);
        old.partner=home.singleSave();
        World loaded=World.decodeLocal(old.encode());
        check(loaded.get(s.x,33,s.z)==8&&loaded.get(s.a(3,0),s.floor+1,s.c(3,0))!=0,"skip entire developed site");
        Moon.Site other=Moon.sites(old.seed)[1];
        check(loaded.get(other.a(3,0),other.floor+1,other.c(3,0))==0,"retrofit untouched old moon");
        check(Arrays.equals(loaded.blocks,World.decodeLocal(loaded.encode()).blocks),"stable after reopen");
    }
    public static void main(String[] args)throws Exception{
        secrets();
        for(boolean story:new boolean[]{false,true}){
            World home=World.settled(492,story,0);
            home.set(26,38,28,7);home.progress.inventory[Materials.COAL]=9;
            byte[] old=home.encode();
            World away=Moon.cross(World.decode(old));
            check(away.moon&&away.story==story&&away.get(48,19,48)==9&&!away.progress.onlineTools,"landing");
            check(!away.collides(away.x,away.y,away.z),"landing zone");
            Ships.Hull rocket=Ships.scan(away,48,19,48,false,true,false,true);
            Ships.Hull rover=Ships.scan(away,54,19,48,true);
            check(rocket.rocket!=null&&rover.road&&rover.parts.size()==5,"assembled return rocket and rover");
            away.ships.update(away,rover.helm,rover.encode());
            away.ships.update(away,rocket.helm,rocket.encode());
            away.set(29,31,34,8);away.progress.inventory[Materials.COAL]--;
            byte[] both=away.encode();
            World resumed=World.decodeLocal(both);
            check(resumed.moon&&resumed.get(29,31,34)==8&&resumed.ships.all.size()==2,"resume on moon");
            World back=Moon.cross(resumed);
            check(!back.moon&&back.get(26,38,28)==7&&back.progress.inventory[Materials.COAL]==8,"return with belongings");
            World again=Moon.cross(World.decode(back.encode()));
            check(again.get(29,31,34)==8&&again.ships.all.size()==2&&again.seed==away.seed,"second landing at existing base");
            check(Arrays.equals(old,home.encode()),"source unchanged");
            both[both.length-7]^=1;
            try{World.decode(both);throw new AssertionError("corruption accepted");}catch(IOException expected){}
        }
        OnlineWorld home=new OnlineWorld(OnlineWorld.villageId(2),OnlineWorld.randomId());
        OnlineWorld moon=home.satellite();
        check(moon.terrain(2)==Moon.TERRAIN&&OnlineWorld.decode(home.encode()).satellite().encode().equals(moon.encode()),"shared destination");
        check(!new OnlineWorld(home.id,OnlineWorld.randomId()).satellite().encode().equals(moon.encode()),"independent invitation");
        World space=World.onlineSpace(123,2,Moon.TERRAIN);
        check(space.moon&&space.village==null&&space.adventure==null,"no overworld structures");
        World west=OnlineTerrain.region(123,0,2,Moon.TERRAIN),east=OnlineTerrain.region(123,1,2,Moon.TERRAIN);
        World seam=OnlineTerrain.area(123,48,0,Moon.TERRAIN);
        for(int x=0;x<96;x++)for(int z=0;z<96;z++)for(int y=0;y<48;y++)
            check(seam.get(x,y,z)==(x<48?west.get(x+48,y,z):east.get(x-48,y,z)),"continuous terrain");
        System.out.println("Moon travel, shared terrain, rocket, rover and save tests passed");
    }
}
