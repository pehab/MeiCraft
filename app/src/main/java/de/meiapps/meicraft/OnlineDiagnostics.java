package de.meiapps.meicraft;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;

/** Local, bounded diagnostics: no request URLs, payloads, user IDs or credentials. */
public final class OnlineDiagnostics {
    private final long started=System.currentTimeMillis();
    private long requests,failures,documents,writes,deletes,receivedBytes,sentBytes,mergedPositions,ownRegionSkips;
    private final long[] actionTimes=new long[256];
    private long actionCount,maxAction,cachedRegions,cachedBlocks,tailBlocks,liveEvents,liveWrites,checkpointCount,checkpointGeneration,checkpointDocuments;private long mechanismRetries,mechanismConflicts,sharedCheckpoint=-1;private String checkpointState="noch nicht geprüft",treeState="noch nicht geprüft";private boolean live,journalActive,journal;
    private final Map<String,Long> operations=new LinkedHashMap<>();
    private final ArrayDeque<String> errors=new ArrayDeque<>();
    public static String clean(String text,String... secrets){
        String value=text==null?"":text;
        for(String secret:secrets)if(secret!=null&&!secret.isEmpty())value=value.replace(secret,"[entfernt]");
        value=value.replaceAll("(?i)(bearer\\s+)[^\\s\\\"']+","$1[entfernt]")
            .replaceAll("eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+","[Token entfernt]")
            .replaceAll("(?i)(auth|key|token|refresh_token|id_token|access_token)=([^&\\s\\\"']+)","$1=[entfernt]")
            .replaceAll("[a-fA-F0-9]{32}","[Kennung entfernt]")
            .replaceAll("[\\r\\n\\t]+"," ").trim();
        return value.length()>1200?value.substring(0,1200)+" …":value;
    }
    public synchronized void actionCompleted(long nanos){long duration=Math.max(0,nanos);actionTimes[(int)(actionCount%actionTimes.length)]=duration;actionCount++;maxAction=Math.max(maxAction,duration);}
    private double actionPercentile(int p){
        int n=(int)Math.min(actionCount,actionTimes.length);if(n==0)return 0;
        long[] sorted=java.util.Arrays.copyOf(actionTimes,n);java.util.Arrays.sort(sorted);return sorted[Math.min(n-1,(int)Math.ceil(n*p/100.0)-1)]/1e6;
    }
    public synchronized void journal(boolean connected){journalActive=true;journal=connected;}
    public synchronized void checkpoint(long generation,long documents){checkpointCount++;checkpointGeneration=generation;checkpointDocuments+=documents;}
    public synchronized void treeState(String state){treeState=clean(state);}
    public synchronized void mechanismConflict(){mechanismConflicts++;}
    public synchronized void mechanismRetry(){mechanismRetries++;}
    public synchronized void checkpointState(String state){checkpointState=clean(state);}
    public synchronized void sharedCheckpoint(long generation){sharedCheckpoint=Math.max(sharedCheckpoint,generation);}
    public synchronized void realtime(boolean connected){live=connected;}
    public synchronized void realtimeEvent(){liveEvents++;}
    public synchronized void realtimeWrite(){liveWrites++;}
    public synchronized void tailApplied(long blocks){tailBlocks+=blocks;}
    public synchronized void cacheRestored(long blocks){cachedRegions++;cachedBlocks+=blocks;}
    public synchronized void positionMerged(){mergedPositions++;}
    public synchronized void ownRegionSkipped(){ownRegionSkips++;}
    public synchronized void request(String operation){requests++;operations.put(operation,operations.getOrDefault(operation,0L)+1);}
    public synchronized void sent(long bytes){sentBytes+=Math.max(0,bytes);}
    public synchronized void received(long bytes){receivedBytes+=Math.max(0,bytes);}
    public synchronized void read(long count){documents+=Math.max(0,count);}
    public synchronized void committed(long writeCount,long deleteCount){writes+=writeCount;deletes+=deleteCount;}
    public synchronized String failed(String detail){
        failures++;String entry=new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss",java.util.Locale.ROOT).format(new java.util.Date())+" · "+clean(detail);
        if(errors.size()==12)errors.removeFirst();errors.addLast(entry);return entry;
    }
    private final ArrayDeque<String> shipStops=new ArrayDeque<>();
    private String previousStop="";
    private long previousStopTime;
    synchronized void shipStop(String detail){
        long now=System.currentTimeMillis();
        if(detail.equals(previousStop)&&now-previousStopTime<5000)return;
        previousStop=detail;previousStopTime=now;
        if(shipStops.size()==5)shipStops.removeLast();
        shipStops.addFirst(new java.text.SimpleDateFormat("HH:mm:ss",java.util.Locale.ROOT).format(new java.util.Date(now))+" · "+clean(detail));
    }
    public synchronized String report(){
        StringBuilder out=new StringBuilder("meiCraft Online-Diagnose\n");
        if(!shipStops.isEmpty()){
            out.append("Schiffsblockaden seit App-Start (neueste zuerst)\n");
            for(String stop:shipStops)out.append(stop).append('\n');
        }
        out.append("Kohärente Firestore-Checkpoints: ").append(checkpointCount).append(" · letzter Journal-Stand: ").append(checkpointGeneration).append(" · gesicherte Dokumente: ").append(checkpointDocuments).append("\n");
        out.append("Baumwachstum: ").append(treeState).append("\n");
        out.append("Checkpoint-Host: ").append(checkpointState).append(" · gemeinsamer gesicherter Stand: ").append(sharedCheckpoint<0?"unbekannt":Long.toString(sharedCheckpoint)).append("\n");
        out.append("Mechanik: automatisch wiederholte Konflikte: ").append(mechanismRetries).append(" · nachgewiesene Regel-/Positionskonflikte: ").append(mechanismConflicts).append("\n");
        if(journalActive)out.append("RTDB-Journal: ").append(journal?"verbunden":"nicht verbunden").append("\n");
        out.append("RTDB-Livekanal: ").append(live?"verbunden":"nicht verbunden").append(" · Ereignisse: ").append(liveEvents).append(" · bestätigte RTDB-Writes: ").append(liveWrites).append("\nFirestore-Dokumentzähler enthalten keine RTDB-Operationen.\n");
        out.append("Laufzeit seit App-Start: ").append((System.currentTimeMillis()-started)/60000).append(" min\n")
           .append("HTTP-Anfragen: ").append(requests).append(" · Fehler: ").append(failures)
           .append("\nEmpfangene Dokumente: ").append(documents).append("\nBestätigte Schreibvorgänge: ").append(writes)
           .append(" · Löschvorgänge: ").append(deletes).append("\nEmpfangene Daten: ").append(receivedBytes/1024).append(" KiB (dekodierter Antwortinhalt)\nGesendete Anfrageinhalte: ").append(sentBytes/1024).append(" KiB (ohne HTTP-Header)\n")
           .append("Eingesparte separate Positionsschreibvorgänge: ").append(mergedPositions).append("\n")
           .append("Lokal wiederhergestellte Bereiche: ").append(cachedRegions).append(" · Blockänderungen: ").append(cachedBlocks).append("\n")
           .append("Blockstände direkt aus der Änderungsübersicht: ").append(tailBlocks).append("\n")
           .append("Übersprungene Bereichsabfragen nach eigenen Änderungen: ").append(ownRegionSkips).append("\n")
           .append(String.format(java.util.Locale.GERMAN,"Bestätigte Aktionen mit Render-Übernahme: %d · Dauer p50/p95/p99: %.2f / %.2f / %.2f ms · Maximum: %.2f ms\n(letzte bis zu 256 erfolgreiche Aktionen; inklusive Worker-Wartezeit, Netzwerk und Render-Übernahme, ohne GPU-Ausführung)\n",actionCount,actionPercentile(50),actionPercentile(95),actionPercentile(99),maxAction/1e6))
           .append("Dies sind lokale Zähler, keine Firebase-Abrechnung. Regel- und Indexlesevorgänge sowie Mindestkosten leerer Abfragen sind nicht enthalten.\n\nAnfragen nach Vorgang:\n");
        for(Map.Entry<String,Long> entry:operations.entrySet())out.append(entry.getKey()).append(": ").append(entry.getValue()).append('\n');
        out.append("\nLetzte Fehler:\n");if(errors.isEmpty())out.append("Keine Fehler in dieser App-Sitzung.\n");else for(String error:errors)out.append(error).append('\n');
        return out.toString();
    }
}
