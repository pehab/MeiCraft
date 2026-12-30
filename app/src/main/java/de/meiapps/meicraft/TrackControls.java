package de.meiapps.meicraft;

import android.app.AlertDialog;
import de.meiapps.meicraft.Tracks.Node;

final class TrackControls {
    final GameView game;
    volatile int tool=-1;
    TrackControls(GameView game){this.game=game;}
    void menu(){
        World w=game.world;
        synchronized(w){
            if(w.tracks.ride.active()){leave(w);return;}
        }
        game.drives.choose("Schienen und Achterbahn",new String[]{
            "Schiene · gerade, Kurve oder Steigung","Antrieb · beschleunigen","Bremse · verlangsamen",
            "Station · einsteigen und anhalten","Weiche · Verbindung umstellen","Sprungschanze · abheben",
            "Schienenbau beenden","Bauanleitung"},i->{
                if(i==7){help();return;}
                if(i==6){tool=-1;return;}
                if(game.lookOnly){game.message("Zum Schienenbau den Baumodus wählen");return;}
                game.art.spraying=false;game.drives.cancel();game.mechanics.cancel();
                tool=i;game.message(Tracks.NAMES[i]+" · + setzen · − entfernen");
            });
    }
    void help(){
        MainActivity a=game.activity;a.paused=true;
        new Kids.Builder(a).setTitle("Deine erste Achterbahn").setMessage(
            "Baue eine Reihe fester Blöcke. Drei Blöcke darüber bleiben frei. Benachbarte Schienen verbinden sich gerade, um die Ecke oder über eine Blockstufe. Lass zwischen parallelen Strecken eine Reihe frei.\n\n"+
            "Wähle die Schienenart. Ziele auf den Unterbau und drücke + zum Verlegen oder Ersetzen. − entfernt nur die Schiene. Tippe zum Beenden auf »Fertig«.\n\n"+
            "Beginne mit einer Station und zwei Antrieben. Vor und auf längeren Anstiegen brauchst du Schub. Vor der Zielstation helfen Bremsen. Für Sprünge lege hinter der Schanze eine lange gerade Landestrecke an.\n\n"+
            "Tippe nahe der Station auf Einsteigen oder ziele auf die Station und drücke ⚙. Wische während der Fahrt zum Umschauen. Mit Geradeaus blickst du wieder nach vorn. An einer Weiche schaltet ⚙ zwischen Streckenpaaren um. Während der Fahrt steigst du mit ⚙ aus.")
            .setPositiveButton("Verstanden",null).setOnDismissListener(d->a.resumePlay()).show();
    }
    void edit(World w,int[] hit,boolean add){
        int kind=tool,x=hit[0],y=hit[1],z=hit[2];
        write(w,x,y,z,add?new Node(x,y,z,kind,0):null);
    }
    void write(World w,int x,int y,int z,Node next){
        try{
            Node old=w.tracks.get(w,x,y,z);
            if(old!=null&&old.train!=null){game.message("Zuerst den Zug entfernen");return;}
            if(old==null&&next==null){game.message("Hier liegt keine Schiene");return;}
            if(next!=null)w.tracks.validate(w,x,y,z);
            if(w.online){
                OnlineSession s=game.activity.online.session;
                if(s==null||!(s.modern instanceof OnlineV6)||!((OnlineV6)s.modern).activated){
                    game.message("Aktuelle Online-Welt erforderlich");return;
                }
                ((OnlineV6)s.modern).rail(old,next,w.get(x,y,z));
            }else{
                if(next==null)w.tracks.remove(w,x,y,z);else w.tracks.set(w,next);
                w.revision++;w.tracks.link(w);confirmed(w,next);
            }
        }catch(IllegalArgumentException ex){game.message(ex.getMessage());}
    }
    void confirmed(World w,Node n){
        if(game.world!=w)return;
        if(n==null){game.message("Schiene entfernt");return;}
        if(n.train!=null){game.message("Zug · "+n.train.coaches+" Personenwagen · "+n.train.amount+" Blöcke");return;}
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
