package de.meiapps.meicraft;

public final class WildlifeTests {
    static void pets()throws Exception{
        int[] counts=new int[5];
        for(int seed=1;seed<=100;seed++)for(int x=0;x<10;x++)for(int z=0;z<10;z++){
            int kind=Wildlife.species(seed,x,z,false);
            int chance=Math.floorMod(Materials.hash(seed,x,73,z),100);
            int roll=Math.floorMod(Materials.hash(seed,x,97,z),100);
            int previous=chance>=60?-1:roll<45?Wildlife.SHEEP:roll<85?Wildlife.HARE:roll<95?Wildlife.DOG:Wildlife.CAT;
            if(kind!=previous&&(kind!=-1||previous!=Wildlife.HARE&&previous!=Wildlife.DOG))
                throw new AssertionError("unrelated habitat changed");
            if(kind>=0)counts[kind]++;
            if(Wildlife.species(seed,x,z,true)==Wildlife.DUCK)counts[Wildlife.DUCK]++;
        }
        int land=counts[0]+counts[1]+counts[3]+counts[4];
        if(land<4950||land>5550||counts[1]<1650||counts[1]>1950||counts[2]<7700||counts[2]>8300||counts[3]<360||counts[3]>540||
            counts[4]<200||counts[4]>400)throw new AssertionError("habitat weights");
        System.out.println("Habitat sample "+java.util.Arrays.toString(counts));
        World w=World.emptyOnlineTile(777);w.story=w.online=false;
        for(int x=12;x<72;x++)for(int z=12;z<72;z++)w.set(x,10,z,1);
        w.x=26.5f;w.z=26.5f;w.y=12.61f;
        int id=Pets.id(26,26);
        Pets.Pet dog=new Pets.Pet(id,Wildlife.DOG,1,"Flocke",Pets.FOLLOW,26,10,26);
        w.pets.install(w,dog);
        for(int i=0;i<80;i++){w.x+=.05f;w.wildlife.tick(w,1000+i*50);}
        if(dog.px<28||w.wildlife.nearby.stream().filter(a->Pets.id(a.x,a.z)==id).count()!=1)
            throw new AssertionError("follow without duplicate");
        Pets.Pet stay=dog.change(1,"Fiffi",Pets.WAIT);
        w.pets.install(w,stay);
        World copy=World.decode(w.encode());Pets.Pet saved=copy.pets.all.get(id);
        if(!saved.encode().equals(stay.encode()))throw new AssertionError("restore pet");
        copy.x+=10;copy.wildlife.tick(copy,7000);
        if(saved.px!=saved.x+.5f||saved.mode!=Pets.WAIT)throw new AssertionError("stay");
        try{saved.change(9,"Nein",Pets.FOLLOW);throw new AssertionError("foreign command");}catch(IllegalArgumentException ok){}
        Pets.Pet loose=saved.change(1,"Mäuschen 🐾",Pets.ROAM);
        copy.pets.install(copy,loose);
        for(int i=0;i<50;i++)copy.wildlife.tick(copy,7100+i*50);
        if(loose.px==saved.px&&loose.pz==saved.pz)throw new AssertionError("explore");
        if(!Pets.decode(copy,loose.encode()).name.equals(loose.name))throw new AssertionError("Unicode");
        OnlineChange c=new OnlineChange(1,0,8,1,8,3,false,OnlineWorld.randomId(),"","parent",loose.encode());
        OnlineChange.decode(c.encode(),"parent");
        World peer=World.onlineSpace(777,3);
        peer.pets.metadata(peer,8,1,8,loose.encode());
        if(!peer.pets.reserved(8,1,8)||peer.pets.all.size()!=1)throw new AssertionError("shared pet");
        peer.pets.metadata(peer,8,1,8,"user");
        if(peer.pets.reserved(8,1,8)||!peer.pets.all.isEmpty())throw new AssertionError("release");
    }
    static void encounters()throws Exception{
        World w=World.emptyOnlineTile(0);
        for(int x=0;x<96;x++)for(int z=0;z<96;z++)w.set(x,14,z,1);
        w.set(4,14,4,4);
        if(Habitats.species(w,4,14,4,0,false)==Habitats.CAMEL)throw new AssertionError("camel outside desert");
        w.terrainVersion=4;
        if(Habitats.species(w,4,14,4,0,false)!=Habitats.CAMEL)throw new AssertionError("desert camel");
        w.set(4,14,4,12);
        if(Habitats.species(w,4,14,4,0,false)!=Habitats.FOX)throw new AssertionError("snow fox");
        w.set(4,14,4,10);w.set(4,13,4,10);w.set(3,14,4,4);
        if(Habitats.species(w,4,14,4,0,false)!=Habitats.FISH||Habitats.species(w,3,14,4,0,false)!=Habitats.TURTLE||
            Habitats.species(w,5,14,4,0,false)!=Habitats.FROG)throw new AssertionError("pond");
        Weather peerSky=new Weather();
        for(long time:new long[]{0,449999,465000,480000,689999,705000,720000}){
            w.weather.tick(0,time);
            peerSky.tick(0,time+720000);
            if(peerSky.light(w)!=w.weather.light(w)||!peerSky.phase().equals(w.weather.phase()))
                throw new AssertionError("independent online clocks");
            boolean night=time>=480000&&time<690000;
            if(w.weather.dark(w)!=night||night&&w.weather.light(w)>.4f)throw new AssertionError("online night");
            w.wildlife.tick(w,time);
            boolean lights=w.wildlife.nearby.stream().anyMatch(a->a.kind==Habitats.FIREFLY);
            if(lights!=night)throw new AssertionError("online fireflies");
        }
        w.weather.tick(0,350000);
        if(Habitats.species(w,5,14,4,0,false)!=Habitats.RAIN_FROG||w.weather.rainbow)throw new AssertionError("rain frog");
        if(Habitats.species(w,48,14,48,0,true)!=Habitats.FIREFLY)throw new AssertionError("night");
        for(int i=0;i<6;i++){
            long now=395000+i*480000L;
            w.weather.tick(0,now);w.wildlife.tick(w,now);
            Wildlife peer=new Wildlife();w.x=70;peer.tick(w,now);
            if(!w.weather.rainbow||w.wildlife.bow.x!=peer.bow.x||w.wildlife.bow.z!=peer.bow.z)throw new AssertionError("shared endpoint");
            long count=w.wildlife.nearby.stream().filter(a->a.kind==Habitats.UNICORN).count();
            if(count!=(i%3==0?1:0))throw new AssertionError("unique unicorn");
            w.weather.tick(0,now+90000);w.wildlife.tick(w,now+90000);
            if(w.wildlife.bow!=null||w.wildlife.nearby.stream().anyMatch(a->a.kind==Habitats.UNICORN))throw new AssertionError("rainbow expired");
        }
        Discovery d=new Discovery();
        for(int i=0;i<5;i++)d.look(Habitats.entry(Habitats.UNICORN),.1f);
        long bits=d.take();
        if(!Discovery.won(bits,6)||Discovery.count(bits,2)!=0||Discovery.count(bits,3)!=1)throw new AssertionError("wild discovery");
    }
    public static void main(String[] args)throws Exception{
        pets();
        encounters();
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
        for(Wildlife.Animal a:first.nearby){
            first.tick(w,1100);
            w.x=a.px;w.z=a.pz+2;w.y=a.py+(a.kind==Wildlife.SHEEP?.5f:.35f);
            w.yaw=0;w.pitch=0;
            if(first.target(w)==a){
                if(first.pet(w,1100)==null)throw new AssertionError("pet");
                first.tick(w,1150);
                if(first.nearby.stream().noneMatch(animal->animal.joy>0))throw new AssertionError("animal reaction");
                w.set((int)w.x,(int)w.y,(int)(w.z-1),3);
                if(first.target(w)==a)throw new AssertionError("through wall");
                w.set((int)w.x,(int)w.y,(int)(w.z-1),0);
                break;
            }
        }
        if(first.friend==null)throw new AssertionError("no animal");
        Weather rain=new Weather();rain.tick(777,340000);
        if(rain.rain!=1||rain.cloud!=1||!rain.exposed(w,50,12,50))throw new AssertionError("rain");
        w.set(50,16,50,8);
        if(rain.exposed(w,50,12,50))throw new AssertionError("roof");
        rain.tick(777,480000);
        if(rain.rain!=0||rain.cloud!=0)throw new AssertionError("sun");
        if((kinds&7)!=7||first.nearby.size()>25)throw new AssertionError("species or budget");
        for(int i=24;i<72;i++)for(int j=24;j<72;j++)w.set(i,11,j,3);
        first.tick(w,4000);
        if(!first.nearby.isEmpty())throw new AssertionError("blocked habitat");
        System.out.println("Wildlife tests passed");
    }
}
