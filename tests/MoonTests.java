package de.meiapps.meicraft;

import java.io.IOException;
import java.util.Arrays;

public final class MoonTests {
    static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    public static void main(String[] args)throws Exception{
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
