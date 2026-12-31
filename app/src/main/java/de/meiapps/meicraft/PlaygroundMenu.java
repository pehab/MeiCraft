package de.meiapps.meicraft;

import static de.meiapps.meicraft.Playground.*;
import de.meiapps.meicraft.Furniture.Item;

final class PlaygroundMenu {
    final PlayMenu menu;
    final World w;
    final GameView g;
    final Playground play;
    PlaygroundMenu(PlayMenu menu){this.menu=menu;g=menu.g;w=menu.world;play=w.play;}
    void say(String words){g.message(words);if(!menu.a.kids.automatic)menu.a.kids.say(words);}
    boolean free(){
        if(g.helm.driving>=0||w.tracks.ride.active()||w.boat.active||w.home.seat>=0||play.ride!=null){
            say("Bitte zuerst aussteigen.");return false;
        }
        return true;
    }
    void open(){
        PlayMenu.Page page=menu.new Page("Spiel und Spaß",true);
        Item pending;
        synchronized(w){pending=play.moving;}
        if(pending!=null){
            page.tile("fun"+icon(pending),"Hierhin versetzen","Schau auf den neuen Boden.",()->move(pending),0xff216351);
            page.tile("cancel","Versetzen abbrechen","Alles bleibt am alten Platz.",()->{
                synchronized(w){play.moving=null;}
            },0xff843b43);
        }
        page.tile("hammer","Spielgerät bauen","Schau auf den Boden und wähle ein Gerät.",this::build,0xff81532e);
        page.tile("play",play.ride!=null?"Aussteigen":"Los geht’s","An der Station starten oder schaukeln",this::use,0xff216351);
        page.tile("gear","Bearbeiten","Wähle ein Spielgerät oder einen Punkt deiner Bahn.",this::select,0xff385582);
        page.tile("fun9","Fußball · "+play.score,"Ball vor dir ablegen. Zum Schießen auf den Ball zulaufen.",()->{
            synchronized(w){if(free())say(play.spawnBall(w)?"Lauf auf den Ball zu!":"Hier fehlt Platz.");}
        },0xff366338);
        if(play.ball)page.tile("cancel","Ball weglegen","Trefferzahl behalten",()->{synchronized(w){play.ball=false;}},0xff385582);
        page.tile("fun10",play.seeking?"Suche beenden":"Verstecken",play.seeking?"Spieler wieder anzeigen":"Du suchst. Zähle zwanzig Sekunden mit geschlossenen Augen.",()->{
            synchronized(w){
                if(play.seeking){play.seeking=false;return;}
                if(!free())return;
                play.stopRace();g.map.goal=null;g.clearInput();play.seeking=true;play.hide=20;
                menu.a.kids.say("Versteckt euch! Ich zähle bis zwanzig.");
            }
        },0xff514970);
        page.tile("fun11","Feuerwerk","Ein bunter Sternenhimmel",()->{synchronized(w){play.fire(w);}},0xff704084);
        if(play.start!=null){
            page.tile("fun5","Zurück zum Punkt","Zur letzten Marke zurück, die Zeit läuft weiter.",()->{
                synchronized(w){
                    if(!free())return;
                    Item p=play.respawn;
                    if(valid(w,p)&&play.place(w,p.x+.5f,p.y+2.62f,p.z+.5f))g.resetMotion();
                    else say("Kontrollpunkt blockiert");
                }
            },0xff385582);
            page.tile("cancel","Rennen beenden","Zeitmessung abbrechen",()->{synchronized(w){play.stopRace();}},0xff893739);
        }
        if(!play.result.isEmpty())page.tile("fun6",play.result,"Letzte Zielzeit",()->say(play.result),0xff366338);
        page.row("Zurück zum Spiel","",null);page.show();
    }
    void build(){
        PlayMenu.Page page=menu.new Page("Auf den Boden stellen",true);
        String[] tips={"Im Laufen darauf treten und hochspringen.","Setze eine Station oben und eine unten.",
            "Lass vor und hinter dem Sitz Platz.","Baue ein Tor und lauf mit Blick zum Tor auf den Ball zu.",
            "Stell dich darauf und wähle Los geht’s.","Sammle alle Punkte der Startfarbe.","Hier endet die Zeitmessung.",
            "Zwei Stationen derselben Farbe verbinden sich.","Baue zwei Stationen für die Fahrt im offenen Sitz."};
        for(int i=0;i<9;i++){
            int k=i;
            page.tile("fun"+i,i==8?"Sessellift":NAMES[i],tips[i],()->place(k),0xff28655d);
        }
        page.row("Zurück","",this::open);page.show();
    }
    void place(int k){
        HomeControls h=new HomeControls(menu);
        try{
            synchronized(w){
                int[] hit=w.home.target(w);
                if(hit==null){say("Schau auf einen festen Boden.");return;}
                h.x=hit[0];h.y=hit[1];h.z=hit[2];h.key=w.idx(h.x,h.y,h.z);
                Item p=w.home.make(w,h.x,h.y,h.z,Furniture.PLAY,k==8?LIFT:k,0);
                if(k==8)p=p.style(LIFT,0,true,0);
                h.save(p,0,0,name(p)+" gebaut");
            }
        }catch(IllegalArgumentException ex){say(ex.getMessage());}
    }
    void use(){
        synchronized(w){
            if(play.ride!=null){play.leave();g.resetMotion();return;}
            if(!free())return;
            Item best=null;float min=7;
            for(Item p:play.items){
                if(!valid(w,p)||!(line(p.finish)||p.finish==SWING||p.finish==START)||!near(w,p,2.5f))continue;
                float dx=p.x+.5f-w.x,dz=p.z+.5f-w.z,d=dx*dx+dz*dz;
                if(d<min){best=p;min=d;}
            }
            if(best==null){say("Stell dich an den Start oder eine Station.");return;}
            if(best.finish==START)say(play.race(w,best));
            else{say(play.board(w,best));if(play.ride!=null){g.resetMotion();g.clearInput();}}
        }
    }
    int icon(Item p){return p.finish==LIFT&&p.on?8:p.finish;}
    String point(Item p){
        Item other=play.pairs.get(p);
        if(other==null)return "Station";
        if(p.finish==SLIDE)return p.y>other.y?"Start oben":"Ende unten";
        return p.y==other.y?"Station":p.y>other.y?"Oben":"Unten";
    }
    String label(Item p){
        return name(p)+(line(p.finish)?" · "+point(p)+" · "+GROUP[p.turn]:"")+" · "+p.x+"/"+p.y+"/"+p.z;
    }
    double distanceSquared(Item p){
        double x=p.x+.5-w.x,y=p.y+2.6-w.y,z=p.z+.5-w.z;
        return x*x+y*y+z*z;
    }
    void select(){
        synchronized(w){
            int[] hit=w.home.target(w);
            Item p=hit==null?null:w.home.all.get(w.idx(hit[0],hit[1],hit[2]));
            if(p!=null&&p.kind==Furniture.PLAY){choose(p);return;}
        }
        list(0);
    }
    void list(int offset){
        PlayMenu.Page page=menu.new Page("Spielgerät auswählen",true);
        synchronized(w){
            play.link(w);
            java.util.ArrayList<Item> choices=new java.util.ArrayList<>(play.items);
            choices.sort(java.util.Comparator.comparingDouble(this::distanceSquared));
            if(choices.isEmpty())page.tile("hammer","Erstes Spielgerät bauen","Schau auf den Boden.",this::build,0xff81532e);
            for(int i=offset;i<Math.min(offset+12,choices.size());i++){
                Item p=choices.get(i);
                page.tile("fun"+icon(p),label(p),"Diesen Punkt bearbeiten",()->choose(p),0xff28655d);
            }
            if(offset>0)page.row("Zurück","Vorige Geräte",()->list(offset-12));
            if(offset+12<choices.size())page.row("Weitere Geräte","",()->list(offset+12));
        }
        page.row("Zurück zum Spiel","",null);page.show();
    }
    void choose(Item p){
        HomeControls h=new HomeControls(menu);
        h.x=p.x;h.y=p.y;h.z=p.z;h.key=w.idx(p.x,p.y,p.z);h.old=p;
        edit(h);
    }
    void move(Item p){
        try{
            synchronized(w){
                if(play.moving!=p||!free())return;
                if(!valid(w,p)){play.moving=null;say("Bitte das Spielgerät neu auswählen.");return;}
                int[] hit=w.home.target(w);
                if(hit==null){say("Schau auf den neuen Boden.");return;}
                Item next=play.destination(w,p,hit[0],hit[1],hit[2]);
                if(w.online){
                    OnlineSession session=menu.a.online==null?null:menu.a.online.session;
                    Furniture.require(session!=null&&session.world==w&&session.healthy&&!session.streaming&&session.modern instanceof OnlineV6,"Verbindung abwarten");
                    ((OnlineV6)session.modern).movePlay(p,next);
                }else play.relocate(w,p,next);
                play.moving=null;
            }
            if(!w.online){menu.a.save();say("Spielgerät versetzt");}
        }catch(IllegalArgumentException ex){say(ex.getMessage());}
    }
    void edit(HomeControls h){
        Item p=h.old,other;
        boolean rotate=p.finish==GOAL||p.finish==SWING;
        PlayMenu.Page page;
        synchronized(w){
            if(w.home.all.get(h.key)!=p){say("Bitte neu auswählen.");return;}
            play.link(w);other=play.pairs.get(p);
            page=menu.new Page(label(p),true);
            String what=line(p.finish)?point(p):name(p);
            page.tile("hammer",what+" versetzen","Schau danach auf den neuen Boden und wähle unter Spiel und Spaß Hierhin versetzen.",()->{
                synchronized(w){if(!free())return;play.moving=p;}
                say("Schau auf den neuen Boden. Dann Spiel und Spaß, Hierhin versetzen.");
            },0xff216351);
            if(other!=null)page.tile("fun"+icon(other),point(other)+" bearbeiten",label(other),()->choose(other),0xff28655d);
        }
        if(p.finish!=JUMP)page.tile("gear",rotate?"Drehen":"Farbe · "+GROUP[p.turn],rotate?"Um eine Vierteldrehung":"Zur nächsten Gruppe wechseln",()->{
            int turn=(p.turn+1)%4;h.save(p.style(p.finish,turn,p.on,0),0,0,rotate?"Gedreht":GROUP[turn]);
        },0xff385582);
        page.tile("gear","Andere Spielgeräte","Alle Geräte in der Nähe anzeigen",()->list(0),0xff385582);
        page.tile("bin",line(p.finish)?"Station entfernen":"Entfernen","Der Boden bleibt erhalten.",()->h.save(null,0,0,"Spielgerät entfernt"),0xff843b43);
        page.row("Zurück zum Spiel","",null);page.show();
    }
}
