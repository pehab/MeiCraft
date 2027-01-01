package de.meiapps.meicraft;

import android.util.AtomicFile;
import java.io.*;
import java.util.*;

/** Each world has its own atomic save and name file; old saves stay in place. */
final class WorldLibrary {
    private final File root, directory;
    WorldLibrary(File root) {
        this.root = root;
        directory = new File(root, "worlds");
    }
    AtomicFile file(SavedWorld world) { return new AtomicFile(new File(root, world.dataPath())); }
    private AtomicFile metadata(String id) { return new AtomicFile(new File(directory, id + ".meta")); }
    private AtomicFile tombstone(String id) { return new AtomicFile(new File(directory,id+".deleted")); }
    private boolean deleted(String id) {File marker=tombstone(id).getBaseFile();return marker.exists()||new File(marker+".bak").exists();}
    private AtomicFile backup(SavedWorld w,int i){
        return new AtomicFile(new File(directory,w.id+".save"+i));
    }
    private void erase(SavedWorld world){
        file(world).delete();metadata(world.id).delete();
        for(int i=0;i<3;i++)backup(world,i).delete();
    }
    List<Integer> backups(SavedWorld w){
        List<Integer> result=new ArrayList<>();
        if(!deleted(w.id))for(int i=0;i<3;i++)if(date(w,i)>0)result.add(i);
        result.sort((i,j)->Long.compare(date(w,j),date(w,i)));return result;
    }
    long date(SavedWorld w,int i){
        File file=backup(w,i).getBaseFile();
        return Math.max(file.lastModified(),new File(file+".bak").lastModified());
    }
    // Called on the serial disk executor. A broken source never displaces a good snapshot.
    void checkpoint(SavedWorld w,long now)throws IOException{
        if(w==null||deleted(w.id))return;
        AtomicFile source=file(w);
        if(!source.getBaseFile().exists()&&!new File(source.getBaseFile()+".bak").exists())return;
        List<Integer> existing=backups(w);
        if(!existing.isEmpty()){
            long age=now-date(w,existing.get(0));
            if(age>=0&&age<300000)return;
        }
        byte[] bytes=source.readFully();
        if(decodeLocal(bytes).story!=(w.mode==1))throw new IOException("Falscher Sicherungsmodus");
        int slot=existing.size()==3?existing.get(2):0;
        if(existing.size()<3)while(existing.contains(slot))slot++;
        // Never rotate pre-failure checkpoints out in favor of a replacement world.
        if(existing.size()==3){
            List<Long> emergencies=emergencyDates(w);
            if(!emergencies.isEmpty()){
                long first=emergencies.get(emergencies.size()-1);
                if(date(w,slot)<=first){
                    slot=existing.get(0);
                    if(date(w,slot)<=first)return;
                }
            }
        }
        write(backup(w,slot),bytes);
    }
    SavedWorld restore(SavedWorld w,int i,long expected)throws IOException{
        if(i<0||i>2||expected<=0||deleted(w.id)||date(w,i)!=expected)throw new IOException("Sicherung hat sich geändert");
        byte[] bytes=backup(w,i).readFully();
        return restoreCopy(w,bytes);
    }
    // Versions through 3.5.0 saved emergency copies in filesDir, even for named worlds.
    private String emergencyPrefix(SavedWorld w){return file(w).getBaseFile().getName()+"-damaged-";}
    List<Long> emergencyDates(SavedWorld w){
        List<Long> dates=new ArrayList<>();
        if(deleted(w.id))return dates;
        String prefix=emergencyPrefix(w);
        String[] names=root.list();
        if(names!=null)for(String name:names)if(name.startsWith(prefix)){
            try{
                long time=Long.parseLong(name.substring(prefix.length()));
                if(time>0&&name.equals(prefix+time)&&new File(root,name).isFile())dates.add(time);
            }catch(NumberFormatException ignored){}
        }
        dates.sort(Collections.reverseOrder());
        return dates;
    }
    byte[] original(SavedWorld w,long time)throws IOException{
        if(deleted(w.id))throw new IOException("Welt gelöscht");
        if(time==0)return file(w).readFully();
        if(time<0)throw new IOException("Ungültige Kopie");
        return java.nio.file.Files.readAllBytes(new File(root,emergencyPrefix(w)+time).toPath());
    }
    SavedWorld recover(SavedWorld w,long time)throws IOException{
        if(time<=0)throw new IOException("Ungültige Kopie");
        byte[] bytes=original(w,time);
        return restoreCopy(w,bytes);
    }
    // 3.5.0 removed metadata and checkpoints on deletion, but left startup copies.
    static final class LostCopy {
        final String id;
        final long time;
        private LostCopy(String id,long time){this.id=id;this.time=time;}
        String label(){
            String name=id.equals("story")?"Storywelt":id.equals("creative")?"Kreativwelt":"Welt "+id.substring(0,8);
            return name+" · "+java.text.DateFormat.getDateTimeInstance().format(new Date(time));
        }
        private String filename(){
            String stem=id.equals("creative")?"world":id;
            return stem+".mcworld-damaged-"+time;
        }
    }
    List<LostCopy> findLostCopies()throws IOException{
        String[] files=root.list();
        if(files==null)throw new IOException("Weltenordner nicht lesbar");
        List<LostCopy> found=new ArrayList<>();
        String marker=".mcworld-damaged-";
        for(String filename:files){
            int pos=filename.indexOf(marker);
            if(pos<1)continue;
            String stem=filename.substring(0,pos);
            String id=stem.equals("world")?"creative":stem;
            try{
                new SavedWorld(id,"Prüfung",id.equals("story")?1:0);
                long time=Long.parseLong(filename.substring(pos+marker.length()));
                LostCopy item=new LostCopy(id,time);
                if(time>0&&item.filename().equals(filename)&&deleted(id)&&new File(root,filename).isFile())found.add(item);
            }catch(IllegalArgumentException ignored){/* Unrelated file. */}
        }
        found.sort((a,b)->Long.compare(b.time,a.time));
        return found;
    }
    byte[] lostBytes(LostCopy item)throws IOException{
        if(!deleted(item.id))throw new IOException("Kopie nicht verfügbar");
        return java.nio.file.Files.readAllBytes(new File(root,item.filename()).toPath());
    }
    private SavedWorld restoreCopy(SavedWorld w,byte[] bytes)throws IOException{
        World decoded=decodeLocal(bytes);
        if(decoded.story!=(w.mode==1))throw new IOException("Falscher Sicherungsmodus");
        return copy("Kopie "+w.name.substring(0,Math.min(w.name.length(),42)),cleanCopy(decoded,bytes));
    }
    // Only the new copy is normalized. copy() validates it with the strict decoder.
    private static byte[] cleanCopy(World decoded,byte[] bytes)throws IOException{
        return decoded.nature.staleFlows==0?bytes:decoded.encode();
    }
    SavedWorld restoreLost(LostCopy item)throws IOException{
        byte[] bytes=lostBytes(item);
        World decoded=decodeLocal(bytes);
        if(item.id.equals("story")&&!decoded.story||item.id.equals("creative")&&decoded.story)
            throw new IOException("Weltmodus stimmt nicht überein");
        return copy(decoded.story?"Gerettete Storywelt":"Gerettete Kreativwelt",cleanCopy(decoded,bytes));
    }
    void delete(SavedWorld world)throws IOException{
        // Mark first: a crash, a stale save or a legacy fallback must never resurrect this world.
        List<Long> dates=emergencyDates(world);
        write(tombstone(world.id),new byte[]{1});erase(world);
        for(long time:dates)new AtomicFile(new File(root,emergencyPrefix(world)+time)).delete();
    }
    SavedWorld entry(String id) throws IOException {
        try{new SavedWorld(id,"Prüfung","story".equals(id)?1:0);}catch(IllegalArgumentException e){throw new IOException("Ungültige Welt-ID",e);}
        if(deleted(id))throw new IOException("Diese Welt wurde gelöscht.");
        if ("creative".equals(id) || "story".equals(id)) {
            AtomicFile meta = metadata(id);
            if (!meta.getBaseFile().exists() && !new File(meta.getBaseFile() + ".bak").exists())
                return SavedWorld.legacy("story".equals(id) ? 1 : 0);
        }
        try { new SavedWorld(id, "Prüfung", "story".equals(id) ? 1 : 0); }
        catch (IllegalArgumentException e) { throw new IOException("Ungültige Welt-ID", e); }
        return SavedWorld.decode(metadata(id).readFully(), id);
    }
    List<SavedWorld> list() throws IOException {
        LinkedHashMap<String, SavedWorld> entries = new LinkedHashMap<>();
        if(!deleted("creative"))entries.put("creative", entry("creative")); if(!deleted("story"))entries.put("story", entry("story"));
        if (directory.exists()) {
            File[] files = directory.listFiles();
            if (files == null) throw new IOException("Weltenordner nicht lesbar");
            for (File candidate : files) {
                String name = candidate.getName();
                if (name.endsWith(".meta.bak")) name = name.substring(0, name.length() - 4);
                if (name.endsWith(".meta")) {
                    String id = name.substring(0, name.length() - 5);
                    if (!deleted(id)&&!entries.containsKey(id)) entries.put(id, entry(id));
                }
            }
        }
        List<SavedWorld> result = new ArrayList<>(entries.values());
        result.sort(Comparator.comparingInt((SavedWorld w) -> w.mode).thenComparing(w -> w.name, String.CASE_INSENSITIVE_ORDER));
        return result;
    }
    void describe(SavedWorld world) throws IOException { if(deleted(world.id))throw new IOException("Diese Welt wurde gelöscht.");write(metadata(world.id), world.encode()); }
    boolean nameUsed(String name, int mode, String exceptId) throws IOException {
        for (SavedWorld world : list())
            if (world.mode == mode && !world.id.equals(exceptId) && world.name.equalsIgnoreCase(name.trim())) return true;
        return false;
    }
    World read(SavedWorld entry) throws IOException {
        if(deleted(entry.id))throw new IOException("Diese Welt wurde gelöscht.");
        AtomicFile source = file(entry);
        if (("creative".equals(entry.id) || "story".equals(entry.id))
                && !source.getBaseFile().exists() && !new File(source.getBaseFile() + ".bak").exists())
            return World.fresh(20261025L + entry.mode, entry.mode == 1);
        World world = decodeLocal(source.readFully());
        if (world.story != (entry.mode == 1)) throw new IOException("Weltmodus stimmt nicht überein");
        return world;
    }
    private static World decodeLocal(byte[] bytes)throws IOException{
        try{return World.decodeLocal(bytes);}
        catch(RuntimeException e){throw new IOException("Lesefehler im Spielstand",e);}
    }
    SavedWorld importCopy(String name,byte[] bytes)throws IOException {
        if(bytes==null||bytes.length>WorldTransfer.MAX_WORLD)throw new IOException("Ungültige Weltgröße");
        return copy(name,bytes);
    }
    private SavedWorld copy(String name,byte[] bytes)throws IOException{
        World decoded=World.decode(bytes);int mode=decoded.story?1:0;
        String base;try{base=SavedWorld.create(name,mode).name;}catch(IllegalArgumentException e){throw new IOException("Ungültiger Weltname",e);}
        String unique=base;
        for(int number=2;nameUsed(unique,mode,null);number++){
            if(number>10000)throw new IOException("Zu viele gleichnamige Welten");
            String suffix=" ("+number+")";unique=base.substring(0,Math.min(base.length(),48-suffix.length()))+suffix;
        }
        SavedWorld entry=SavedWorld.create(unique,mode);AtomicFile destination=file(entry);
        if(destination.getBaseFile().exists())throw new IOException("Welt-ID bereits vorhanden");
        try{write(destination,bytes);describe(entry);return entry;}
        catch(IOException e){destination.delete();metadata(entry.id).delete();throw e;}
    }
    static void write(AtomicFile destination, byte[] data) throws IOException {
        File parent = destination.getBaseFile().getParentFile();
        if (parent == null || !parent.isDirectory() && !parent.mkdirs()) throw new IOException("Speicherordner nicht verfügbar");
        FileOutputStream stream = null;
        try { stream = destination.startWrite(); stream.write(data); destination.finishWrite(stream); }
        catch (IOException e) { if (stream != null) destination.failWrite(stream); throw e; }
    }
}

