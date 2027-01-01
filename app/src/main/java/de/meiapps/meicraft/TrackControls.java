package de.meiapps.meicraft;

import android.app.AlertDialog;
import de.meiapps.meicraft.Tracks.Node;

final class TrackControls {
    final GameView game;
    volatile int tool=-1;
    volatile Node preview;
    volatile boolean allowed;
    volatile String problem="";
    volatile Node saving;
    boolean pending(){Node n=preview;return tool>=Tracks.LOOP8&&n!=null&&n.kind==tool;}
    String hint(int kind){
        Node n=preview;
        if(kind<Tracks.LOOP8)return "Gleisbau · "+Tracks.NAMES[kind]+" · Zum Beenden auf Fertig tippen";
        if(n==null||n.kind!=kind)return Tracks.NAMES[kind]+" · In Fahrtrichtung schauen · + Vorschau";
        if(saving==n)return "Schiene wird gespeichert …";
        if(!allowed)return problem+" · − Zurück";
        return Tracks.NAMES[kind]+" · + Bauen · − Zurück · "+exit(n);
    }
    String exit(Node n){
        return "Weiter bei X "+(n.outX()+n.fx())+" Y "+n.outY()+" Z "+(n.outZ()+n.fz());
    }
    TrackControls(GameView game){this.game=game;}
    void menu(){
        World w=game.world;
        synchronized(w){
            if(w.tracks.ride.active()){leave(w);return;}
        }
        game.drives.choose("Schienen und Achterbahn",new String[]{
            "Schiene · gerade, Kurve oder Steigung","Antrieb · beschleunigen","Bremse · verlangsamen",
            "Station · einsteigen und anhalten","Weiche · Verbindung umstellen","Sprungschanze · abheben",
            "Kettenlift · langsam bergauf","Steilkurve · in einer Kurve setzen",
            "Looping · 8 Blöcke","Looping · 12 Blöcke","Looping · 16 Blöcke","Senkrechte Abfahrt · 8 tief",
            "Schienenbau beenden","Bauanleitung"},i->{
                if(i==Tracks.NAMES.length+1){help();return;}
                preview=null;
                if(i==Tracks.NAMES.length){tool=-1;return;}
                if(game.lookOnly){game.message("Zum Schienenbau den Baumodus wählen");return;}
                game.art.spraying=false;game.drives.cancel();game.mechanics.cancel();
                tool=i;game.message(i>=Tracks.LOOP8?hint(i):Tracks.NAMES[i]+" · + setzen · − entfernen");
            });
    }
    void help(){
        MainActivity a=game.activity;a.paused=true;
        new Kids.Builder(a).setTitle("Deine erste Achterbahn").setMessage(
            "Baue eine Reihe fester Blöcke. Drei Blöcke darüber bleiben frei. Benachbarte Schienen verbinden sich gerade, um die Ecke oder über eine Blockstufe. Lass zwischen parallelen Strecken eine Reihe frei.\n\n"+
            "Wähle die Schienenart. Ziele auf den Unterbau und drücke + zum Verlegen oder Ersetzen. − entfernt nur die Schiene. Tippe zum Beenden auf »Fertig«.\n\n"+
            "Beginne mit einer Station und zwei Antrieben. Vor und auf längeren Anstiegen brauchst du Schub. Vor der Zielstation helfen Bremsen. Für Sprünge lege hinter der Schanze eine lange gerade Landestrecke an.\n\n"+
            "Looping oder Abfahrt wählen. Schau vom Anlauf aus auf den letzten Bodenblock. + zeigt die Vorschau, nochmal + baut, − verwirft. Am gelben Ende mit einer geraden Schiene weiterbauen. Beim Looping ist die Ausfahrt drei Blöcke nach rechts versetzt. Für die Abfahrt baue eine Plattform acht Blöcke über dem Boden. Ziele auf die freie Kante. Die nächste Schiene liegt sieben Blöcke vor und acht tiefer.\n\n"+
            "Für den großen Looping helfen zehn Antriebe in Folge. Mit zu wenig Schwung rollst du zurück. Lege Kettenlifte auf jede Stufe bergauf. Ersetze den Eckpunkt einer Kurve durch eine Steilkurve.\n\n"+
            "Tippe nahe der Station auf Einsteigen oder ziele auf die Station und drücke ⚙. Wische während der Fahrt zum Umschauen. Mit Geradeaus blickst du wieder nach vorn. An einer Weiche schaltet ⚙ zwischen Streckenpaaren um. Während der Fahrt steigst du mit ⚙ aus.")
            .setPositiveButton("Verstanden",null).setOnDismissListener(d->a.resumePlay()).show();
    }
    void edit(World w,int[] hit,boolean add){
        if(pending()){
            Node n=preview;
            if(saving==n){game.message("Schiene wird gespeichert …");return;}
            if(add)write(w,n.x,n.y,n.z,n);
            else{preview=null;game.message("Vorschau verworfen");}
            return;
        }
        int kind=tool,x=hit[0],y=hit[1],z=hit[2];
        if(add&&kind>=Tracks.LOOP8){
            int dir=Math.floorMod(Math.round((float)(-w.yaw/(Math.PI/2)))-1,4);
            Node n=new Node(x,y,z,kind,dir);
            try{check(w,n);allowed=true;game.message("Vorschau · + zum Bauen · − zum Abbrechen");}
            catch(IllegalArgumentException ex){problem=ex.getMessage();allowed=false;game.message(problem);}
            preview=n;return;
        }
        write(w,x,y,z,add?new Node(x,y,z,kind,0):null);
    }
    void check(World w,Node n){
        if(w.tracks.hasTrain(w,n.x,n.y,n.z))throw new IllegalArgumentException("Zuerst den Zug entfernen");
        w.tracks.validatePiece(w,n);
        if(n.special()&&w.online){
            OnlineSession session=game.activity.online==null?null:game.activity.online.session;
            for(int i=0;i<=128;i++)if(session==null||session.world!=w||!session.canMove(n.x(i/128f),n.z(i/128f)))
                throw new IllegalArgumentException("Strecke noch nicht geladen");
        }
    }
    void write(World w,int x,int y,int z,Node next){
        try{
            Node old=w.tracks.get(w,x,y,z);
            if(old!=null&&old.train!=null){game.message("Zuerst den Zug entfernen");return;}
            if(old==null&&next==null){game.message("Hier liegt keine Schiene");return;}
            if(next!=null)check(w,next);
            if(w.online){
                OnlineSession s=game.activity.online.session;
                if(s==null||!(s.modern instanceof OnlineV6)||!((OnlineV6)s.modern).activated){
                    game.message("Aktuelle Online-Welt erforderlich");return;
                }
                if(next!=null&&next==preview)saving=next;
                ((OnlineV6)s.modern).rail(old,next,w.get(x,y,z));
            }else{
                if(next==null)w.tracks.remove(w,x,y,z);else w.tracks.set(w,next);
                w.revision++;w.tracks.link(w);confirmed(w,next);
            }
        }catch(IllegalArgumentException ex){
            failed(next,ex.getMessage());game.message(ex.getMessage());
        }
    }
    void failed(Node n,String reason){
        if(n==null)return;
        if(saving==n)saving=null;
        if(preview==n){
            problem=reason==null||reason.length()>55?"Bau fehlgeschlagen · + erneut prüfen":reason;
            allowed=false;
        }
    }
    void confirmed(World w,Node n){
        if(game.world!=w)return;
        if(n==null){game.message("Schiene entfernt");return;}
        if(n.train!=null){game.message("Zug · "+n.train.coaches+" Personenwagen · "+n.train.amount+" Blöcke");return;}
        if(n.special()){
            Node p=preview;
            if(p!=null&&p.x==n.x&&p.y==n.y&&p.z==n.z&&p.kind==n.kind&&p.choice==n.choice){
                preview=null;
                if(tool==n.kind)tool=Tracks.RAIL;
            }
            game.message(Tracks.NAMES[n.kind]+" gebaut · "+exit(n));return;
        }
        if(n.kind==Tracks.SWITCH)game.message(n.degree<3?"Weiche · drei Anschlüsse nötig":"Weiche · "+n.direction(n.a)+" ↔ "+n.direction(n.b));
        else if(n.degree>2)game.message("Abzweigung · hier eine Weiche setzen");
        else if(n.kind==Tracks.STATION)game.message("Station · mit ⚙ einsteigen");
    }
    void leave(World w){
        w.tracks.ride.stop("Ausgestiegen");game.resetMotion();game.clearInput();game.message("Ausgestiegen");
    }
    Node nearby(World w){
        if(game.drives.editing()||game.mechanics.stage!=0||w.tracks.ride.active()||w.tracks.nodes.isEmpty()
            ||w.machines.riding(w)!=null)return null;
        return w.tracks.nearby(w);
    }
    void board(World w,Node station){
        if(w.tracks.railway.stations.containsKey(station)||station.train!=null){
            new TransportControls(game).station(w,station);return;
        }
        if(station.a==null)game.message("Erst die Station mit der Strecke verbinden");
        else if(station.b==null)start(w,station,-1);
        else game.drives.choose("Fahrtrichtung",new String[]{"Losfahren · "+station.direction(station.a),"Losfahren · "+station.direction(station.b)},
            i->start(w,station,i==0?-1:1));
    }
    Node target(World w,int[] hit){
            if(game.drives.editing()||game.mechanics.stage!=0||w.tracks.nodes.isEmpty())return null;
            w.tracks.link(w);
            Node n=hit==null?null:w.tracks.get(w,hit[0],hit[1],hit[2]);
            if(n==null&&hit!=null&&(w.machines.button(hit[0],hit[1],hit[2])!=null||
                w.mechanics.at(w,hit[0],hit[1],hit[2])!=null))return null;
            if(n==null){
                int y=(int)Math.floor(w.y-1.6f)-1;
                n=w.tracks.get(w,(int)w.x,y,(int)w.z);
            }
            if(n==null||n.kind!=Tracks.STATION&&n.kind!=Tracks.SWITCH){
                Node close=nearby(w);
                if(close!=null)n=close;
            }
            return n;
    }
    boolean use(){

        World w=game.world;
        synchronized(w){
            if(w.tracks.ride.active()){leave(w);return true;}
            Node n=target(w,w.ray(6));
            if(n==null)return false;
            if(n.kind==Tracks.SWITCH){
                if(n.degree<3)game.message("Weiche · drei Anschlüsse nötig");
                else write(w,n.x,n.y,n.z,n.toggle());
                return true;
            }
            if(n.kind!=Tracks.STATION){game.message(Tracks.NAMES[n.kind]+" · an einer Station einsteigen");return true;}
            board(w,n);
            return true;
        }
    }
    void start(World w,Node station,int sign){
        synchronized(w){
            try{
                if(w!=game.world)return;
                w.tracks.ride.start(w,station,sign);
                tool=-1;game.art.spraying=false;game.resetMotion();game.clearInput();game.message("Gute Fahrt · ⚙ zum Aussteigen");
            }catch(IllegalArgumentException ex){game.message(ex.getMessage());}
        }
    }
    boolean tick(World w,OnlineSession s,float dt){
        Tracks.Ride ride=w.tracks.ride;
        if(!ride.active())return false;
        if(w.online&&(!s.healthy||s.streaming)){
            game.message("Strecke wird geladen …");return true;
        }
        float x=w.x,y=w.y,z=w.z;
        if(ride.train>=0){w.tracks.link(w);w.tracks.railway.move(w,game.art.now());}
        else ride.tick(w,dt);
        if(w.online&&!s.canMove(w.x,w.z)){
            w.x=x;w.y=y;w.z=z;
            ride.stop("Strecke noch nicht geladen");
        }
        if(!ride.active()){game.message(ride.notice);game.resetMotion();game.clearInput();}
        else w.yaw=(float)Math.IEEEremainder(w.yaw,2*Math.PI);
        return true;
    }
}
