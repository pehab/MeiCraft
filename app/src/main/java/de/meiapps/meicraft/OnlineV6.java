package de.meiapps.meicraft;

import org.json.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.LockSupport;

/** Durable RTDB cells + atomic resource journal; Firestore contains immutable coherent checkpoints. */
final class OnlineV6 extends OnlineV5 implements AutoCloseable {
    RtdbRest db;String base,epoch;volatile boolean activated,journalConnected,stopped;volatile String latest="";
    boolean cachePrimed=true;JournalHead head;final ExecutorService journalReader=Executors.newSingleThreadExecutor();OnlineCheckpoint checkpoints;
    final OnlineMechanics mechanisms=new OnlineMechanics(this);
    final boolean services;OnlineNature nature;OnlineResources resources;
    OnlineV6(OnlineSession s){this(s,true);}
    OnlineV6(OnlineSession s,boolean services){super(s);this.services=services;}
    String storage(){return base+"/storage";}
    JSONObject object(Object raw)throws IOException{if(raw==JSONObject.NULL)return new JSONObject();if(!(raw instanceof JSONObject))throw new IOException("Ungültige RTDB-Antwort.");return (JSONObject)raw;}
    JSONObject remote(String path)throws Exception{return object(db.request("GET",path,null));}
    @Override void start(boolean create,String name,int side)throws Exception{
        int protocol=5;boolean migrating=false;
        if(!create){
            JSONObject member=f.get(s.member(f.uid)),root=null;
            if(member!=null&&member.getJSONObject("fields").getJSONObject("banned").getBoolean("booleanValue"))throw new IOException("Du wurdest aus dieser Welt entfernt.");
            if(member==null){try{root=f.get(s.base());}catch(FirebaseRest.Failure e){if(e.status!=403)throw e;}if(root==null)f.commit(new JSONArray().put(s.memberWrite()));}
            if(root==null)root=f.get(s.base());if(root==null)throw new IOException("Diese Welt existiert nicht.");JSONObject data=root.getJSONObject("fields");
            s.terrainVersion=data.has("terrain")?FirebaseRest.integer(data,"terrain"):1;if(s.terrainVersion<1||s.terrainVersion>2)throw new IOException("Bitte App aktualisieren: Landschaftsversion.");s.owner=FirebaseRest.string(data,"owner");s.name=FirebaseRest.string(data,"name");s.seed=integer(data,"seed");s.side=FirebaseRest.integer(data,"side");s.invitation=new OnlineWorld(s.invitation.id,FirebaseRest.string(data,"invite"));protocol=FirebaseRest.integer(data,"protocol");migrating=data.has("migration")&&FirebaseRest.string(data,"migration").equals("rtdb6");s.deletionOnly=data.getJSONObject("closed").getBoolean("booleanValue");
            if(s.side<2||s.side>4)throw new IOException("Ungültige Weltgröße.");
            if(s.deletionOnly&&protocol<=5&&data.has("migration")&&FirebaseRest.string(data,"migration").equals("v5"))s.deletionOnly=false;
            if(s.deletionOnly)throw new IOException("Diese Welt wurde geschlossen.");
            if(protocol<6&&!s.owner())throw new IOException("Bitte zuerst den Weltbesitzer mit dieser Version verbinden lassen, damit der dauerhafte RTDB-Spielstand eingerichtet wird.");
            if(protocol==6){JSONObject frozen=f.get(path());state=frozen.getJSONObject("fields");}else if(protocol>6)throw new IOException("Bitte App aktualisieren.");
        }
        if(create||protocol<6)super.start(create,name,side);
        else s.terrainVersion=s.invitation.terrain(s.terrainVersion);
        db=new RtdbRest(f);base="worlds/"+s.owner+"/"+s.invitation.id;
        // First-time guests must prove their invitation before reading protected storage.
        try(OnlineRealtime presence=new OnlineRealtime(s)){presence.initialize();}
        JSONObject status=remote(storage()+"/control");
        if(protocol==6&&!migrating&&!status.optString("phase").equals("ready"))throw new IOException("Der dauerhafte RTDB-Spielstand fehlt. Kein automatischer Rückgriff auf einen älteren Firestore-Stand. Bitte Datenbank und Checkpoint prüfen.");
        if(create||protocol<6||migrating){
            if(!s.owner())throw new IOException("Die Migration läuft noch. Bitte den Weltbesitzer verbinden lassen.");new JournalMigration(this).run();
        }
        JSONObject control=remote(storage()+"/control");if(!control.getString("phase").equals("ready"))throw new IOException("Migration noch nicht abgeschlossen.");epoch=control.getString("epoch");
        activated=true;readSync();
        if(s.world!=null)cachePrimed=false;if(s.regionCache!=null)s.regionCache.close();s.regionCache=new OnlineRegionCache(new File(s.activity.getCacheDir(),"online-regions-v6-"+epoch+"-t"+s.terrainVersion),s.invitation.id,s.seed,s.side);
        if(s.world==null){s.world=World.onlineSpace(s.seed,s.side,s.terrainVersion);World origin=OnlineTerrain.region(s.seed,0,s.side,s.terrainVersion);s.world.x=origin.x;s.world.y=origin.y;s.world.z=origin.z;s.px=origin.x;s.py=origin.y;s.pz=origin.z;}
        OnlineInventory.apply(s.world.progress,s.inventory);
        s.world.pets.local=Pets.owner(f.uid);
        syncVisible(true);
        if(s.closed)return;
        if(portalNetwork&&s.readyRegions.size()!=s.side*s.side)
            throw new IOException("Portalziele konnten nicht vollständig geladen werden.");
        s.remember();
        nature=new OnlineNature(this);resources=new OnlineResources(this);if(services){resources.start();nature.join();}checkpoints=new OnlineCheckpoint(this);if(services){checkpoints.start();journalReader.execute(this::listen);}
    }
    void listen(){java.util.concurrent.atomic.AtomicInteger failures=new java.util.concurrent.atomic.AtomicInteger();RealtimeTree tree=new RealtimeTree();
        while(!stopped&&!s.closed){
            if(!s.foreground){journalConnected=false;LockSupport.parkNanos(200000000);continue;}
            try{
                db.listen(storage()+"/head",(type,payload)->{
                    if(stopped||!s.foreground)throw new IOException("Journal pausiert.");if(type.equals("keep-alive")){failures.set(0);return;}
                    if(type.equals("auth_revoked")){f.invalidateToken(f.token);throw new IOException("Journal-Anmeldung erneuern.");}if(type.equals("cancel"))throw new IOException("Journal-Zugriff beendet.");
                    if(!type.equals("put")&&!type.equals("patch"))return;
                    try{tree.apply(type,payload);FirebaseRest.DIAGNOSTICS.realtimeEvent();long g=tree.root.optLong("g",-1);if(g>=0){latest=tree.root.toString();boolean resumed=!journalConnected;journalConnected=true;failures.set(0);if(resumed){FirebaseRest.DIAGNOSTICS.journal(true);s.realtimeStatus();}s.requestRealtimeSync();}}
                    catch(JSONException e){throw new IOException("Ungültiger Journal-Stream.",e);}
                });
            }catch(Exception e){if(!stopped&&s.foreground){try{if(Boolean.TRUE.equals(db.request("GET",base+"/meta/closed",null))){s.problem(new IOException("Diese Welt wurde geschlossen."),true);return;}}catch(Exception ignored){/* Own membership / Firestore diagnostics explain revoked access. */}failures.updateAndGet(n->Math.min(6,n+1));}}
            finally{boolean lost=journalConnected;journalConnected=false;FirebaseRest.DIAGNOSTICS.journal(false);if(lost)s.realtimeStatus();}
            long until=System.nanoTime()+Math.min(60000,1000L<<Math.min(5,failures.get()))*1000000L;while(!stopped&&s.foreground&&System.nanoTime()<until)LockSupport.parkNanos(100000000);
        }
    }
    JournalHead fetchHead()throws Exception{return new JournalHead(remote(storage()+"/head"));}
    void accept(JournalHead next)throws Exception{
        if(head!=null&&next.generation<head.generation)return;
        for(OnlineChange c:next.tail)if(c.region>=s.side*s.side)throw new IOException("Änderung außerhalb der Welt.");JSONObject me=next.actors.optJSONObject(f.uid);
        if(me!=null&&me.getLong("rev")<revision)return;
        if(nature!=null&&head!=null&&s.world!=null&&next.generation>head.generation)for(OnlineChange c:next.tail){
            if(c.sequence<=head.heads.getOrDefault(c.actor,0L)||c.type!=0||!s.readyRegions.contains(c.region))continue;
            int gx=c.region%s.side*World.W+c.x,gz=c.region/s.side*World.D+c.z;
            if(s.world.get(gx,c.y,gz)==5)nature.changed(c.region);
        }
        head=next;heads.clear();heads.putAll(next.heads);tail.clear();tail.addAll(next.tail);s.announcedReadTime=java.time.Instant.EPOCH.toString();
        if(me==null||me.optString("inventory").isEmpty()){
            Story initial=new Story();JSONObject legacy=f.get(s.inventoryPath());if(legacy!=null)initial=s.decodeInventory(legacy.getJSONObject("fields"));
            revision=me==null?0:me.getLong("rev");sequence=me==null?0:me.getLong("seq");commit(initial,null);head=fetchHead();me=head.actors.getJSONObject(f.uid);heads.clear();heads.putAll(head.heads);tail.clear();tail.addAll(head.tail);
        }
        long rev=me.getLong("rev");if(s.inventoryVersion.isEmpty()||revision!=rev){s.inventory=cipher(false).decrypt(me.getString("inventory"),s.invitation.id,f.uid,rev);revision=rev;s.inventoryVersion=Long.toString(rev);if(s.world!=null)s.applyInventory(s.inventory);}sequence=me.getLong("seq");s.inventoryUncertain=false;
    }
    @Override void readSync()throws Exception{
        if(!activated){super.readSync();return;}
        JournalHead next=!journalConnected||s.inventoryUncertain||latest.isEmpty()?fetchHead():new JournalHead(new JSONObject(latest));accept(next);
    }
    @Override void heartbeat()throws Exception{if(!activated)super.heartbeat();}
    boolean portalNetwork;
    // The address stone holds the marker. Bind it to these particular frame
    // blocks so repairing an older ring cannot steal an established connection.
    long frameStamp(WorldArt.Mark gate){
        long stamp=1;
        for(int i=-gate.left-1;i<=gate.right();i++)for(int j=0;j<=gate.height+1;j++){
            if(i==0&&j==0||!gate.rim(i,j))continue;
            int x=gate.atX(i,j),z=gate.atZ(i,j);
            OnlineSession.Region region=s.regions.get(OnlineWorld.sectorAt(x,z,s.side));
            if(region==null||!region.generated)return 0;
            String key=(x%World.W)+"_"+gate.atY(j)+"_"+(z%World.D);
            stamp=31*stamp+region.versions.getOrDefault(key,"").hashCode();
        }
        return stamp==0?1:stamp;
    }
    void checkFrames(World world){
        synchronized(world){
            if(world.art.marks.values().removeIf(m->{
                if(!m.gate())return false;
                long stamp=frameStamp(m);
                return stamp!=0&&stamp!=m.owner;
            }))world.art.dirty=true;
        }
    }
    @Override void syncVisible(boolean initial)throws Exception{
        if(!activated){super.syncVisible(initial);return;}World target=s.world;if(target==null)return;
        // A portal may first appear while replaying the cache or the journal.
        // Extend the current join before exposing the world to the player.
        List<Integer> ids=new ArrayList<>();
        for(int id:OnlineWorld.visibleSectors(s.px,s.pz,s.side,portalNetwork?World.W*s.side*2:82))ids.add(id);
        // Keep the shared pet registry in sync when a companion crosses a sector.
        if(!ids.contains(0))ids.add(0);
        try{for(int index=0;index<ids.size();index++){
            int id=ids.get(index);
            if(initial)s.report(portalNetwork?s.activity.getString(R.string.loading_portal):s.activity.getString(R.string.loading_spawn),index,ids.size());
            if(s.closed)return;OnlineSession.Region r=s.regions.get(id);if(r==null){r=new OnlineSession.Region(id);s.regions.put(id,r);OnlineRegionCache.Snapshot cache=s.regionCache==null?null:s.regionCache.load(id);if(cache!=null){r.versions.putAll(cache.versions);r.types.putAll(cache.types);r.renewable.putAll(cache.renewable);r.heads.putAll(cache.heads);r.tags.putAll(cache.tags);r.revision=cache.revision;r.complete=true;FirebaseRest.DIAGNOSTICS.cacheRestored(cache.types.size());}}
            long announced=head.region(id);if(r.revision>announced)throw new IOException("Weltstand zurückgesetzt. Bitte erneut beitreten.");World tile=r.generated?null:OnlineTerrain.region(s.seed,id,s.side,s.terrainVersion);if(tile!=null){s.streaming=true;for(String key:r.types.keySet()){String[] xyz=key.split("_");int x=Integer.parseInt(xyz[0]),y=Integer.parseInt(xyz[1]),z=Integer.parseInt(xyz[2]);tile.set(x,y,z,r.types.get(key));metadata(r,x,y,z,r.types.get(key),r.tags.getOrDefault(key,""));}}
            boolean changed=announced!=r.revision||!r.complete;List<OnlineChange> delta=r.complete?OnlineChange.reconcile(id,r.revision,announced,r.heads,r.versions,r.own,tail):null;
            // The current head already proves an untouched sector has no patches.
            if(!r.complete&&s.side==4&&announced==0&&r.versions.isEmpty()&&r.own.isEmpty()&&
                keys(head.chunks).stream().noneMatch(key->key.startsWith(id+"_")))delta=Collections.emptyList();
            if(delta==null)loadRegion(r,tile);else{for(OnlineChange c:delta)cell(r,tile,c.x,c.y,c.z,c.type,c.renewable,c.token,c.nature);if(!delta.isEmpty())FirebaseRest.DIAGNOSTICS.tailApplied(delta.size());}
            if(changed&&nature!=null)nature.changed(id);
            r.revision=head.region(id);r.ownChanges=0;r.own.clear();r.complete=true;r.heads.clear();r.heads.putAll(head.heads);
            if((changed||!cachePrimed)&&s.regionCache!=null)s.regionCache.offer(id,new OnlineRegionCache.Snapshot(r.revision,java.time.Instant.EPOCH.toString(),r.versions,r.types,r.renewable,r.heads,r.tags));
            if(tile!=null){r.generated=true;if(initial){OnlineInventory.install(target,tile,id,s.side);s.markReady(id);}else s.activity.game.gl.queueEvent(()->{if(!s.closed&&s.world==target){synchronized(target){OnlineInventory.install(target,tile,id,s.side);}for(int x=id%s.side*World.W;x<(id%s.side+1)*World.W;x+=16)for(int z=id/s.side*World.D;z<(id/s.side+1)*World.D;z+=16)s.activity.game.renderer.dirty(x,z);s.markReady(id);}});}
            synchronized(target){target.ships.includeTiles(ids,s.side);}
            if(initial&&portalNetwork&&ids.size()<s.side*s.side){
                for(int extra=0;extra<s.side*s.side;extra++)if(!ids.contains(extra))ids.add(extra);
            }
        }
        synchronized(target){
            if(!target.ships.pending.isEmpty()){
                if(initial)target.ships.finishLoading(target);
                else s.activity.game.gl.queueEvent(()->{
                    synchronized(target){if(!s.closed&&s.world==target)target.ships.finishLoading(target);}
                });
            }
        }
        if(initial)s.report(s.activity.getString(R.string.loading_prepare),ids.size(),ids.size());
        if(portalNetwork)checkFrames(target);
        cachePrimed=true;
        }finally{s.streaming=false;}
    }
    void loadRegion(OnlineSession.Region region,World tile)throws Exception{
        for(int attempt=0;attempt<5;attempt++){
            JournalHead before=fetchHead();Map<String,String> values=new HashMap<>();
            for(String id:keys(before.chunks))if(id.startsWith(region.id+"_"))values.putAll(JournalHead.cells(remote(storage()+"/chunks/"+id)));
            JournalHead after=fetchHead();List<OnlineChange> delta=OnlineChange.reconcile(region.id,before.region(region.id),after.region(region.id),before.heads,JournalHead.versions(values),Collections.emptyList(),after.tail);
            if(delta==null){delta=OnlineChange.reconcile(region.id,before.region(region.id),after.region(region.id),before.heads,JournalHead.versions(values),Collections.emptyList(),JournalSnapshot.history(db,storage(),before,after));}if(delta==null)continue;for(OnlineChange c:delta)values.put(c.key(),c.value());
            for(String key:values.keySet()){String[] xyz=key.split("_"),value=values.get(key).split(":");cell(region,tile,Integer.parseInt(xyz[0]),Integer.parseInt(xyz[1]),Integer.parseInt(xyz[2]),Integer.parseInt(value[0]),value[1].equals("1"),value[2],value.length>3?value[3]:"");}
            accept(after);return;
        }throw new IOException("Viele gleichzeitige Änderungen. Bereich wird erneut abgeglichen.");
    }
    void metadata(OnlineSession.Region r,int x,int y,int z,int type,String tag)throws Exception{
        String key=x+"_"+y+"_"+z;if(tag.isEmpty())r.tags.remove(key);else r.tags.put(key,tag);
        World world=s.world;if(world==null)return;int gx=r.id%s.side*World.W+x,gz=r.id/s.side*World.D+z;
        synchronized(world){
            world.home.metadata(world,gx,y,gz,type,tag);
            if(tag.startsWith(Furniture.PREFIX))tag="";
            world.garden.metadata(world,gx,y,gz,type,tag);
            if(tag.startsWith(Garden.PREFIX))tag="";
            world.atlas.metadata(world,gx,y,gz,tag);
            if(tag.startsWith(Atlas.PREFIX))tag="";
            world.pets.metadata(world,gx,y,gz,tag);
            if(Pets.tag(tag))tag="";
            boolean art=WorldArt.special(tag),machine=Machines.tag(tag);
            if(machine||!world.machines.rigs.isEmpty())
                world.machines.update(world,new Mechanics.Block(gx,y,gz,type),tag);
            int helm=Ships.key(gx,y,gz);
            if(Ships.large(tag)&&!world.ships.all.containsKey(helm))world.ships.pending.put(helm,tag);
            else{
                world.ships.pending.remove(helm);
                world.ships.update(world,helm,tag);
            }
            world.tracks.update(world,gx,y,gz,tag);
            world.mechanics.update(world,gx,y,gz,type,art||machine||Ships.tag(tag)||Tracks.tag(tag)?"":tag);
            world.art.update(world,gx,y,gz,type,tag);
            if(!portalNetwork&&art&&world.art.marks.get(world.idx(gx,y,gz)).gate()){
                portalNetwork=true;world.ships.fullMap=true;if(!s.loading)s.requestRealtimeSync();
            }
        }
    }
    void cell(OnlineSession.Region r,World tile,int x,int y,int z,int type,boolean water,String token,String tag)throws Exception{
        super.cell(r,tile,x,y,z,type,water,token);metadata(r,x,y,z,type,tag);
    }
    JSONObject increment()throws JSONException{return new JSONObject().put(".sv",new JSONObject().put("increment",1));}
    void commit(Story inventory,OnlineChange c)throws Exception{commit(inventory,c,"");}
    void commit(Story inventory,OnlineChange c,String operation)throws Exception{
        long rev=revision+1;String uid=f.uid,eventKey=OnlineJournal.eventKey(rev),op=OnlineWorld.randomId(),prefix="head/actors/"+uid+"/",encrypted=encrypt(inventory,rev);
        JSONObject patch=new JSONObject().put(prefix+"mechanic",JSONObject.NULL).put(prefix+"resourceRegion",JSONObject.NULL).put(prefix+"resourceSite",JSONObject.NULL).put(prefix+"batch",JSONObject.NULL).put(prefix+"count",JSONObject.NULL).put(prefix+"base",JSONObject.NULL).put(prefix+"presenceBase",JSONObject.NULL).put(prefix+"growthToken",JSONObject.NULL).put(prefix+"growthDay",JSONObject.NULL).put(prefix+"decayRegion",JSONObject.NULL).put(prefix+"reactionRegion",JSONObject.NULL).put(prefix+"needsSpace",JSONObject.NULL).put("head/g",increment()).put(prefix+"schemaRev",rev).put(prefix+"rev",rev).put(prefix+"seq",sequence+(c==null?0:1)).put(prefix+"inventory",encrypted).put(prefix+"op",op).put(prefix+"eventKey",eventKey);
        if(c!=null){JSONObject last=JournalBatch.last(c);
            patch.put(prefix+"last",last).put(prefix+"tail/e"+(c.sequence%16),c.encode()).put("head/regions/s"+c.region,increment()).put("head/chunks/"+OnlineJournal.chunk(c),increment()).put("chunks/"+OnlineJournal.chunk(c)+"/cells/"+c.key(),JournalBatch.cell(c,null));}
        if(c!=null){
            String saplingPath="growth/saplings/"+c.region+"/"+c.key();
            if(c.nature.startsWith("tree_"))patch.put(saplingPath,new JSONObject().put("stage",0).put("plantedAt",new JSONObject().put(".sv","timestamp")).put("lastGrowthDay",day()).put("token",c.token));
            else patch.put(saplingPath,JSONObject.NULL);
        }
        patch.put("journal/"+uid+"/"+eventKey,new JSONObject().put("rev",rev).put("seq",sequence+(c==null?0:1)).put("inventory",encrypted).put("op",op).put("event",c==null?"":c.encode()));
        if(operation.isEmpty())db.request("PATCH",storage(),patch);else db.request("PATCH",storage(),patch,operation);
    }
    long day(){return Math.floorDiv(System.currentTimeMillis()+db.serverOffset,TreeGrowth.DAY);}
    String designation(int type,int x,int y,int z){if(type!=6)return "user";World w=s.world;boolean single=w!=null&&w.get(x+1,y,z)!=6&&w.get(x-1,y,z)!=6&&w.get(x,y,z+1)!=6&&w.get(x,y,z-1)!=6&&w.get(x,y+1,z)!=6;return single&&(w.get(x,y-1,z)==1||w.get(x,y-1,z)==2)?"tree_0_"+day()+"_"+(System.currentTimeMillis()+db.serverOffset):"decor";}
    void ship(Ships.Hull old,Ships.Hull next,OnlineMechanics.Completion done){
        if(!s.beginAction())throw new IllegalArgumentException("Laufende Aktion abwarten");
        long started=s.actionStarted;
        s.worker.execute(()->{
            Exception error=null;
            try{
                int p=(old==null?next:old).helm,a=Ships.x(p),b=Ships.y(p),c=Ships.z(p);
                int id=OnlineWorld.sectorAt(a,c,s.side),x=a%World.W,z=c%World.D;
                OnlineSession.Region region=s.regions.get(id);
                Ships.require(region!=null&&region.generated,"Bauplatz wird geladen");
                String key=x+"_"+b+"_"+z,prior=region.tags.getOrDefault(key,"");
                Ships.require(old==null?(prior.isEmpty()||prior.equals("user")||prior.equals("decor")):
                    prior.equals(old.original),"Schiff inzwischen geändert");
                int type;
                synchronized(s.world){
                    type=s.world.get(a,b,c);
                    Ships.require(s.world.ships.all.get(p)==old&&s.world.solid(a,b,c),"Steuerblock geändert");
                    if(old==null)Ships.require(Ships.scan(s.world,a,b,c,next.road,next.air,next.helicopter,next.rocket!=null).parts.equals(next.parts),"Rumpf geändert");
                    if(old!=null&&next!=null&&next.rocket!=null){
                        Ships.require(old.until<=System.currentTimeMillis()+db.serverOffset,"Testflug läuft bereits");
                        next.rocket.checkPad(s.world,next);
                    }
                    if(next!=null&&!next.fits(s.world)){
                        FirebaseRest.DIAGNOSTICS.shipStop(next.stopDetail(s.world,old==null?"Einrichten":"Online-Abgleich"));
                        throw new IllegalArgumentException(next.blockedMessage());
                    }
                }
                Story inventory=OnlineInventory.copy(s.inventory);
                Rocket.fuel(inventory,old,next);
                OnlineChange change=new OnlineChange(sequence+1,id,x,b,z,type,false,OnlineWorld.randomId(),
                    OnlineChange.nonce(region.versions.getOrDefault(key,"")),f.uid,next==null?"user":next.encode());
                commit(inventory,change,"Schiff");
                if(old==null&&Ships.large(change.nature))synchronized(s.world){
                    s.world.ships.update(s.world,p,change.nature);
                }
                region.versions.put(key,change.token);region.types.put(key,type);region.renewable.put(key,false);
                region.own.add(change);region.ownChanges++;metadata(region,x,b,z,type,change.nature);
                sequence++;revision++;s.inventory=inventory;s.inventoryVersion=Long.toString(revision);
                s.applyInventory(inventory,started);
            }catch(Exception e){error=e;if(e instanceof IOException)s.mutationFailed(e);}
            finally{s.pending=false;Exception result=error;s.activity.runOnUiThread(()->{if(!s.closed)done.done(result);});}
        });
    }
    void rail(Tracks.Node old,Tracks.Node next,int type){rail(old,next,type,0,0);}
    void rail(Tracks.Node old,Tracks.Node next,int type,int block,int amount){
        Tracks.Node b=old==null?next:old;
        mechanisms.submit(()->{
            int id=OnlineWorld.sectorAt(b.x,b.z,s.side),x=b.x%World.W,z=b.z%World.D;
            OnlineSession.Region region=s.regions.get(id);
            if(region==null||!region.generated)throw new IllegalArgumentException("Strecke noch nicht geladen");
            String key=x+"_"+b.y+"_"+z,prior=region.tags.getOrDefault(key,"");
            if(old==null?!(prior.isEmpty()||prior.equals("user")):!old.encode().equals(prior))
                throw new IllegalArgumentException("Unterbau belegt oder inzwischen geändert");
            synchronized(s.world){
                if(s.world.get(b.x,b.y,b.z)!=type||region.types.getOrDefault(key,type)!=type)
                    throw new IllegalArgumentException("Unterbau verändert");
                if(next!=null)s.world.tracks.validatePiece(s.world,next);
            }
            Story candidate=OnlineInventory.copy(s.inventory);
            if(amount!=0){
                Tracks.Node expected=old.with(old.train.transfer(candidate,block,amount));
                if(!expected.encode().equals(next.encode()))throw new IllegalArgumentException("Fracht geändert");
            }
            OnlineChange c=new OnlineChange(sequence+1,id,x,b.y,z,type,false,OnlineWorld.randomId(),
                OnlineChange.nonce(region.versions.getOrDefault(key,"")),f.uid,next==null?"user":next.encode());
            commit(candidate,c,"Schiene");
            mechanisms.refresh();
        },error->{
            if(s.activity.game.world==s.world)synchronized(s.world){
                TrackControls rail=s.activity.game.rail;
                if(error!=null){rail.failed(next,"Online nicht bestätigt · + erneut prüfen");return;}
                if(rail.saving==next)rail.saving=null;
                s.world.tracks.link(s.world);
                s.activity.game.rail.confirmed(s.world,s.world.tracks.get(s.world,b.x,b.y,b.z));
            }
        });
    }
    void drive(Machines.Rig old,Machines.Rig next,OnlineMechanics.Completion done){
        mechanisms.submit(()->{
            Mechanics.Block b=(old==null?next:old).buttons[0];
            int id=OnlineWorld.sectorAt(b.x,b.z,s.side),x=b.x%World.W,z=b.z%World.D;
            OnlineSession.Region region=s.regions.get(id);
            if(region==null||!region.generated)throw new IllegalArgumentException("Schalter noch nicht geladen");
            String key=x+"_"+b.y+"_"+z,prior=region.tags.getOrDefault(key,"");
            if(old==null?!(prior.isEmpty()||prior.equals("user")):!old.encode().equals(prior))
                throw new IllegalArgumentException("Schalter belegt oder inzwischen geändert");
            synchronized(s.world){
                if(s.world.get(b.x,b.y,b.z)!=b.type||region.types.getOrDefault(key,b.type)!=b.type)
                    throw new IllegalArgumentException("Schalter verändert");
                if(old==null)s.world.machines.validate(s.world,next);else s.world.machines.validateReplacement(s.world,old,next);
            }
            OnlineChange c=new OnlineChange(sequence+1,id,x,b.y,z,b.type,false,OnlineWorld.randomId(),
                OnlineChange.nonce(region.versions.getOrDefault(key,"")),f.uid,next==null?"user":next.encode());
            commit(s.inventory,c,"Antrieb");
            mechanisms.refresh();
        },done);
    }
    // Sector zero is synchronized for everyone. Only use untouched natural
    // stone, separate from the pet registry, and preserve the block itself.
    void pin(int slot,Atlas.Pin old,Atlas.Pin next){
        mechanisms.submit(()->{
            OnlineSession.Region region=s.regions.get(0);
            if(region==null||!region.generated)throw new IllegalArgumentException("Die Karte lädt noch");
            int cell=slot;
            long owner=Pets.owner(f.uid);
            synchronized(s.world){
                if(old==null&&next==null||old!=null&&(old.owner!=owner||s.world.atlas.shared.get(slot)!=old)||
                    next!=null&&(next.owner!=owner||next.x>=s.world.width||next.z>=s.world.depth))
                    throw new IllegalArgumentException("Bitte die Karte neu öffnen");
                if(old==null){
                    cell=-1;
                    int start=Math.floorMod(next.encode().hashCode(),9216);
                    for(int i=0;i<9216;i++){
                        int candidate=(start+i)%9216,x=candidate%96,z=candidate/96;
                        String key=x+"_2_"+z;
                        if(s.world.get(x,2,z)==3&&!region.versions.containsKey(key)&&!region.types.containsKey(key)&&
                            !s.world.machines.occupied(s.world,x,2,z)){cell=candidate;break;}
                    }
                }
            }
            if(cell<0)throw new IllegalArgumentException("Kein freier Kartenplatz");
            int x=cell%96,z=cell/96;
            String key=x+"_2_"+z;
            if(old!=null&&!old.encode().equals(region.tags.get(key)))throw new IllegalArgumentException("Bitte die Karte neu öffnen");
            OnlineChange c=new OnlineChange(sequence+1,0,x,2,z,3,false,OnlineWorld.randomId(),
                OnlineChange.nonce(region.versions.getOrDefault(key,"")),f.uid,next==null?"user":next.encode());
            commit(s.inventory,c,"Kartenmarkierung");mechanisms.refresh();
        },error->{
            if(error==null&&s.activity.game.world==s.world)s.activity.game.message(next==null?"Markierung entfernt":next.name+" · Für alle markiert");
        });
    }
    void furnish(Furniture.Item old,Furniture.Item proposed,int block,int amount,String result){
        mechanisms.submit(()->{
            Story candidate=OnlineInventory.copy(s.inventory);
            Furniture.Item next=amount==0?proposed:old.transfer(candidate,block,amount);
            OnlineChange c=furnitureChange(old,next,sequence+1);
            commit(candidate,c,"Einrichtung");mechanisms.refresh();
        },error->{if(error==null)s.activity.game.message(result);});
    }
    OnlineChange furnitureChange(Furniture.Item old,Furniture.Item next,long seq)throws Exception{
        Furniture.Item p=old==null?next:old;
        int id=OnlineWorld.sectorAt(p.x,p.z,s.side),x=p.x%World.W,z=p.z%World.D;
        OnlineSession.Region r=s.regions.get(id);
        if(r==null||!r.generated)throw new IllegalArgumentException("Einrichtung lädt noch");
        String key=x+"_"+p.y+"_"+z;
        String before=r.tags.getOrDefault(key,"");
        synchronized(s.world){
            s.world.home.validate(s.world,old,next);
            if(old==null?!before.isEmpty()&&!before.equals("user"):!before.equals(old.encode()))
                throw new IllegalArgumentException("Dieser Platz wurde inzwischen verändert.");
        }
        return new OnlineChange(seq,id,x,p.y,z,p.base,false,OnlineWorld.randomId(),
            OnlineChange.nonce(r.versions.getOrDefault(key,"")),f.uid,next==null?"user":next.encode());
    }
    void movePlay(Furniture.Item old,Furniture.Item next){
        mechanisms.submit(()->{
            synchronized(s.world){
                Furniture.require(old.kind==Furniture.PLAY&&s.world.play.destination(s.world,old,next.x,next.y,next.z).encode().equals(next.encode()),"Bitte neu auswählen.");
            }
            // Normal furniture writes cover one cell. Capture both versions before writing.
            OnlineChange add=furnitureChange(null,next,sequence+1);
            OnlineChange remove=furnitureChange(old,null,sequence+2);
            commit(s.inventory,add,"Spielgerät versetzen");
            mechanisms.refresh();
            OnlineSession.Region region=s.regions.get(add.region);
            if(sequence!=add.sequence||region==null||!add.token.equals(region.versions.get(add.key())))
                throw new IOException("Ziel hat sich geändert. Bitte beide Plätze prüfen.");
            commit(s.inventory,remove,"Spielgerät versetzen");
            mechanisms.refresh();
        },error->s.activity.game.message(error==null?"Spielgerät versetzt":"Versetzen nicht bestätigt. Bitte beide Plätze prüfen."));
    }
    void garden(Garden.Plot old,Garden.Plot next,String result){
        mechanisms.submit(()->{
            Garden.Plot p=old==null?next:old;
            int id=OnlineWorld.sectorAt(p.x,p.z,s.side),x=p.x%World.W,z=p.z%World.D;
            OnlineSession.Region r=s.regions.get(id);
            if(r==null||!r.generated)throw new IllegalArgumentException("Garten lädt noch");
            String key=x+"_"+p.y+"_"+z;
            String before=r.tags.getOrDefault(key,"");
            synchronized(s.world){
                if(s.world.garden.plots.get(s.world.idx(p.x,p.y,p.z))!=old||
                   s.world.get(p.x,p.y,p.z)!=p.soil||next!=null&&!next.valid(s.world)||
                   (old==null?!before.isEmpty()&&!before.equals("user"):!before.equals(old.encode())))
                    throw new IllegalArgumentException("Der Platz ist belegt oder wurde inzwischen verändert.");
            }
            boolean spring=p.soil==10&&r.renewable.getOrDefault(key,!r.versions.containsKey(key));
            OnlineChange c=new OnlineChange(sequence+1,id,x,p.y,z,p.soil,spring,OnlineWorld.randomId(),
                OnlineChange.nonce(r.versions.getOrDefault(key,"")),f.uid,next==null?"user":next.encode());
            commit(s.inventory,c,"Garten");mechanisms.refresh();
        },error->{if(error==null)s.activity.game.message(result);});
    }
    void pet(Pets.Pet old,Pets.Pet next){
        mechanisms.submit(()->{
            OnlineSession.Region region=s.regions.get(0);
            if(region==null||!region.generated)throw new IllegalArgumentException("Die Tierliste lädt noch");
            int id=old==null?next.id:old.id,slot=-1;
            boolean zoo=(old==null?next:old).mode==Pets.ZOO;
            int edge=Pets.cellSize(s.world);
            synchronized(s.world){
                if(s.world.pets.all.get(id)!=old||old!=null&&old.owner!=Pets.owner(f.uid)||
                    next!=null&&(next.id!=id||next.owner!=Pets.owner(f.uid)))
                    throw new IllegalArgumentException("Das Tier hat sich inzwischen geändert");
                if(old!=null)slot=old.slot;
                else for(int i=0;i<(zoo?Zoo.CELLS:edge*edge);i++){
                    int cell=(id-Zoo.FIRST)*Zoo.CELLS+i;
                    int x=zoo?cell%96:Pets.column(id)*edge+i%edge;
                    int z=zoo?cell/96:Pets.row(id)*edge+i/edge;
                    String key=x+"_1_"+z;
                    if(s.world.get(x,1,z)==3&&(!region.versions.containsKey(key)&&!region.types.containsKey(key)||
                        "user".equals(region.tags.get(key))&&region.types.getOrDefault(key,0)==3)&&
                        !s.world.machines.occupied(s.world,x,1,z)){
                        slot=z*96+x;break;
                    }
                }
            }
            if(slot<0)throw new IllegalArgumentException("Kein freier Tierplatz");
            int x=slot%96,z=slot/96;String key=x+"_1_"+z;
            if(old!=null&&!old.encode().equals(region.tags.get(key)))throw new IllegalArgumentException("Tierliste erneut öffnen");
            OnlineChange c=new OnlineChange(sequence+1,0,x,1,z,3,false,OnlineWorld.randomId(),
                OnlineChange.nonce(region.versions.getOrDefault(key,"")),f.uid,next==null?"user":next.encode());
            commit(s.inventory,c,"Haustier");mechanisms.refresh();
        },error->{
            if(error==null&&s.activity.game.world==s.world)
                s.activity.game.message(next==null?(old.mode==Pets.ZOO?"Zurück in der Sammlung":"Zurück in der Wildnis"):next.name+" · "+Pets.MODES[next.mode]);
        });
    }
    void mark(WorldArt.Mark m,boolean add){
        if(!s.beginAction())return;
        long started=s.actionStarted;
        s.worker.execute(()->{
            try{
                int id=OnlineWorld.sectorAt(m.x,m.z,s.side),x=m.x%World.W,z=m.z%World.D;
                OnlineSession.Region region=s.regions.get(id);
                if(region==null||!region.generated)return;
                String key=x+"_"+m.y+"_"+z;
                String previous=region.tags.getOrDefault(key,"");
                synchronized(s.world){
                    WorldArt.Mark old=s.world.art.marks.get(s.world.idx(m.x,m.y,m.z));
                    if(!m.valid(s.world)||region.types.getOrDefault(key,m.type)!=m.type||
                       old!=null&&(old.gate()||old.owner!=m.owner)||!add&&old==null||
                       !(previous.isEmpty()||previous.equals("user")||WorldArt.special(previous))){
                        s.activity.game.message("Block belegt oder inzwischen verändert");return;
                    }
                }
                Story next=OnlineInventory.copy(s.inventory);
                if(m.gate()){
                    String problem=OnlineInventory.place(next,10);
                    if(!problem.isEmpty()){s.activity.game.message(problem);return;}
                }
                long stamp=m.gate()?frameStamp(m):0;
                if(m.gate()&&stamp==0){s.activity.game.message("Umgebung wird nachgeladen …");return;}
                WorldArt.Mark published=m.gate()?m.bound(stamp):m;
                OnlineChange c=new OnlineChange(sequence+1,id,x,m.y,z,m.type,false,OnlineWorld.randomId(),
                    OnlineChange.nonce(region.versions.getOrDefault(key,"")),f.uid,add?published.encode():"user");
                commit(next,c,m.gate()?"Portal aktivieren":"Graffiti");
                region.versions.put(key,c.token);region.types.put(key,c.type);region.renewable.put(key,false);
                region.own.add(c);region.ownChanges++;metadata(region,x,m.y,z,c.type,c.nature);
                sequence++;revision++;s.inventory=next;s.inventoryVersion=Long.toString(revision);
                s.applyInventory(next,started);
                if(m.gate())s.activity.game.art.sound();
                s.activity.game.message(m.gate()?"Portal · "+World.NAMES[m.type]:add?"Graffiti · 24 Stunden":"Graffiti entfernt");
            }catch(Exception e){s.mutationFailed(e);}finally{s.pending=false;}
        });
    }
    @Override void edit(int x,int y,int z,int type){
        if(!activated){super.edit(x,y,z,type);return;}World target=s.world;
        if(target!=null&&target.atlas.reserved(x,y,z)){s.activity.game.message("Dieser Stein trägt eine Kartenmarkierung");return;}
        if(target!=null&&target.tracks.hasTrain(target,x,y,z)){s.activity.game.message("Zuerst den Zug entfernen");return;}
        if(target!=null&&target.home.reserved(target,x,y,z)){s.activity.game.message("Zuerst die Einrichtung entfernen");return;}
        if(target!=null&&target.pets.reserved(x,y,z)){s.activity.game.message("Dieser Stein gehört zu einem Haustier");return;}
        if(target==null||!target.contains(x,y,z)||y==0||type<0||type>=World.NAMES.length||!s.beginAction())return;int r=OnlineWorld.sectorAt(x,z,s.side),lx=x-r%s.side*World.W,lz=z-r/s.side*World.D,expected=target.get(x,y,z);long started=s.actionStarted;
        s.worker.execute(()->{try{OnlineSession.Region data=s.regions.get(r);if(data==null||!data.generated)return;String key=lx+"_"+y+"_"+lz;if(data.tags.getOrDefault(key,"").startsWith(Furniture.PREFIX)||data.types.containsKey(key)&&data.types.get(key)!=expected||type!=0&&expected!=0){s.activity.game.message("Der Block wurde inzwischen geändert. Bitte erneut versuchen.");return;}
            Story next=OnlineInventory.copy(s.inventory);String problem=type==0?OnlineInventory.harvest(next,expected):OnlineInventory.place(next,type);if(!problem.isEmpty()){s.activity.game.message(problem);return;}
            boolean water=type==0&&expected==10&&(data.renewable.getOrDefault(key,false)||!data.versions.containsKey(key));OnlineChange c=new OnlineChange(sequence+1,r,lx,y,lz,water?10:type,water,OnlineWorld.randomId(),OnlineChange.nonce(data.versions.getOrDefault(key,"")),f.uid,designation(type,x,y,z));
            commit(next,c);if(expected==5&&type==0&&nature!=null)nature.changed(r);data.versions.put(key,c.token);data.types.put(key,c.type);data.renewable.put(key,water);data.own.add(c);data.ownChanges++;metadata(data,lx,y,lz,c.type,c.nature);sequence++;revision++;s.inventory=next;s.inventoryVersion=Long.toString(revision);s.apply(target,r,lx,y,lz,c.type,false);s.applyInventory(next,started);
        }catch(Exception e){s.mutationFailed(e);}finally{s.pending=false;}});
    }
    @Override void progressAction(int recipe){if(!activated){super.progressAction(recipe);return;}if(!s.beginAction())return;long started=s.actionStarted;s.worker.execute(()->{try{Story next=OnlineInventory.copy(s.inventory);String message=recipe<0?(next.claim()?"Werkzeug / Auftrag freigeschaltet":next.goal()):next.craft(recipe);if(!OnlineInventory.same(next,s.inventory)){commit(next,null);revision++;s.inventory=next;s.inventoryVersion=Long.toString(revision);s.applyInventory(next,started);}String text=message;s.activity.runOnUiThread(()->{if(!s.closed){s.activity.toast(text);s.activity.online.refreshWorkbench();}});}catch(Exception e){s.mutationFailed(e);}finally{s.pending=false;}});}
    void pause(){if(db!=null)db.interrupt();if(checkpoints!=null)checkpoints.pause();}
    @Override void deleteWorld(Runnable success,java.util.function.Consumer<String> failure){
        if(!s.owner()||s.closed)return;s.loading=true;s.healthy=false;s.worker.execute(()->{try{
            JSONObject root=f.get(s.base());if(root!=null&&FirebaseRest.integer(root.getJSONObject("fields"),"protocol")==6){
                if(checkpoints!=null)checkpoints.stop();if(db==null)db=new RtdbRest(f);if(base==null)base="worlds/"+s.owner+"/"+s.invitation.id;
                if(s.realtime==null)s.realtime=new OnlineRealtime(s);s.realtime.closeWorld();
                f.commit(new JSONArray().put(f.write(s.base(),FirebaseRest.fields("closed",true),new String[]{"closed"},new JSONObject().put("exists",true),false)));
                db.request("DELETE",storage(),null);db.request("DELETE",base+"/live",null);
                s.deleteCollection(s.base()+"/saved",false);s.deleteCollection(s.base()+"/uploads",false);f.commit(new JSONArray().put(new JSONObject().put("delete",f.documentName(s.base()+"/sync/checkpoint"))));
            }super.deleteWorld(success,failure);
        }catch(Exception e){s.activity.runOnUiThread(()->failure.accept("Löschen unterbrochen. Bitte erneut versuchen."));}});
    }
    @Override public void close(){stopped=true;if(resources!=null)resources.closed=true;if(nature!=null)nature.closed=true;journalConnected=false;if(activated)FirebaseRest.DIAGNOSTICS.journal(false);if(db!=null)db.close();journalReader.shutdownNow();if(checkpoints!=null)checkpoints.close();}
}
