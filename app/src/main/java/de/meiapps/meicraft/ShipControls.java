package de.meiapps.meicraft;

import android.app.AlertDialog;
import static de.meiapps.meicraft.Ships.*;

/** The wheel controls the hull. Other players keep their ordinary movement controls. */
final class ShipControls {
    final GameView game;
    final int token=new java.util.Random().nextInt()|1;
    volatile int driving=-1;
    volatile boolean busy;
    volatile String line="";
    long retry;
    ShipControls(GameView game){this.game=game;}
    void reset(){driving=-1;line="";retry=0;busy=false;}
    void menu(){
        World w=game.world;
        synchronized(w){
            if(w.boat.active||w.tracks.ride.active()){game.message("Zuerst aussteigen");return;}
            Hull h=w.ships.aboard(w);
            if(h!=null){manage(w,h);return;}
            if(game.lookOnly){game.message("Zum Einrichten in den Baumodus wechseln");return;}
            int[] hit=w.ray(6);
            try{
                require(hit!=null,"Steuerblock anvisieren");
                Hull next=scan(w,hit[0],hit[1],hit[2]);
                game.activity.paused=true;game.clearInput();
                new AlertDialog.Builder(game.activity).setTitle("Schiff · "+next.parts.size()+" Blöcke")
                    .setMessage("Alle über Flächen verbundenen Blöcke fahren mit. Für eine andere Auswahl zuerst die Verbindung trennen oder Blöcke ergänzen.\n\nStell dich am goldenen Steuerblock aufs Deck und tippe ⚙. Glutstein mit Wasserkontakt treibt an. Lava fährt als Fracht mit. Aktive Motoren: "+next.thrust(w)+" · Lava: "+next.lava.size())
                    .setPositiveButton("Steuerblock festlegen",(d,i)->{
                        synchronized(w){if(w==game.world)save(w,null,next,0);}
                    }).setNegativeButton("Weiterbauen",null).setOnDismissListener(d->game.activity.resumePlay()).show();
            }catch(IllegalArgumentException e){game.activity.toast(e.getMessage());}
        }
    }
    void manage(World w,Hull h){
        game.activity.paused=true;game.clearInput();
        new AlertDialog.Builder(game.activity).setTitle("Schiff · "+h.parts.size()+" Blöcke")
            .setMessage("Lava an Bord: "+h.lava.size()+" · aktive Glutsteinmotoren: "+h.thrust(w)+
                "\nAm Steuerblock mit ⚙ übernehmen. Zum Beladen Lava auswählen und + auf eine freie Rumpffläche tippen. Mit − wieder aufnehmen.\n\nZum Umbau zuerst entladen. Beim Auflösen kehren die Blöcke zum Bauplatz zurück ("+x(h.helm)+" / "+z(h.helm)+").")
            .setPositiveButton(driving<0?"Steuern":"Steuer abgeben",(d,i)->use())
            .setNeutralButton("Umbau",(d,i)->game.activity.handler.post(()->remove(w,h)))
            .setNegativeButton("Zurück",null).setOnDismissListener(d->game.activity.resumePlay()).show();
    }
    void remove(World w,Hull h){
        if(w!=game.world)return;
        game.activity.paused=true;
        new AlertDialog.Builder(game.activity).setTitle("Schiff am Bauplatz auflösen?")
            .setMessage("Alle Mitfahrer vorher an Land bringen. Das Schiff wird wieder zu einzelnen Baublöcken.")
            .setPositiveButton("Auflösen",(d,i)->{synchronized(w){
                if(game.world!=w||w.ships.all.get(h.helm)!=h)return;
                if(game.lookOnly||driving>=0||!h.lava.isEmpty()||h.until>game.art.now()){
                    game.message("Erst Steuer abgeben, entladen und Baumodus wählen");return;
                }
                save(w,h,null,0);
            }}).setNegativeButton("Zurück",null).setOnDismissListener(d->game.activity.resumePlay()).show();
    }
    boolean use(){
        World w=game.world;
        synchronized(w){
            if(busy){game.message("Schiff wird gespeichert");return true;}
            if(driving>=0){
                Hull h=w.ships.all.get(driving);driving=-1;game.clearInput();game.resetMotion();
                if(w.online&&!busy&&h!=null&&h.pilot==token){
                    Hull next=h.copy();next.pilot=0;next.until=0;save(w,h,next,0);
                }
                return true;
            }
            if(w.ships.all.isEmpty()||w.boat.active||w.tracks.ride.active()||game.drives.editing()||game.mechanics.stage!=0)return false;
            Hull h=w.ships.aboard(w);if(h==null)return false;
            if(Math.hypot(w.x-x(h.helm)-h.ox-.5,w.z-z(h.helm)-h.oz-.5)>2.25||Math.abs(w.y-2.6f-y(h.helm))>1.1){
                game.message("Zum goldenen Steuerblock gehen");return true;
            }
            if(h.pilot!=token&&h.until>game.art.now()){game.message("Steuer besetzt · du fährst mit");return true;}
            game.clearInput();game.resetMotion();driving=h.helm;
            if(w.online){Hull next=h.copy();next.pilot=token;next.until=game.art.now()+8000;save(w,h,next,0);}
            return true;
        }
    }
    // Trace in vessel coordinates. A hit stops mining the terrain behind the hull.
    boolean edit(World w,boolean add){
        if(w.ships.all.isEmpty()||w.boat.active||w.tracks.ride.active())return false;
        if(driving>=0)return true;
        double vx=-Math.sin(w.yaw)*Math.cos(w.pitch),vy=Math.sin(w.pitch),vz=-Math.cos(w.yaw)*Math.cos(w.pitch);
        for(float t=0;t<=6;t+=.04f){
            int a=(int)Math.floor(w.x+vx*t),b=(int)Math.floor(w.y+vy*t),c=(int)Math.floor(w.z+vz*t);
            if(!w.contains(a,b,c))return false;
            for(Hull h:w.ships.all.values()){
                int p=key((int)Math.floor(w.x+vx*t-h.ox),b,(int)Math.floor(w.z+vz*t-h.oz));
                if(!h.contains(p))continue;
                try{
                    require(!game.lookOnly,"Baumodus wählen");
                    require(h.until<=game.art.now()&&h.ox==h.dx&&h.oz==h.dz,"Erst Steuer abgeben und anhalten");
                    if(add){
                        require(w.selected==15,"Zum Beladen Lava auswählen");
                        p=key((int)Math.floor(w.x+vx*(t-.04f)-h.ox),(int)Math.floor(w.y+vy*(t-.04f)),(int)Math.floor(w.z+vz*(t-.04f)-h.oz));
                        require(!w.overlapsPlayer(x(p)+h.dx,y(p),z(p)+h.dz),"Hier stehst du selbst");
                    }
                    Hull next=h.cargo(w,p,add);save(w,h,next,add?1:-1);
                }catch(IllegalArgumentException e){game.message(e.getMessage());}
                return true;
            }
            if(w.get(a,b,c)!=0&&!w.machines.hidden.get(w.idx(a,b,c)))return false;
        }
        return false;
    }
    void save(World w,Hull old,Hull next,int cargo){
        if(busy){game.message("Schiff wird gespeichert");return;}
        try{
            int id=(old==null?next:old).helm;
            require(w.ships.all.get(id)==old,"Schiff inzwischen geändert");
            if(old==null)require(scan(w,x(id),y(id),z(id)).encode().equals(next.encode()),"Rumpf oder Ladung inzwischen geändert");
            if(next==null){
                for(int p:old.parts)require(!w.overlapsPlayer(x(p),y(p),z(p)),"Bitte den Bauplatz freimachen");
            }
            if(w.online){
                OnlineSession s=game.activity.online.session;
                require(s!=null&&s.modern instanceof OnlineV6&&!s.streaming&&s.healthy,"Bitte auf Verbindung warten");
                busy=true;
                ((OnlineV6)s.modern).ship(old,next,cargo,error->{
                    if(game.world!=w)return;
                    busy=false;
                    if(error!=null){driving=-1;game.message(error.getMessage());}
                    else notice(w,next,cargo);
                });
            }else{
                String data=next==null?"":next.encode();
                if(w.story)transfer(w.progress,cargo);
                if(old==null)next.loadDeck(w);
                w.ships.update(w,id,data);w.revision++;
                notice(w,next,cargo);
            }
        }catch(Exception e){busy=false;driving=-1;game.message(e.getMessage());}
    }
    static void transfer(Story inventory,int cargo){
        if(cargo==0)return;
        String error=cargo>0?OnlineInventory.place(inventory,15):OnlineInventory.harvest(inventory,15);
        require(error.isEmpty(),error);
    }
    void notice(World w,Hull h,int cargo){
        if(h==null)game.message("Schiff wieder am Bauplatz");
        else if(cargo!=0)game.message("Lava: "+h.lava.size()+" · Motoren: "+h.thrust(w));
        else if(driving<0)game.message("Schiff gespeichert");
    }
    boolean tick(World w,OnlineSession s,float dt,float fw,float st){
        if(w.ships.all.isEmpty()){driving=-1;line="";return false;}
        w.ships.step(w,dt);
        Hull h=w.ships.all.get(driving);
        if(h==null||!h.deck(w.x,w.y,w.z)){
            driving=-1;line=w.ships.aboard(w)==null?"":"Mitfahrt · ⚙ am Steuerblock";return false;
        }
        int power=h.thrust(w);
        line="Lava "+h.lava.size()+" · Motoren "+power+" · ⚙ Loslassen";
        long now=game.art.now();
        if(busy||now<retry)return true;
        if(w.online&&(s.pending||s.streaming||!s.healthy)){line="Warte auf Verbindung";return true;}
        if(w.online&&(h.pilot!=token||h.until<=now)){driving=-1;game.message("Steuer frei · ⚙ zum Übernehmen");return false;}
        if(h.dx!=h.ox||h.dz!=h.oz)return true;
        double vx=-Math.sin(w.yaw)*fw+Math.cos(w.yaw)*st,vz=-Math.cos(w.yaw)*fw-Math.sin(w.yaw)*st;
        if(Math.hypot(vx,vz)<.18)return true;
        Hull next=h.copy();
        int steps=w.online?Math.min(7,1+power):1;
        double max=Math.max(Math.abs(vx),Math.abs(vz));
        for(int i=1;i<=steps;i++){
            int u=h.dx+(int)Math.round(vx*i/max),t=h.dz+(int)Math.round(vz*i/max);
            if(w.online&&!s.canMove(x(h.helm)+u,z(h.helm)+t))break;
            if(!h.fits(w,u,t)||!h.fits(w,u,next.dz)||!h.fits(w,next.dx,t))break;
            next.dx=u;next.dz=t;
        }
        if(next.dx==h.dx&&next.dz==h.dz){
            line=w.online&&!w.ships.fullMap&&Math.hypot(h.dx,h.dz)>55?"Reichweite · Richtung Bauplatz fahren":"Weg blockiert · ⚙ Loslassen";
            return true;
        }
        if(w.online){next.until=now+8000;retry=now+500;}
        save(w,h,next,0);return true;
    }
}
