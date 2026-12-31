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
    static void zoo()throws Exception{
        long book=Discovery.range(0,Discovery.END);
        World w=World.emptyOnlineTile(777);w.online=w.story=false;
        for(int x=10;x<80;x++)for(int z=40;z<=44;z++)w.set(x,14,z,1);
        for(int x=29;x<=31;x++)w.set(x,14,42,10);
        for(int y=15;y<=18;y++)w.set(66,y,42,5);
        for(int x=65;x<=67;x++)for(int z=41;z<=43;z++)if(x!=66||z!=42)w.set(x,19,z,8);
        try{Zoo.place(w,0,Habitats.FISH,new int[]{30,14,42},null);throw new AssertionError("locked animal");}
        catch(IllegalArgumentException expected){}
        try{Zoo.place(w,book,Habitats.FISH,new int[]{32,14,42},null);throw new AssertionError("dry fish");}
        catch(IllegalArgumentException expected){}
        for(int kind=0;kind<=Habitats.CHAMELEON;kind++){
            int x=10+kind*4;
            Pets.Pet p=Zoo.place(w,book,kind,new int[]{x,kind==Habitats.CHAMELEON?16:14,42},null);
            w.pets.install(w,p);
            if(!Zoo.known(book,kind)||!Zoo.validId(p.id,kind))throw new AssertionError("all zoo species");
        }
        try{Zoo.place(w,book,Habitats.UNICORN,new int[]{15,14,42},null);throw new AssertionError("duplicate unicorn");}
        catch(IllegalArgumentException expected){}
        w=World.decode(w.encode());
        if(w.pets.all.size()!=15)throw new AssertionError("zoo after restart");
        w.weather.tick(0,400000);w.wildlife.tick(w,400000);
        if(w.wildlife.nearby.stream().anyMatch(a->a.pet==null&&a.kind==Habitats.UNICORN))
            throw new AssertionError("wild duplicate at rainbow");
        for(Pets.Pet p:w.pets.all.values()){
            float bottom=100,top=-1;
            for(int t=0;t<15000;t+=100){
                p.pose(w,t);
                if(p.kind==Habitats.FISH&&(p.model.py>=15||w.get((int)p.px,14,(int)p.pz)!=10))
                    throw new AssertionError("fish left water");
                bottom=Math.min(p.py,bottom);top=Math.max(p.py,top);
            }
            if(p.kind==Habitats.CHAMELEON&&(bottom<15||top>=19||top-bottom<3))throw new AssertionError("climbing "+bottom+" "+top+" "+p.y);
        }
        World desert=World.fresh(1,false,2);desert.x=24;desert.z=31;
        Zoo.trees(desert,desert.wildlife);
        if(desert.wildlife.nearby.isEmpty())throw new AssertionError("oasis has no climber");
        for(Wildlife.Animal a:desert.wildlife.nearby)if(desert.get(a.x,a.y,a.z)!=5||OnlineTerrain.oasis(desert.seed,a.x,a.z)>15)
            throw new AssertionError("oasis habitat");
        desert.terrainVersion=2;desert.wildlife.nearby.clear();Zoo.trees(desert,desert.wildlife);
        if(!desert.wildlife.nearby.isEmpty())throw new AssertionError("outside desert");
    }
    static void rooms()throws Exception{
        World w=World.emptyOnlineTile(777);w.online=w.story=false;
        for(int i=0;i<Furniture.NAMES.length;i++){
            int x=20+i;
            w.set(x,14,32,9);
            Furniture.Item p=w.home.make(w,x,14,32,i,2,1);
            w.home.validate(w,null,p);w.home.install(w,w.idx(x,14,32),p);
            if(w.mine(x,14,32)||w.place(x,15,32,3))throw new AssertionError("protect floor and furniture");
        }
        int door=w.idx(26,14,32),chest=w.idx(31,14,32);
        Furniture.Item panel=w.home.all.get(door);
        if(!w.collides(26.5f,16.61f,32.5f))throw new AssertionError("closed door");
        w.home.install(w,door,panel.style(2,1,true,0));
        if(w.collides(26.5f,16.61f,32.5f))throw new AssertionError("open door");
        w.progress.inventory[5]=11;
        Furniture.Item full=w.home.all.get(chest).transfer(w.progress,5,10);
        w.home.install(w,chest,full);
        try{w.home.validate(w,full,null);throw new AssertionError("discarded contents");}catch(IllegalArgumentException expected){}
        try{full.transfer(w.progress,5,10);throw new AssertionError("negative inventory");}catch(IllegalArgumentException expected){}
        w.set(45,14,32,9);
        WorldArt.Mark art=new WorldArt.Mark(45,14,32,9,0,1,1,"Bild",2).frame(true);
        w.art.put(w,art);
        w=World.decode(w.encode());
        if(!w.art.marks.get(w.idx(45,14,32)).framed||!w.home.all.get(door).on||w.home.all.size()!=Furniture.NAMES.length)throw new AssertionError("rooms after restart");
        if(w.progress.inventory[5]!=1||w.home.all.get(chest).transfer(w.progress,5,-10).total()!=0||w.progress.inventory[5]!=11)
            throw new AssertionError("chest stock conservation");
        if(Discovery.END>63||Discovery.furnishing(full)!=Discovery.END-1)throw new AssertionError("home catalog");
    }
    static void rejected(World w,Pets.Pet first,long now){
        try{Zoo.offspring(w,first,now);throw new AssertionError("unexpected baby "+first.kind);}
        catch(IllegalArgumentException expected){}
    }
    static void nurseries()throws Exception{
        long now=1798600000000L;
        int[] floor={1,1,1,1,9,10,6,1,4,1,1,0,4,12,5};
        int[] nearby={0,0,0,9,5,4,5,10,10,0,0,0,0,5,6};
        for(int k=0;k<=Habitats.CHAMELEON;k++){
            World w=World.emptyOnlineTile(777);w.online=w.story=false;
            int ground=k==Habitats.FISH?10:k==Habitats.CHAMELEON?5:3;
            w.set(20,14,20,ground);w.set(23,14,20,ground);
            Pets.Pet first=Zoo.place(w,-1L,k,new int[]{20,14,20},null);
            w.pets.install(w,first);
            rejected(w,first,now);
            if(k==Habitats.UNICORN){
                if(Zoo.breedable(k))throw new AssertionError("unique unicorn");
                continue;
            }
            Pets.Pet second=Zoo.place(w,-1L,k,new int[]{23,14,20},null);
            w.pets.install(w,second);
            w.set(21,14,20,floor[k]);
            rejected(w,first,now);
            if(nearby[k]!=0)w.set(19,14,22,nearby[k]);
            else{
                int plant=k==Habitats.CAMEL?Garden.BUSH:k==Habitats.FIREFLY?Garden.FLOWER:k==Habitats.RAIN_FROG?Garden.LILY:0;
                w.set(19,14,22,plant==Garden.LILY?10:1);
                w.set(19,14,23,10);
                w.garden.plots.put(w.idx(19,14,22),w.garden.plant(w,19,14,22,plant,now-3600000));
            }
            w.set(21,14,20,0);rejected(w,first,now);
            w.set(21,14,20,floor[k]);
            w.pets.install(w,new Pets.Pet(second.id,k,2,"Gast",Pets.ZOO,23,14,20));
            rejected(w,first,now);
            w.pets.install(w,second);
            Pets.Pet baby=Zoo.offspring(w,first,now);
            if(baby.kind!=k||baby.x!=21||baby.owner!=first.owner)throw new AssertionError("wrong baby "+k);
            w.pets.install(w,baby);
            rejected(w,baby,now+600000);
            Pets.Pet saved=World.decode(w.encode()).pets.all.get(baby.id);
            if(saved.born!=now||saved.size(now+129599999)>=1||saved.size(now+129600000)!=1)throw new AssertionError("growth "+k);
        }
    }
    static void oldGrowth()throws Exception{
        World w=World.emptyOnlineTile(777);w.online=w.story=false;
        long now=1798600000000L;
        w.set(20,14,20,1);w.set(19,14,20,10);
        String tag=Garden.PREFIX+"0_1_"+now+"_2";
        w.garden.metadata(w,20,14,20,1,tag);
        Pets.Pet sheep=new Pets.Pet(Zoo.FIRST+1,Wildlife.SHEEP,1,"Wölkchen",Pets.ZOO,22,14,20).ageFrom(now);
        sheep.legacyAge=true;w.pets.install(w,sheep);
        World copy=World.decode(w.encode());
        Garden.Plot old=copy.garden.plots.get(copy.idx(20,14,20));
        if(!tag.equals(old.encode())||old.stage(copy,now+45000)!=3)throw new AssertionError("2.x crop");
        Garden.Plot next=old.harvest(copy,now+45000);
        if(next.remaining(copy,now+45000)!=3600000||next.basket!=3)throw new AssertionError("new harvest cycle");
        Pets.Pet saved=copy.pets.all.get(sheep.id);
        if(!saved.encode().equals(sheep.encode())||saved.change(1,"Wolle",Pets.ZOO).remaining(now+600000)!=0)
            throw new AssertionError("2.x lamb");
    }
    static void garden()throws Exception{
        World w=World.emptyOnlineTile(777);w.online=w.story=false;
        for(int x=10;x<24;x++)for(int z=40;z<=44;z++)w.set(x,14,z,1);
        long now=1798600000000L;
        Garden.Plot wheat=w.garden.plant(w,12,14,42,0,now);
        int key=w.idx(12,14,42);
        w.garden.plots.put(key,wheat);
        if(wheat.stage(w,now+7199999)>=3||wheat.stage(w,now+7200000)!=3)throw new AssertionError("dry crop");
        w.set(11,14,42,10);
        if(wheat.stage(w,now+3599999)==3||wheat.stage(w,now+3600000)!=3)throw new AssertionError("wet crop");
        Garden.Plot tree=w.garden.plant(w,22,14,42,Garden.TREE,now);
        if(tree.stage(w,now+14399999)==3||tree.stage(w,now+14400000)!=3)throw new AssertionError("dry tree");
        w.set(23,14,42,10);
        if(tree.stage(w,now+7199999)==3||tree.stage(w,now+7200000)!=3)throw new AssertionError("wet tree");
        Garden.Plot hive=w.garden.plant(w,18,14,42,Garden.HIVE,now);
        if(hive.stage(w,now+90000)!=0)throw new AssertionError("no pollination");
        w.garden.plots.put(w.idx(19,14,42),w.garden.plant(w,19,14,42,Garden.FLOWER,now));
        if(hive.stage(w,now+90000)!=3)throw new AssertionError("honey");
        Pets.Pet sheep=Zoo.place(w,1,0,new int[]{14,14,42},null);
        w.pets.install(w,sheep);
        try{Zoo.offspring(w,sheep,now+3601000);throw new AssertionError("no partner");}
        catch(IllegalArgumentException expected){}
        w.pets.install(w,Zoo.place(w,1,0,new int[]{16,14,42},null));
        Pets.Pet child=Zoo.offspring(w,sheep,now+3601000);
        w.pets.install(w,child);
        try{Zoo.offspring(w,sheep,now+3602000);throw new AssertionError("second baby");}
        catch(IllegalArgumentException expected){}
        Garden.Plot picked=wheat.harvest(w,now+3603000);
        w.garden.plots.put(key,picked);
        World copy=World.decode(w.encode());
        Pets.Pet saved=copy.pets.all.get(child.id);
        if(saved.size(now+3605000)>=1||saved.size(now+133201000)!=1||copy.garden.plots.get(key).basket!=1)
            throw new AssertionError("age and harvest persistence");
        OnlineChange c=new OnlineChange(1,0,12,14,42,1,false,OnlineWorld.randomId(),"","parent",picked.encode());
        World peer=World.onlineSpace(777,3);
        peer.garden.metadata(peer,108,14,42,1,OnlineChange.decode(c.encode(),"parent").nature);
        if(peer.garden.plots.get(peer.idx(108,14,42)).basket!=1)throw new AssertionError("online plot");
        copy.set(12,14,42,0);
        if(copy.garden.plots.containsKey(key))throw new AssertionError("removed soil");
    }
    public static void main(String[] args)throws Exception{
        rooms();garden();nurseries();oldGrowth();
        zoo();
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
