package de.meiapps.meicraft;

import android.app.AlertDialog;
import java.util.*;
import de.meiapps.meicraft.Mechanics.Block;
import de.meiapps.meicraft.Machines.Rig;

/** Pick actual blocks with the crosshair. Only the completed configuration is shared. */
final class MachineControls {
    final GameView game;
    final MainActivity a;
    volatile World draft;
    int axis;
    final List<Block> selected=new ArrayList<>(),buttons=new ArrayList<>();
    boolean choosingSwitch;
    volatile boolean saving;
    volatile String instruction="";
    MachineControls(GameView game){this.game=game;a=game.activity;}
    boolean editing(){return draft!=null;}
    String hint(){return instruction;}
    synchronized void cancel(){
        draft=null;selected.clear();buttons.clear();choosingSwitch=false;
        if(game.mechanics!=null)game.mechanics.highlights=Collections.emptyList();
    }
    void step(World w,float dt){
        Machines m=w.machines;
        if(!m.rigs.isEmpty()||m.dirty)m.step(w,w.online?game.art.now():m.now+Math.round(dt*1000));
    }
    void choose(String title,String[] rows,java.util.function.IntConsumer action){
        a.paused=true;game.clearInput();World w=game.world;
        new AlertDialog.Builder(a).setTitle(title).setItems(rows,(d,i)->a.handler.post(()->{
            if(game.world==w)action.accept(i);
        })).setNegativeButton("Zurück",null).setOnDismissListener(d->a.resumePlay()).show();
    }
    void menu(){
        if(saving){game.message("Antrieb wird gespeichert …");return;}
        if(editing()){
            boolean next=axis!=0&&!choosingSwitch;
            choose(axis==0?"Aufzug einrichten":"Drehmotor einrichten",
                new String[]{next?"Weiter zum Schalter":"Speichern","Weiter auswählen","Auswahl verwerfen"},i->{
                    if(i==2){cancel();return;}
                    if(i!=0)return;
                    synchronized(game.world){synchronized(this){
                        if(next){
                            if(selected.size()<2){game.message("Drehpunkt und mindestens einen weiteren Block auswählen");return;}
                            choosingSwitch=true;preview();return;
                        }
                        finish();
                    }}
                });return;
        }
        List<String> rows=new ArrayList<>(Arrays.asList("Neuer Aufzug","Neuer Drehmotor","Bauanleitung"));
        World w=game.world;List<Rig> list;
        synchronized(w){
            list=new ArrayList<>(w.machines.rigs.values());
            for(Rig r:list)rows.add(r.label()+(r.active?(r.moving(w.machines.now)?" · läuft":""):" · blockiert"));
        }
        choose("Aufzüge und Drehmotoren",rows.toArray(new String[0]),i->{
            if(i==0)begin(0);
            else if(i==1)choose("Drehachse",new String[]{"X · Rad in der YZ-Ebene","Y · Karussell","Z · Rad in der XY-Ebene"},n->begin(n+1));
            else if(i==2)help();
            else manage(list.get(i-3));
        });
    }
    void help(){
        a.paused=true;
        new AlertDialog.Builder(a).setTitle("Bauen und fahren").setMessage(
            "Aufzug\nBaue eine feste Plattform bis 5 × 5. Markiere mit + zwei gegenüberliegende Ecken. Für einen einzigen Block wähle ihn zweimal. Wähle 2 bis 6 feste Rufschalter neben dem Schacht. Der erste gehört zur Starthöhe, die anderen sitzen entsprechend höher oder tiefer. Lass zwei Blöcke Kopffreiheit. Eine Druckplatte direkt unter dem Rufschalter öffnet bei Ankunft deine Tür.\n\n"+
            "Drehmotor\nWähle die Achse, dann mit + den Drehpunkt und bis zu 24 weitere Blöcke. Halte den ganzen Drehkreis frei. Bei X und Z kannst du danach im Menü Gondeln anbauen. Mit ⚙ geht es zum festen Schalter neben dem Drehkreis.\n\n"+
            "Mit − nimmst du die letzte Auswahl zurück. ⚙ speichert die Auswahl. Danach den Schalter anvisieren und ⚙ drücken. Auf dem Aufzug fahren ↓ und ↑ zur nächsten Etage. Für die Etagenwahl vom Schalter wegschauen und »Etage wählen« antippen. Zum Mitfahren den Flugmodus ausschalten.")
            .setPositiveButton("Verstanden",null).setOnDismissListener(d->a.resumePlay()).show();
    }
    synchronized void begin(int mode){
        if(game.lookOnly){game.message("Zum Einrichten in den Baumodus wechseln");return;}
        cancel();game.mechanics.cancel();game.art.spraying=false;game.rail.tool=-1;axis=mode;draft=game.world;preview();
    }
    void preview(){
        List<int[]> marks=new ArrayList<>();
        for(List<Block> list:Arrays.asList(selected,buttons))for(Block b:list)marks.add(new int[]{b.x,b.y,b.z});
        game.mechanics.highlights=marks;game.mechanics.highlightUntil=Long.MAX_VALUE;
        if(axis==0)instruction=selected.isEmpty()?"Aufzug · erste Ecke mit + wählen":selected.size()==1?
            "Gegenüberliegende Ecke mit + wählen":"Rufschalter mit + · "+buttons.size()+"/6 · erster = Start · ⚙ fertig";
        else instruction=choosingSwitch?(buttons.isEmpty()?"Festen Schalter außerhalb des Drehkreises mit + wählen":"⚙ zum Speichern"):
            selected.isEmpty()?"Drehpunkt mit + wählen":"Drehmotor · + weitere Blöcke · "+selected.size()+"/25 · ⚙ weiter";
    }
    synchronized boolean capture(World w,int[] hit,boolean add){
        if(!editing())return false;
        if(w!=draft){cancel();return true;}
        if(saving)return true;
        if(!add){
            if(!buttons.isEmpty())buttons.remove(buttons.size()-1);
            else if(choosingSwitch)choosingSwitch=false;
            else if(!selected.isEmpty())selected.remove(selected.size()-1);
            else cancel();
            if(editing())preview();return true;
        }
        if(hit==null){game.message("Näher an einen Block herangehen");return true;}
        try{
            Block b=new Block(hit[0],hit[1],hit[2],w.get(hit[0],hit[1],hit[2]));Mechanics.valid(b);
            if(w.machines.occupied(w,b.x,b.y,b.z))throw new IllegalArgumentException("Bereits für einen Antrieb reserviert");
            if(choosingSwitch||axis==0&&selected.size()==2){
                if(buttons.size()>=(axis==0?6:1))throw new IllegalArgumentException("⚙ zum Speichern oder − für zurück");
                for(Block other:buttons)if(b.y==other.y)throw new IllegalArgumentException("Pro Etage einen Schalter auswählen");
                buttons.add(b);
            }else{
                if(!selected.isEmpty()){
                    Block p=selected.get(0);
                    if(axis==0&&(p.y!=b.y||Math.abs(p.x-b.x)>4||Math.abs(p.z-b.z)>4))
                        throw new IllegalArgumentException("Gleiche Höhe, höchstens 5 × 5");
                    if(axis!=0){
                        for(Block other:selected)if(other.key().equals(b.key()))throw new IllegalArgumentException("Schon markiert");
                        if(Math.max(Math.abs(p.y-b.y),Math.max(Math.abs(p.x-b.x),Math.abs(p.z-b.z)))>7)
                            throw new IllegalArgumentException("Maximal 7 Blöcke je Richtung vom Drehpunkt");
                    }
                }
                if(selected.size()==25)throw new IllegalArgumentException("Maximal 25 Blöcke");
                selected.add(b);
            }
            preview();
        }catch(IllegalArgumentException ex){game.message(ex.getMessage());}
        return true;
    }
    void finish(){
        World w=draft;if(w==null)return;
        if(selected.size()<2||buttons.size()<(axis==0?2:1)){game.message(axis==0?"Zwei Ecken und mindestens zwei Schalter wählen":"Einen festen Schalter wählen");return;}
        List<Block> parts=new ArrayList<>(selected);
        if(axis==0){
            Block p=selected.get(0),q=selected.get(1);parts.clear();
            for(int x=Math.min(p.x,q.x);x<=Math.max(p.x,q.x);x++)for(int z=Math.min(p.z,q.z);z<=Math.max(p.z,q.z);z++)
                parts.add(new Block(x,p.y,z,w.get(x,p.y,z)));
        }
        try{
            Rig rig=new Rig(buttons.toArray(new Block[0]),parts.toArray(new Block[0]),axis,2,0,0,0,false);
            save(w,null,rig);
        }catch(IllegalArgumentException e){game.message(e.getMessage());}
    }
    Rig cabin(World w){
        if(editing()||game.mechanics.stage!=0)return null;
        Rig r=w.machines.riding(w);
        return r!=null&&r.lift()?r:null;
    }
    boolean travel(int direction){
        World w=game.world;
        synchronized(w){
            Rig r=cabin(w);
            if(r==null)return false;
            if(w.flying){game.message("Zum Mitfahren den Flugmodus ausschalten");return true;}
            if(saving||r.moving(w.machines.now)){game.message("Bitte bis zum Halt warten");return true;}
            int next=r.adjacentStop(direction);
            if(next<0)game.message(direction>0?"Oberste Etage":"Unterste Etage");
            else change(r,next,r.rate,true);
            return true;
        }
    }
    boolean use(){
        if(editing()){menu();return true;}
        if(game.mechanics.stage!=0)return false;
        World w=game.world;
        synchronized(w){
            if(w.machines.rigs.isEmpty())return false;
            int[] hit=w.ray(6);
            Rig button=hit==null?null:w.machines.button(hit[0],hit[1],hit[2]);
            if(button!=null){
                int floor=button.index(new Block(hit[0],hit[1],hit[2],0));
                change(button,floor,button.rate,button.lift()||!button.running);
                return true;
            }
            if(hit!=null&&w.mechanics.at(w,hit[0],hit[1],hit[2])!=null)return false;
            Rig ride=w.machines.riding(w);
            if(ride!=null){manage(ride);return true;}
        }
        return false;
    }
    void manage(Rig r){
        List<String> rows=new ArrayList<>();
        if(r.lift())for(int i=0;i<r.buttons.length;i++){
            int h=r.floor(i);
            rows.add((h==0?"Start":(h>0?"+":"")+h+" Blöcke")+" · Höhe "+(r.parts[0].y+h));
        }else{rows.add(r.running?"Anhalten":"Starten");rows.add("Drehrichtung umkehren");}
        int speed=rows.size();
        rows.add("Tempo ändern · Stufe "+Math.abs(r.rate));rows.add("Schalter markieren");rows.add("Antrieb entfernen");
        if(r.axis==Machines.X||r.axis==Machines.Z)rows.add(r.cabins==null?"Riesenrad · Gondeln anbauen":"Gondeln ändern oder abbauen");
        choose(r.label(),rows.toArray(new String[0]),i->{
            if(i==speed)choose("Tempo",r.lift()?new String[]{"Langsam · 1,5 Blöcke/s","Normal · 3 Blöcke/s","Schnell · 4,5 Blöcke/s"}:
                new String[]{"24 Sekunden pro Runde","12 Sekunden pro Runde","8 Sekunden pro Runde"},
                n->change(r,r.target,(r.rate<0?-1:1)*(n+1),r.running));
            else if(i==speed+1){
                List<int[]> marks=new ArrayList<>();for(Block b:r.buttons)marks.add(new int[]{b.x,b.y,b.z});
                game.mechanics.highlights=marks;game.mechanics.highlightUntil=System.currentTimeMillis()+15000;
            }else if(i==speed+2)choose("Blöcke in die Startposition setzen?",new String[]{"Antrieb entfernen"},n->save(game.world,r,null));
            else if(i==speed+3)wheel(r);
            else if(r.lift())change(r,i,r.rate,true);
            else change(r,0,i==1?-r.rate:r.rate,i==1?r.running:!r.running);
        });
    }
    void wheel(Rig r){
        if(r.running){game.message("Zuerst den Motor anhalten");return;}
        String axis=r.axis==Machines.X?"X":"Z";
        choose("Gondeln · Umbau in Startposition",new String[]{
            "4 Gondeln · Radius ab 3","6 Gondeln · Radius ab 4","8 Gondeln · Radius ab 5",
            "Gondeln entfernen","Bauanleitung"},n->{
            if(n==4){
                a.paused=true;
                new AlertDialog.Builder(a).setTitle("Riesenrad").setMessage(
                    "Baue das Rad flach in einer senkrechten Ebene. Der erste Motorblock ist die Mitte. Der äußerste markierte Block bestimmt den Radius. Wähle die Seite für die Gondeln und halte dort zwei Blockreihen frei. Unter dem tiefsten Radblock brauchst du drei freie Ebenen.\n\n"+
                    "Steige von der Außenseite ein. Mit ⚙ kannst du an Bord starten. Jede Gondel hält unten vier Sekunden. Schalte den Flugmodus zum Mitfahren aus.")
                    .setPositiveButton("Verstanden",null).setOnDismissListener(d->a.resumePlay()).show();return;
            }
            if(n==3){if(r.cabins!=null)retrofit(r,0);return;}
            int count=4+2*n;
            choose("Auf welcher Seite?",new String[]{"+"+axis+" · höhere Koordinate","−"+axis+" · niedrigere Koordinate"},i->retrofit(r,i==0?count:-count));
        });
    }
    void retrofit(Rig r,int layout){
        World w=game.world;
        synchronized(w){
            if(w.machines.riding(w)==r){game.message("Vor dem Umbau bitte aussteigen");return;}
            try{save(w,r,r.retrofit(layout,w.online?game.art.now():w.machines.now));}
            catch(IllegalArgumentException ex){game.message(ex.getMessage());}
        }
    }
    void change(Rig r,int goal,int rate,boolean running){
        World w=game.world;
        synchronized(w){
            if(!r.active){game.message("Fahrweg oder Antrieb blockiert");return;}
            long time=w.online?game.art.now():w.machines.now;
            save(w,r,r.command(time,goal,rate,running));
        }
    }
    void save(World w,Rig old,Rig next){
        if(saving||game.world!=w)return;
        Block anchor=(old==null?next:old).buttons[0];
        try{
            synchronized(w){
                if(w.machines.rigs.get(Machines.key(w,anchor))!=old)throw new IllegalArgumentException("Antrieb inzwischen geändert");
                if(old==null){
                    if(w.machines.rigs.size()>=256)throw new IllegalArgumentException("Maximal 256 Antriebe");
                    w.machines.validate(w,next);
                }
                if(old!=null)w.machines.validateReplacement(w,old,next);
                if(next==null)for(Block b:old.parts)if(w.overlapsPlayer(b.x,b.y,b.z))throw new IllegalArgumentException("Bitte die Startposition freimachen");
                if(w.online){
                    OnlineSession session=a.online.session;
                    if(session==null||!(session.modern instanceof OnlineV6))throw new IllegalArgumentException("Aktuelle Online-Welt erforderlich");
                    saving=true;
                    ((OnlineV6)session.modern).drive(old,next,error->{
                        saving=false;if(w!=game.world)return;
                        if(error!=null){game.message(error.getMessage());return;}
                        if(old==null)cancel();game.message(notice(old,next));
                    });
                }else{
                    w.machines.update(w,anchor,next==null?"":next.encode());w.revision++;
                    w.machines.rebuild(w);
                    if(old==null)cancel();game.message(notice(old,next));
                }
            }
        }catch(Exception e){saving=false;game.message(e.getMessage());}
    }
    String notice(Rig old,Rig next){
        if(next==null)return "Antrieb entfernt";
        if(old==null)return "Bereit · Schalter anvisieren und ⚙ drücken";
        if(old.layout!=next.layout)return next.cabins==null?"Gondeln entfernt":"Riesenrad bereit · von außen einsteigen";
        return next.lift()?"Zielhöhe "+(next.parts[0].y+next.floor(next.target)):next.running?"Motor läuft":"Motor steht";
    }
}
