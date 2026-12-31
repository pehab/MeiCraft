package de.meiapps.meicraft;

import org.json.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

/** Event-driven nature work on the session's serial worker; no idle timer or extra stream. */
final class OnlineNature {
    final OnlineV6 v;final OnlineSession s;boolean queued,closed,dayWatchStarted,pendingTrees,dailyRetryQueued;long checkedDay=-1,nextTreeCheck;Exception failure;final Set<Integer> decayRegions=new LinkedHashSet<>(),reactionPending=new HashSet<>();
    String treePhase="Start";
    final Map<Integer,World> terrain=new HashMap<>();final Map<Integer,Map<String,String>> cellCache=new HashMap<>();final Map<String,Long> counters=new HashMap<>();
    OnlineNature(OnlineV6 v){this.v=v;s=v.s;}
    static final class Deferred extends Exception {private static final long serialVersionUID=1L;}
    void yieldToPlayer()throws Deferred{if(s.pending||v.services&&System.nanoTime()-s.actionStarted<250000000L)throw new Deferred();}
    void join(){s.worker.execute(()->{dailyStep();for(int id:s.readyRegions)decayRegions.add(id);schedule();if(v.services&&!dayWatchStarted){dayWatchStarted=true;s.worker.scheduleWithFixedDelay(this::checkDay,60,60,TimeUnit.SECONDS);}});}
    void checkDay(){if(!closed&&!s.closed&&s.foreground&&(checkedDay!=v.day()||pendingTrees&&now()>=nextTreeCheck))dailyStep();}
    void dailyStep(){if(closed||s.closed||!s.foreground)return;try{yieldToPlayer();treePhase="Tagesprüfung starten";FirebaseRest.DIAGNOSTICS.treeState("Prüfung läuft");daily();checkedDay=v.day();nextTreeCheck=now()+60000;}catch(Deferred e){if(v.services&&!dailyRetryQueued){dailyRetryQueued=true;s.worker.schedule(()->{dailyRetryQueued=false;dailyStep();},500,TimeUnit.MILLISECONDS);}}catch(Exception e){pendingTrees=true;nextTreeCheck=now()+60000;checkedDay=v.day();String reason="Baumprüfung · "+treePhase+" · "+e.getClass().getSimpleName()+" · "+OnlineDiagnostics.clean(e.getMessage(),v.f.uid,s.invitation.id);FirebaseRest.DIAGNOSTICS.treeState("Fehlgeschlagen · "+reason);FirebaseRest.DIAGNOSTICS.failed(reason);}}
    void changed(int region){decayRegions.add(region);schedule();}
    void schedule(){if(!v.services||queued||closed||s.closed||decayRegions.isEmpty())return;queued=true;s.worker.schedule(this::decay,3,TimeUnit.SECONDS);}
    long now(){return System.currentTimeMillis()+v.db.serverOffset;}
    void daily()throws Exception{
        treePhase="Wachstumssperre lesen";String path=v.storage()+"/growth/run";RtdbRest.Version version=v.db.version(path);JSONObject old=v.object(version.value);long day=v.day();
        pendingTrees=false;
        if(old.optLong("day",-1)==day&&old.optLong("until")>now()&&!old.optString("uid").equals(v.f.uid)){pendingTrees=true;FirebaseRest.DIAGNOSTICS.treeState("Anderes Gerät prüft Bäume");return;}
        // Completion belongs to each tree/day, not to a once-only world scan. Previously blocked trees remain due.
        treePhase="Baumindex prüfen";repairIndex();treePhase="Pflanzungen lesen";JSONObject saplings=saplings();boolean due=false;
        for(String region:OnlineV5.keys(saplings))for(String key:OnlineV5.keys(saplings.getJSONObject(region))){JSONObject record=saplings.getJSONObject(region).getJSONObject(key);if(record.optInt("stage",0)<3&&record.optLong("lastGrowthDay",day)<day)due=true;}
        if(old.optLong("day",-1)==day&&old.optBoolean("done")&&!due){FirebaseRest.DIAGNOSTICS.treeState("Heute keine Bäume fällig");return;}
        String token=old.optLong("day",-1)==day&&old.optString("uid").equals(v.f.uid)&&!old.optBoolean("done")?old.getString("token"):OnlineWorld.randomId();JSONObject run=new JSONObject().put("day",day).put("uid",v.f.uid).put("token",token).put("until",now()+15000).put("done",false);
        treePhase="Wachstumssperre übernehmen";try{v.db.compare(path,run,version.etag);}catch(FirebaseRest.Failure e){if(e.status==412){pendingTrees=true;return;}throw e;}
        saplings=saplings();
        for(String region:OnlineV5.keys(saplings))for(String key:OnlineV5.keys(saplings.getJSONObject(region))){
            if(closed||s.closed)return;yieldToPlayer();
            JSONObject known=saplings.getJSONObject(region).getJSONObject(key);
            if(known.optInt("stage",0)>=3||known.optLong("lastGrowthDay",-1)>=day)continue;
            // Renew only while processing actual trees. A killed client can be replaced on the next join.
            run.put("until",now()+15000);v.db.request("PUT",path,run);
            treePhase="Wachstumsstufe prüfen und speichern";pendingTrees|=grow(Integer.parseInt(region),key,day,token);
        }
        treePhase="Tagesprüfung abschließen";run.put("done",true).put("until",0);v.db.request("PUT",path,run);v.readSync();v.syncVisible(false);
    }
    JSONObject saplings()throws Exception{return saplingRegions(v.db.request("GET",v.storage()+"/growth/saplings",null),s.side);}
    // RTDB serializes dense integer keys (0..8) as JSON arrays; sparse maps remain objects.
    // Keep the stored region keys unchanged and normalize only this bounded secondary index.
    static JSONObject saplingRegions(Object raw,int side)throws Exception{
        JSONObject regions=new JSONObject();int limit=side*side;
        if(raw==JSONObject.NULL)return regions;
        if(raw instanceof JSONArray){JSONArray array=(JSONArray)raw;if(array.length()>limit)throw new IOException("Baumindex außerhalb der Welt");for(int i=0;i<array.length();i++)if(!array.isNull(i))regions.put(Integer.toString(i),array.get(i));}
        else if(raw instanceof JSONObject)regions=(JSONObject)raw;
        else throw new IOException("Ungültiger Baumindex: Objekt oder Bereichsliste erwartet");
        for(String key:OnlineV5.keys(regions))if(!key.matches("(?:[0-9]|1[0-5])")||Integer.parseInt(key)>=limit||!(regions.get(key) instanceof JSONObject))throw new IOException("Ungültiger Bereich im Baumindex");
        return regions;
    }
    void repairIndex()throws Exception{
        if(Boolean.TRUE.equals(v.db.request("GET",v.storage()+"/growth/indexReady",null)))return;
        JournalHead head=v.fetchHead();JSONObject patch=new JSONObject();
        for(String chunk:OnlineV5.keys(head.chunks)){
            yieldToPlayer();JSONObject cells=JournalHead.object(v.remote(v.storage()+"/chunks/"+chunk),"cells");String region=chunk.substring(0,chunk.indexOf('_'));
            for(String key:OnlineV5.keys(cells)){
                JSONObject cell=cells.getJSONObject(key);String metadata=cell.optString("nature");if(!metadata.startsWith("tree_"))continue;String[] p=metadata.split("_");
                patch.put("saplings/"+region+"/"+key,new JSONObject().put("stage",Integer.parseInt(p[1])).put("lastGrowthDay",Long.parseLong(p[2])).put("plantedAt",Long.parseLong(p[3])).put("token",cell.getString("token")).put("chunk",chunk));
            }
        }
        patch.put("indexReady",true);v.db.request("PATCH",v.storage()+"/growth",patch);
    }
    final class Tile implements TreeGrowth.Space,MaterialReactions.Space {
        final long presenceVersion;final World world;final Map<String,String> values;final JSONObject players;final int region,side;final OnlineSession s;
        Tile(World w,Map<String,String> values,JSONObject players,int region,OnlineSession s){world=w;this.values=values;this.presenceVersion=players.optLong("poseVersion",0);this.players=JournalHead.object(players,"players");this.region=region;side=s.side;this.s=s;}
        public int get(int x,int y,int z){
            if(x>=0&&x<World.W&&z>=0&&z<World.D)return world.get(x,y,z);
            int gx=region%side*World.W+x,gz=region/side*World.D+z;if(gx<0||gz<0||gx>=side*World.W||gz>=side*World.D)return 0;
            int r=gz/World.D*side+gx/World.W;World neighbor=terrain.get(r);return neighbor==null?5:neighbor.get(gx%World.W,y,gz%World.D);
        }
        public boolean occupied(int x,int y,int z){
            float gx=region%side*World.W+x,gz=region/side*World.D+z;
            if(overlap(gx,y,gz,s.px,s.py,s.pz))return true;
            for(String uid:OnlineV5.keys(players)){JSONObject p=players.optJSONObject(uid);if(p==null||now()-p.optLong("t",0)>8000)continue;int r=p.optInt("sector",-1);if(r<0)continue;
                if(overlap(gx,y,gz,(float)p.optDouble("x")+r%side*World.W,(float)p.optDouble("y"),(float)p.optDouble("z")+r/side*World.D))return true;
            }return false;
        }
        static boolean overlap(float x,float y,float z,float px,float py,float pz){return x+1>px-.4f&&x<px+.4f&&y+1>py-1.7f&&y<py+.3f&&z+1>pz-.4f&&z<pz+.4f;}
        public boolean inside(int x,int y,int z){int gx=region%side*World.W+x,gz=region/side*World.D+z;return gx>=0&&gz>=0&&gx<side*World.W&&gz<side*World.D&&y>0&&y<World.H;}
        String valueAt(int x,int y,int z){if(!inside(x,y,z))return "";int gx=region%side*World.W+x,gz=region/side*World.D+z,r=gz/World.D*side+gx/World.W;return cellCache.getOrDefault(r,Collections.emptyMap()).getOrDefault(gx%World.W+"_"+y+"_"+gz%World.D,"");}
        public String tag(int x,int y,int z){String[] p=valueAt(x,y,z).split(":",-1);return p.length>3?p[3]:"";}
        public String token(int x,int y,int z){String[] p=valueAt(x,y,z).split(":",-1);return p.length>2?p[2]:"";}
        String nature(String key){String value=values.get(key);if(value==null)return "";String[] parts=value.split(":",-1);return parts.length>3?parts[3]:"";}
        String nonce(String key){String value=values.get(key);return value==null?"":value.split(":")[2];}
    }
    void loadTerrain(int region,JournalHead head)throws Exception{
        yieldToPlayer();
        World world=terrain.computeIfAbsent(region,id->OnlineTerrain.region(s.seed,id,s.side,s.terrainVersion));Map<String,String> values=cellCache.computeIfAbsent(region,id->new HashMap<>());
        for(String chunk:OnlineV5.keys(head.chunks))if(chunk.startsWith(region+"_")&&counters.getOrDefault(chunk,-1L)!=head.chunk(chunk)){
            yieldToPlayer();Map<String,String> changed=JournalHead.cells(v.remote(v.storage()+"/chunks/"+chunk));values.putAll(changed);
            for(String key:changed.keySet()){String[] xyz=key.split("_");world.set(Integer.parseInt(xyz[0]),Integer.parseInt(xyz[1]),Integer.parseInt(xyz[2]),Integer.parseInt(changed.get(key).split(":")[0]));}
            counters.put(chunk,head.chunk(chunk));
        }
    }
    Tile load(int region,JournalHead head)throws Exception{return load(region,head,true);}
    Tile load(int region,JournalHead head,boolean positions)throws Exception{
        loadTerrain(region,head);return new Tile(terrain.get(region),cellCache.get(region),positions?v.remote(v.base+"/live"):new JSONObject(),region,s);
    }
    boolean grow(int region,String key,long day,String lease)throws Exception{
        for(int retry=0;retry<3;retry++){
            JournalHead h=v.fetchHead();v.accept(h);Tile tile=load(region,h);JSONObject record=v.remote(v.storage()+"/growth/saplings/"+region+"/"+key);
            int stage=record.optInt("stage",-1);if(stage<0||stage>=3||record.optLong("lastGrowthDay",day)>=day)return false;
            String[] xyz=key.split("_");int x=Integer.parseInt(xyz[0]),y=Integer.parseInt(xyz[1]),z=Integer.parseInt(xyz[2]);
            // Old registrations are accepted only while the original planted leaf still exists.
            if(stage>0&&!tile.nature(xyzKey(key,stage)).equals("leaf")){FirebaseRest.DIAGNOSTICS.treeState("Wachstumsspitze verändert · Stufe "+stage);return false;}
            if(record.has("token")&&!record.getString("token").equals(tile.nonce(key))){FirebaseRest.DIAGNOSTICS.treeState("Stamm verändert · Stufe "+stage);return false;}
            List<TreeGrowth.Block> plan=TreeGrowth.stage(x,y,z,stage,tile);if(plan.isEmpty()){FirebaseRest.DIAGNOSTICS.treeState("Wachstumsplatz blockiert · Stufe "+stage+" · erneute Prüfung folgt");return true;}
            String nature="tree_"+(stage+1)+"_"+day+"_"+record.optLong("plantedAt",now());
            List<OnlineChange> changes=new ArrayList<>();
            // The root also carries durable provenance, backed up with its normal chunk.
            if(stage>0)changes.add(change(region,x,y,z,5,tile,changes.size(),nature));
            for(TreeGrowth.Block b:plan)changes.add(change(region,b.x,b.y,b.z,b.type,tile,changes.size(),b.x==x&&b.y==y&&b.z==z?nature:b.type==6?"leaf":""));
            JSONObject patch=JournalBatch.patch(v,changes);String p="head/actors/"+v.f.uid+"/";
            patch.put(p+"base",h.generation).put(p+"growthToken",lease).put(p+"growthDay",day).put(p+"presenceBase",tile.presenceVersion);
            patch.put("growth/saplings/"+region+"/"+key,new JSONObject().put("stage",stage+1).put("lastGrowthDay",day).put("plantedAt",record.optLong("plantedAt",now())).put("token",changes.get(0).token));
            publish(patch,changes);FirebaseRest.DIAGNOSTICS.treeState("Baum gewachsen · Stufe "+(stage+1));return false;
        }return true;
    }
    String xyzKey(String key,int stage){String[] xyz=key.split("_");return xyz[0]+"_"+(Integer.parseInt(xyz[1])+stage)+"_"+xyz[2];}
    OnlineChange change(int region,int x,int y,int z,int type,Tile tile,int offset,String nature){return new OnlineChange(v.sequence+offset+1,region,x,y,z,type,false,OnlineWorld.randomId(),tile.nonce(x+"_"+y+"_"+z),v.f.uid,nature);}
    void publish(JSONObject patch,List<OnlineChange> changes)throws Exception{
        yieldToPlayer();
        String actor="head/actors/"+v.f.uid+"/";String operation=!patch.isNull(actor+"growthToken")?"Baumwachstum":!patch.isNull(actor+"reactionRegion")?"Materialreaktion":"Laubzerfall";
        try{v.db.request("PATCH",v.storage(),patch,operation);}catch(FirebaseRest.Failure e){
            if(e.status==401||e.status==403){
                String p="head/actors/"+v.f.uid+"/";JournalHead current=v.fetchHead();
                if(current.generation!=patch.optLong(p+"base",-1)){v.accept(current);throw new Deferred();}
                boolean presence=patch.isNull(p+"decayRegion")&&(patch.isNull(p+"reactionRegion")||patch.optBoolean(p+"needsSpace"));
                if(presence&&v.remote(v.base+"/live").optLong("poseVersion",0)!=patch.optLong(p+"presenceBase",0))throw new Deferred();
                for(String kind:new String[]{"decay","reactions"}){
                    String field=p+(kind.equals("decay")?"decayRegion":"reactionRegion");
                    if(patch.has(field)&&!patch.isNull(field)&&v.remote(v.storage()+"/growth/"+kind+"/"+patch.getInt(field)).optLong("at",0)>now()-2800)throw new Deferred();
                }
            }throw e;
        }
        v.revision+=changes.size();v.sequence+=changes.size();s.inventoryVersion=Long.toString(v.revision);
        // Do not paint speculative blocks. The ordinary head/tail/region path applies confirmed changes.
        v.accept(v.fetchHead());v.syncVisible(false);
    }
    boolean candidate(int region){
        World w=s.world;if(w==null)return false;int ox=region%s.side*World.W,oz=region/s.side*World.D;
        synchronized(w){TreeGrowth.Space local=new TreeGrowth.Space(){public int get(int x,int y,int z){return w.get(ox+x,y,oz+z);}public boolean occupied(int x,int y,int z){return false;}};
            for(int y=2;y<World.H;y++)for(int z=0;z<World.D;z++)for(int x=0;x<World.W;x++)if(local.get(x,y,z)==6&&local.get(x,y-1,z)!=1&&local.get(x,y-1,z)!=2&&!TreeGrowth.supported(local,x,y,z))return true;
        }return false;
    }
    boolean materialCandidate(int region){
        if(reactionPending.contains(region))return true;World w=s.world;if(w==null)return false;int ox=region%s.side*World.W,oz=region/s.side*World.D;
        synchronized(w){TreeGrowth.Space space=new TreeGrowth.Space(){public int get(int x,int y,int z){return w.get(ox+x,y,oz+z);}public boolean occupied(int x,int y,int z){return false;}};
            for(int y=1;y<World.H;y++)for(int z=0;z<World.D;z++)for(int x=0;x<World.W;x++)if(MaterialReactions.potential(space,x,y,z))return true;
        }return false;
    }
    void neighbors(int region,JournalHead h)throws Exception{for(int rz=Math.max(0,region/s.side-1);rz<=Math.min(s.side-1,region/s.side+1);rz++)for(int rx=Math.max(0,region%s.side-1);rx<=Math.min(s.side-1,region%s.side+1);rx++)loadTerrain(rz*s.side+rx,h);}
    boolean reactions(int region,JournalHead h,Tile tile)throws Exception{
        neighbors(region,h);List<MaterialReactions.Change> plan=MaterialReactions.plan(tile,true,true);
        boolean solidifying=false;for(MaterialReactions.Change c:plan)solidifying|=c.type==Materials.BASALT&&tile.get(c.x,c.y,c.z)==15;
        if(solidifying){tile=new Tile(tile.world,tile.values,v.remote(v.base+"/live"),region,s);plan=MaterialReactions.plan(tile,true,true);}
        if(plan.isEmpty()){reactionPending.remove(region);return false;}
        List<OnlineChange> changes=new ArrayList<>();boolean active=false,needsSpace=false;
        for(MaterialReactions.Change c:plan){int gx=region%s.side*World.W+c.x,gz=region/s.side*World.D+c.z,r=gz/World.D*s.side+gx/World.W;active|=MaterialReactions.active(c.tag);needsSpace|=tile.get(c.x,c.y,c.z)==15&&c.type==Materials.BASALT;
            changes.add(new OnlineChange(v.sequence+changes.size()+1,r,gx%World.W,c.y,gz%World.D,c.type,false,OnlineWorld.randomId(),tile.token(c.x,c.y,c.z),v.f.uid,c.tag));}
        String prefix="head/actors/"+v.f.uid+"/";JSONObject patch=JournalBatch.patch(v,changes).put(prefix+"base",h.generation).put(prefix+"presenceBase",tile.presenceVersion).put(prefix+"reactionRegion",region).put(prefix+"needsSpace",needsSpace)
            .put("growth/reactions/"+region,new JSONObject().put("at",new JSONObject().put(".sv","timestamp")));
        publish(patch,changes);if(active){reactionPending.add(region);decayRegions.add(region);}else reactionPending.remove(region);return true;
    }
    void decay(){
        failure=null;queued=false;if(closed||s.closed||!s.foreground)return;Set<Integer> work=new LinkedHashSet<>(decayRegions);if(v.services&&work.size()>1){int first=work.iterator().next();work.clear();work.add(first);}decayRegions.removeAll(work);
        for(int region:work)try{
            yieldToPlayer();boolean materials=materialCandidate(region);if(!materials&&!candidate(region))continue;
            JournalHead h=v.fetchHead();v.accept(h);Tile tile=load(region,h,false);
            if(materials&&reactions(region,h,tile))continue;
            boolean border=false;for(int y=2;y<World.H&&!border;y++)for(int z=0;z<World.D&&!border;z++)for(int x=0;x<World.W;x++)if((x<4||x>=World.W-4||z<4||z>=World.D-4)&&tile.get(x,y,z)==6){border=true;break;}
            if(border)for(int rz=Math.max(0,region/s.side-1);rz<=Math.min(s.side-1,region/s.side+1);rz++)for(int rx=Math.max(0,region%s.side-1);rx<=Math.min(s.side-1,region%s.side+1);rx++)loadTerrain(rz*s.side+rx,h);
            List<OnlineChange> changes=new ArrayList<>();boolean more=false;
            for(int y=2;y<World.H;y++)for(int z=0;z<World.D;z++)for(int x=0;x<World.W;x++){
                if(tile.get(x,y,z)!=6||tile.get(x,y-1,z)==1||tile.get(x,y-1,z)==2)continue;
                String key=x+"_"+y+"_"+z,nature=tile.nature(key);
                // A modified leaf of unknown provenance belongs to the player. Generated leaves and grown crowns may decay.
                if(tile.values.containsKey(key)&&!nature.equals("leaf"))continue;
                if(TreeGrowth.supported(tile,x,y,z))continue;
                if(changes.size()<4)changes.add(change(region,x,y,z,0,tile,changes.size(),""));else more=true;
            }
            if(!changes.isEmpty()){
                JSONObject patch=JournalBatch.patch(v,changes).put("head/actors/"+v.f.uid+"/base",h.generation).put("head/actors/"+v.f.uid+"/presenceBase",tile.presenceVersion);
                patch.put("head/actors/"+v.f.uid+"/decayRegion",region).put("growth/decay/"+region,new JSONObject().put("at",new JSONObject().put(".sv","timestamp")));
                publish(patch,changes);if(more)decayRegions.add(region);
            }
        }catch(Deferred e){decayRegions.add(region);}catch(Exception e){failure=e;FirebaseRest.DIAGNOSTICS.failed("Laubprüfung · "+e.getClass().getSimpleName());/* Next join / block change retries; no permanent failure polling. */}
        schedule();
    }
}
