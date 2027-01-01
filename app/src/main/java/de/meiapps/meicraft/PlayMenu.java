package de.meiapps.meicraft;

import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Shared menu tree for creative, story and online worlds. */
final class PlayMenu {
    final GameView g;
    final MainActivity a;
    final World world;
    PlayMenu(GameView game){g=game;a=g.activity;world=g.world;}
    int dp(int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    final class Page{
        final android.app.Dialog dialog=new android.app.Dialog(a,android.R.style.Theme_Material_Light_NoActionBar_Fullscreen);
        final LinearLayout root=g.book.line(false),rows=g.book.line(false);
        final boolean compact;
        final int columns;
        int n;
        LinearLayout line;
        Page(String title){this(title,false);}
        Page(String title,boolean compact){
            this.compact=compact;
            int width=a.getResources().getConfiguration().screenWidthDp;
            columns=compact?(width>=580?4:width>=420?3:2):(width>=800?3:width>=490?2:1);
            root.setBackgroundColor(0xff102f35);
            if(android.os.Build.VERSION.SDK_INT>=30){
                root.setOnApplyWindowInsetsListener((v,insets)->{
                    android.graphics.Insets edges=insets.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout());
                    v.setPadding(edges.left,edges.top,edges.right,edges.bottom);
                    return insets;
                });
            }else root.setFitsSystemWindows(true);
            LinearLayout bar=g.book.line(true);
            bar.setPadding(dp(9),dp(4),dp(9),dp(4));bar.setBackgroundColor(0xff143d42);
            TextView label=g.book.text(title,18,Pictures.GOLD);
            label.setSingleLine(true);label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            label.setPadding(dp(8),0,dp(6),0);a.kids.listen(label,title);
            bar.addView(label,new LinearLayout.LayoutParams(0,-2,1));
            String intro="Halte ein Bild mit dem Finger fest. Dann sage ich dir, was es macht. Tippe kurz, um es zu öffnen. Das rote Quadrat stoppt das Vorlesen.";
            bar.addView(a.kids.action("sound","Vorlesen",()->a.kids.say(title+". "+intro)),dp(48),dp(48));
            bar.addView(a.kids.action("cancel","Schließen",dialog::dismiss),dp(48),dp(48));
            root.addView(bar);
            rows.setPadding(dp(7),dp(4),dp(7),dp(8));
            ScrollView scroll=new ScrollView(a);scroll.addView(rows);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
            dialog.setContentView(root);dialog.setOnDismissListener(d->a.resumePlay());
        }
        void row(String title,String hint,Runnable run){row(title,hint,run,0xff19494e);}
        void row(String title,String hint,Runnable run,int color){tile(Pictures.key(title),title,hint,run,color);}
        void tile(String key,String title,String hint,Runnable run,int color){
            if(n++%columns==0){
                line=g.book.line(true);line.setWeightSum(columns);line.setBaselineAligned(false);
                rows.addView(line,new LinearLayout.LayoutParams(-1,-2));
            }
            if(key.equals("bin"))color=0xff843b43;
            else if(color==0xff19494e){
                switch(key){
                    case "map":case "friends":case "boat":case "fly":color=0xff215b7a;break;
                    case "book":case "gear":case "save":case "rail":color=0xff514970;break;
                    case "bench":case "hammer":case "pack":case "paint":color=0xff844b32;break;
                    case "zoo":case "paw":case "walk":color=0xff32634d;break;
                    default:break;
                }
            }
            LinearLayout tile=g.book.line(!compact);tile.setGravity(compact?Gravity.CENTER:Gravity.CENTER_VERTICAL);
            int pad=dp(compact?5:10);
            tile.setPadding(pad,dp(6),pad,dp(6));
            tile.setMinimumHeight(dp(compact?75:72));
            tile.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x55ffffff),g.book.panel(color,14),null));
            android.widget.ImageView picture=new android.widget.ImageView(a);
            int size=compact&&a.getResources().getConfiguration().screenHeightDp>=480?58:42;
            picture.setImageDrawable(a.kids.art.icon(key,size));tile.addView(picture,dp(size),dp(size));
            int ink=color==0xffffdb76?Pictures.INK:Color.WHITE;
            LinearLayout words=g.book.line(false);
            if(!compact)words.setPadding(dp(10),0,0,0);
            TextView label=g.book.text(title,compact?14:16,ink);label.setTypeface(Typeface.DEFAULT_BOLD);
            if(compact)label.setGravity(Gravity.CENTER);
            words.addView(label,new LinearLayout.LayoutParams(-1,-2));
            if(!compact&&!hint.isEmpty())words.addView(g.book.text(hint,13,ink==Color.WHITE?0xffd5eeee:Pictures.INK));
            tile.addView(words,compact?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1));
            tile.setFocusable(true);a.kids.listen(tile,title+". "+hint);
            tile.setOnClickListener(v->{dialog.dismiss();if(run!=null)a.handler.post(()->{
                if(g.world==world&&!a.busy)run.run();
            });});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);
            lp.setMargins(dp(4),dp(4),dp(4),dp(4));line.addView(tile,lp);
        }
        void show(){a.paused=true;g.clearInput();dialog.show();a.kids.watch(root);}
    }
    void main(OnlineSession s){
        Page p=new Page(s==null?a.active.label():s.name+" · Online",true);
        p.row("Weiterbauen","Zurück in die Welt",null,0xffffdb76);
        if(world.moon)p.tile("earth","Zur Heimat","Mondbasis speichern und ohne Rakete zurückkehren",()->a.travel(world),0xff315987);
        p.tile("homePoint","Unsere Welt","Zuhause, Reisen, Jahreszeiten und Schätze",()->new JourneyMenu(this).open(),0xff32634d);
        p.row("Weltkarte","Orte markieren und Ziele finden",g.map::open);
        p.tile("fun0","Spiel und Spaß","Spielgeräte, Rennen, Fußball und Verstecken",()->new PlaygroundMenu(this).open(),0xff704084);
        if(!world.moon)p.tile("village","Dorf","Bewohner finden, tauschen und helfen",()->new VillageMenu(this).open(),0xff476328);
        if(!world.moon)p.tile("treasure","Schatzkarte","Ziele suchen und Schalterrätsel lösen",()->new TreasureHunt(g).open(),0xff77532e);
        p.row("Entdeckerbuch",g.book.summary(),g.book::open);
        p.row("Mein Zoo","Gesammelte Tiere ins Gehege setzen",()->new PetControls(g).zoo());
        p.tile("train","Transport","Fahrzeuge, Züge, Schiffe und Flugschule",()->new TransportControls(g).open(),0xff275780);
        p.tile("room0","Wohnen","Schau auf den Boden oder ein Möbelstück. Hier kannst du einrichten.",()->new HomeControls(this).open(),0xff844b32);
        p.tile("garden7","Mein Garten","Schau auf Gras, Erde, Wasser oder Holz. Hier kannst du pflanzen und ernten.",this::garden,0xff32634d);
        p.row("Meine Haustiere","Rufen, warten lassen oder umbenennen",()->new PetControls(g).list());
        p.row("Bauwerkzeuge","Schalter, Aufzüge, Bahnen, Schiffe und Farben",this::tools);
        p.row("Baumaterial wählen","Blöcke und Vorräte",a::palette);
        if(s!=null){
            p.row("Werkbank / Werkzeuge","Herstellen und verbessern",a.online::workbench);
            p.row("Spieler / Einladung","Mit anderen spielen",a.online::players);
        }else{
            if(world.story)p.row("Story und Werkbank","Aufträge und Werkzeuge",a::storyMenu);
            else p.row(world.flying?"Laufen statt fliegen":"Fliegen statt laufen","Fortbewegung wechseln",()->{
                synchronized(world){world.flying=!world.flying;}g.resetMotion();
            });
            p.row("Spielstand speichern","",()->a.save(true));
        }
        p.row("Hilfe und Einstellungen","Spieltipps, Umschauen und Grafik",()->settings(s));
        if(s==null)p.row("Hauptmenü","Welt wechseln",a::showHome);
        else p.row("Online-Welt verlassen","Zurück zum Hauptmenü",a.online::leave);
        p.show();
    }
    void garden(){
        int[] hit;
        Garden.Plot plant;
        int soil,stage;
        long remaining=0;
        synchronized(world){
            hit=world.ray(6);
            if(hit==null){gardenHelp();return;}
            soil=world.get(hit[0],hit[1],hit[2]);
            plant=world.garden.plots.get(world.idx(hit[0],hit[1],hit[2]));
            long now=System.currentTimeMillis();
            stage=plant==null?0:plant.stage(world,now);
            if(plant!=null&&plant.kind<Garden.FLOWER)remaining=plant.remaining(world,now);
        }
        Page page=new Page(plant==null?"Mein Garten":Garden.NAMES[plant.kind],plant==null);
        if(plant==null){
            for(int i=0;i<Garden.NAMES.length;i++)if(Garden.accepts(i,soil)){
                final int k=i;
                page.tile("garden"+k,Garden.NAMES[k],Garden.tip(k),()->editGarden(hit,null,k),0xff32634d);
            }
            if(page.n==0){gardenHelp();return;}
        }else{
            int k=plant.kind;
            if(!Garden.GOODS[k].isEmpty()){
                String stock="Korb am Beet · "+plant.basket+" "+Garden.GOODS[k];
                if(remaining>0)stock="Reif in "+Garden.timeLeft(remaining)+" · "+stock;
                page.tile("garden"+k,stage==3?"Ernten":"Wächst · "+stage+" / 3",stock,()->editGarden(hit,plant,k),0xff32634d);
                if(k==Garden.HIVE&&stage==0)page.row("Blumen für Bienen",Garden.tip(k),()->a.kids.say(Garden.tip(k)));
            }
            page.tile("bin","Entfernen","Auch der Korb an diesem Platz wird entfernt.",()->{
                a.paused=true;
                new Kids.Builder(a).setTitle(Garden.NAMES[k]).setMessage("Pflanzung oder Holzfarbe und den Korb entfernen?")
                    .setPositiveButton("Entfernen",(d,i)->editGarden(hit,plant,-1))
                    .setNegativeButton("Abbrechen",null).setOnDismissListener(d->a.resumePlay()).show();
            },0xff843b43);
        }
        page.row("Gartenhilfe","Pflanzen, Bienen und Tierbabys",this::gardenHelp);
        page.row("Zurück zum Spiel","",null);page.show();
    }
    void gardenHelp(){
        a.paused=true;
        new Kids.Builder(a).setTitle("Mein Garten").setMessage("Schau auf Gras oder Erde und öffne den Garten. Gemüse und Beeren brauchen mit Wasser eine Stunde, ohne Wasser zwei. Obstbäume brauchen mit Wasser zwei Stunden, ohne Wasser vier. Für Seerosen schau auf Wasser, für Holzfarben auf Holz. Blumen locken Bienen zum Stock. Zum Ernten schau auf den Boden der Pflanze und öffne den Garten. Für Schafe, Hasen und Enten lass reifes Futter am Wasser stehen. Andere Tiere brauchen andere Plätze. Öffne Mein Zoo, tippe auf Wie bekomme ich Tierbabys und wähle dein Tier.")
            .setPositiveButton("Zurück",null).setOnDismissListener(d->a.resumePlay()).show();
    }
    void editGarden(int[] hit,Garden.Plot old,int k){
        if(world!=g.world)return;
        try{
            String result;
            synchronized(world){
                int x=hit[0],y=hit[1],z=hit[2],id=world.idx(x,y,z);
                if(world.home.reserved(world,x,y,z)||world.garden.plots.get(id)!=old)throw new IllegalArgumentException("Öffne den Garten noch einmal.");
                long now=System.currentTimeMillis();
                Garden.Plot next=k<0?null:old==null?world.garden.plant(world,x,y,z,k,now):old.harvest(world,now);
                result=k<0?"Entfernt":old==null?Garden.NAMES[k]+" · "+Garden.tip(k):"Im Korb · "+next.basket+" "+Garden.GOODS[k];
                if(world.online){
                    OnlineSession s=a.online==null?null:a.online.session;
                    if(s==null||s.world!=world||!s.healthy||s.streaming||!(s.modern instanceof OnlineV6))
                        throw new IllegalArgumentException("Bitte auf die Verbindung warten.");
                    ((OnlineV6)s.modern).garden(old,next,result);return;
                }
                if(next==null)world.garden.plots.remove(id);else world.garden.plots.put(id,next);
                world.revision++;
            }
            a.save();g.message(result);
        }catch(IllegalArgumentException ex){g.message(ex.getMessage());}
    }
    void tools(){
        if(world.boat.active||world.tracks.ride.active()||g.helm.driving>=0){g.message("Erst die Fahrt beenden");return;}
        if(g.drives.editing()){g.drives.menu();return;}
        if(g.mechanics.stage>0){g.mechanics.open();return;}
        Page p=new Page("Bauwerkzeuge");
        p.row("Schalter und Türen","Blöcke bewegen und Druckplatten verbinden",g.mechanics::open);
        p.row("Aufzüge und Drehmotoren","Fahrstuhl, Riesenrad oder Karussell bauen",g.drives::menu);
        p.tile("truck","Transport","Fahrzeuge, Bahn und Anker",()->new TransportControls(g).open(),0xff275780);
        p.row("Schienen und Achterbahn","Loopings, Steilkurven, Lifte und Stationen",g.rail::menu);
        p.row("Schiff · Steuerblock","Einen Block am Schiff anvisieren oder an Bord gehen",g.helm::menu);
        p.row("Sprühdose · Name und Farbe","Beschriften und bemalen",g.art::open);
        p.row("Zurück zum Spiel","",null,0xffffdb76);p.show();
    }
    void settings(OnlineSession s){
        Page p=new Page("Hilfe und Einstellungen");
        p.tile(a.kids.automatic?"sound":"stopSpeech","Automatisch vorlesen · "+(a.kids.automatic?"An":"Aus"),
            (a.kids.automatic?"Tippen zum Ausschalten. ":"Tippen zum Einschalten. ")+"Für dieses Gerät. Zum Vorlesen kannst du immer ein Bild gedrückt halten.",
            a.kids::toggle,a.kids.automatic?0xff32634d:0xff385582);
        if(!g.status.isEmpty())p.row("Letzten Hinweis vorlesen",g.status,()->a.kids.say(g.status));
        p.tile("helicopter","Flugschule","Ballon, Luftschiff, Flugzeug, Hubschrauber und Rakete bauen",()->new TransportControls(g).flightSchool(),0xff26665c);
        p.row("So geht’s","Tiere, Fahrten und Bauen",this::help);
        p.row("Spielmodus",g.lookOnly?"Umschauen":"Bauen",g::playMode);
        p.row("Anzeigehilfen",g.showPlayerHints?"Namen anzeigen":"Namen ausgeblendet",g::visibilitySettings);
        p.row("Grafik",g.economy?"Sparsam · weniger Effekte":"Automatisch · passt sich dem Gerät an",()->{
            g.economy=!g.economy;
            a.getSharedPreferences("play-settings",0).edit().putBoolean("economy",g.economy).apply();
            g.message(g.economy?"Grafik sparsam":"Grafik automatisch");
        });
        if(s!=null)p.row("Online-Diagnose","Leistung und Verbindung prüfen",a.online::diagnostics);
        p.row("Zurück zum Menü","",()->main(s));
        if(s!=null&&s.owner())p.row("Online-Welt löschen","Nur für den Besitzer",()->{
            if(a.online.session==s&&s.owner())a.online.confirmDelete(s);
        },0xff80383c);
        p.show();
    }
    void help(){
        a.paused=true;
        new Kids.Builder(a).setTitle("So geht’s").setMessage(
            "Halte ein Bild gedrückt, um es dir vorlesen zu lassen. Links läufst du, rechts wischst du zum Umsehen. Schau Tiere und Blöcke kurz an, um dein Entdeckerbuch zu füllen. Schau ein Tier an und tippe auf »Tier«. Entdeckte Arten stehen in „Mein Zoo“ bereit. Schau auf den Boden im Gehege und wähle dort „Tier einsetzen“."+
            "\n\nAn einer Station erscheint »Einsteigen«. Am goldenen Steuerblock übernimmst du das Steuer. Unter Transport → Flugschule findest du die Bauanleitungen für alle Fluggeräte. Im Aufzug bringen dich die Pfeile nach oben und unten."+
            "\n\nMit + baust du, mit − baust du ab. Unter »Bauen« richtest du Schalter und Fahrzeuge ein. Zum Erkunden ohne Abbauen wähle den Spielmodus »Umschauen«.")
            .setPositiveButton("Los geht’s",null).setOnDismissListener(d->a.resumePlay()).show();
    }
}
