package de.meiapps.meicraft;

import static de.meiapps.meicraft.Furniture.*;

/** The same picture menu for placement, use and editing. */
final class HomeControls {
    final PlayMenu menu;
    final World w;
    final GameView g;
    final MainActivity a;
    final Furniture home;
    int x,y,z,key;
    Item old;
    HomeControls(PlayMenu menu){this.menu=menu;w=menu.world;home=w.home;g=menu.g;a=menu.a;}
    void error(String text){g.message(text);a.kids.say(text);}
    void open(){
        synchronized(w){
            if(w!=g.world)return;
            int[] hit=home.target(w);
            if(hit==null){error("Schau auf einen Boden, ein Möbelstück oder dein Graffiti und öffne Wohnen.");return;}
            x=hit[0];y=hit[1];z=hit[2];key=w.idx(x,y,z);
            old=home.all.get(key);
            WorldArt.Mark mark=w.art.marks.get(key);
            if(mark!=null&&!mark.gate()){frame(mark);return;}
        }
        if(old==null){
            PlayMenu.Page page=menu.new Page("Wohnen · auf den Boden stellen",true);
            for(int i=0;i<TROPHY;i++){
                final int k=i;
                page.tile("room"+k,NAMES[k],"Farbe oder Holz auswählen",()->colors(k),0xff74452c);
            }
            for(int j=0;j<Adventure.PRIZES.length;j++)if((g.book.treasures&(1<<j))!=0){
                final int prize=j;
                page.tile("prize"+j,Adventure.PRIZES[j],"Auf einem Sockel ausstellen",()->{
                    try{
                        Item next;
                        synchronized(w){next=home.make(w,x,y,z,TROPHY,prize,0);}
                        save(next,0,0,Adventure.PRIZES[prize]);
                    }catch(IllegalArgumentException ex){error(ex.getMessage());}
                },0xff684e78);
            }
            page.tile("paint","Bilderrahmen","Schau auf dein Graffiti und öffne Wohnen.",()->error("Sprühe zuerst ein Graffiti. Schau es an und öffne Wohnen."),0xff445578);
            page.row("Zurück zum Spiel","",null);page.show();return;
        }
        Item p=old;
        if(p.kind==PLAY){new PlaygroundMenu(menu).edit(this);return;}
        PlayMenu.Page page=menu.new Page(p.kind==TROPHY?Adventure.PRIZES[p.finish]:NAMES[p.kind]+" · "+FINISH[p.finish]);
        if(p.seat())page.tile("room"+p.kind,"Hinsetzen","Bewege dich zum Aufstehen.",()->{
            synchronized(w){
                if(g.helm.driving>=0||w.tracks.ride.active()||w.boat.active||home.all.get(key)!=p){error("Bitte zuerst aussteigen.");return;}
                home.seat=key;
                if(!home.sit(w,false)){error("Hier ist zu wenig Platz.");return;}
                g.resetMotion();g.clearInput();
            }
            g.message("Bewegen zum Aufstehen");
        },0xff245d57);
        if(p.kind==BED&&w.village!=null){
            if(p.on)page.tile("back","Ausziehen lassen","Zurück ins Dorf",()->save(p.style(p.finish,p.turn,false,p.dawn),0,0,"Zurück im Dorf"),0xff885333);
            else page.tile("village","Einziehen lassen","Wähle einen Bewohner",this::invite,0xff476328);
        }
        if(p.kind==BED&&!p.on)page.tile("room0","Schlafen","Bis zum Morgen schlafen. Online wird es für alle hell.",this::sleep,0xff524971);
        if(p.kind==DOOR||p.kind==WINDOW||p.kind==CURTAIN||p.kind==CUPBOARD||p.kind==LAMP){
            String action=p.kind==LAMP?(p.on?"Licht aus":"Licht an"):(p.on?"Schließen":"Öffnen");
            page.tile("room"+p.kind,action,NAMES[p.kind],()->save(p.style(p.finish,p.turn,!p.on,0),0,0,action),0xff245d57);
        }
        if(p.kind==CHEST){
            page.tile("room11","Einlagern","Aus deinem Vorrat in die Truhe",()->contents(true),0xff245d57);
            page.tile("pack","Herausnehmen",p.total()+" Blöcke in der Truhe",()->contents(false),0xff245d57);
        }
        if(p.kind!=TROPHY&&!(p.kind==BED&&p.on))page.tile("paint","Farbe und Holz","Aussehen ändern",()->colors(p.kind),0xff524971);
        page.tile("gear","Drehen","Eine Vierteldrehung",()->save(p.style(p.finish,(p.turn+1)%4,p.on,p.dawn),0,0,"Gedreht"),0xff415d78);
        page.tile("bin","Entfernen","Der Boden bleibt erhalten.",()->save(null,0,0,"Einrichtung entfernt"),0xff843b43);
        page.row("Zurück zum Spiel","",null);page.show();
    }
    void frame(WorldArt.Mark mark){
        PlayMenu.Page page=menu.new Page("Bilderrahmen");
        page.tile("paint",mark.framed?"Rahmen entfernen":"Graffiti einrahmen","Gerahmte Bilder bleiben dauerhaft erhalten.",()->{
            synchronized(w){
                if(w!=g.world||mark.owner!=g.art.owner||w.art.marks.get(key)!=mark){error("Schau auf dein eigenes Graffiti.");return;}
                WorldArt.Mark picture=new WorldArt.Mark(x,y,z,mark.type,mark.face,g.art.now(),mark.owner,mark.name,mark.color).frame(!mark.framed);
                if(w.online){g.art.submit(picture,true);return;}
                w.art.put(w,picture);
            }
            a.save();g.message("Bild geändert");
        },0xff74452c);
        page.row("Zurück zum Spiel","",null);page.show();
    }
    void colors(int k){
        PlayMenu.Page page=menu.new Page(NAMES[k]+" · Farbe und Holz",true);
        for(int i=0;i<FINISH.length;i++){
            final int finish=i;
            page.tile("finish"+i,FINISH[i],NAMES[k],()->{
                try{
                    Item next;
                    synchronized(w){
                        int turn=Math.floorMod(Math.round(w.yaw/1.57079633f),4);
                        next=old==null?home.make(w,x,y,z,k,finish,turn):old.style(finish,old.turn,old.on,old.dawn);
                        if(old==null&&next.hull(w)!=null)next=next.style(finish,Math.floorMod(Math.round((w.yaw-next.hull(w).yaw)/1.57079633f),4),next.on,0);
                    }
                    save(next,0,0,NAMES[k]+" · "+FINISH[finish]);
                }catch(IllegalArgumentException ex){error(ex.getMessage());}
            },0xff245d57);
        }
        page.row("Zurück","",this::open);page.show();
    }
    void invite(){
        PlayMenu.Page page=menu.new Page("Wer soll hier wohnen?",true);
        for(int i=0;i<4;i++){
            int job=i;
            page.tile("person"+job,Village.NAME[job],Village.JOB[job],()->{
                save(old.style(job,old.turn,true,0),0,0,Village.NAME[job]+" zieht am Abend ein.");
            },0xff476328);
        }
        page.row("Zurück zum Spiel","",null);page.show();
    }
    void sleep(){
        long now=g.art.now();
        synchronized(w){
            if(w!=g.world||home.all.get(key)!=old)return;
            if(!w.weather.dark(w)){error("Du kannst nachts schlafen.");return;}
            if(!w.online&&w.story){
                w.survival.time=0;w.survival.mobs.clear();w.revision++;
            }else{
                long cycle=w.online?720000:480000;
                long end=w.online?cycle:210000;
                long until=now+end-Math.floorMod(now+Math.floorMod(w.seed,cycle),cycle);
                save(old.style(old.finish,old.turn,false,until),0,0,"Guten Morgen!");return;
            }
        }
        a.save();g.message("Guten Morgen!");
    }
    void contents(boolean deposit){
        PlayMenu.Page page=menu.new Page(deposit?"Einlagern":"Herausnehmen",true);
        synchronized(w){
            for(int i=1;i<World.NAMES.length;i++){
                int n=deposit?w.progress.inventory[i]:old.stock[i];
                if(n<=0||Nature.liquid(i))continue;
                final int b=i;
                page.tile("block"+b,World.NAMES[b]+" · "+n,deposit?"Einlagern":"Entnehmen",()->amount(b,deposit,n),0xff22525b);
            }
        }
        if(page.n==0)page.row("Leer","Keine festen Blöcke",this::open);
        page.row("Zurück","",this::open);page.show();
    }
    void amount(int block,boolean deposit,int n){
        String action=deposit?"Einlagern":"Herausnehmen";
        PlayMenu.Page page=menu.new Page(action+" · "+World.NAMES[block]);
        for(int count:new int[]{1,10})if(n>=count){
            String label=count+" "+World.NAMES[block];
            page.tile("block"+block,label,action,()->save(old,block,deposit?count:-count,action+" · "+label),0xff22525b);
        }
        page.row("Zurück","",()->contents(deposit));page.show();
    }
    void save(Item next,int block,int amount,String message){
        try{
            synchronized(w){
                if(g.world!=w)return;
                home.validate(w,old,next);
                if(w.online){
                    OnlineSession session=a.online==null?null:a.online.session;
                    require(session!=null&&session.world==w&&session.healthy&&!session.streaming&&session.modern instanceof OnlineV6,"Verbindung abwarten");
                    ((OnlineV6)session.modern).furnish(old,next,block,amount,message);return;
                }
                if(amount!=0)next=old.transfer(w.progress,block,amount);
                home.install(w,key,next);w.revision++;
            }
            a.save();g.message(message);
        }catch(IllegalArgumentException ex){error(ex.getMessage());}
    }
}
