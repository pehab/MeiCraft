package de.meiapps.meicraft;

import static de.meiapps.meicraft.Tracks.*;
import static de.meiapps.meicraft.Railway.*;

final class TransportControls {
    final GameView g;
    final World w;
    final PlayMenu menu;
    final MainActivity a;
    TransportControls(GameView game){g=game;w=g.world;a=g.activity;menu=new PlayMenu(g);}
    void error(String msg){g.message(msg);}
    void open(){
        synchronized(w){
            if(w.tracks.ride.active()||w.boat.active||g.helm.driving>=0){error("Zuerst aussteigen oder Steuer abgeben.");return;}
            PlayMenu.Page page=menu.new Page("Transport");
            if(w.moon){
                page.tile("earth","Zur Heimat","Auch ohne Rakete zurückkehren",()->a.travel(w),0xff315987);
                page.tile("book","Mondbasis","Rückflug, Rohstoffe und Mondfahrzeug",this::moonGuide,0xff534782);
            }else if(w.online&&a.online!=null&&a.online.session!=null){
                String moon=a.online.session.invitation.satellite().id;
                if(a.getSharedPreferences("moon-routes",0).contains(moon))
                    page.tile("rocket","Zur Reisegruppe","Nach einer Unterbrechung wieder zum Mond",()->a.travel(w),0xff534782);
            }
            Ships.Hull h=w.ships.aboard(w);
            if(h!=null&&h.rocket!=null){
                page.tile("rocket","Rakete","Raumanzug, Treibstoff und Countdown",g.helm::menu,0xff315987);
            }else if(h!=null){
                page.tile(h.helicopter?"helicopter":h.plane()?"plane":h.air?"airship":h.road?"truck":"boat",h.helicopter?"Hubschrauber":h.plane()?"Flugzeug":h.air?"Fluggerät":h.road?"Fahrzeug":"Schiff","Steuern oder umbauen",g.helm::menu,0xff22525b);
                String label=h.helicopter?(h.anchored?"Steuer freigeben":"Steuer sperren"):h.road?(h.anchored?"Parkbremse lösen":"Parkbremse anziehen"):(h.anchored?"Anker lichten":"Anker werfen");
                page.tile("anchor",label,"Das Steuer bleibt bis zum Lösen gesperrt.",()->g.helm.park(w,h),0xff385582);
            }else{
                page.tile("rocket","Rakete","Ziele auf die Mitte des Startdecks.",()->g.helm.menu(false,true,false,true),0xff534782);
                page.tile("helicopter","Hubschrauber","Kohlekufen, Glutstein und ein Eisenblock ganz oben. Schau auf den Boden der Kabine.",()->g.helm.menu(false,true,true),0xff26665c);
                page.tile("plane","Flugzeug","Kohleräder auf Ziegeln, je zwei Bretter links und rechts, Glutstein vorn. Mitte anvisieren.",()->g.helm.menu(true,true),0xff315987);
                page.tile("airship","Ballon oder Luftschiff","Frei bauen. Je 16 Blöcke ein Kristall über dem Steuerblock. Glutstein für Vortrieb.",()->g.helm.menu(false,true),0xff385582);
                page.tile("truck","Fahrzeug festlegen","Schau auf den Steuerblock über den Kohlerädern.",()->g.helm.menu(true),0xff995339);
                page.tile("wheel","Rad bauen","Kohleblock auswählen und auf festen Boden setzen.",()->{
                    synchronized(w){w.selected=Materials.COAL;g.rail.tool=-1;g.art.spraying=false;}
                    g.message("Kohleblock setzen · Beim Festlegen wird er zum Rad");
                },0xff45617a);
                page.tile("boat","Schiff festlegen","Mit Glutstein und Schneesegel",g.helm::menu,0xff22525b);
            }
            page.tile("book","Flugschule","Bauanleitungen für Ballon, Luftschiff, Flugzeug, Hubschrauber und Rakete",this::flightSchool,0xff514970);
            page.tile("train","Bahnhof und Zug","Schau auf eine Station oder stell dich daneben.",()->{
                synchronized(w){
                    Node n=g.rail.target(w,w.ray(6));
                    if(n==null||n.kind!=STATION){error("Baue eine Station und geh zu ihr.");return;}
                    station(w,n);
                }
            },0xff524971);
            page.tile("rail","Gleise und Weichen","Auch für die Achterbahn",g.rail::menu,0xff785231);
            page.row("Hilfe","Auto, Schiff, Zug und Fluggeräte",this::help);
            page.row("Zurück zum Spiel","",null);page.show();
        }
    }
    void moonGuide(){
        lesson("Mondbasis",
            "Am goldenen Rand der Basis liegt der Landeplatz. Hier springst du bei einem Sechstel der Schwerkraft höher. Der Raumanzug bleibt aktiv.\n\n"+
            "Bei X 54, Z 48 steht ein Mondfahrzeug. Es fährt auch über rauen Basalt. Einzelne Stufen von einem Block kannst du direkt überqueren. Bei steilen Kraterrändern hilft eine flachere Rampe. Ziele auf das mittlere Brett und wähle Transport → Fahrzeug festlegen. Bei X 42 liegen Kohleblöcke. Grabe unter Mondstein nach Kristallen, Erz und Glutstein.\n\n"+
            "Schau dir den Fels auch von der Seite an. Wo du hineinpasst, kannst du zu Fuß nachsehen. Jeder entdeckt für sein eigenes Buch. Deine Bilder findest du im Entdeckerbuch unter Mondfunde. Online sollte der Besitzer zuerst mit der neuen Version landen.\n\n"+
            "Die Rückrakete steht bei X 48, Z 48. Lege in der Deckmitte den Steuerblock fest und wähle nach dem Anziehen »Zur Heimat«. Ohne Rakete geht es über Menü → Zur Heimat. Online haben beide Welten eigene Vorräte.");
    }
    void flightSchool(){
        PlayMenu.Page page=menu.new Page("Flugschule");
        page.tile("rocket","Rakete","Bauplan und gemeinsamer Testflug",()->lesson("Rakete · Testflug",
            "1. Stelle vier Kohleblöcke an die Ecken eines 3 × 3 Feldes auf ebenem Boden. Lass den Himmel darüber frei.\n\n"+
            "2. Baue direkt darauf ein Deck aus 3 × 3 Brettern. Ersetze das hintere mittlere Brett durch Glutstein. Setze darauf zwei Glasblöcke und oben einen Eisenblock. Entferne alle Stützen.\n\n"+
            "3. Ziele auf die Deckmitte. Wähle Transport → Rakete → Steuerblock festlegen. Alle steigen auf das Deck.\n\n"+
            "4. Tippe auf den gelben Knopf »Rakete«, dann auf »Anzug anziehen« und »Zum Mond« oder »Testflug«. In Story und online kostet der Start einen Kohleblock. Beim ersten Online-Mondflug muss der Besitzer mitfliegen. Alle an Bord reisen mit.\n\n"+
            "5. Zählt von fünf runter! Nach dem Abheben könnt ihr im All über den Bildschirm wischen und eure Rakete von allen Seiten anschauen. Beim Testflug landet ihr wieder am Startplatz."),0xff534782);
        page.tile("earth","Mondbasis","Mondfahrzeug, Kristalle und Rückflug",this::moonGuide,0xff315987);
        page.tile("airship","Ballon und Luftschiff","Mit Kristallen schweben und mit Glutstein fahren.",()->lesson("Ballon und Luftschiff",
            "1. Baue auf einer Hilfsstütze eine Plattform aus 3 mal 3 Brettern. Setze an eine Ecke einen Kristall auf das Deck. Ein Kristall trägt bis zu 16 Blöcke, sich selbst mitgezählt. Er muss höher als der Steuerblock sitzen.\n\n"+
            "2. Für einen Ballon bist du fertig. Für ein Luftschiff ersetze ein äußeres Brett durch einen Glutstein. Entferne alle Stützen. Die Plattform muss frei schweben.\n\n"+
            "3. Ziele auf das mittlere Brett. Wähle unter Transport »Ballon oder Luftschiff« und lege den Steuerblock fest.\n\n"+
            "4. Mit den Pfeilen steigst oder sinkst du. Lass los zum Schweben. Nur mit Glutstein kannst du mit dem Stick vorwärts und rückwärts fliegen."),0xff385582);
        page.tile("plane","Flugzeug","Baue Flügel, einen Propeller und eine Landebahn.",()->lesson("Flugzeug",
            "1. Baue eine ebene Bahn aus Ziegeln oder poliertem Basalt. Probiere 9 mal 40 Blöcke. Setze zwei Kohleräder hintereinander mit einer Lücke von einem Block.\n\n"+
            "2. Baue darüber einen Rumpf aus fünf Blöcken. Vorn sitzt ein Glutstein für den Propeller, dahinter vier Bretter. Der Rumpf steht an beiden Enden einen Block über.\n\n"+
            "3. Verlängere das mittlere Brett links und rechts um je zwei Bretter. Ziele auf die Mitte und wähle Transport und dann »Flugzeug«.\n\n"+
            "4. Halte den Stick nach vorn. Sobald du schnell genug bist, drücke ↑. Bleib auf dem Gas, sonst sinkst du. Mit ↓ zur Bahn sinken und nach dem Aufsetzen den Stick loslassen."),0xff315987);
        page.tile("helicopter","Hubschrauber","Starte vom Dach und lande auf einer Insel.",()->lesson("Hubschrauber",
            "1. Baue auf ebenem Boden zwei parallele Kufen aus je drei Kohleblöcken. Lass eine Reihe dazwischen frei.\n\n"+
            "2. Setze darauf einen Boden aus 3 mal 3 Brettern. Ersetze das hintere mittlere Brett durch einen Glutstein. Ein Motor trägt bis zu 32 Blöcke. Nur die Kufen berühren den Boden.\n\n"+
            "3. Staple auf dem Glutstein zwei Bretter und darauf einen Eisenblock. Er muss ganz oben sitzen. Über ihm entsteht der Rotor. Lass dafür 5 mal 5 Blöcke frei.\n\n"+
            "4. Ziele auf das mittlere Brett und wähle »Hubschrauber« unter Transport. Mit ↑ hebst du direkt ab. Lass die Pfeile los, um die Höhe zu halten. Bremse über dem Ziel und halte ↓, bis »Gelandet« erscheint."),0xff26665c);
        page.tile("friends","Steuern und mitfliegen","So steigt ihr zusammen ein.",()->lesson("Steuern und mitfliegen",
            "Stellt euch beide auf den Boden des Fluggeräts. Nur einer übernimmt am goldenen Steuerblock mit »Steuern« das Steuer. Schau dabei in Flugrichtung. Beim Flugzeug gibt der Propeller die Richtung vor.\n\n"+
            "Der Stick regelt den Schub. Lenke seitlich oder wische. Lass den Stick rechtzeitig los und warte, bis das Fluggerät steht. Lande auf einer freien Fläche, bevor ihr aussteigt. Mit dem Zahnrad gibst du das Steuer ab.\n\n"+
            "Zum Umbauen unter Transport das Fluggerät auflösen. Alle Blöcke kehren an den ursprünglichen Bauplatz zurück."),0xff514970);
        page.row("Zurück zum Spiel","",null);page.show();
    }
    void lesson(String title,String text){
        a.paused=true;g.clearInput();
        new Kids.Builder(a).setTitle(title).setMessage(text)
            .setPositiveButton("Zum Spiel",null)
            .setNeutralButton("Flugschule",(dialog,index)->a.handler.post(this::flightSchool))
            .setOnDismissListener(dialog->a.resumePlay()).show();
    }
    void help(){
        a.paused=true;g.clearInput();
        new Kids.Builder(a).setTitle("Transport").setMessage(
            "Fliegen: Unter Transport findest du die Flugschule mit Bauanleitungen und Flugtipps für alle fünf Fluggeräte.\n\n"+
            "Auto oder Bus: Setze auf ebenem, festem Boden mindestens zwei Kohleblöcke als Räder. Baue darüber einen verbundenen Boden mit Glutstein. Nur die Räder berühren den Boden. Ziele auf den Boden und wähle Fahrzeug festlegen. Stell dich zum goldenen Steuerblock und schau nach vorn.\n\n"+
            "Straße: Alle festen Blöcke sind befahrbar. Lege mindestens drei Reihen auf gleicher Höhe, dann eine Reihe einen Block höher oder tiefer. So kannst du Brücken bauen. Lass oben Platz für das ganze Fahrzeug.\n\n"+
            "Schiff: Baue ein Segel aus Schnee mindestens zwei Blöcke über dem tiefsten Block. Rückenwind macht dich schneller. Gib das Steuer ab und öffne Transport zum Ankern.\n\n"+
            "Bahn: Verbinde zwei Endstationen mit Gleisen. Lass drei Blöcke darüber frei. Öffne am Ende den Bahnhof und setze eine Lok ein. Der Zug pendelt automatisch. Er hält acht Sekunden. Tippe am Bahnsteig auf Einsteigen.")
            .setPositiveButton("Zurück",null).setOnDismissListener(d->a.resumePlay()).show();
    }
    void station(World current,Node n){
        if(w!=current||w!=g.world)return;
        w.tracks.link(w);
        Line line=w.tracks.railway.stations.get(n);
        Node base=n.train!=null?n:line==null?null:line.base;
        PlayMenu.Page page=menu.new Page("Bahnhof");
        if(base==null){
            page.tile("train","Lok einsetzen","Am Streckenende. Beginnt mit einem Personenwagen.",()->configure(n,1,0),0xff245d57);
            page.tile("rail","Achterbahn","Ohne Zug mit der Lore fahren",()->g.rail.board(w,n),0xff615281);
        }else{
            Train train=base.train;
            if(line!=null&&line.base==base){
                line.sample(g.art.now());
                for(int i=0;i<=train.coaches;i++){
                    final int car=i;
                    page.tile(i==0?"train":"coach",i==0?"Lok":"Personenwagen "+i,
                        line.waiting==n?"Jetzt einsteigen":"Bitte auf den Zug warten",()->board(n,car),0xff245d57);
                }
            }else page.row("Strecke prüfen","Weiche stellen oder fehlende Gleise ergänzen",this::help);
            if(train.vans>0){
                int type=train.amount==0?w.selected:train.block;
                page.tile("freight","Güterwagen · "+train.amount+" / "+train.vans*100,train.amount==0?
                    "In der Leiste einen festen Block auswählen.":World.NAMES[type],()->cargo(n,type),0xff785231);
            }
            if(base==n){
                page.tile("gear","Wagen ankuppeln",train.coaches+" Personenwagen · "+train.vans+" Güterwagen",()->couple(n),0xff524971);
                page.tile("bin","Zug entfernen","Erst die Fracht abholen.",()->configure(n,-1,0),0xff843b43);
            }
        }
        page.row("Zurück zum Spiel","",null);page.show();
    }
    void board(Node n,int car){
        synchronized(w){
            try{
                w.tracks.railway.board(w,n,car,g.art.now());
                g.rail.tool=-1;g.clearInput();g.resetMotion();
                g.message("Mitfahrt · zum Aussteigen auf ⚙ tippen");
            }catch(IllegalArgumentException ex){error(ex.getMessage());}
        }
    }
    void couple(Node n){
        Train t=n.train;PlayMenu.Page page=menu.new Page("Bis zu fünf Wagen");
        if(t.coaches+t.vans<5){
            page.tile("coach","Personenwagen dazu","Ein weiterer Sitzplatz",()->configure(n,t.coaches+1,t.vans),0xff245d57);
            page.tile("freight","Güterwagen dazu","Platz für hundert Blöcke",()->configure(n,t.coaches,t.vans+1),0xff785231);
        }
        if(t.coaches>0)page.row("Personenwagen abkoppeln","",()->configure(n,t.coaches-1,t.vans));
        if(t.vans>0)page.row("Güterwagen abkoppeln","",()->configure(n,t.coaches,t.vans-1));
        page.row("Zurück zum Spiel","",null);page.show();
    }
    void configure(Node n,int people,int freight){
        synchronized(w){
            try{
                check(!g.lookOnly,"In den Baumodus wechseln");
                check(n.train==null||n.train.amount==0,"Zuerst den Zug entladen.");
                w.tracks.link(w);
                Line current=w.tracks.railway.lines.get(w.idx(n.x,n.y,n.z));
                if(current!=null){current.sample(g.art.now());check(current.waiting==n,"Warte auf den Zug am Startbahnhof.");}
                Train next=people<0?null:new Train(g.art.now(),people,freight,0,0);
                if(next!=null){
                    Line preview=new Line(w,n,next);
                    for(Node stop:preview.stops){
                        Line existing=w.tracks.railway.stations.get(stop);
                        check((existing==null||existing==current)&&(stop==n||stop.train==null),"Hier fährt schon ein Zug.");
                    }
                }
                save(n,n.with(next),0,0);
            }catch(IllegalArgumentException ex){error(ex.getMessage());}
        }
    }
    void cargo(Node n,int type){
        if(type<=0||type>=World.NAMES.length||Nature.liquid(type)){error("Wähle einen festen Block.");return;}
        PlayMenu.Page page=menu.new Page("Fracht · "+World.NAMES[type]);
        for(int amount:new int[]{1,10,-1,-10}){
            page.tile("block"+type,(amount>0?"Einladen · ":"Ausladen · ")+Math.abs(amount),World.NAMES[type],()->{
                synchronized(w){
                    try{
                        Line line=w.tracks.railway.stations.get(n);
                        check(line!=null,"Bahnhof erneut öffnen");
                        line.sample(g.art.now());
                        check(line.waiting==n,"Auf den Zug warten");
                        Node b=line.base;
                        Train next=b.train.transfer(OnlineInventory.copy(w.progress),type,amount);
                        save(b,b.with(next),type,amount);
                    }catch(IllegalArgumentException ex){error(ex.getMessage());}
                }
            },amount>0?0xff245d57:0xff785231);
        }
        page.row("Zurück zum Spiel","",null);page.show();
    }
    void save(Node old,Node next,int type,int amount){
        check(g.world==w&&w.tracks.get(w,old.x,old.y,old.z)==old,"Bahnhof erneut öffnen");
        if(w.online){
            OnlineSession s=a.online==null?null:a.online.session;
            check(s!=null&&s.world==w&&s.modern instanceof OnlineV6&&s.healthy&&!s.streaming,"Auf die Verbindung warten.");
            ((OnlineV6)s.modern).rail(old,next,w.get(old.x,old.y,old.z),type,amount);
        }else{
            if(amount!=0)old.train.transfer(w.progress,type,amount);
            w.tracks.set(w,next);w.tracks.link(w);w.revision++;
            a.save();g.message(next.train==null?"Zug entfernt":"Zug gespeichert");
        }
    }
}
