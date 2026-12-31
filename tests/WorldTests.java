package de.meiapps.meicraft;
import java.util.*;
import java.io.*;
public final class WorldTests {
 static int count;static void check(boolean b,String m){count++;if(!b)throw new AssertionError(m);}
 static void discovery(){
  World w=World.emptyOnlineTile(9);w.online=w.story=false;w.x=22;w.y=8;w.z=20;
  Discovery d=w.discovery;
  Arrays.fill(w.progress.inventory,999);
  check(d.take()==0,"no collection from stock");
  for(int i=0;i<Discovery.END;i++)check(!Discovery.title(i).isEmpty()&&!Discovery.hint(i).isEmpty(),"catalog "+i);
  for(int i=0;i<4;i++)d.look(2,.1f);
  d.look(-1,0);d.look(2,.1f);check(d.take()==0,"brief glances do not accumulate");
  for(int i=0;i<5;i++)d.look(2,.1f);
  check(d.take()==4,"duck under crosshair");
  d.reaction(w,65,6,20,18,21);d.reaction(w,20,6,20,0,21);
  check(d.take()==0,"remote or placed result is not a recipe");
  w.set(20,5,20,15);w.place(20,6,20,18);
  for(int i=0;i<3;i++)w.materials.step(w);
  check(w.get(20,6,20)==21&&d.take()==(Discovery.bit(25)|Discovery.bit(31)),"ember reaction and result");
  for(int i=0;i<8;i++)d.reaction(w,20,6,20,Discovery.FROM[i],Discovery.TO[i]);
  check(Discovery.count(d.take(),2)==8,"all recipes");
  for(int i=0;i<Discovery.MEDALS.length;i++)check(!Discovery.won(0,i)&&Discovery.won(Discovery.range(0,Discovery.END),i),"medal "+i);
  check(!Discovery.won(8,2)&&Discovery.won(24,2),"both rare species required");
 }
 static Furniture.Item fixture(World w,int x,int y,int z,int type){
  w.set(x,y,z,9);
  Furniture.Item p=w.home.make(w,x,y,z,Furniture.PLAY,type,0);
  w.home.validate(w,null,p);w.home.install(w,w.idx(x,y,z),p);return p;
 }
 static void horizon()throws Exception{
  long seed=421;
  World w=World.onlineSpace(seed,4,10);
  check(w.width==384&&w.depth==384&&w.terrainVersion==Horizon.MOSAIC,"four by four");
  check(OnlineWorld.sectorAt(383.5f,383.5f,4)==15,"outermost sector");
  check(OnlineWorld.visibleSectors(48,48,4,82).length<16,"load only nearby regions");
  Set<Integer> ids=new HashSet<>();
  for(int x=0;x<384;x+=12)for(int z=0;z<384;z+=12){
   int id=Pets.id(x,z);
   check(ids.add(id)&&Pets.column(id)==x/12&&Pets.row(id)==z/12&&(id<Zoo.FIRST||id>=Zoo.FIRST+Zoo.LIMIT),"unique habitat");
  }
  for(int region=15;region>=0;region--){
   World part=OnlineTerrain.region(seed,region,4,10);
   OnlineInventory.install(w,part,region,4);
  }
  for(int z=0;z<384;z++){
   int x=(int)Math.round(Horizon.riverX(seed,z));
   check(w.get(x,12,z)==10,"connected river "+z);
  }
  for(int y=13;y<=27;y++)check(w.get(267,y,211)==10,"waterfall");
  check(w.get(267,12,212)==10,"basin");
  w.village.tick(w,1000);
  check(w.village.people[0].visible,"large village");
  for(Adventure.Site place:w.adventure.sites){place.locate(w);check(place.valid(w),"large treasure");}
  Atlas.Pin outer=new Atlas.Pin(1,383,383,0,0,"★ "+Adventure.PRIZES[1]);
  w.atlas.metadata(w,4,2,4,outer.encode());
  check(Horizon.shared(w)==2,"shared prize");
  try{Atlas.Pin.decode(outer.encode(),288);throw new AssertionError("foreign map");}catch(IOException expected){}
  Pets.Pet pet=new Pets.Pet(Pets.id(372,372),Wildlife.DOG,1,"Bello",Pets.WAIT,380,15,380);
  w.pets.metadata(w,93,1,93,pet.encode());
  check(w.pets.all.containsKey(pet.id),"outer pet");
  check(Horizon.seasonAt(0,17000)==0&&Horizon.seasonAt(4,0)==4,"fixed season");
  for(int i=0;i<8;i++)check(Horizon.seasonAt(5,i*Horizon.PERIOD)==i%4+1,"season cycle");
  check(OnlineChange.decode(new OnlineChange(1,15,95,10,95,3,false,OnlineWorld.randomId(),"","player").encode(),"player").region==15,"journal region 15");
 }
 static void playground()throws Exception{
  World w=World.emptyOnlineTile(777);w.online=w.story=false;
  for(int x=5;x<40;x++)for(int z=5;z<40;z++)w.set(x,8,z,9);
  w.x=10.5f;w.z=10.5f;w.y=10.62f;
  Playground a=w.play;
  fixture(w,10,8,10,Playground.JUMP);
  check(a.bounce(w),"bounce");
  Furniture.Item start=fixture(w,15,8,10,Playground.START);
  fixture(w,18,8,10,Playground.CHECK);fixture(w,21,8,10,Playground.END);
  w.x=15.5f;a.race(w,start);w.x=18.5f;a.tick(w,.1f);
  check(a.start==null,"false start");
  w.x=15.5f;a.race(w,start);a.tick(w,3.1f);
  w.x=21.5f;a.tick(w,1);check(a.start!=null,"missing checkpoint");
  w.x=18.5f;a.tick(w,1);a.tick(w,1);check(a.passed.size()==1,"checkpoint once");
  w.x=21.5f;a.tick(w,1);check(a.start==null&&!a.result.isEmpty(),"finish");
  Furniture.Item lift=fixture(w,12,8,15,Playground.LIFT);
  w.x=12.5f;w.z=15.5f;a.board(w,lift);check(a.ride==null,"unpaired");
  fixture(w,24,8,15,Playground.LIFT);
  w.set(17,11,15,9);
  a.board(w,lift);check(a.ride==lift,"board");
  for(int i=0;i<80;i++)a.move(w,.05f);
  check(a.ride==null&&w.x<17,"wall stops lift");
  w.set(17,11,15,0);w.x=12.5f;w.y=10.62f;
  a.board(w,lift);for(int i=0;i<80;i++)a.move(w,.05f);
  check(a.ride==null&&w.x==24.5f,"arrival");
  Furniture.Item top=fixture(w,12,13,22,Playground.SLIDE);
  fixture(w,24,8,22,Playground.SLIDE);w.x=12.5f;w.z=22.5f;w.y=15.62f;
  a.board(w,top);for(int i=0;i<80;i++)a.move(w,.05f);
  check(a.ride==null&&w.x==24.5f&&w.y<11,"downhill");
  Furniture.Item bottom=a.pairs.get(top);
  for(int x:new int[]{10,13}){
   try{a.destination(w,bottom,x,8,x==10?10:22);throw new AssertionError("invalid destination");}
   catch(IllegalArgumentException expected){check(Playground.valid(w,bottom),"original preserved");}
  }
  w.set(28,15,22,9);
  try{a.destination(w,bottom,28,15,22);throw new AssertionError("slide ends reversed");}
  catch(IllegalArgumentException expected){check(a.pairs.get(top)==bottom,"keep original slide direction");}
  Furniture.Item moved=a.destination(w,bottom,28,8,22);
  a.relocate(w,bottom,moved);a.link(w);
  check(a.pairs.get(top)==moved&&!Playground.valid(w,bottom)&&w.get(24,8,22)==9,"move lower station");
  w.set(14,14,22,9);
  Furniture.Item upper=a.destination(w,top,14,14,22);
  a.relocate(w,top,upper);a.link(w);
  check(a.pairs.get(moved)==upper&&upper.turn==top.turn,"move upper station");
  try{a.destination(w,top,30,8,22);throw new AssertionError("stale station");}catch(IllegalArgumentException expected){}
  Furniture.Item swing=fixture(w,24,8,23,Playground.SWING);
  w.z=23.5f;a.board(w,swing);a.move(w,.5f);check(w.z>24&&w.y>11,"swing arc");a.leave();
  fixture(w,24,8,17,Playground.GOAL);
  w.y=10.62f;w.z=24.5f;w.yaw=0;check(a.spawnBall(w),"pass");
  w.z-=.8f;for(int i=0;i<60;i++)a.tick(w,.04f);
  check(a.score==1&&!a.ball,"goal once");
  World copy=World.decode(w.encode());copy.play.tick(copy,.01f);
  check(copy.play.items.size()==a.items.size()&&copy.play.pairs.size()==4&&copy.play.score==0,"restore fixtures");
 }
 static void villages()throws Exception{
  check(World.decode(World.expedition(166,true,1).encode()).village==null,"preserve pre-village save");
  for(int i=0;i<Village.DEAL.length;i++){
   Story stock=new Story();
   int[] d=Village.DEAL[i];
   stock.craft(Village.FIRST+i);
   check(stock.inventory[d[2]]==0,"no free trade");
   stock.inventory[d[0]]=d[1];stock.inventory[d[2]]=1000000;
   stock.craft(Village.FIRST+i);
   check(stock.inventory[d[0]]==d[1],"no loss if full");
   stock.inventory[d[2]]=0;
   stock.craft(Village.FIRST+i);
   check(stock.inventory[d[0]]==0&&stock.inventory[d[2]]==d[3],"atomic delivery");
  }
  for(int profile=0;profile<4;profile++){
   long seed=420+profile;
   World w=World.settled(seed,true,profile);
   Village v=w.village;
   for(Adventure.Site site:w.adventure.sites){site.locate(w);check(site.valid(w),"village outside adventure");}
   w.survival.time=20;v.tick(w,1000);
   check(v.floor>1,"market");
   for(Village.Person p:v.people){
    check(p.visible&&!p.home,"day");
    w.x=p.x;w.y=p.y+1.62f;w.z=p.z;
    check(!w.collides(w.x,w.y,w.z),"path");
   }
   check(v.near(w,3)&&!v.near(w,2),"distance");
   int x=v.x,z=v.z+5,y=v.floor;
   Furniture.Item bed=w.home.make(w,x,y,z,Furniture.BED,1,0).style(1,0,true,0);
   check(!Village.sheltered(w,bed),"outdoor bed");
   w.set(x,y+3,z,9);w.home.validate(w,null,bed);w.home.install(w,w.idx(x,y,z),bed);
   World copy=World.decode(w.encode());
   check(Arrays.equals(w.blocks,copy.blocks),"village preserved");
   copy.survival.time=500;copy.village.tick(copy,2000);
   Village.Person guest=copy.village.people[1];
   check(guest.home&&guest.visible&&guest.x==x+.5f&&guest.z==z+.5f,"bed after load");
   copy.set(x,y+3,z,0);copy.village.tick(copy,3000);
   check(guest.x!=x+.5f,"return without shelter");
   copy.set(v.x,y,v.z,0);World changed=World.decode(copy.encode());
   changed.village.tick(changed,4000);
   check(changed.village.floor==y,"offline fallback to doorways");
   OnlineWorld invite=new OnlineWorld(OnlineWorld.villageId(profile),OnlineWorld.randomId());
   int terrain=OnlineWorld.decode(invite.encode()).terrain(2);
   check(terrain==10+profile,"village invitation");
   World tile=OnlineTerrain.region(seed,0,3,terrain);
   World shared=World.onlineSpace(seed,3,terrain);
   check(Arrays.equals(tile.blocks,OnlineTerrain.region(seed,0,2,terrain).blocks),"shared market");
   shared.village.tick(shared,1000);
   for(Village.Person person:shared.village.people)check(!person.visible,"no residents before sector load");
   OnlineInventory.install(shared,tile,0,3);
   shared.weather.solarTime=20;shared.village.tick(shared,1600);
   Village market=shared.village;
   int level=market.floor;
   check(tile.get(market.x,level,market.z)==23&&tile.get(market.x,level-1,market.z)==11,"original elevation");
   for(Village.Person person:market.people)check(person.visible&&!person.detour,"normal online route");
   tile.set(market.x,level,market.z,9);tile.set(market.x,level-1,market.z,0);
   World rejoined=World.onlineSpace(seed,2,terrain);
   OnlineInventory.install(rejoined,tile,0,2);
   rejoined.weather.solarTime=20;
   Village restored=rejoined.village;restored.tick(rejoined,2000);
   for(Village.Person person:restored.people){
    check(person.visible&&!person.detour,"residents after market edit and reconnect");
    rejoined.set((int)person.x,level+1,(int)person.z,3);
   }
   byte[] untouched=rejoined.blocks.clone();
   restored.tick(rejoined,2600);
   for(Village.Person person:restored.people)
    check(person.visible&&person.detour&&!rejoined.collides(person.x,person.y+1.62f,person.z),"walkway fallback");
   check(restored.report(rejoined).contains("Ausweichplatz"),"online diagnostics");
   rejoined.weather.solarTime=510;restored.tick(rejoined,3200);
   for(Village.Person person:restored.people)check(person.home&&person.visible,"online night");
   check(Arrays.equals(untouched,rejoined.blocks),"no terrain repair writes");
   check(shared.village.floor>1&&shared.terrainVersion==profile+2,"village on starting tile");
  }
 }
 static void adventures()throws Exception{
  check(World.decode(World.fresh(901,true).encode()).adventure==null,"preserve old worlds");
  for(int p=0;p<4;p++){
   long seed=912+p;
   World initial=World.expedition(seed,p%2==0,p);
   World w=World.decode(initial.encode());
   check(w.adventure!=null&&Arrays.equals(initial.blocks,w.blocks),"preserve expedition");
   Adventure a=w.adventure;
   for(Adventure.Site s:a.sites){
    s.locate(w);check(s.valid(w),"plate "+s.kind);
    w.x=s.x+.5f;w.z=s.z+.5f;w.y=s.y+2.62f;
    check(!w.collides(w.x,w.y,w.z),"space to stand "+s.kind);
    a.tick(w,1000,1,0,0);
    check(a.active==s.kind&&w.collides(w.x,w.y,w.z-2),"closed");
    a.press(w,s.symbol(0));a.press(w,s.symbol(0));
    check(a.step==0,"incorrect order");
    a.press(w,s.symbol(0));w.x++;a.tick(w,1100,1,0,0);
    check(a.step==0&&a.active<0,"leaving pad");
    w.x--;a.tick(w,1200,1,0,0);
    for(int i=0;i<3;i++)check(a.press(w,s.symbol(i))==(i==2),"order");
    a.tick(w,1300,1,0,1<<s.kind);
    check(!w.collides(w.x,w.y,w.z-2),"gate opens "+s.kind);
    a.tick(w,1400,1,1,0);
    check(w.collides(w.x,w.y,w.z-2),"different book");
    w.set(s.x,s.y,s.z,0);
   }
   World edited=World.decode(w.encode());
   for(Adventure.Site s:edited.adventure.sites){s.locate(edited);check(!s.valid(edited),"no regeneration");}
   OnlineWorld invite=new OnlineWorld(OnlineWorld.adventureId(p),OnlineWorld.randomId());
   int terrain=OnlineWorld.decode(invite.encode()).terrain(2);
   check(terrain==6+p,"expedition invitation");
   World shared=World.onlineSpace(seed,3,terrain);
   World[] tiles=new World[9];
   for(Adventure.Site s:shared.adventure.sites){
    int sector=s.x/World.W+3*(s.z/World.D);
    if(tiles[sector]==null)tiles[sector]=OnlineTerrain.region(seed,sector,3,terrain);
    World tile=tiles[sector];
    for(int y=0;y<World.H;y++)for(int dz=-1;dz<=0;dz++)
     shared.blocks[shared.idx(s.x,y,s.z+dz)]=(byte)tile.get(s.x%World.W,y,s.z%World.D+dz);
    s.locate(shared);check(s.valid(shared),"shared site "+s.kind);
   }
  }
 }
 static void landscapes()throws Exception{
  check(Arrays.equals(World.fresh(901,true).blocks,World.fresh(901,true,0).blocks),"mixed unchanged");
  for(int profile=1;profile<=3;profile++){
   OnlineWorld invite=new OnlineWorld(OnlineWorld.landscapeId(profile),OnlineWorld.randomId());
   int terrain=OnlineWorld.decode(invite.encode()).terrain(2);
   check(terrain==2+profile,"landscape survives invitation");
   World local=World.fresh(901,true,profile),restored=World.decode(local.encode());
   check(restored.terrainVersion==terrain&&Arrays.equals(local.blocks,restored.blocks),"local landscape restore");
   check(!local.collides(local.x,local.y,local.z)&&local.y>World.SEA+2,"dry safe spawn");
   World left=OnlineTerrain.region(901,0,3,terrain),right=OnlineTerrain.region(901,1,3,terrain);
   World overlap=OnlineTerrain.area(901,48,0,terrain);
   for(int x=0;x<96;x++)for(int z=0;z<96;z++)for(int y=0;y<48;y++)
    if(overlap.get(x,y,z)!=(x<48?left:right).get((x+48)%96,y,z))throw new AssertionError("landscape seam "+profile+" "+x+" "+y+" "+z);
   int sea=0,sand=0,snow=0;
   for(int x=0;x<288;x++)for(int z=0;z<288;z++){
    int h=OnlineTerrain.height(901,x,z,terrain);
    if(h<12)sea++;
    else if(OnlineTerrain.surface(901,x,z,h,terrain)==4)sand++;
    else if(OnlineTerrain.surface(901,x,z,h,terrain)==12)snow++;
    if(profile==1&&(Math.abs(x-88)<17||Math.abs(z-88)<17)&&h>9)throw new AssertionError("shipping lane");
   }
   if(profile==1)check(sea>57000,"ocean");
   if(profile==2)check(sand>60000&&sea>200,"dunes and oases");
   if(profile==3)check(snow>5000,"snow caps");
   System.out.println("Terrain "+profile+" sea/sand/snow "+sea+"/"+sand+"/"+snow);
  }
 }
 public static void main(String[]args)throws Exception{
  horizon();
  playground();
  villages();
  adventures();
  landscapes();
  discovery();
  World chart=World.emptyOnlineTile(3);
  Atlas.Pin flag=new Atlas.Pin(17,12,22,2,4,"Häfen ⚓");
  String encoded=flag.encode();
  check(encoded.matches("mech_[A-Za-z0-9_-]{20,140}")&&Atlas.Pin.decode(encoded,96).name.equals(flag.name),"map codec");
  try{Atlas.Pin.decode(encoded,20);throw new AssertionError("map bounds");}catch(IOException expected){}
  chart.atlas.metadata(chart,2,2,4,encoded);
  check(chart.machines.occupied(chart,2,2,4)&&!chart.atlas.reserved(2,1,4),"map slot");
  chart.atlas.metadata(chart,2,2,4,"user");
  check(!chart.atlas.reserved(2,2,4),"release slot");
  chart.set(4,8,7,1);chart.set(4,9,7,2);
  int[] palette={0,0xff00ff00,0xffff0000};
  check((Atlas.pixels(chart,null,0,palette)[7*96+4]&0xff0000)!=0,"roof on map");
  chart.machines.hidden.set(chart.idx(4,9,7));
  check((Atlas.pixels(chart,null,0,palette)[7*96+4]&0x00ff00)!=0,"skip hidden roof");
  check(Atlas.arrow(1,0,0).equals("→")&&Atlas.arrow(1,0,-(float)Math.PI/2).equals("↑")&&Atlas.arrow(0,1,0).equals("↓"),"camera-relative route");
  RenderMetrics metrics=new RenderMetrics();
  metrics.frame(5000000,90000000);
  check(!metrics.reduced,"ignore isolated stutter");
  for(int i=0;i<24;i++)metrics.frame(15000000,45000000);
  check(metrics.reduced&&metrics.report().contains("Automatisch reduziert"),"scale down effects on slower devices");
  for(int i=0;i<120;i++)metrics.frame(9000000,17000000);
  check(metrics.reduced,"avoid rapid detail changes");
  for(int i=0;i<30;i++)metrics.frame(9000000,17000000);
  check(!metrics.reduced,"recover full detail");
  World a=new World(20261025),b=new World(20261025),c=new World(999);
  check(Arrays.equals(a.blocks,b.blocks),"same seed yields identical world");check(!Arrays.equals(a.blocks,c.blocks),"different seeds yield different worlds");
  check(!a.collides(a.x,a.y,a.z),"safe spawn");
  int[] counts=new int[13];for(byte block:a.blocks)counts[block]++;
  for(int t=1;t<=6;t++)check(counts[t]>0,"generated terrain/tree type "+t);check(counts[10]>0,"water generated");
  check(!a.set(0,0,0,0),"indestructible floor");check(!a.set(-1,2,0,1),"negative edit rejected");check(!a.set(96,2,0,1),"far edit rejected");check(!a.set(1,2,0,World.NAMES.length),"invalid block rejected");
  Arrays.fill(a.blocks,(byte)0);a.x=10.5f;a.y=20.5f;a.z=10.5f;a.yaw=0;a.pitch=0;
  a.set(10,20,7,3);int[] hit=a.ray(6);check(Arrays.equals(hit,new int[]{10,20,7,10,20,8}),"ray -z and previous empty neighbor");
  check(a.ray(2)==null,"ray distance limit");a.yaw=(float)-Math.PI/2;a.set(13,20,10,1);hit=a.ray(6);check(hit[0]==13&&hit[3]==12,"ray +x");
  a.yaw=0;a.pitch=(float)Math.PI/2;a.set(10,23,10,3);hit=a.ray(6);check(hit[1]==23&&hit[4]==22,"vertical ray");
  check(a.overlapsPlayer(10,19,10),"prevent placing inside player feet");check(!a.overlapsPlayer(12,19,10),"allow placement away from player");
  a.set(10,19,10,3);check(a.collides(10.5f,20.5f,10.5f),"body collision");a.set(10,19,10,10);check(!a.collides(10.5f,20.5f,10.5f),"water traversable");
  check(a.collides(.1f,20,10),"world boundary collision");
  a.selected=11;a.flying=false;a.pitch=-.8f;byte[] save=a.encode();World restored=World.decode(save);
  check(Arrays.equals(restored.blocks,a.blocks),"all blocks persist");check(restored.x==a.x&&restored.y==a.y&&restored.z==a.z&&restored.pitch==a.pitch,"camera persists");check(restored.selected==11&&!restored.flying,"material/movement persists");
  boolean rejected=false;try{World.decode(Arrays.copyOf(save,save.length-9));}catch(IOException e){rejected=true;}check(rejected,"truncated save rejected");
  a.x=Float.NaN;rejected=false;try{World.decode(a.encode());}catch(IOException e){rejected=true;}check(rejected,"NaN player rejected");a.x=10;
  a.blocks[20]=(byte)99;rejected=false;try{World.decode(a.encode());}catch(IOException e){rejected=true;}check(rejected,"invalid block save rejected");
  for(int seed=0;seed<30;seed++){World w=new World(seed);check(!w.collides(w.x,w.y,w.z),"safe spawn seed "+seed);}
  System.out.println("PASS: "+count+" world assertions");
 }
}
