package de.meiapps.meicraft;
import static de.meiapps.meicraft.Ships.*;
public final class ShipTests {
    static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}
    static void reject(Runnable r){try{r.run();throw new AssertionError("Should reject");}catch(IllegalArgumentException good){}}
    static World sea(){
        World w=World.emptyOnlineTile(123);w.online=w.story=false;
        for(int i=10;i<60;i++)for(int k=10;k<60;k++)w.set(i,12,k,10);
        for(int i=20;i<=24;i++)for(int k=20;k<=26;k++)w.set(i,13,k,9);
        w.x=22.5f;w.z=23.5f;w.y=15.61f;w.flying=false;return w;
    }
    public static void main(String[] args)throws Exception{
        World legacy=sea();
        check(World.decode(legacy.encode()).ships.all.isEmpty(),"legacy save without ships");
        World w=sea();w.set(19,13,19,3);
        Hull hull=scan(w,22,13,23);
        check(hull.parts.size()==35,"only face connections");
        w.set(19,13,20,9);
        for(int y=1;y<=12;y++)w.set(19,y,19,3);
        w.blocks[w.idx(19,0,19)]=3;
        reject(()->scan(w,22,13,23));
        w.set(19,13,20,0);
        reject(()->scan(w,30,12,30));
        int dry=key(21,14,22),wet=key(19,13,23);
        Hull h=hull.cargo(w,dry,true).cargo(w,wet,true);
        check(h.lava.size()==2&&h.thrust(w)==0,"even wet cargo is passive");
        w.set(20,13,23,Materials.EMBER);
        check(h.thrust(w)==1,"ember on water");
        w.set(20,12,23,0);check(h.thrust(w)==0,"engine loses water");w.set(20,12,23,10);
        w.set(23,13,23,Materials.EMBER);check(h.thrust(w)==2,"two engines");
        w.set(23,13,23,9);
        World loaded=sea();loaded.set(20,13,23,Materials.EMBER);loaded.set(20,14,23,Materials.EMBER);
        loaded.place(21,14,22,15);loaded.place(21,15,22,15);
        Hull cargo=scan(loaded,22,13,23);
        check(cargo.lava.size()==2&&cargo.thrust(loaded)==1,"dry ember and stacked cargo");
        cargo.loadDeck(loaded);loaded.ships.update(loaded,cargo.helm,cargo.encode());
        check(loaded.get(21,14,22)==0&&loaded.nature.active.isEmpty(),"no duplicate source");
        reject(()->cargo.cargo(loaded,dry,false));
        check(cargo.cargo(loaded,key(21,15,22),false).cargo(loaded,dry,false).lava.isEmpty(),"unload stack");
        reject(()->h.cargo(w,key(44,14,44),true));
        w.ships.update(w,h.helm,h.encode());
        check(w.ships.aboard(w)!=null&&w.collides(w.x,w.y-.1f,w.z),"deck");
        check(w.machines.hidden.cardinality()==35,"source hidden");
        check(!w.set(20,13,20,0),"source reserved");
        check(h.fits(w,1,0),"waterway");
        w.set(25,13,21,3);check(!h.fits(w,1,0),"shore");w.set(25,13,21,0);
        h.dx=4;w.ships.update(w,h.helm,h.encode());
        for(int i=0;i<60;i++)w.ships.step(w,.05f);
        check(Math.abs(w.x-26.5f)<.001f&&w.ships.aboard(w)!=null,"ride without helm");
        check(!w.collides(21.5f,14,21.5f),"empty origin");
        World copy=World.decode(w.encode());Hull arrived=copy.ships.aboard(copy);
        check(arrived!=null&&arrived.dx==4&&arrived.lava.size()==2,"save position and cargo");
        Hull unloaded=arrived.cargo(copy,dry,false);
        check(unloaded.lava.size()==1&&unloaded.thrust(copy)==1,"unload dry cargo");
        reject(()->unloaded.cargo(copy,dry,false));
        w.x=34;h.dx=5;w.ships.update(w,h.helm,h.encode());w.ships.step(w,.5f);
        check(w.x==34,"walk off");
        w.ships.update(w,h.helm,"user");check(w.machines.hidden.isEmpty(),"unregister");
        World peer=sea();peer.online=true;peer.ships.update(peer,h.helm,h.encode());
        check(peer.ships.all.get(h.helm).dx==5,"late join");
        check(h.encode().matches("mech_[A-Za-z0-9_-]{20,140}"),"journal size");
        Hull max=new Hull(key(10,13,10));
        for(int i=10;i<26;i++)for(int k=10;k<20;k++){
            max.parts.add(key(i,13,k));max.lava.add(key(i,14,k));
        }
        check(max.encode().length()<=145&&decode(w,max.helm,max.encode()).lava.size()==160,"maximum cargo");
        OnlineChange c=new OnlineChange(1,0,10,13,10,9,false,OnlineWorld.randomId(),"","parent",max.encode());
        check(OnlineChange.decode(c.encode(),"parent").nature.equals(max.encode()),"journal codec");
        System.out.println("Ship tests passed");
    }
}
