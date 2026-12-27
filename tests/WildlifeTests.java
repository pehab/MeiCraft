package de.meiapps.meicraft;

public final class WildlifeTests {
    public static void main(String[] args){
        World w=World.emptyOnlineTile(777);
        for(int i=24;i<72;i++)for(int j=24;j<72;j++)w.set(i,10,j,i<36?10:1);
        Wildlife first=w.wildlife,peer=new Wildlife();
        first.tick(w,1000);peer.tick(w,1000);
        int kinds=0;
        for(int i=0;i<first.nearby.size();i++){
            Wildlife.Animal a=first.nearby.get(i),b=peer.nearby.get(i);
            kinds|=1<<a.kind;
            if(a.px!=b.px||a.pz!=b.pz||a.kind!=b.kind)throw new AssertionError("different habitats");
            for(int t=0;t<20000;t+=33){
                a.pose(t);
                if(w.get((int)a.px,10,(int)a.pz)!=(a.kind==Wildlife.DUCK?10:1))throw new AssertionError("left habitat");
            }
        }
        if(kinds!=7||first.nearby.size()>25)throw new AssertionError("species or budget");
        for(int i=24;i<72;i++)for(int j=24;j<72;j++)w.set(i,11,j,3);
        first.tick(w,4000);
        if(!first.nearby.isEmpty())throw new AssertionError("blocked habitat");
        System.out.println("Wildlife tests passed");
    }
}
