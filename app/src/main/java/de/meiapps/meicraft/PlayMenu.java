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
            String intro="Halte ein Bild mit dem Finger fest. Dann sage ich dir, was es macht. Tippe kurz, um es zu öffnen.";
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
        void show(){a.paused=true;g.clearInput();dialog.show();}
    }
    void main(OnlineSession s){
        Page p=new Page(s==null?a.active.label():s.name+" · Online",true);
        p.row("Weiterbauen","Zurück in die Welt",null,0xffffdb76);
        p.row("Weltkarte","Orte markieren und Ziele finden",g.map::open);
        p.row("Entdeckerbuch",g.book.summary(),g.book::open);
        p.row("Mein Zoo","Gesammelte Tiere ins Gehege setzen",()->new PetControls(g).zoo());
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
    void tools(){
        if(world.boat.active||world.tracks.ride.active()||g.helm.driving>=0){g.message("Erst die Fahrt beenden");return;}
        if(g.drives.editing()){g.drives.menu();return;}
        if(g.mechanics.stage>0){g.mechanics.open();return;}
        Page p=new Page("Bauwerkzeuge");
        p.row("Schalter und Türen","Blöcke bewegen und Druckplatten verbinden",g.mechanics::open);
        p.row("Aufzüge und Drehmotoren","Fahrstuhl, Riesenrad oder Karussell bauen",g.drives::menu);
        p.row("Schienen und Achterbahn","Gleise, Weichen und Stationen setzen",g.rail::menu);
        p.row("Schiff · Steuerblock","Einen Block am Schiff anvisieren oder an Bord gehen",g.helm::menu);
        p.row("Sprühdose · Name und Farbe","Beschriften und bemalen",g.art::open);
        p.row("Zurück zum Spiel","",null,0xffffdb76);p.show();
    }
    void settings(OnlineSession s){
        Page p=new Page("Hilfe und Einstellungen");
        p.row("Hinweise vorlesen",a.kids.automatic?"An · Tippen zum Ausschalten":"Aus · Tippen zum Einschalten",a.kids::toggle);
        if(!g.status.isEmpty())p.row("Letzten Hinweis vorlesen",g.status,()->a.kids.say(g.status));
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
            "\n\nAn einer Station erscheint »Einsteigen«. Am Steuerblock kannst du das Schiff steuern. Im Aufzug bringen dich die Pfeile nach oben und unten."+
            "\n\nMit + baust du, mit − baust du ab. Unter »Bauen« richtest du Schalter und Fahrzeuge ein. Zum Erkunden ohne Abbauen wähle den Spielmodus »Umschauen«.")
            .setPositiveButton("Los geht’s",null).setOnDismissListener(d->a.resumePlay()).show();
    }
}
