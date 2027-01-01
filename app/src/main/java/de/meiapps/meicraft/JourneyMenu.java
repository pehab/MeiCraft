package de.meiapps.meicraft;

/** Book-specific homes and group destinations reuse the existing map and journal. */
final class JourneyMenu {
    final PlayMenu menu;
    final World w;
    final GameView g;
    final OnlineSession s;
    JourneyMenu(PlayMenu menu){
        this.menu=menu;w=menu.world;g=menu.g;
        s=w.online&&menu.a.online!=null?menu.a.online.session:null;
    }
    void say(String words){g.message(words);}
    void open(){
        PlayMenu.Page page=menu.new Page("Unsere Welt",true);
        Atlas.Pin home=g.map.home(w,s);
        if(home!=null)page.tile("homePoint","Nach Hause","Zeige mir den Weg nach Hause",()->navigate(home),0xff325c40);
        page.tile("flagHome",home==null?"Heimat setzen":"Heimat ändern","Dein Platz in dieser Welt für dieses Entdeckerbuch",()->{
            if(home==null)setHome();
            else{
                PlayMenu.Page confirm=menu.new Page("Dein Zuhause hierher verlegen?",true);
                confirm.tile("yes","Hier wohnen","Den alten Punkt ersetzen",this::setHome,0xff32634d);
                confirm.tile("cancel","Behalten","Alles bleibt wie bisher",null,0xff843b43);confirm.show();
            }
        },0xff77532e);
        page.tile("map","Weltkarte","Markiere Orte und finde Wege.",g.map::open,0xff215b7a);
        page.tile("season5","Jahreszeiten","Schalte die Jahreszeiten ein oder aus.",this::seasons,0xff385582);
        if(s!=null){
            page.tile("friends","Gemeinsam reisen","Finde deine Mitspieler oder setze einen Treffpunkt.",this::travel,0xff215b7a);
            page.tile("treasure","Unsere Schätze","Trage deine Funde in die gemeinsame Karte ein.",this::collection,0xff77532e);
        }else page.tile("treasure","Meine Schätze","Deine Funde ansehen",()->new TreasureHunt(g).collection(),0xff77532e);
        page.tile("train","Transport","Fahren, segeln und fliegen. Hier findest du auch die Flugschule.",()->new TransportControls(g).open(),0xff514970);
        page.row("Zurück zum Spiel","",null);page.show();
    }
    void setHome(){
        Atlas.Pin pin=here("Zuhause",3,0);
        g.map.prefs.edit().putString("home:"+g.map.scope(w,s),pin.encode()).apply();
        say("Das Haus auf der Karte zeigt jetzt dein Zuhause.");
    }
    Atlas.Pin here(String name,int icon,long owner){
        synchronized(w){return new Atlas.Pin(owner,(int)w.x,(int)w.z,icon,2,name);}
    }
    void navigate(Atlas.Pin pin){
        g.map.goal=g.map.new Point(pin.name,Atlas.ICONS[pin.icon],Atlas.COLORS[pin.color],pin.x+.5f,pin.z+.5f);
        say("Folge dem Pfeil. "+pin.name);
    }
    void seasons(){
        PlayMenu.Page page=menu.new Page("Jahreszeiten dieser Welt",true);
        for(int i=0;i<6;i++){
            int n=i;
            if(!w.online&&w.story&&i>0&&i<5)continue;
            String name=Horizon.MONTHS[n];
            page.tile("season"+i,name,n==5?"Alle dreißig Minuten eine andere Jahreszeit.":name,()->{
                if(w.online){
                    if(s==null||!s.owner()){say("Nur der Weltbesitzer kann die Jahreszeit ändern.");return;}
                    OnlineRealtime live=s.realtime;
                    if(live==null||!live.connected||s.closed){say("Warte auf die Verbindung zur Welt.");return;}
                    s.worker.execute(()->{
                        if(s.closed)return;
                        try{
                            live.db.request("PUT",live.base+"/live/season",n);
                            say("Für alle gespeichert · "+name);
                        }catch(Exception e){say("Jahreszeit konnte nicht gespeichert werden. Verbindung und Weltregeln prüfen.");}
                    });
                    return;
                }
                synchronized(w){w.horizon.setting=n;w.revision++;}
                say("Jahreszeiten. "+name);
            },w.horizon.setting==i?0xff32634d:0xff385582);
        }
        page.row("Zurück","",this::open);page.show();
    }
    void travel(){
        PlayMenu.Page page=menu.new Page("Gemeinsam reisen",true);
        page.tile("flagHome","Treffpunkt teilen","Alle sehen hier eine Fahne auf der Karte.",()->publish(here("Treffpunkt",1,w.pets.local)),0xff77532e);
        if(g.hints())for(OnlineSession.Player p:s.players){
            if(p.uid.equals(s.firebase.uid))continue;
            page.tile("friends",p.name,"Zeige mir unterwegs die Richtung zu "+p.name,()->{
                WorldMap.Point route=g.map.new Point(p.name,"●",p.color,0,0);route.player=p.uid;
                if(!route.locate(w,s)){say("Diese Person ist gerade nicht da.");return;}
                g.map.goal=route;say("Folge dem Pfeil zu "+p.name);
            },0xff215b7a);
        }
        synchronized(w){
            for(Atlas.Pin pin:w.atlas.shared.values())if(pin.icon==1)
                page.tile("flagHome",pin.name+" · "+pin.x+" / "+pin.z,"Dorthin gehen",()->navigate(pin),0xff32634d);
        }
        page.row("Zurück","",this::open);page.show();
    }
    void publish(Atlas.Pin pin){
        if(s.world!=w||!s.healthy||s.streaming||!(s.modern instanceof OnlineV6)){say("Bitte auf die Verbindung warten.");return;}
        try{((OnlineV6)s.modern).pin(-1,null,pin);}catch(IllegalArgumentException ex){say(ex.getMessage());}
    }
    void collection(){
        int bits;
        synchronized(w){bits=Horizon.shared(w);}
        PlayMenu.Page page=menu.new Page("Unsere Schätze · "+Integer.bitCount(bits)+" / 6",true);
        for(int i=0;i<6;i++){
            int k=i;boolean shared=(bits&(1<<i))!=0,own=(g.book.treasures&(1<<i))!=0;
            String prize=Adventure.PRIZES[i];
            page.tile((own||shared?"prize":"site")+i,shared?"★ "+prize:own?prize+" teilen":Adventure.NAMES[i],
                shared?"Schon gemeinsam entdeckt.":own?"Setze einen Stern für alle auf die Karte.":"Öffne die Schatzkarte.",()->{
                    if(shared){g.map.open();return;}
                    if(!own){new TreasureHunt(g).open();return;}
                    if(w.adventure==null){say("Hier gibt es keine Schatzorte.");return;}
                    Adventure.Site site=w.adventure.sites[k];
                    publish(new Atlas.Pin(w.pets.local,site.x,site.z,0,0,"★ "+prize));
                },shared?0xff32634d:own?0xff77532e:0xff385582);
        }
        page.row("Zurück","",this::open);page.show();
    }
}
