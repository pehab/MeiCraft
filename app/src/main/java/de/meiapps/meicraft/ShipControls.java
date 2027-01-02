package de.meiapps.meicraft;

import android.app.AlertDialog;
import static de.meiapps.meicraft.Ships.*;

/** The wheel controls the hull. Other players keep their ordinary movement controls. */
final class ShipControls {
    final GameView game;
    int token;
    volatile boolean suited;
    volatile boolean onFlight;
    volatile Hull exterior;
    long remaining,transferTime;
    float orbitYaw,orbitPitch;
    volatile int driving=-1;
    volatile boolean busy;
    volatile String line="";
    long retry,logAfter;
    ShipControls(GameView game){this.game=game;}
    void reset(){exterior=null;transferTime=0;suited=onFlight=false;driving=-1;line="";retry=0;busy=false;releasing=false;}
    static String motorInfo(World w,Hull h){
        if(h.helicopter)return "↑ senkrecht starten, loslassen zum Schweben. Mit dem Stick fliegen. Über dem Ziel anhalten und ↓ bis zur Landung halten.";
        if(h.plane())return "Ab "+(int)Math.ceil(h.takeoff*3.6f)+" km/h abheben. Stick nach vorn halten und ↑ drücken. Mit ↓ zur Landebahn sinken, dann bremsen.";
        return String.format(java.util.Locale.GERMANY,
            "Aktive Glutsteinmotoren: %d · bis %.1f km/h",h.thrust(w),3.6f*h.forwardLimit(w));
    }
    void menu(){menu(false);}
    void menu(boolean road){menu(road,false);}
    boolean flying(World w){
        Hull h=w.ships.all.get(driving);
        return h!=null&&h.air;
    }
    void menu(boolean road,boolean air){menu(road,air,false);}
    void menu(boolean road,boolean air,boolean helicopter){menu(road,air,helicopter,false);}
    void menu(boolean road,boolean air,boolean helicopter,boolean rocket){
        World w=game.world;
        synchronized(w){
            if(w.boat.active||w.tracks.ride.active()){game.message("Zuerst aussteigen");return;}
            Hull h=w.ships.aboard(w);
            if(h!=null){manage(w,h);return;}
            if(game.lookOnly){game.message("Zum Einrichten in den Baumodus wechseln");return;}
            int[] hit=w.ray(6);
            try{
                require(hit!=null,"Steuerblock anvisieren");
                Hull next=scan(w,hit[0],hit[1],hit[2],road,air,helicopter,rocket);
                game.activity.paused=true;game.clearInput();
                new Kids.Builder(game.activity).setTitle((rocket?"Rakete · ":helicopter?"Hubschrauber · ":next.plane()?"Flugzeug · ":air?"Fluggerät · ":road?"Fahrzeug · ":"Schiff · ")+next.parts.size()+" Blöcke")
                    .setMessage(rocket?"Stell dich auf das Deck. Mit dem gelben Knopf »Rakete« ziehst du den Raumanzug an und startest den Countdown. Die Rakete landet wieder hier.":helicopter||next.plane()?motorInfo(w,next):air?"Stell dich auf den goldenen Steuerblock. Mit ↑ und ↓ steigst und sinkst du. Loslassen zum Schweben. Ein Glutstein macht den Ballon zum lenkbaren Luftschiff. "+motorInfo(w,next):road?"Kohleblöcke sind Räder. Glutsteine treiben an. Für Rampen kannst du jeden festen Block nehmen. Baue flache Stufen mit höchstens einem Block Höhenunterschied. Stell dich zum goldenen Steuerblock und schau nach vorne. "+motorInfo(w,next):"Alle über Flächen verbundenen Blöcke fahren mit. Für eine andere Auswahl zuerst die Verbindung trennen oder Blöcke ergänzen.\n\nStell dich am goldenen Steuerblock aufs Deck, schau zum Bug und tippe auf »Steuern«. Die erste Blickrichtung legt vorwärts fest. Glutstein mit Wasserkontakt treibt an. Je weniger Blöcke, desto schneller fährt das Schiff mit denselben Motoren.\n\n"+motorInfo(w,next))
                    .setPositiveButton("Steuerblock festlegen",(d,i)->{
                        synchronized(w){if(w==game.world)save(w,null,next);}
                    }).setNegativeButton("Weiterbauen",null).setOnDismissListener(d->game.activity.resumePlay()).show();
            }catch(IllegalArgumentException e){game.activity.toast(e.getMessage());}
        }
    }
    void rocketMenu(World w,Hull h){
        synchronized(w){
            if(w!=game.world||w.ships.aboard(w)!=h||h.rocket==null)return;
            if(h.until>game.art.now()||h.lift!=0){game.message("Testflug läuft");return;}
            game.activity.paused=true;game.clearInput();
            Kids.Builder dialog=new Kids.Builder(game.activity);
            dialog.setTitle(w.moon?"Rakete · Rückflug":"Rakete · Reiseziel");
            String fuel=w.story?"Treibstoff pro Start · 1 Kohleblock (Vorrat "+w.progress.inventory[Materials.COAL]+")":"Treibstoff im Kreativmodus inklusive";
            dialog.setMessage(fuel+"\n"+(suited?"Raumanzug angelegt":"Raumanzug fehlt")+
                "\n\nAlle aufs Deck! Mitfahrer bekommen ihren Anzug automatisch. Beim Testflug landet ihr nach 17 Sekunden wieder hier. Beim ersten Online-Mondflug muss der Weltbesitzer mitfliegen.");
            dialog.setPositiveButton(suited?"Testflug":"Anzug anziehen",(d,n)->{
                synchronized(w){
                    if(w!=game.world||w.ships.aboard(w)!=h||busy)return;
                    if(!suited){
                        suited=true;
                        game.activity.handler.post(()->rocketMenu(w,h));
                        return;
                    }
                    try{save(w,h,h.rocket.launch(w,h,game.art.now(),suited));}
                    catch(IllegalArgumentException ex){game.activity.toast(ex.getMessage());}
                }
            });
            if(suited)dialog.setNeutralButton(w.moon?"Zur Heimat":"Zum Mond",(d,n)->{
                synchronized(w){
                    if(w!=game.world||w.ships.aboard(w)!=h||busy)return;
                    try{
                        Hull next=h.rocket.launch(w,h,game.art.now(),suited);
                        // Vertical rockets have no steering angle. A finite bow marks travel.
                        next.bow=0;
                        save(w,h,next);
                    }catch(IllegalArgumentException ex){game.activity.toast(ex.getMessage());}
                }
            });
            else dialog.setNeutralButton("Umbau",(d,n)->game.activity.handler.post(()->remove(w,h)));
            dialog.setNegativeButton("Zurück",(d,n)->suited=false).setOnDismissListener(d->game.activity.resumePlay()).show();
        }
    }
    void manage(World w,Hull h){
        if(h.rocket!=null){rocketMenu(w,h);return;}
        game.activity.paused=true;game.clearInput();
        new Kids.Builder(game.activity).setTitle((h.helicopter?"Hubschrauber · ":h.plane()?"Flugzeug · ":h.air?"Fluggerät · ":h.road?"Fahrzeug · ":"Schiff · ")+h.parts.size()+" Blöcke")
            .setMessage((h.helicopter||h.plane()?"":h.air?"↑ Steigen · ↓ Sinken · Loslassen zum Schweben. ":"")+motorInfo(w,h)+
                "\nBeim ersten Übernehmen zum Bug schauen und »Steuern« antippen. Stick vor oder zurück zum Fahren. Seitlich lenken oder wischen.\n\nBeim Auflösen kehren die Blöcke zum Bauplatz zurück ("+x(h.helm)+" / "+z(h.helm)+").")
            .setPositiveButton(driving<0?"Steuern":"Steuer abgeben",(d,i)->use())
            .setNeutralButton("Umbau",(d,i)->game.activity.handler.post(()->remove(w,h)))
            .setNegativeButton("Zurück",null).setOnDismissListener(d->game.activity.resumePlay()).show();
    }
    void remove(World w,Hull h){
        if(w!=game.world)return;
        game.activity.paused=true;
        new Kids.Builder(game.activity).setTitle("Am Bauplatz auflösen?")
            .setMessage("Alle Mitfahrer vorher an Land bringen. Das Fahrzeug wird wieder zu einzelnen Baublöcken.")
            .setPositiveButton("Auflösen",(d,i)->{synchronized(w){
                if(game.world!=w||w.ships.all.get(h.helm)!=h)return;
                if(game.lookOnly||driving>=0||h.until>game.art.now()){
                    game.message("Erst Steuer abgeben und Baumodus wählen");return;
                }
                save(w,h,null);
            }}).setNegativeButton("Zurück",null).setOnDismissListener(d->game.activity.resumePlay()).show();
    }
    void park(World w,Hull h){
        synchronized(w){
            if(w!=game.world||w.ships.aboard(w)!=h||driving>=0||h.until>game.art.now()||busy){
                game.message("Zuerst das Steuer abgeben");return;
            }
            Hull next=h.copy();next.anchored=!h.anchored;next.pilot=0;next.until=0;
            save(w,h,next);
        }
    }
    boolean releasing;
    boolean use(){
        World w=game.world;
        synchronized(w){
            if(driving>=0){
                game.clearInput();game.resetMotion();releasing=true;
                release(w);return true;
            }
            if(busy){game.message("Fahrzeug wird gespeichert");return true;}
            if(w.ships.all.isEmpty()||w.boat.active||w.tracks.ride.active()||game.drives.editing()||game.mechanics.stage!=0)return false;
            Hull h=w.ships.aboard(w);if(h==null)return false;
            if(h.rocket!=null){rocketMenu(w,h);return true;}
            if(h.anchored){game.message(h.helicopter?"Unter Transport das Steuer freigeben":h.road?"Unter Transport die Parkbremse lösen":"Unter Transport den Anker lichten");return true;}
            if(!h.nearHelm(w)){
                game.message("Zum goldenen Steuerblock gehen");return true;
            }
            if(w.online&&game.activity.online.session==null)return true;
            if(h.pilot!=token&&h.until>game.art.now()){game.message("Steuer besetzt · du fährst mit");return true;}
            game.clearInput();game.resetMotion();driving=h.helm;releasing=false;retry=0;
            if(Float.isNaN(h.bow))h.bow=wrap(w.yaw-h.yaw);
            w.yaw=wrap(h.bow+h.yaw);h.speed=0;h.blend=0;
            if(w.online){
                token=h.pilotToken(game.activity.online.session.firebase.uid,w.x,w.z);
                Hull next=h.copy();next.pilot=token;next.until=game.art.now()+8000;save(w,h,next);}
            return true;
        }
    }
    void release(World w){
        if(busy)return;
        Hull h=w.ships.all.get(driving);driving=-1;releasing=false;
        if(h==null)return;
        h.speed=0;
        if(w.online&&h.pilot==token){
            Hull next=h.copy();next.pilot=0;next.until=0;save(w,h,next);
        }
    }
    boolean edit(World w){
        if(w.ships.all.isEmpty()||w.boat.active||w.tracks.ride.active())return false;
        if(driving>=0||onFlight)return true;
        double vx=-Math.sin(w.yaw)*Math.cos(w.pitch),vy=Math.sin(w.pitch),vz=-Math.cos(w.yaw)*Math.cos(w.pitch);
        for(float t=0;t<=6;t+=.04f){
            float a=(float)(w.x+vx*t),c=(float)(w.z+vz*t);
            int i=(int)Math.floor(a),b=(int)Math.floor(w.y+vy*t),k=(int)Math.floor(c);
            if(!w.contains(i,b,k))return false;
            for(Hull h:w.ships.all.values())if(h.at(a,(int)Math.floor(w.y+vy*t-h.offset(a,c)),c)){
                game.message("Zum Ändern am Bauplatz auflösen");return true;
            }
            if(w.get(i,b,k)!=0&&!w.machines.hidden.get(w.idx(i,b,k)))return false;
        }
        return false;
    }
    void save(World w,Hull old,Hull next){
        if(busy){game.message("Fahrzeug wird gespeichert");return;}
        try{
            int id=(old==null?next:old).helm;
            require(w.ships.all.get(id)==old,"Schiff inzwischen geändert");
            if(old==null)require(scan(w,x(id),y(id),z(id),next.road,next.air,next.helicopter,next.rocket!=null).parts.equals(next.parts),"Rumpf inzwischen geändert");
            if(next==null){
                for(int p:old.parts)require(!w.overlapsPlayer(x(p),y(p),z(p)),"Bitte den Bauplatz freimachen");
            }
            if(w.online){
                OnlineSession s=game.activity.online.session;
                require(s!=null&&s.modern instanceof OnlineV6&&!s.streaming&&s.healthy,"Bitte auf Verbindung warten");
                busy=true;
                ((OnlineV6)s.modern).ship(old,next,error->{
                    synchronized(w){
                        if(game.world!=w)return;
                        busy=false;
                        if(error!=null){failed(old,error);return;}
                        if(releasing)release(w);
                        if(old==null||next==null)game.message(next==null?"Wieder am Bauplatz":"Fahrzeug gespeichert");
                    }
                });
            }else{
                w.ships.update(w,id,next==null?"":next.encode());
                if(w.story)Rocket.fuel(w.progress,old,next);
                w.revision++;
                if(old!=null&&next!=null&&next.rocket!=null)return;
                game.message(next==null?"Wieder am Bauplatz":"Fahrzeug gespeichert");
            }
        }catch(Exception e){failed(old,e);}
    }
    void failed(Hull h,Exception e){
        busy=false;driving=-1;releasing=false;
        if(h!=null){h.blend=.4f;h.speed=0;}
        game.message(e.getMessage());
    }
    boolean tick(World w,OnlineSession s,float dt,float fw,float st,float swipe){
        exterior=null;
        if(w.ships.all.isEmpty()){suited=onFlight=false;driving=-1;line="";return false;}
        long now=game.art.now();
        if(w.online&&s!=null&&!s.streaming&&s.healthy){
            for(Hull ship:w.ships.all.values())if(ship.helm!=driving&&ship.pilot!=0&&ship.until>now)
                for(OnlineSession.Player p:s.players)if(!p.uid.equals(s.firebase.uid)&&!p.sailing&&p.serverTime>ship.liveTime)
                    ship.preview(p.uid,p.serverTime,now,p.sector%s.side*World.W+p.x,p.y,p.sector/s.side*World.D+p.z,p.yaw);
        }
        w.ships.step(w,dt,driving,now);
        Hull deck=w.ships.aboard(w);
        boolean landed=onFlight;
        onFlight=deck!=null&&deck.rocket!=null&&deck.flight;
        if(onFlight){
            if(!landed){orbitYaw=.55f;orbitPitch=.18f;}
            remaining=deck.until-now;
            suited=true;
            game.resetMotion();
            boolean travel=Float.isFinite(deck.bow);
            line=(travel?(w.moon?"Heimat":"Mond"):"Raumanzug")+" · "+deck.rocket.status(deck.until-now);
            if(Rocket.outside(remaining,travel))exterior=deck;
            if(travel&&remaining<=Rocket.LEG&&deck.until!=transferTime){
                transferTime=deck.until;
                game.activity.handler.post(()->game.activity.travel(w));
            }
            return true;
        }
        if(landed){suited=false;game.resetMotion();game.message("Willkommen zurück am Startplatz!");}
        if(deck!=null&&deck.rocket!=null){
            line=suited?"Raumanzug an · Rakete starten":"Rakete · Raumanzug anziehen";
            return false;
        }
        Hull h=w.ships.all.get(driving);
        if(h==null||!h.deck(w.x,w.y,w.z)){
            driving=-1;line=w.ships.aboard(w)==null?"":"Mitfahrt · ⚙ am Steuerblock";return false;
        }
        if(releasing){release(w);return true;}
        if(w.online){
            if(s.streaming||!s.healthy){line="Warte auf Verbindung";return true;}
            if(h.pilot!=token||h.until<=now){
                if(busy&&h.pilot==0)return true;
                h.blend=.35f;driving=-1;game.message("Steuer frei · ⚙ zum Übernehmen");return false;
            }
        }
        boolean ok=h.drive(w,dt,Math.abs(fw)<.08f?0:fw,Math.abs(st)<.08f?0:st,swipe);
        if(h.air)ok=h.fly(w,dt,game.vertical)&&ok;
        if(!ok&&w.online&&now>=logAfter){
            logAfter=now+1000;
            String action=Math.abs(fw)<.08f?"Stand":fw>0?"Vorwärts":"Rückwärts";
            if(Math.abs(st)>.12f||swipe!=0)action+=swipe-st*dt*1.65f>0?" links":" rechts";
            FirebaseRest.DIAGNOSTICS.shipStop(h.stopDetail(w,action));
        }
        line=ok?(h.air?"Höhe "+Math.round(y(h.helm)+h.lift)+" · ":"")+Math.round(Math.abs(h.speed)*3.6f)+" km/h · Motoren "+h.thrust(w) + (h.tailwind(w)>.1f?" · Rückenwind":"")+" · ⚙ Loslassen":h.blockedMessage();
        if(ok&&h.helicopter)line=(h.landed(w)?"Gelandet":Math.abs(h.speed)<.05f&&game.vertical==0?"Schwebeflug":"Hubschrauber")+
            " · Höhe "+Math.round(h.bottom()+h.lift)+" · "+Math.round(Math.abs(h.speed)*3.6f)+" km/h · ⚙ Loslassen";
        if(ok&&h.plane())line=Math.round(h.speed*3.6f)+" km/h · "+
            (h.speed>=h.takeoff?"↑ Steigen · ↓ Sinken":h.onRunway(w)?"Abheben ab "+(int)Math.ceil(h.takeoff*3.6f)+" km/h":"Sinkflug · mehr Schub");
        if(w.online){
            if(!busy&&!s.pending&&now>=retry&&(h.air&&h.lift!=h.targetLift||h.dx!=h.ox||h.dz!=h.oz||h.angle!=h.yaw||h.until-now<3000)){
                Hull next=h.copy();next.until=now+8000;retry=now+300;
                save(w,h,next);
            }
        }else{
            h.confirmPlane();h.dx=h.ox;h.dz=h.oz;h.angle=h.yaw;
        }
        return true;
    }
}
