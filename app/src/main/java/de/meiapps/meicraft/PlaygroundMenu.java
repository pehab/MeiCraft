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
        page.tile("hammer","Spielgerät bauen","Schau auf den Boden und wähle ein Gerät.",this::build,0xff81532e);
        page.tile("play",play.ride!=null?"Aussteigen":"Los geht’s","An der Station starten oder schaukeln",this::use,0xff216351);
        page.tile("gear","Bearbeiten","Schau auf das Gerät zum Drehen, Färben oder Entfernen.",()->new HomeControls(menu).open(),0xff385582);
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
    void edit(HomeControls h){
        Item p=h.old;
        boolean rotate=p.finish==GOAL||p.finish==SWING;
        PlayMenu.Page page=menu.new Page(name(p),true);
        if(p.finish!=JUMP)page.tile("gear",rotate?"Drehen":"Farbe · "+GROUP[p.turn],rotate?"Um eine Vierteldrehung":"Zur nächsten Gruppe wechseln",()->{
            int turn=(p.turn+1)%4;h.save(p.style(p.finish,turn,p.on,0),0,0,rotate?"Gedreht":GROUP[turn]);
        },0xff385582);
        page.tile("bin","Entfernen","Der Boden bleibt erhalten.",()->h.save(null,0,0,"Spielgerät entfernt"),0xff843b43);
        page.row("Zurück zum Spiel","",null);page.show();
    }
}
